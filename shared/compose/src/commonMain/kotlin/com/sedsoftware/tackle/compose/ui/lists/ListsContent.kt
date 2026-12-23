package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.editor_close
import tackle.shared.compose.generated.resources.lists_account_hint
import tackle.shared.compose.generated.resources.lists_change_failed
import tackle.shared.compose.generated.resources.lists_failed
import tackle.shared.compose.generated.resources.lists_follow_hint
import tackle.shared.compose.generated.resources.lists_hidden
import tackle.shared.compose.generated.resources.lists_members_empty
import tackle.shared.compose.generated.resources.lists_members_failed
import tackle.shared.compose.generated.resources.lists_members_hint
import tackle.shared.compose.generated.resources.lists_members_title
import tackle.shared.compose.generated.resources.lists_membership
import tackle.shared.compose.generated.resources.lists_open
import tackle.shared.compose.generated.resources.lists_profile_empty
import tackle.shared.compose.generated.resources.lists_remove
import tackle.shared.compose.generated.resources.lists_title
import tackle.shared.compose.generated.resources.lists_unsupported
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ListsContent(component: ListsComponent) {
    val model by component.model.subscribeAsState()
    val selected = model.selected
    val state = rememberLazyListState()
    val rows = rememberListRows()
    val back = remember { FocusRequester() }
    if (selected == null && model.accountHandle == null) {
        ListsCatalog(component, model, state, rows, back)
        return
    }
    TackleScreenTemplate(
        navigationModifier = Modifier.testTag("lists-back").focusRequester(back),
        titleString = selected?.let { stringResource(Res.string.lists_members_title, it.title) }
            ?: stringResource(Res.string.lists_title),
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (model.changeFailed) ChangeError()
                when {
                    selected != null -> Members(component, model)
                    model.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(20.dp))
                    model.failed -> key(model.failureId) {
                        Retry(stringResource(Res.string.lists_failed), { component.onRetryRead(model.failureId) })
                    }
                    model.capabilities?.lists == true -> rows.Restore(state, model.lists, 1, back) { modifier ->
                        ListPicker(component, model, state, modifier) { id ->
                            rows.capture(state, id)
                            component.onOpen(id)
                        }
                    }
                    else -> Text(stringResource(Res.string.lists_unsupported))
                }
            }
        }
    }
}

@Composable
private fun ListPicker(
    component: ListsComponent,
    model: Model,
    state: LazyListState,
    modifierFor: @Composable (String) -> Modifier,
    open: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.testTag("lists-rows"),
        state = state,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        model.accountHandle?.takeIf { model.lists.isNotEmpty() }?.let { handle ->
            item {
                Text(
                    stringResource(Res.string.lists_account_hint, handle.removePrefix("@")),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!model.following) Text(stringResource(Res.string.lists_follow_hint), style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (model.lists.isEmpty()) item {
            Text(stringResource(Res.string.lists_profile_empty))
        }
        items(model.lists, key = { it.id }) { list ->
            ListRow(component, model, list, { open(list.id) }, modifierFor)
        }
    }
}

@Composable
private fun ListRow(
    component: ListsComponent,
    model: Model,
    list: MastodonList,
    onOpen: () -> Unit,
    rowFocus: @Composable (String) -> Modifier,
) {
    val open = stringResource(Res.string.lists_open)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (model.accountHandle != null) {
                val member = list.id in model.memberships
                val label = stringResource(Res.string.lists_membership, list.title)
                Checkbox(
                    checked = member,
                    enabled = !model.busy && (member || model.following),
                    onCheckedChange = { component.onSetMembership(list.id, it) },
                    modifier = Modifier.semantics { contentDescription = label },
                )
            }
            Row(
                modifier = rowFocus(list.id).weight(1f)
                    .clickable(enabled = !model.busy, role = Role.Button, onClickLabel = open, onClick = onOpen)
                    .heightIn(min = 56.dp).padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(list.title, style = MaterialTheme.typography.titleMedium)
                    if (list.exclusive == true) {
                        Text(
                            stringResource(Res.string.lists_hidden),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        }
    }
}

@Composable
private fun Members(component: ListsComponent, model: Model) {
    LazyColumn(horizontalAlignment = Alignment.CenterHorizontally, contentPadding = PaddingValues(vertical = 12.dp)) {
        item {
            Text(
                stringResource(Res.string.lists_members_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            )
        }
        items(model.members, key = { it.id }) { account ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Identity(account, Modifier.weight(1f).padding(vertical = 12.dp))
                IconButton(
                    onClick = { component.onRemoveMember(account.id) },
                    enabled = !model.busy && !model.loading && !model.failed,
                ) {
                    Icon(painterResource(Res.drawable.editor_close), stringResource(Res.string.lists_remove, account.acct))
                }
            }
        }
        item {
            when {
                model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                model.failed -> Retry(stringResource(Res.string.lists_members_failed), component::onRetry, enabled = !model.busy)
                model.hasMore -> TextButton(onClick = component::onLoadMore, enabled = !model.busy) {
                    Text(stringResource(Res.string.reactions_load_more))
                }
                model.members.isEmpty() -> Text(stringResource(Res.string.lists_members_empty))
            }
        }
    }
}

@Composable
internal fun ChangeError() {
    Text(
        stringResource(Res.string.lists_change_failed),
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 8.dp),
    )
}
