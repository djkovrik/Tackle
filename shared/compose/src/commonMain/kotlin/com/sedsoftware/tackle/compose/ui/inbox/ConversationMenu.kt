package com.sedsoftware.tackle.compose.ui.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.inbox.InboxComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.inbox_actions
import tackle.shared.compose.generated.resources.inbox_confirm
import tackle.shared.compose.generated.resources.inbox_read
import tackle.shared.compose.generated.resources.inbox_remove
import tackle.shared.compose.generated.resources.inbox_remove_prompt

@Composable
internal fun ConversationMenu(component: InboxComponent, model: InboxComponent.Model, row: Conversation, names: String) {
    val trigger = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    var menu by remember(model.revision) { mutableStateOf<Any?>(null) }
    DisposableEffect(model.revision) { onDispose { menu = null } }
    val ticket = menu
    if (model.busyId == row.id) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(24.dp))
        }
        return
    }
    if (model.removing != null || model.busyId != null || model.loading) return
    val label = stringResource(Res.string.inbox_actions, names)
    MenuTrigger(
        label, LocalPostMenuPresentation.current, onClick = { component.ifCurrent(model) { menu = Any() } },
        modifier = Modifier.testTag("inbox-menu-${row.id}").focusRequester(trigger), expanded = ticket != null,
    )
    if (ticket != null) {
        val commands = buildList {
            if (row.unread) {
                add(MenuCommand(stringResource(Res.string.inbox_read), AtlasIcon.ATTACHMENT_DONE) {
                    component.ifCurrent(model) { onReadClick(row.id) }
                })
            }
            add(MenuCommand(stringResource(Res.string.inbox_remove), AtlasIcon.LIST_REMOVE, destructive = true) {
                component.ifCurrent(model) { onRemoveClick(row.id) }
            })
        }
        val dismiss = {
            if (menu === ticket) {
                menu = null
                restore = true
            }
        }
        MenuPopup(label, listOf(commands), LocalPostMenuPresentation.current, dismiss, choose = {
            if (menu === ticket) {
                dismiss()
                it.onClick()
            }
        })
    } else if (restore) {
        LaunchedEffect(Unit) {
            trigger.requestFocus()
            restore = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConfirmRemoval(dismiss: () -> Unit, confirm: () -> Unit) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancel.requestFocus() }
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())) {
        HorizontalDivider()
        Text(stringResource(Res.string.inbox_remove_prompt), Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = dismiss, modifier = Modifier.focusRequester(cancel)) {
                Text(stringResource(Res.string.common_cancel))
            }
            TextButton(
                onClick = confirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(Res.string.inbox_confirm))
            }
        }
    }
}
