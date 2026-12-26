package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.onWarningContainer
import com.sedsoftware.tackle.compose.designsystem.theme.warningContainer
import com.sedsoftware.tackle.compose.ui.reactions.AccountRow
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.collections_add
import tackle.shared.compose.generated.resources.collections_confirm_delete
import tackle.shared.compose.generated.resources.collections_confirm_remove
import tackle.shared.compose.generated.resources.collections_confirm_revoke
import tackle.shared.compose.generated.resources.collections_delete
import tackle.shared.compose.generated.resources.collections_edit
import tackle.shared.compose.generated.resources.collections_empty_members
import tackle.shared.compose.generated.resources.collections_members
import tackle.shared.compose.generated.resources.collections_owner
import tackle.shared.compose.generated.resources.collections_pending
import tackle.shared.compose.generated.resources.collections_rejected
import tackle.shared.compose.generated.resources.collections_remove
import tackle.shared.compose.generated.resources.collections_reveal
import tackle.shared.compose.generated.resources.collections_revoke
import tackle.shared.compose.generated.resources.collections_revoked
import tackle.shared.compose.generated.resources.collections_sensitive
import tackle.shared.compose.generated.resources.collections_unknown
import tackle.shared.compose.generated.resources.common_cancel

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollectionDetail(
    component: CollectionsComponent,
    model: Model,
    selected: AccountCollection,
    state: LazyListState,
    onAccount: (String) -> Unit,
) {
    val hidden = selected.sensitive && !model.revealed
    val managing = model.ownCollection && model.managing
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var returning by remember { mutableStateOf(origin) }
    var removal by remember { mutableStateOf<Int?>(null) }
    val focus = remember { FocusRequester() }
    val target = if (removal != null) {
        selected.items.getOrNull(checkNotNull(removal).coerceAtMost(selected.items.lastIndex))?.id
    } else returning
    LaunchedEffect(target, model.busy, removal, managing) {
        if (model.busy || (removal == null && returning == null)) return@LaunchedEffect
        withFrameNanos { }
        val visible = state.layoutInfo.visibleItemsInfo.any { it.key == target }
        val canRestore = removal == null || managing
        if (target != null && canRestore && visible) {
            focus.requestFocus()
            withFrameNanos { }
        }
        origin = null
        returning = null
        removal = null
    }
    val spec = if (target == null) LocalBringIntoViewSpec.current else PreserveRowOffset
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        // Keep a single keyed header in both modes. If the anchor itself disappears, its
        // former index falls to the next member with the same firstVisibleItemScrollOffset.
        LazyColumn(Modifier.fillMaxSize().testTag("collections.detail"), state) {
            item {
                DetailHeader(component, model, selected, hidden, managing, onAccount)
            }
            if (!hidden) itemsIndexed(selected.items, key = { _, item -> item.id }) { index, item ->
                val restore = if (target == item.id) Modifier.focusRequester(focus) else Modifier
                Member(
                    selected, item, managing, model.busy,
                    profileModifier = if (removal == null) restore else Modifier,
                    removeModifier = if (removal != null) restore else Modifier,
                    onAccount = {
                        if (component.model.value == model && !model.busy) {
                            origin = item.id
                            onAccount(it)
                        }
                    },
                    onCancel = { removal = index },
                    onRemove = {
                        if (component.model.value == model) {
                            removal = index
                            component.onRemove(item.id)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun DetailHeader(
    component: CollectionsComponent,
    model: Model,
    selected: AccountCollection,
    hidden: Boolean,
    managing: Boolean,
    onAccount: (String) -> Unit,
) {
    val description = remember { FocusRequester() }
    var focusDescription by remember { mutableStateOf(false) }
    val destination = if (focusDescription) Modifier.focusRequester(description).focusable() else Modifier
    LaunchedEffect(hidden, focusDescription) {
        if (focusDescription && !hidden) description.requestFocus()
    }
    Column(Modifier.fillMaxWidth()) {
        selected.accounts.firstOrNull { it.id == selected.accountId }?.let { owner ->
            SectionLabel(Res.string.collections_owner)
            AccountRow(owner, !model.busy) { if (component.model.value == model) onAccount(owner.id) }
        }
        if (!selected.discoverable) Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Unlisted() }
        if (model.canRevoke) {
            ConfirmAction(
                Res.string.collections_revoke, stringResource(Res.string.collections_confirm_revoke, selected.name),
                model.busy, action = { if (component.model.value == model) component.onRevoke() },
            )
        }
        if (hidden) {
            val colors = MaterialTheme.colorScheme
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                    .background(colors.warningContainer, TackleShapes.quote).padding(top = 12.dp),
            ) {
                Text(
                    stringResource(Res.string.collections_sensitive), Modifier.padding(horizontal = 12.dp),
                    color = colors.onWarningContainer, style = MaterialTheme.typography.bodyMedium,
                )
                MulberryButton(
                    stringResource(Res.string.collections_reveal),
                    {
                        if (component.model.value == model) {
                            focusDescription = true
                            component.onReveal()
                        }
                    },
                    size = ButtonSize.Compact, priority = ButtonPriority.Text, enabled = !model.busy,
                )
            }
        } else if (selected.description.isNotBlank()) {
            Text(selected.description, destination.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp))
        }
        if (managing) OwnerActions(component, model, selected, hidden)
        if (!hidden) {
            HorizontalDivider()
            SectionLabel(Res.string.collections_members, if (selected.description.isBlank()) destination else Modifier)
            if (selected.items.isEmpty()) Text(
                stringResource(Res.string.collections_empty_members), Modifier.fillMaxWidth().padding(16.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SectionLabel(label: StringResource, modifier: Modifier = Modifier) {
    Text(
        stringResource(label), modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OwnerActions(component: CollectionsComponent, model: Model, selected: AccountCollection, hidden: Boolean) {
    val trigger = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    LaunchedEffect(model.pickerInstance) {
        if (model.pickerInstance != null) {
            restore = true
        } else if (restore && !hidden && model.available) {
            withFrameNanos { }
            trigger.requestFocus()
            restore = false
        }
    }
    Column {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            if (!hidden) MulberryButton(
                stringResource(Res.string.collections_add),
                { if (component.model.value === model) component.onOpenPicker() },
                Modifier.focusRequester(trigger).testTag("collections.add"),
                size = ButtonSize.Compact, priority = ButtonPriority.Text, enabled = !model.busy, icon = AtlasIcon.EDITOR_ADD,
            )
            MulberryButton(
                stringResource(Res.string.collections_edit),
                {
                    if (component.model.value == model) {
                        component.onEdit(CollectionDraft(selected.name, selected.description, selected.discoverable, selected.sensitive))
                    }
                },
                size = ButtonSize.Compact, priority = ButtonPriority.Text, enabled = !hidden && !model.busy,
            )
            ConfirmAction(
                Res.string.collections_delete, stringResource(Res.string.collections_confirm_delete, selected.name),
                model.busy, action = { if (component.model.value == model) component.onDelete() },
            )
        }
    }
}

@Composable
private fun Member(
    selected: AccountCollection,
    item: CollectionItem,
    managing: Boolean,
    busy: Boolean,
    onAccount: (String) -> Unit,
    onCancel: () -> Unit,
    onRemove: () -> Unit,
    profileModifier: Modifier = Modifier,
    removeModifier: Modifier = Modifier,
) {
    val id = item.accountId?.takeIf { it.isNotBlank() }
    val account = selected.accounts.firstOrNull { it.id == id }
    val status = when (item.state) {
        "pending" -> Res.string.collections_pending
        "rejected" -> Res.string.collections_rejected
        "revoked" -> Res.string.collections_revoked
        else -> null
    }
    val label = account?.let { "@${it.acct}" } ?: id ?: stringResource(status ?: Res.string.collections_unknown)
    Row(Modifier.fillMaxWidth().testTag("collections.item.${item.id}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (account != null) AccountRow(account, !busy, profileModifier) { onAccount(account.id) }
            else {
                val link = if (id == null) Modifier else profileModifier.clickable(enabled = !busy, role = Role.Button) { onAccount(id) }
                Text(label, link.fillMaxWidth().heightIn(min = 56.dp).padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
            if (status != null && id != null) Text(
                stringResource(status), Modifier.padding(start = 64.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall,
            )
        }
        if (managing) ConfirmAction(
            Res.string.collections_remove, stringResource(Res.string.collections_confirm_remove, label, selected.name),
            busy, onRemove, removeModifier.testTag("collections.remove.${item.id}"), label, onCancel,
        )
    }
}

@Composable
private fun ConfirmAction(
    label: StringResource,
    prompt: String,
    busy: Boolean,
    action: () -> Unit,
    modifier: Modifier = Modifier,
    member: String? = null,
    onCancel: () -> Unit = {},
) {
    var confirming by remember(prompt) { mutableStateOf(false) }
    val text = stringResource(label)
    if (member == null) {
        MulberryButton(text, { confirming = true }, modifier, ButtonSize.Compact, ButtonPriority.DestructiveText, enabled = !busy)
    } else {
        IconButton(
            { confirming = true }, modifier.size(48.dp).semantics { contentDescription = "$text · $member" }, enabled = !busy,
        ) {
            Box(Modifier.size(14.dp, 2.dp).background(MaterialTheme.colorScheme.error, TackleShapes.control))
        }
    }
    val cancel = remember { FocusRequester() }
    val dismiss = {
        confirming = false
        onCancel()
    }
    if (confirming) AlertDialog(
        onDismissRequest = dismiss,
        text = { Text(prompt) },
        confirmButton = {
            MulberryButton(
                text, {
                    if (confirming) {
                        confirming = false
                        action()
                    }
                },
                size = ButtonSize.Compact, priority = ButtonPriority.DestructiveText, enabled = !busy,
            )
        },
        dismissButton = {
            LaunchedEffect(Unit) { cancel.requestFocus() }
            MulberryButton(
                stringResource(Res.string.common_cancel), dismiss, Modifier.focusRequester(cancel),
                size = ButtonSize.Compact, priority = ButtonPriority.Text,
            )
        },
    )
}
