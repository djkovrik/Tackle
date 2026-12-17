package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.lists_confirm_delete
import tackle.shared.compose.generated.resources.lists_delete
import tackle.shared.compose.generated.resources.lists_edit
import tackle.shared.compose.generated.resources.lists_exclusive
import tackle.shared.compose.generated.resources.lists_name
import tackle.shared.compose.generated.resources.lists_new
import tackle.shared.compose.generated.resources.lists_policy
import tackle.shared.compose.generated.resources.lists_reply_followed
import tackle.shared.compose.generated.resources.lists_reply_list
import tackle.shared.compose.generated.resources.lists_reply_none

@Composable
internal fun ListEditorSheet(component: ListsComponent, model: Model, list: MastodonList?, close: () -> Unit) {
    val busy by rememberUpdatedState(model.busy)
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.background,
        onDismissRequest = { if (!busy) close() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || !busy },
        ),
    ) {
        ListEditor(component, model, list, close)
    }
}

@Composable
internal fun ListEditor(component: ListsComponent, model: Model, list: MastodonList?, close: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(list?.title.orEmpty()) }
    var policy by rememberSaveable { mutableStateOf(list?.repliesPolicy ?: ListRepliesPolicy.LIST) }
    var exclusive by rememberSaveable { mutableStateOf(list?.exclusive == true) }
    var attempted by rememberSaveable { mutableStateOf(false) }
    val showPolicy = model.capabilities?.repliesPolicy == true && (list == null || list.repliesPolicy != null)
    val showExclusive = model.capabilities?.exclusive == true && (list == null || list.exclusive != null)
    Column(
        modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(if (list == null) Res.string.lists_new else Res.string.lists_edit),
            style = MaterialTheme.typography.titleLarge,
        )
        TackleTextField(
            value = title,
            onValueChange = { title = it },
            enabled = !model.busy,
            singleLine = true,
            label = { Text(stringResource(Res.string.lists_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (showPolicy) PolicyChoice(policy, !model.busy) { policy = it }
        if (showExclusive) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .toggleable(exclusive, enabled = !model.busy, role = Role.Switch) { exclusive = it },
            ) {
                Text(stringResource(Res.string.lists_exclusive), modifier = Modifier.weight(1f).padding(end = 12.dp))
                Switch(checked = exclusive, onCheckedChange = null, enabled = !model.busy)
            }
        }
        if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (attempted && model.changeFailed) ChangeError()
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            TextButton(onClick = close, enabled = !model.busy) { Text(stringResource(Res.string.common_cancel)) }
            TackleButton(
                text = stringResource(Res.string.edit_save),
                enabled = !model.busy && title.isNotBlank(),
                onClick = {
                    attempted = true
                    component.onSave(
                        list?.id,
                        ParamsList(title.trim(), policy.takeIf { showPolicy }, exclusive.takeIf { showExclusive }),
                    )
                },
            )
        }
        if (list != null) DeleteList(list, !model.busy) {
            attempted = true
            component.onDelete(list.id)
        }
    }
}

@Composable
private fun PolicyChoice(policy: ListRepliesPolicy, enabled: Boolean, select: (ListRepliesPolicy) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Text(stringResource(Res.string.lists_policy), style = MaterialTheme.typography.titleSmall)
        ListRepliesPolicy.entries.forEach { option ->
            val label = when (option) {
                ListRepliesPolicy.LIST -> Res.string.lists_reply_list
                ListRepliesPolicy.FOLLOWED -> Res.string.lists_reply_followed
                ListRepliesPolicy.NONE -> Res.string.lists_reply_none
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(policy == option, enabled, Role.RadioButton) { select(option) },
            ) {
                RadioButton(selected = policy == option, onClick = null, enabled = enabled)
                Text(stringResource(label))
            }
        }
    }
}

@Composable
private fun DeleteList(list: MastodonList, enabled: Boolean, delete: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }, enabled = enabled) {
        Text(stringResource(Res.string.lists_delete), color = MaterialTheme.colorScheme.error)
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            text = { Text(stringResource(Res.string.lists_confirm_delete, list.title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    delete()
                }, enabled = enabled) {
                    Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(Res.string.common_cancel)) }
            },
        )
    }
}
