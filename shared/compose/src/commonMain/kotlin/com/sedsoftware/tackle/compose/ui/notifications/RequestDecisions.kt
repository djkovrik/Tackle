@file:OptIn(ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Confirmation
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_accept_help
import tackle.shared.compose.generated.resources.alerts_confirm_accept
import tackle.shared.compose.generated.resources.alerts_confirm_reject
import tackle.shared.compose.generated.resources.alerts_confirm_sender
import tackle.shared.compose.generated.resources.alerts_reject_help
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.requests_accept
import tackle.shared.compose.generated.resources.requests_reject

internal val Model.canDecide get() = !loading && !reconcile && !unsupported && confirmation == null

@Composable
internal fun Decisions(id: String?, model: Model, component: AlertRequestsComponent) {
    // The same retained queue and revision can return after leaving this screen.
    var attached by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { attached = false } }
    val reject = remember { FocusRequester() }
    val accept = remember { FocusRequester() }
    var restore by remember { mutableStateOf<FocusRequester?>(null) }
    val enabled = model.canDecide && (id != null || model.selected.isNotEmpty())

    fun decide(allow: Boolean) {
        if (!attached) return
        val current = component.model.value
        if (!enabled || !current.canDecide || current.revision != model.revision) return
        if (current.selecting != model.selecting || current.selected.toList() != model.selected.toList()) return
        if (id == null) component.onBatchDecision(allow) else component.onDecision(id, allow)
        if (component.model.value.confirmation != null) restore = if (allow) accept else reject
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val tag = if (id == null) "alerts-dismiss-selected" else "alerts-dismiss-request-$id"
        MulberryButton(
            stringResource(Res.string.requests_reject), { decide(false) }, Modifier.testTag(tag).focusRequester(reject),
            ButtonSize.Compact, ButtonPriority.DestructiveText, enabled,
        )
        MulberryButton(
            stringResource(Res.string.requests_accept), { decide(true) },
            Modifier.testTag("alerts-accept-${id ?: "selected"}").focusRequester(accept),
            ButtonSize.Compact, enabled = enabled,
        )
    }
    if (enabled && restore != null) {
        LaunchedEffect(Unit) {
            restore?.requestFocus()
            restore = null
        }
    }
}

@Composable
internal fun RequestOverlay(component: AlertRequestsComponent, model: Model, prompt: Confirmation) {
    val cancel = { component.onCancel(prompt) }
    val confirm = { component.onConfirm(prompt) }
    DisposableEffect(component, prompt) { onDispose { if (component.model.value.confirmation === prompt) cancel() } }
    if (LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
            onDismissRequest = cancel,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = TackleShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            RequestPrompt(model, prompt, cancel, confirm)
        }
    } else {
        Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = TackleShapes.media) {
                RequestPrompt(model, prompt, cancel, confirm)
            }
        }
    }
}

@Composable
internal fun RequestPrompt(model: Model, prompt: Confirmation, cancel: () -> Unit, confirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    val title = when {
        prompt.accept -> stringResource(Res.string.alerts_confirm_accept, prompt.ids.size)
        prompt.batch -> stringResource(Res.string.alerts_confirm_reject, prompt.ids.size)
        else -> {
            val sender = model.items.firstOrNull { it.id == prompt.ids.single() }?.account ?: return
            stringResource(Res.string.alerts_confirm_sender, sender.acct)
        }
    }
    Column(
        Modifier.featureBack(cancel).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.testTag("alerts-confirm-title").semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(if (prompt.accept) Res.string.alerts_accept_help else Res.string.alerts_reject_help))
        Column(Modifier.testTag("alerts-confirm-ids")) {
            prompt.ids.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MulberryButton(
                stringResource(Res.string.common_cancel), cancel,
                Modifier.testTag("alerts-cancel").focusRequester(focus), ButtonSize.Compact, ButtonPriority.Secondary,
            )
            MulberryButton(
                stringResource(if (prompt.accept) Res.string.requests_accept else Res.string.requests_reject),
                confirm, Modifier.testTag("alerts-confirm"), ButtonSize.Compact,
                if (prompt.accept) ButtonPriority.Primary else ButtonPriority.DestructiveText,
            )
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
