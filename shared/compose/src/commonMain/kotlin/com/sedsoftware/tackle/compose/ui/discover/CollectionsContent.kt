package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.collections_add
import tackle.shared.compose.generated.resources.collections_address
import tackle.shared.compose.generated.resources.collections_confirm_delete
import tackle.shared.compose.generated.resources.collections_confirm_remove
import tackle.shared.compose.generated.resources.collections_confirm_revoke
import tackle.shared.compose.generated.resources.collections_delete
import tackle.shared.compose.generated.resources.collections_denied
import tackle.shared.compose.generated.resources.collections_description
import tackle.shared.compose.generated.resources.collections_discoverable
import tackle.shared.compose.generated.resources.collections_duplicate
import tackle.shared.compose.generated.resources.collections_edit
import tackle.shared.compose.generated.resources.collections_empty
import tackle.shared.compose.generated.resources.collections_empty_featured
import tackle.shared.compose.generated.resources.collections_empty_members
import tackle.shared.compose.generated.resources.collections_featured
import tackle.shared.compose.generated.resources.collections_full
import tackle.shared.compose.generated.resources.collections_invalid
import tackle.shared.compose.generated.resources.collections_load_failed
import tackle.shared.compose.generated.resources.collections_lookup
import tackle.shared.compose.generated.resources.collections_lookup_failed
import tackle.shared.compose.generated.resources.collections_manual
import tackle.shared.compose.generated.resources.collections_mine
import tackle.shared.compose.generated.resources.collections_name
import tackle.shared.compose.generated.resources.collections_new
import tackle.shared.compose.generated.resources.collections_paused
import tackle.shared.compose.generated.resources.collections_pending
import tackle.shared.compose.generated.resources.collections_rejected
import tackle.shared.compose.generated.resources.collections_remove
import tackle.shared.compose.generated.resources.collections_request
import tackle.shared.compose.generated.resources.collections_reveal
import tackle.shared.compose.generated.resources.collections_revoke
import tackle.shared.compose.generated.resources.collections_revoked
import tackle.shared.compose.generated.resources.collections_save
import tackle.shared.compose.generated.resources.collections_save_failed
import tackle.shared.compose.generated.resources.collections_saved
import tackle.shared.compose.generated.resources.collections_sensitive
import tackle.shared.compose.generated.resources.collections_title
import tackle.shared.compose.generated.resources.collections_unknown
import tackle.shared.compose.generated.resources.collections_unlisted
import tackle.shared.compose.generated.resources.collections_unsupported
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun CollectionsContent(component: CollectionsComponent, onAccount: (String) -> Unit, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    val selected = model.selected
    val draft = model.draft
    val title = when {
        draft != null -> stringResource(if (selected == null) Res.string.collections_new else Res.string.collections_edit)
        selected != null -> selected.name
        else -> stringResource(Res.string.collections_title)
    }
    TackleScreenTemplate(
        modifier = modifier,
        titleString = title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onClose,
    ) {
        Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                FeedbackMessage(model.feedback)
                key(model.detailId, model.section, draft != null) {
                    var revealed by rememberSaveable { mutableStateOf(false) }
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when {
                            model.inputPaused -> item {
                                Retry(stringResource(Res.string.collections_paused), component::onRetry, enabled = !model.busy)
                                if (draft != null) Editor(component, model, draft)
                                else if (model.address.isNotBlank()) Text(model.address)
                            }
                            draft != null -> item { Editor(component, model, draft) }
                            selected != null -> details(component, model, selected, onAccount, revealed) { revealed = true }
                            model.available && model.detailId == null -> catalog(component, model)
                            !model.busy && !model.available && model.feedback == null -> item {
                                Text(stringResource(Res.string.collections_unsupported))
                            }
                        }
                        if (!model.inputPaused && model.feedback == Feedback.LOAD_FAILED) item {
                            Retry(stringResource(Res.string.collections_load_failed), component::onRetry)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackMessage(feedback: Feedback?) {
    val message = when (feedback) {
        Feedback.LOOKUP_FAILED -> Res.string.collections_lookup_failed
        Feedback.SAVE_FAILED -> Res.string.collections_save_failed
        Feedback.INVALID_DRAFT -> Res.string.collections_invalid
        Feedback.SAVED -> Res.string.collections_saved
        else -> return
    }
    Text(
        stringResource(message),
        color = if (feedback == Feedback.SAVED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 8.dp),
    )
}

private fun LazyListScope.catalog(component: CollectionsComponent, model: Model) {
    if (model.ownProfile) item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Section.entries.forEach { section ->
                FilterChip(
                    selected = model.section == section,
                    onClick = { component.onSection(section) },
                    enabled = !model.busy,
                    label = {
                        val label = if (section == Section.PROFILE) Res.string.collections_mine else Res.string.collections_featured
                        Text(stringResource(label))
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (model.section == Section.PROFILE) {
            TackleButton(
                stringResource(Res.string.collections_new), Modifier.fillMaxWidth(),
                onClick = { component.onEdit(CollectionDraft("")) }, enabled = !model.busy,
            )
        }
    }
    items(model.collections, key = { it.id }) { collection ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().clickable(enabled = !model.busy, role = Role.Button) {
                    component.onOpen(collection.id)
                }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(collection.name, style = MaterialTheme.typography.titleMedium)
                if (collection.sensitive) Text(stringResource(Res.string.collections_sensitive))
                else if (collection.description.isNotBlank()) Text(collection.description)
                if (!collection.discoverable) {
                    Text(stringResource(Res.string.collections_unlisted), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (model.feedback == Feedback.LOAD_FAILED) return
    if (model.hasMore) item {
        TextButton(component::onLoadMore, enabled = !model.busy) { Text(stringResource(Res.string.reactions_load_more)) }
    } else if (model.collections.isEmpty() && !model.busy) item {
        Text(stringResource(if (model.section == Section.FEATURED) Res.string.collections_empty_featured else Res.string.collections_empty))
    }
}

private fun LazyListScope.details(
    component: CollectionsComponent,
    model: Model,
    selected: AccountCollection,
    onAccount: (String) -> Unit,
    revealed: Boolean,
    reveal: () -> Unit,
) {
    item {
        selected.accounts.firstOrNull { it.id == selected.accountId }?.let { owner ->
            Identity(owner, Modifier.fillMaxWidth().clickable(enabled = !model.busy) { onAccount(owner.id) }.padding(vertical = 12.dp))
        }
        if (!selected.discoverable) Text(stringResource(Res.string.collections_unlisted))
        if (model.canRevoke) {
            ConfirmAction(
                Res.string.collections_revoke, Res.string.collections_confirm_revoke, selected.name, model.busy, component::onRevoke,
            )
        }
    }
    if (model.ownCollection) item {
        Row {
            TextButton(
                onClick = {
                    component.onEdit(CollectionDraft(selected.name, selected.description, selected.discoverable, selected.sensitive))
                },
                enabled = !model.busy,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(Res.string.collections_edit)) }
            ConfirmAction(
                Res.string.collections_delete, Res.string.collections_confirm_delete,
                selected.name, model.busy, component::onDelete, Modifier.weight(1f),
            )
        }
    }
    if (selected.sensitive && !revealed) {
        item { TextButton(reveal) { Text(stringResource(Res.string.collections_reveal)) } }
    } else {
        if (selected.description.isNotBlank()) item { Text(selected.description) }
        if (model.ownCollection) item { AccountPicker(component, model, selected) }
        if (selected.items.isEmpty()) item { Text(stringResource(Res.string.collections_empty_members)) }
        items(selected.items, key = { it.id }) { item ->
            Member(component, model, selected, item, onAccount)
        }
    }
}

@Composable
private fun Member(
    component: CollectionsComponent,
    model: Model,
    selected: AccountCollection,
    item: CollectionItem,
    onAccount: (String) -> Unit,
) {
    val account = selected.accounts.firstOrNull { it.id == item.accountId }
    val label = account?.let { "@${it.acct}" } ?: item.accountId ?: stringResource(Res.string.collections_unknown)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val id = item.accountId
            val action = if (id == null) Modifier else Modifier.clickable(enabled = !model.busy) { onAccount(id) }
            if (account != null) Identity(account, action.fillMaxWidth().heightIn(min = 48.dp))
            else Text(label, action.heightIn(min = 48.dp))
            val status = when (item.state) {
                "pending" -> Res.string.collections_pending
                "rejected" -> Res.string.collections_rejected
                "revoked" -> Res.string.collections_revoked
                else -> null
            }
            if (status != null) Text(stringResource(status), style = MaterialTheme.typography.bodySmall)
        }
        if (model.ownCollection) {
            ConfirmAction(
                Res.string.collections_remove, Res.string.collections_confirm_remove, label, model.busy, { component.onRemove(item.id) },
            )
        }
    }
}

@Composable
private fun ConfirmAction(
    label: StringResource,
    prompt: StringResource,
    target: String,
    busy: Boolean,
    action: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirming by rememberSaveable(target) { mutableStateOf(false) }
    TextButton({ confirming = true }, modifier, enabled = !busy) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.error)
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        text = { Text(stringResource(prompt, target)) },
        confirmButton = {
            TextButton(
                onClick = {
                    confirming = false
                    action()
                },
                enabled = !busy,
            ) { Text(stringResource(label)) }
        },
        dismissButton = {
            TextButton({ confirming = false }) { Text(stringResource(Res.string.common_cancel)) }
        },
    )
}

@Composable
private fun AccountPicker(component: CollectionsComponent, model: Model, selected: AccountCollection) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TackleTextField(
            model.address, component::onAddressChange, Modifier.fillMaxWidth(), enabled = !model.busy,
            singleLine = true, label = { Text(stringResource(Res.string.collections_address)) },
        )
        TextButton({ component.onLookup(model.address) }, enabled = !model.busy && model.address.trim().removePrefix("@").isNotBlank()) {
            Text(stringResource(Res.string.collections_lookup))
        }
        model.candidate?.let { account ->
            Identity(account, Modifier.fillMaxWidth())
            val manual = account.featureApproval == FeatureApproval.MANUAL
            val message = when {
                account.featureApproval == FeatureApproval.DENIED -> Res.string.collections_denied
                selected.items.any { it.accountId == account.id } -> Res.string.collections_duplicate
                !model.canAdd -> Res.string.collections_full
                manual -> Res.string.collections_manual
                else -> null
            }
            if (message != null) Text(stringResource(message))
            if (model.canAdd) TackleButton(
                stringResource(if (manual) Res.string.collections_request else Res.string.collections_add),
                onClick = component::onAdd, enabled = !model.busy,
            )
        }
    }
}

@Composable
private fun Editor(component: CollectionsComponent, model: Model, draft: CollectionDraft) {
    val disabled = model.busy || !model.available
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TackleTextField(
            draft.name, { component.onEdit(draft.copy(name = it)) }, Modifier.fillMaxWidth(),
            enabled = !disabled, singleLine = true, label = { Text(stringResource(Res.string.collections_name)) },
        )
        TackleTextField(
            draft.description, { component.onEdit(draft.copy(description = it)) }, Modifier.fillMaxWidth(),
            enabled = !disabled, minLines = 2, label = { Text(stringResource(Res.string.collections_description)) },
        )
        Flag(Res.string.collections_discoverable, draft.discoverable, disabled) { component.onEdit(draft.copy(discoverable = it)) }
        if (!draft.discoverable) Text(stringResource(Res.string.collections_unlisted), style = MaterialTheme.typography.bodySmall)
        Flag(Res.string.collections_sensitive, draft.sensitive, disabled) { component.onEdit(draft.copy(sensitive = it)) }
        TackleButton(
            stringResource(Res.string.collections_save), Modifier.fillMaxWidth(),
            onClick = { if (model.selected == null) component.onCreate(draft) else component.onUpdate(draft) },
            enabled = !disabled && draft.name.isNotBlank(),
        )
    }
}

@Composable
private fun Flag(label: StringResource, checked: Boolean, busy: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, !busy, Role.Checkbox, change).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = !busy)
        Text(stringResource(label), Modifier.padding(start = 12.dp))
    }
}
