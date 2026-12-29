package com.sedsoftware.tackle.compose.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.root.PrivacyComponent
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Model
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import com.sedsoftware.tackle.root.PrivacyLinks
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.ad_consent_settings
import tackle.shared.compose.generated.resources.preferences_session
import tackle.shared.compose.generated.resources.privacy_account
import tackle.shared.compose.generated.resources.privacy_deletion
import tackle.shared.compose.generated.resources.privacy_device
import tackle.shared.compose.generated.resources.privacy_device_detail
import tackle.shared.compose.generated.resources.privacy_docs
import tackle.shared.compose.generated.resources.privacy_failed
import tackle.shared.compose.generated.resources.privacy_policy
import tackle.shared.compose.generated.resources.privacy_report
import tackle.shared.compose.generated.resources.privacy_report_hint
import tackle.shared.compose.generated.resources.privacy_server
import tackle.shared.compose.generated.resources.privacy_decimal
import tackle.shared.compose.generated.resources.privacy_size
import tackle.shared.compose.generated.resources.privacy_standards
import tackle.shared.compose.generated.resources.privacy_support
import tackle.shared.compose.generated.resources.privacy_title

@Composable
internal fun PrivacyContent(
    component: PrivacyComponent,
    isCurrent: () -> Boolean = { true },
    onBack: () -> Unit,
) = MulberryTheme {
    key(component) {
        val model = component.model.subscribeAsState().value
        val preferences = component.preferences
        val account = preferences?.model?.subscribeAsState()?.value
        val back = { if (isCurrent()) onBack() }
        val dispatch: (Action) -> Unit = { action ->
            val current = component.model.value
            val valid = if (action == Action.CONFIRM) current === model else current.stage == model.stage
            if (isCurrent() && valid) {
                component.onAction(action)
            }
        }
        when (model.stage) {
            Stage.DELETING, Stage.PARTIAL, Stage.LOCAL_FAILED -> DeletionStatus(model, dispatch)
            else -> if (preferences != null && account != null) {
                val focus = remember { CacheFocus() }
                TackleScreenLayout(
                    modifier = Modifier.featureBack(back),
                    topBar = { PreferencesHeader(stringResource(Res.string.privacy_title), back, focus) },
                ) {
                    if (account.expiredSession) {
                        Text(stringResource(Res.string.preferences_session), Modifier.padding(16.dp).testTag("preferences.expired"))
                    } else {
                        PrivacyOptions(model, account, focus, dispatch) {
                            if (isCurrent()) preferences.onClearCache()
                        }
                    }
                }
                val prompt = account.confirmation
                when {
                    account.expiredSession -> Unit
                    prompt != null -> Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                        CachePrompt(back) { if (isCurrent()) preferences.onConfirmClear(prompt) }
                    }
                    model.stage != Stage.IDLE -> Dialog(
                        onDismissRequest = { dispatch(Action.CANCEL) },
                        properties = DialogProperties(usePlatformDefaultWidth = false),
                    ) { PrivacyPrompt(model, dispatch) }
                }
            }
        }
    }
}

@Composable
private fun PrivacyOptions(
    model: Model,
    account: PreferencesComponent.Model,
    focus: CacheFocus,
    dispatch: (Action) -> Unit,
    clear: () -> Unit,
) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
        val size = model.cacheBytes?.let {
            stringResource(Res.string.privacy_size, megabytes(it, stringResource(Res.string.privacy_decimal)))
        }
        ImageCache(account, focus, size, clear)
        LocalAdConsent.current?.let { open ->
            MulberryButton(
                stringResource(Res.string.ad_consent_settings), open,
                focus.other.padding(horizontal = 16.dp).testTag("privacy.ads"), priority = ButtonPriority.Text,
            )
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Hint(Res.string.privacy_device_detail)
            MulberryButton(
                stringResource(Res.string.privacy_device), { dispatch(Action.DEVICE) },
                focus.other.testTag("privacy.device"), priority = ButtonPriority.DestructiveText, enabled = !account.clearing,
            )
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle(stringResource(Res.string.privacy_server))
            Text(model.server, style = MaterialTheme.typography.bodyMedium)
            MulberryButton(
                stringResource(Res.string.privacy_account), { dispatch(Action.ACCOUNT) },
                focus.other.testTag("privacy.account"), priority = ButtonPriority.DestructiveText,
                trailingIcon = AtlasIcon.MATERIAL_OPEN_IN_NEW,
            )
        }
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            SectionTitle(stringResource(Res.string.privacy_docs))
            DocumentLinks(focus, dispatch)
            ExternalLink(Res.string.privacy_standards, focus.other) { dispatch(Action.CHILD_SAFETY) }
            HorizontalDivider(Modifier.padding(vertical = 12.dp))
            ExternalLink(Res.string.privacy_support, focus.other.testTag("privacy.contact")) { dispatch(Action.CONTACT) }
            Hint(Res.string.privacy_report_hint)
            ExternalLink(Res.string.privacy_report, focus.other.testTag("privacy.report")) { dispatch(Action.REPORT) }
        }
    }
}

private const val BYTES_PER_MB = 1_000_000L
private const val TENTH_MB = BYTES_PER_MB / 10

private fun megabytes(bytes: Long, separator: String): String = when {
    bytes == 0L -> "0"
    bytes < TENTH_MB -> "< 0${separator}1"
    else -> "${bytes / BYTES_PER_MB}$separator${bytes % BYTES_PER_MB / TENTH_MB}"
}

@Composable
private fun Hint(resource: StringResource) {
    Text(stringResource(resource), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun PublicDocuments() {
    val handler = LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalDivider()
        DocumentLinks {
            val url = if (it == Action.POLICY) PrivacyLinks.POLICY else PrivacyLinks.DELETION
            failed = runCatching { handler.openUri(url) }.isFailure
        }
        if (failed) {
            Text(
                stringResource(Res.string.privacy_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun DocumentLinks(focus: CacheFocus? = null, dispatch: (Action) -> Unit) {
    val modifier = focus?.other ?: Modifier
    ExternalLink(Res.string.privacy_policy, modifier.testTag("privacy.policy")) { dispatch(Action.POLICY) }
    ExternalLink(Res.string.privacy_deletion, modifier.testTag("privacy.deletion")) { dispatch(Action.DELETION) }
}

@Composable
internal fun ExternalLink(label: StringResource, modifier: Modifier = Modifier, onClick: () -> Unit) {
    MulberryButton(
        stringResource(label), onClick, modifier, priority = ButtonPriority.Text, trailingIcon = AtlasIcon.MATERIAL_OPEN_IN_NEW,
    )
}
