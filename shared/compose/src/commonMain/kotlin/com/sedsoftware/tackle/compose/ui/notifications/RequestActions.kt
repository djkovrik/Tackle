@file:OptIn(ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.compose.ui.reactions.handle
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.notifications.FollowAction
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.requests_accept
import tackle.shared.compose.generated.resources.requests_accept_label
import tackle.shared.compose.generated.resources.requests_accepted
import tackle.shared.compose.generated.resources.requests_check
import tackle.shared.compose.generated.resources.requests_check_status
import tackle.shared.compose.generated.resources.requests_checking
import tackle.shared.compose.generated.resources.requests_confirm_reject
import tackle.shared.compose.generated.resources.requests_decision_error
import tackle.shared.compose.generated.resources.requests_inactive
import tackle.shared.compose.generated.resources.requests_reject
import tackle.shared.compose.generated.resources.requests_reject_label
import tackle.shared.compose.generated.resources.requests_rejected
import tackle.shared.compose.generated.resources.requests_sending
import tackle.shared.compose.generated.resources.requests_uncertain
import tackle.shared.compose.generated.resources.requests_unknown

private fun Account.fullAddress(): String {
    val name = handle()
    val domain = url.substringAfter("://", "").substringBefore('/').substringAfterLast('@')
    return if ('@' in name.drop(1) || domain.isBlank()) name else "$name@$domain"
}

@Composable
internal fun RequestActions(account: Account, model: Model, actor: FocusRequester, act: (FollowAction) -> Boolean) {
    val id = account.id
    val reject = remember { FocusRequester() }
    var awaiting by remember { mutableStateOf(false) }
    var rejecting by remember { mutableStateOf(false) }
    val status = when {
        model.busyId == id -> if (model.uncertainId == id) Res.string.requests_checking else Res.string.requests_sending
        model.uncertainId == id -> Res.string.requests_uncertain
        model.outcomes[id] == true -> Res.string.requests_accepted
        model.outcomes[id] == false -> Res.string.requests_rejected
        id in model.inactive -> Res.string.requests_inactive
        id in model.unverified -> Res.string.requests_unknown
        else -> null
    }
    if (awaiting && model.confirmation == null && model.busyId == null) {
        LaunchedEffect(model.revision) {
            withFrameNanos { }
            if (rejecting && status == null && model.followEnabled) reject.requestFocus() else actor.requestFocus()
            awaiting = false
        }
    }
    key(model.revision) {
        if (status != null) {
            Text(
                stringResource(status), Modifier.testTag("follow-status-$id").semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (model.uncertainId == id && model.busyId == null) {
                MulberryButton(
                    stringResource(Res.string.requests_check_status), {
                        if (act(FollowAction.Retry)) {
                            awaiting = true
                            rejecting = false
                        }
                    },
                    Modifier.testTag("follow-reconcile-$id"), ButtonSize.Compact, ButtonPriority.Secondary, !model.loading,
                )
            } else if (id in model.unverified && model.notifications && model.uncertainId != id) {
                MulberryButton(
                    stringResource(Res.string.requests_check), { act(FollowAction.Source(false)) },
                    Modifier.testTag("follow-check-$id"), ButtonSize.Compact, ButtonPriority.Text, model.followEnabled,
                )
            }
        } else {
            DecisionButtons(account, reject, model.followEnabled) { accept ->
                if (act(FollowAction.Decide(id, accept))) {
                    awaiting = true
                    rejecting = !accept
                }
            }
            if (model.failedId == id) {
                Text(
                    stringResource(Res.string.requests_decision_error), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun DecisionButtons(account: Account, reject: FocusRequester, enabled: Boolean, decide: (Boolean) -> Unit) {
    val address = account.fullAddress()
    val acceptLabel = stringResource(Res.string.requests_accept_label, address)
    val rejectLabel = stringResource(Res.string.requests_reject_label, address)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth / LocalDensity.current.fontScale
        val button = if (width <= 272.dp) Modifier.fillMaxWidth() else Modifier
        FlowRow(
            Modifier.padding(start = if (width >= 320.dp) 64.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MulberryButton(
                stringResource(Res.string.requests_reject), { decide(false) },
                button.testTag("follow-reject-${account.id}").focusRequester(reject).semantics { contentDescription = rejectLabel },
                ButtonSize.Compact, ButtonPriority.DestructiveText, enabled,
            )
            MulberryButton(
                stringResource(Res.string.requests_accept), { decide(true) },
                button.testTag("follow-accept-${account.id}").semantics { contentDescription = acceptLabel },
                ButtonSize.Compact, enabled = enabled,
            )
        }
    }
}

@Composable
internal fun RejectDialog(account: Account, cancel: () -> Unit, confirm: () -> Unit) {
    Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = TackleShapes.media) {
            RejectPrompt(account, cancel, confirm)
        }
    }
}

@Composable
internal fun RejectPrompt(account: Account, cancel: () -> Unit, confirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    Column(
        Modifier.featureBack(cancel).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.requests_confirm_reject, account.fullAddress()),
            Modifier.testTag("follow-confirm-title").semantics { heading() }, style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MulberryButton(
                stringResource(Res.string.common_cancel), cancel,
                Modifier.testTag("follow-cancel").focusRequester(focus), ButtonSize.Compact, ButtonPriority.Secondary,
            )
            MulberryButton(
                stringResource(Res.string.requests_reject), confirm,
                Modifier.testTag("follow-confirm"), ButtonSize.Compact, ButtonPriority.DestructiveText,
            )
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
