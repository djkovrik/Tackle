package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggle
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.model.StatusContextAction
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.post_delete_failure
import tackle.shared.compose.generated.resources.post_delete_title
import tackle.shared.compose.generated.resources.post_delete_warning
import tackle.shared.compose.generated.resources.status_more_actions

@Composable
internal fun PostMenu(
    model: StatusComponent.Model,
    request: (Boolean) -> Unit,
    select: (StatusContextAction) -> Unit,
    decide: (StatusComponent.DeleteConfirmation, Boolean) -> Unit,
) {
    val label = stringResource(Res.string.status_more_actions)
    val presentation = LocalPostMenuPresentation.current
    val trigger = remember { FocusRequester() }
    var restore by remember(model.status.id) { mutableStateOf(model.deleteFailed) }
    val confirmation = model.deleteConfirmation
    Box {
        MenuTrigger(
            label, presentation, { request(true) },
            Modifier.focusRequester(trigger), expanded = model.menuVisible, postAction = true,
        )
        when {
            confirmation != null -> {
                val cancel = { decide(confirmation, false) }
                // Collapsing an alert can remove the dialog without stopping its row.
                com.sedsoftware.tackle.compose.ui.BeforeWindowClose(confirmation, cancel)
                DisposableEffect(confirmation) { onDispose { cancel() } }
                Dialog(onDismissRequest = cancel) {
                    DeletePrompt(cancel, { decide(confirmation, true) })
                }
            }
            model.menuVisible && model.menuGroups.isNotEmpty() -> {
                var closed by remember { mutableStateOf(false) }
                val dismiss = remember { { request(false) } }
                DisposableEffect(Unit) {
                    onDispose {
                        if (!closed) dismiss()
                        closed = true
                    }
                }
                MenuPopup(
                    label, postCommands(model.menuGroups, select), presentation,
                    dismiss = {
                        if (!closed) {
                            closed = true
                            restore = true
                            request(false)
                        }
                    },
                    choose = {
                        if (!closed) {
                            closed = true
                            restore = true
                            it.onClick()
                        }
                    },
                    divideGroups = true,
                )
            }
            restore -> LaunchedEffect(Unit) {
                trigger.requestFocus()
                restore = false
            }
        }
    }
}

@Composable
internal fun postCommands(
    groups: List<List<StatusContextAction>>,
    onSelect: (StatusContextAction) -> Unit,
): List<List<MenuCommand>> = groups.map { group ->
    group.map { action ->
        MenuCommand(
            stringResource(action.getTitle()), action.icon(),
            destructive = action == StatusContextAction.DELETE,
            accentIcon = action == StatusContextAction.UNBOOKMARK,
        ) {
            onSelect(action)
        }
    }
}

private fun StatusContextAction.icon(): AtlasIcon = when (this) {
    StatusContextAction.EDIT -> AtlasIcon.EDITOR_EDIT
    StatusContextAction.PIN, StatusContextAction.UNPIN -> AtlasIcon.STATUS_PINNED
    StatusContextAction.BOOKMARK -> PostToggle.BOOKMARK.normal
    StatusContextAction.UNBOOKMARK -> PostToggle.BOOKMARK.active
    StatusContextAction.TRANSLATE, StatusContextAction.SHOW_ORIGINAL -> AtlasIcon.EDITOR_LANGUAGE
    StatusContextAction.QUOTE, StatusContextAction.REQUEST_QUOTE, StatusContextAction.QUOTES -> AtlasIcon.STATUS_QUOTE
    StatusContextAction.FAVOURITED_BY -> AtlasIcon.STATUS_FAVORITE
    StatusContextAction.REBLOGGED_BY -> AtlasIcon.STATUS_REBLOG
    StatusContextAction.MUTE -> AtlasIcon.STATUS_MUTED
    StatusContextAction.UNMUTE -> AtlasIcon.TAB_NOTIFICATIONS
    StatusContextAction.DELETE -> AtlasIcon.EDITOR_DELETE
    StatusContextAction.REPORT -> AtlasIcon.EDITOR_ALERT
}

@Composable
internal fun DeleteFailure() {
    MulberryMessage(stringResource(Res.string.post_delete_failure), MessageKind.Error)
}

@Composable
internal fun DeletePrompt(cancel: () -> Unit, confirm: () -> Unit) {
    val initial = remember { FocusRequester() }
    val title = stringResource(Res.string.post_delete_title)
    Surface(
        shape = TackleShapes.media,
        modifier = Modifier.semantics { paneTitle = title }.onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown && (it.key == Key.Escape || it.key == Key.Back)) {
                cancel()
                true
            } else false
        },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.post_delete_warning), style = MaterialTheme.typography.bodyLarge)
            MulberryButton(
                stringResource(Res.string.common_cancel), cancel,
                Modifier.fillMaxWidth().focusRequester(initial), priority = ButtonPriority.Secondary,
            )
            MulberryButton(
                stringResource(Res.string.common_delete), confirm,
                Modifier.fillMaxWidth(), priority = ButtonPriority.DestructiveText,
            )
        }
    }
    LaunchedEffect(Unit) { initial.requestFocus() }
}
