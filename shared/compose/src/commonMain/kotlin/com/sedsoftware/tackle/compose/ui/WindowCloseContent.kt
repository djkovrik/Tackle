package com.sedsoftware.tackle.compose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.root.WindowClose
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.window_close_discard
import tackle.shared.compose.generated.resources.window_close_collection
import tackle.shared.compose.generated.resources.window_close_edit
import tackle.shared.compose.generated.resources.window_close_editor
import tackle.shared.compose.generated.resources.window_close_editor_media
import tackle.shared.compose.generated.resources.window_close_filter
import tackle.shared.compose.generated.resources.window_close_report
import tackle.shared.compose.generated.resources.window_close_rules
import tackle.shared.compose.generated.resources.window_close_list
import tackle.shared.compose.generated.resources.window_close_note
import tackle.shared.compose.generated.resources.window_close_profile
import tackle.shared.compose.generated.resources.window_close_saving
import tackle.shared.compose.generated.resources.window_close_stay
import tackle.shared.compose.generated.resources.window_close_follow
import tackle.shared.compose.generated.resources.window_close_scheduled
import tackle.shared.compose.generated.resources.window_close_directory
import tackle.shared.compose.generated.resources.window_close_direct
import tackle.shared.compose.generated.resources.window_close_direct_media
import tackle.shared.compose.generated.resources.window_close_endorsement
import tackle.shared.compose.generated.resources.window_close_tag
import tackle.shared.compose.generated.resources.window_close_title

@Composable
internal fun BeforeWindowClose(owner: Any, dismiss: () -> Unit) {
    val window = CompositionLocalProviders.LocalWindowClose.current ?: return
    DisposableEffect(window, owner) { onDispose(window.beforeRequest(dismiss)) }
}

@Composable
internal fun WindowCloseContent(close: WindowClose) {
    val prompt by close.prompt.subscribeAsState()
    when (val decision = prompt) {
        WindowClose.Prompt.Idle -> Unit
        WindowClose.Prompt.Saving -> WindowSavingMessage()
        is WindowClose.Prompt.Confirm -> key(decision) {
            Dialog(onDismissRequest = decision.stay) {
                WindowClosePanel(decision.losses, decision.stay, decision.discard)
            }
        }
    }
}

@Composable
internal fun WindowSavingMessage() = MulberryTheme {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
        MulberryMessage(stringResource(Res.string.window_close_saving), MessageKind.Info, Modifier.widthIn(max = 480.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WindowClosePanel(forms: Collection<WindowClose.Form>, stay: () -> Unit, discard: () -> Unit) = MulberryTheme {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 380.dp).fillMaxWidth(), shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(
                stringResource(Res.string.window_close_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            forms.forEach { form ->
                val message = when (form) {
                    WindowClose.Form.Collection -> Res.string.window_close_collection
                    WindowClose.Form.Edit -> Res.string.window_close_edit
                    WindowClose.Form.Editor -> Res.string.window_close_editor
                    WindowClose.Form.EditorWithAttachments -> Res.string.window_close_editor_media
                    WindowClose.Form.PrivateNote -> Res.string.window_close_note
                    WindowClose.Form.NotificationRules -> Res.string.window_close_rules
                    WindowClose.Form.Report -> Res.string.window_close_report
                    WindowClose.Form.FilterChanges -> Res.string.window_close_filter
                    WindowClose.Form.ListChanges -> Res.string.window_close_list
                    WindowClose.Form.Follow -> Res.string.window_close_follow
                    WindowClose.Form.Scheduled -> Res.string.window_close_scheduled
                    WindowClose.Form.Directory -> Res.string.window_close_directory
                    WindowClose.Form.Direct -> Res.string.window_close_direct
                    WindowClose.Form.DirectWithAttachments -> Res.string.window_close_direct_media
                    WindowClose.Form.Endorsement -> Res.string.window_close_endorsement
                    WindowClose.Form.FeaturedTag -> Res.string.window_close_tag
                    WindowClose.Form.Profile -> Res.string.window_close_profile
                }
                Text(stringResource(message), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            ) {
                MulberryButton(
                    stringResource(Res.string.window_close_stay), stay, Modifier.focusRequester(focus),
                    size = ButtonSize.Compact, priority = ButtonPriority.Text,
                )
                MulberryButton(
                    stringResource(Res.string.window_close_discard), discard,
                    size = ButtonSize.Compact, priority = ButtonPriority.DestructiveText,
                )
            }
        }
    }
    LaunchedEffect(focus) { focus.requestFocus() }
}
