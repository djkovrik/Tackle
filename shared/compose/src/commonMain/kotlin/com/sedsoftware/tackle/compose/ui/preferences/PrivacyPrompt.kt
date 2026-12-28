package com.sedsoftware.tackle.compose.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Model
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.privacy_account
import tackle.shared.compose.generated.resources.privacy_account_body
import tackle.shared.compose.generated.resources.privacy_android
import tackle.shared.compose.generated.resources.privacy_close
import tackle.shared.compose.generated.resources.privacy_delete
import tackle.shared.compose.generated.resources.privacy_device_body
import tackle.shared.compose.generated.resources.privacy_device_confirm
import tackle.shared.compose.generated.resources.privacy_failed
import tackle.shared.compose.generated.resources.privacy_local
import tackle.shared.compose.generated.resources.privacy_local_failed
import tackle.shared.compose.generated.resources.privacy_mail
import tackle.shared.compose.generated.resources.privacy_open
import tackle.shared.compose.generated.resources.privacy_partial
import tackle.shared.compose.generated.resources.privacy_partial_body
import tackle.shared.compose.generated.resources.privacy_partial_reports
import tackle.shared.compose.generated.resources.privacy_progress
import tackle.shared.compose.generated.resources.privacy_settings

@Composable
internal fun DeletionStatus(model: Model, dispatch: (Action) -> Unit) {
    val stage = model.stage
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val title = when (stage) {
                    Stage.PARTIAL -> Res.string.privacy_partial
                    Stage.LOCAL_FAILED -> Res.string.privacy_local_failed
                    else -> Res.string.privacy_progress
                }
                Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                if (stage == Stage.PARTIAL) {
                    Text(stringResource(Res.string.privacy_partial_body))
                    if (model.android) Text(stringResource(Res.string.privacy_partial_reports))
                }
                if (stage != Stage.DELETING) {
                    MulberryButton(
                        stringResource(Res.string.common_retry), { dispatch(Action.RETRY) },
                        Modifier.fillMaxWidth().testTag("privacy.retry"),
                    )
                }
                if (stage == Stage.PARTIAL) {
                    MulberryButton(
                        stringResource(Res.string.privacy_local), { dispatch(Action.LOCAL_ONLY) },
                        Modifier.fillMaxWidth().testTag("privacy.local"), priority = ButtonPriority.DestructiveText,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PrivacyPrompt(model: Model, dispatch: (Action) -> Unit) {
    val cancel = { dispatch(Action.CANCEL) }
    val focus = remember { FocusRequester() }
    val device = model.stage == Stage.CONFIRM_DEVICE
    val server = model.stage == Stage.CONFIRM_ACCOUNT
    Surface(Modifier.widthIn(max = 480.dp).padding(16.dp).featureBack(cancel), shape = TackleShapes.media) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    device -> {
                        SectionTitle(stringResource(Res.string.privacy_device_confirm))
                        Text(stringResource(Res.string.privacy_device_body))
                        if (model.android) Text(stringResource(Res.string.privacy_android))
                    }
                    server -> {
                        SectionTitle(stringResource(Res.string.privacy_account))
                        Text(stringResource(Res.string.privacy_account_body, model.server))
                    }
                    else -> SelectionContainer {
                        Text(stringResource(if (model.stage == Stage.MAIL_FAILED) Res.string.privacy_mail else Res.string.privacy_failed))
                    }
                }
            }
            MulberryButton(
                stringResource(if (device || server) Res.string.common_cancel else Res.string.privacy_close), cancel,
                Modifier.fillMaxWidth().focusRequester(focus).testTag("privacy.cancel"), priority = ButtonPriority.Text,
            )
            if (server) {
                MulberryButton(
                    stringResource(Res.string.privacy_settings), { dispatch(Action.ACCOUNT_SETTINGS) },
                    Modifier.fillMaxWidth().testTag("privacy.settings"), priority = ButtonPriority.Secondary,
                )
            }
            if (device || server) {
                MulberryButton(
                    stringResource(if (device) Res.string.privacy_delete else Res.string.privacy_open),
                    { dispatch(Action.CONFIRM) }, Modifier.fillMaxWidth().testTag("privacy.confirm"),
                    priority = if (device) ButtonPriority.DestructiveText else ButtonPriority.Primary,
                )
            }
        }
    }
    LaunchedEffect(model.stage) { focus.requestFocus() }
}
