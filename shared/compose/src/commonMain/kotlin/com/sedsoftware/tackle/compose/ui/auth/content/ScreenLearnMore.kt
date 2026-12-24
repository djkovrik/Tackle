package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.auth_example
import tackle.shared.compose.generated.resources.auth_example_instruction
import tackle.shared.compose.generated.resources.auth_join
import tackle.shared.compose.generated.resources.auth_learn_more
import tackle.shared.compose.generated.resources.auth_mastodon_description
import tackle.shared.compose.generated.resources.auth_no_account
import tackle.shared.compose.generated.resources.auth_server_description
import tackle.shared.compose.generated.resources.status_alt_close

@Composable
internal fun ServerHelpSheet(component: AuthComponent) {
    val visit = component.visit.subscribeAsState().value
    val first = remember { FocusRequester() }
    var mounted by remember(component) { mutableStateOf(true) }
    DisposableEffect(component) { onDispose { mounted = false } }
    fun available() = mounted && visit.active && component.visit.value === visit && component.model.value.isLearnMoreVisible

    fun close() {
        if (available()) component.onHideLearnMore()
    }
    ModalBottomSheet(
        sheetMaxWidth = sheetMaxWidth(),
        onDismissRequest = ::close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = TackleShapes.sheet,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        LaunchedEffect(component) {
            withFrameNanos { }
            first.requestFocus()
        }
        ScreenLearnMore(
            first = first,
            onClose = ::close,
            onJoinMastodonClick = {
                if (available()) component.onJoinMastodonClick()
            },
        )
    }
}

@Composable
internal fun ScreenLearnMore(
    onJoinMastodonClick: () -> Unit = {},
    first: FocusRequester = remember { FocusRequester() },
    onClose: () -> Unit = {},
) {
    MulberryTheme {
        ServerHelp(first, onClose, onJoinMastodonClick)
    }
}

@Composable
private fun ServerHelp(first: FocusRequester, onClose: () -> Unit, onJoin: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val close = stringResource(Res.string.status_alt_close)
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                onClose()
                true
            } else false
        }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.auth_learn_more), Modifier.weight(1f).semantics { heading() },
                style = type.titleLarge,
            )
            IconButton(
                onClose,
                Modifier.size(48.dp).testTag("auth-close-help").focusRequester(first)
                    .semantics { contentDescription = close },
            ) {
                AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL)
            }
        }
        Text(stringResource(Res.string.auth_mastodon_description), style = type.bodyMedium)
        Column(
            Modifier.fillMaxWidth().background(colors.secondaryContainer, TackleShapes.quote).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(Res.string.auth_example), style = type.bodySmall, color = colors.onSecondaryContainer)
            val domainStyle = SpanStyle(color = colors.primary, fontWeight = FontWeight.SemiBold)
            Text(
                buildAnnotatedString {
                    append("@anna@")
                    withStyle(domainStyle) { append("social.example") }
                },
                style = type.bodyLarge,
            )
            Text(stringResource(Res.string.auth_example_instruction), style = type.bodyMedium)
        }
        Text(stringResource(Res.string.auth_server_description), style = type.bodyMedium)
        Text(stringResource(Res.string.auth_no_account), style = type.titleMedium)
        MulberryButton(
            stringResource(Res.string.auth_join), onJoin, Modifier.testTag("auth-join"),
            priority = ButtonPriority.Text, trailingIcon = AtlasIcon.MATERIAL_OPEN_IN_NEW,
        )
    }
}
