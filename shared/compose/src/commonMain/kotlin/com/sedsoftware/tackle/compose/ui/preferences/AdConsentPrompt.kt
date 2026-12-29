package com.sedsoftware.tackle.compose.ui.preferences

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.root.PrivacyLinks
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.ad_consent_allow
import tackle.shared.compose.generated.resources.ad_consent_body
import tackle.shared.compose.generated.resources.ad_consent_decline
import tackle.shared.compose.generated.resources.ad_consent_title
import tackle.shared.compose.generated.resources.instance_privacy
import tackle.shared.compose.generated.resources.privacy_failed

@Suppress("CompositionLocalAllowlist")
val LocalAdConsent = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun AdConsentDialog(onAccept: () -> Unit, onDecline: () -> Unit, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            AdConsentPrompt(onAccept, onDecline, onDismiss)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdConsentPrompt(onAccept: () -> Unit, onDecline: () -> Unit, onDismiss: () -> Unit) = MulberryTheme {
    val focus = remember { FocusRequester() }
    Surface(
        Modifier.widthIn(max = 432.dp).padding(horizontal = 12.dp, vertical = 16.dp).featureBack(onDismiss),
        shape = TackleShapes.media,
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(Res.string.ad_consent_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(Res.string.ad_consent_body), style = MaterialTheme.typography.bodyMedium)
                AdPolicyLink()
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.ad_consent_decline), onDecline,
                    Modifier.focusRequester(focus).testTag("ads.decline"), priority = ButtonPriority.Text,
                )
                MulberryButton(
                    stringResource(Res.string.ad_consent_allow), onAccept,
                    Modifier.testTag("ads.allow"), priority = ButtonPriority.Text,
                )
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun AdPolicyLink() = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val handler = LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    Text(
        stringResource(Res.string.instance_privacy),
        modifier = Modifier.testTag("ads.policy").heightIn(min = 48.dp).clickable(role = Role.Button) {
            failed = runCatching { handler.openUri(PrivacyLinks.POLICY) }.isFailure
        }.padding(vertical = 12.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
    )
    if (failed) {
        Text(
            stringResource(Res.string.privacy_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
        )
    }
}
