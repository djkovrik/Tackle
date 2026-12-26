package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.ProfileFormWindow

internal enum class PushCategory { SOURCE, TYPES }
internal enum class PushConfirmation { LEAVE, DISABLE }

internal data class PushDraft(
    val alerts: Set<String>,
    val policy: String,
    val picker: PushCategory? = null,
    val selection: Set<String> = alerts,
    val prompt: PushConfirmation? = null,
) {
    fun dirty(state: PushState) = alerts != state.alerts || policy != state.policy
}

internal sealed interface PushAction {
    data object Back : PushAction
    data object Cancel : PushAction
    data object Disable : PushAction
    data object Confirm : PushAction
    data object Allow : PushAction
    data object Settings : PushAction
    data object Submit : PushAction
    data object Check : PushAction
    data class Open(val category: PushCategory) : PushAction
    data class Choose(val value: String) : PushAction
    data object Done : PushAction
    class Code(val value: String) : PushAction
}

// A callback belongs to one revision of one visit. Never retain the enrollment code in saved state.
private class PushEditor(state: PushState) {
    var draft by mutableStateOf(PushDraft(state.alerts, state.policy))
    var code by mutableStateOf("")
    var ticket by mutableStateOf(Any())
    var disposed = false

    fun dispose() {
        disposed = true
        code = ""
    }

    fun accept(action: PushAction, state: PushState, controller: PushController, close: () -> Unit) {
        if (action !is PushAction.Code) ticket = Any()
        val current = draft
        fun dismiss() {
            draft = current.copy(picker = null, prompt = null, selection = current.alerts)
        }
        when {
            action == PushAction.Cancel -> dismiss()
            current.prompt != null -> if (action == PushAction.Confirm) {
                dismiss()
                if (current.prompt == PushConfirmation.DISABLE) controller.disable() else close()
            }
            current.picker != null -> pick(action, current)
            action == PushAction.Back -> {
                if (current.dirty(state) || code.isNotEmpty()) {
                    draft = current.copy(prompt = PushConfirmation.LEAVE)
                } else close()
            }
            action == PushAction.Check && state.reconcile -> controller.refresh()
            action == PushAction.Settings -> controller.openSettings()
            action == PushAction.Allow -> controller.permission()
            action == PushAction.Disable && state.status in setOf(PushStatus.ON, PushStatus.BLOCKED) ->
                draft = current.copy(prompt = PushConfirmation.DISABLE)
            !state.reconcile -> edit(action, state, controller)
        }
    }

    private fun pick(action: PushAction, current: PushDraft) {
        val selected = current.selection
        when {
            action == PushAction.Done && current.picker == PushCategory.TYPES && selected.isNotEmpty() ->
                draft = current.copy(alerts = selected, picker = null)
            action is PushAction.Choose && current.picker == PushCategory.SOURCE ->
                draft = current.copy(policy = action.value, picker = null)
            action is PushAction.Choose ->
                draft = current.copy(selection = if (action.value in selected) selected - action.value else selected + action.value)
        }
    }

    private fun edit(action: PushAction, state: PushState, controller: PushController) {
        val current = draft
        when (action) {
            is PushAction.Open -> draft = current.copy(picker = action.category, selection = current.alerts)
            is PushAction.Code -> code = action.value
            PushAction.Submit -> if (current.alerts.isNotEmpty()) {
                if (state.status == PushStatus.ON && current.dirty(state)) {
                    controller.update(current.alerts, current.policy)
                } else if (state.status == PushStatus.OFF && code.isNotBlank()) {
                    val input = code.trim()
                    code = ""
                    controller.enable(input, current.alerts, current.policy)
                }
            }
            else -> Unit
        }
    }
}

@Composable
internal fun PushSettings(
    controller: PushController,
    modifier: Modifier = Modifier,
    window: Boolean = false,
    close: () -> Unit,
) = key(controller) {
    val state by controller.state.collectAsState()
    val snapshot = state
    var submitted by remember(snapshot.sessionEpoch) { mutableStateOf<PushDraft?>(null) }
    val editor = remember(snapshot.sessionEpoch, snapshot.status, snapshot.alerts, snapshot.policy) {
        PushEditor(snapshot).also { editor ->
            if (snapshot.conflict) submitted?.let { editor.draft = it }
        }
    }
    DisposableEffect(editor) { onDispose { editor.dispose() } }
    val ticket = editor.ticket
    val act: (PushAction) -> Unit = { action ->
        if (!editor.disposed && ticket === editor.ticket && !snapshot.busy) {
            controller.dispatch(snapshot) {
                when (action) {
                    PushAction.Submit -> submitted = editor.draft
                    PushAction.Check -> Unit
                    else -> submitted = null
                }
                editor.accept(action, snapshot, this, close)
            }
        }
    }
    val draft = editor.draft
    val cancel = { act(PushAction.Cancel) }
    val back = { act(PushAction.Back) }
    val content: @Composable () -> Unit = {
        MulberryTheme {
            val saved = snapshot.status == PushStatus.ON && !snapshot.conflict && submitted?.dirty(snapshot) == false
            key(snapshot.sessionEpoch) {
                PushPanel(snapshot, draft, modifier, editor.code, saved, act)
            }
            if (draft.picker != null) {
                ProfileFormWindow(cancel) { PushPicker(draft, act) }
            }
            val prompt = draft.prompt
            if (prompt != null) {
                Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                    PushPrompt(prompt == PushConfirmation.DISABLE, cancel) { act(PushAction.Confirm) }
                }
            }
        }
    }
    if (window) {
        Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) { content() }
    } else content()
}
