package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Expiry
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import com.sedsoftware.tackle.utils.DateTimeUtils
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.filters_account
import tackle.shared.compose.generated.resources.filters_action
import tackle.shared.compose.generated.resources.filters_add_keyword
import tackle.shared.compose.generated.resources.filters_add_post
import tackle.shared.compose.generated.resources.filters_blur
import tackle.shared.compose.generated.resources.filters_change_failed
import tackle.shared.compose.generated.resources.filters_contexts
import tackle.shared.compose.generated.resources.filters_day
import tackle.shared.compose.generated.resources.filters_delete
import tackle.shared.compose.generated.resources.filters_duplicate
import tackle.shared.compose.generated.resources.filters_duration
import tackle.shared.compose.generated.resources.filters_edit
import tackle.shared.compose.generated.resources.filters_empty
import tackle.shared.compose.generated.resources.filters_failed
import tackle.shared.compose.generated.resources.filters_hide
import tackle.shared.compose.generated.resources.filters_hint
import tackle.shared.compose.generated.resources.filters_home
import tackle.shared.compose.generated.resources.filters_hour
import tackle.shared.compose.generated.resources.filters_keep
import tackle.shared.compose.generated.resources.filters_keyword
import tackle.shared.compose.generated.resources.filters_name
import tackle.shared.compose.generated.resources.filters_never
import tackle.shared.compose.generated.resources.filters_new
import tackle.shared.compose.generated.resources.filters_none
import tackle.shared.compose.generated.resources.filters_notifications
import tackle.shared.compose.generated.resources.filters_post
import tackle.shared.compose.generated.resources.filters_public
import tackle.shared.compose.generated.resources.filters_summary
import tackle.shared.compose.generated.resources.filters_thread
import tackle.shared.compose.generated.resources.filters_title
import tackle.shared.compose.generated.resources.filters_unsupported
import tackle.shared.compose.generated.resources.filters_until
import tackle.shared.compose.generated.resources.filters_warn
import tackle.shared.compose.generated.resources.filters_week
import tackle.shared.compose.generated.resources.filters_whole
import tackle.shared.compose.generated.resources.profile_change
import tackle.shared.compose.generated.resources.profile_discard
import tackle.shared.compose.generated.resources.profile_discard_action
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun FiltersContent(component: FiltersComponent, onBack: () -> Unit) {
    val model by component.model.subscribeAsState()
    val selected = model.selected
    TackleScreenTemplate(
        titleResource = when (model.draft) {
            is Draft.Group -> if (selected == null) Res.string.filters_new else Res.string.filters_edit
            is Draft.Keyword -> Res.string.filters_keyword
            is Draft.Post -> Res.string.filters_add_post
            null -> Res.string.filters_title
        },
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = { if (model.atRoot) onBack() else component.onBack() },
    ) {
        Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (model.failed) {
                    Text(
                        stringResource(if (model.atRoot) Res.string.filters_failed else Res.string.filters_change_failed),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                    if (model.atRoot) TextButton(onClick = component::onReload) { Text(stringResource(Res.string.common_retry)) }
                }
                val draft = model.draft
                when {
                    draft != null -> FilterForm(model, draft, component)
                    selected != null -> Rules(selected, model.busy, component)
                    else -> FilterList(model, component)
                }
                if (model.confirmDiscard) {
                    FilterConfirmation(stringResource(Res.string.profile_discard), Res.string.profile_discard_action, component::onDiscard)
                }
            }
        }
    }
}

@Composable
private fun FilterList(model: Model, component: FiltersComponent) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Button(onClick = { component.onEdit(Draft.Group()) }, enabled = !model.busy && !model.failed) {
                Text(stringResource(Res.string.filters_new))
            }
        }
        if (!model.busy && !model.failed && model.filters.isEmpty()) item { Text(stringResource(Res.string.filters_empty)) }
        items(model.filters, key = { it.id }) { filter ->
            OutlinedCard(onClick = { component.onOpen(filter.id) }, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterSummary(filter)
                    Text(
                        stringResource(Res.string.filters_summary, filter.keywords.size, filter.statuses.size),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterSummary(filter: Filter) {
    val contexts = filter.context.map { stringResource(it.label()) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(filter.title, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(filter.filterAction.label()), color = MaterialTheme.colorScheme.primary)
        Text(contexts.joinToString(), style = MaterialTheme.typography.bodyMedium)
        Text(
            filter.expiresAt?.let {
                stringResource(Res.string.filters_until, DateTimeUtils.prettify(it.toLocalDateTime(TimeZone.currentSystemDefault())))
            } ?: stringResource(Res.string.filters_never),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun Rules(filter: Filter, busy: Boolean, component: FiltersComponent) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterSummary(filter) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { component.onEdit(Draft.Group(filter)) }, enabled = !busy) {
                    Text(stringResource(Res.string.filters_edit))
                }
                DeleteRule(filter.title, !busy, component::onDelete)
            }
        }
        if (filter.keywords.isEmpty() && filter.statuses.isEmpty()) item { Text(stringResource(Res.string.filters_none)) }
        item {
            Button(onClick = { component.onEdit(Draft.Keyword()) }, enabled = !busy) {
                Text(stringResource(Res.string.filters_add_keyword))
            }
        }
        items(filter.keywords, key = { "keyword-" + it.id }) { keyword ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(keyword.keyword, style = MaterialTheme.typography.titleMedium)
                    if (keyword.wholeWord) Text(stringResource(Res.string.filters_whole), style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { component.onEdit(Draft.Keyword(keyword)) }, enabled = !busy) {
                            Text(stringResource(Res.string.profile_change))
                        }
                        DeleteRule(keyword.keyword, !busy) { component.onRemoveKeyword(keyword.id) }
                    }
                }
            }
        }
        item {
            Button(onClick = { component.onEdit(Draft.Post()) }, enabled = !busy) { Text(stringResource(Res.string.filters_add_post)) }
        }
        items(filter.statuses, key = { "post-" + it.id }) { post ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(post.statusId, modifier = Modifier.weight(1f))
                DeleteRule(post.statusId, !busy) { component.onRemovePost(post.id) }
            }
        }
    }
}

@Composable
private fun DeleteRule(label: String, enabled: Boolean, delete: () -> Unit) {
    var confirm by remember(label) { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }, enabled = enabled) {
        Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
    }
    if (confirm) FilterConfirmation(stringResource(Res.string.filters_delete, label), Res.string.common_delete) {
        confirm = false
        if (it) delete()
    }
}

@Composable
private fun FilterConfirmation(title: String, action: StringResource, decide: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { decide(false) },
        text = { Text(title) },
        confirmButton = { TextButton(onClick = { decide(true) }) { Text(stringResource(action)) } },
        dismissButton = { TextButton(onClick = { decide(false) }) { Text(stringResource(Res.string.common_cancel)) } },
    )
}

@Composable
private fun FilterForm(model: Model, draft: Draft, component: FiltersComponent) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val enabled = !model.busy
        when (draft) {
            is Draft.Group -> GroupForm(model, draft, component::onEdit)
            is Draft.Keyword -> {
                FilterField(draft.text, Res.string.filters_keyword, enabled) { component.onEdit(draft.copy(text = it)) }
                FilterChip(
                    selected = draft.wholeWord,
                    enabled = enabled,
                    label = { Text(stringResource(Res.string.filters_whole)) },
                    onClick = { component.onEdit(draft.copy(wholeWord = !draft.wholeWord)) },
                )
                if (enabled && !model.canSave && draft.text.isNotBlank()) Text(stringResource(Res.string.filters_duplicate))
            }
            is Draft.Post -> {
                FilterField(draft.statusId, Res.string.filters_post, enabled) { component.onEdit(draft.copy(statusId = it)) }
                Text(stringResource(Res.string.filters_hint))
                if (enabled && !model.canSave && draft.valid) Text(stringResource(Res.string.filters_duplicate))
            }
        }
        Button(onClick = component::onSave, enabled = model.canSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.edit_save))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupForm(model: Model, draft: Draft.Group, change: (Draft.Group) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FilterField(draft.title, Res.string.filters_name, !model.busy) { change(draft.copy(title = it)) }
        Text(stringResource(Res.string.filters_contexts), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterContext.entries.filter { it != FilterContext.UNKNOWN }.forEach { context ->
                val checked = context in draft.contexts
                FilterChip(
                    selected = checked,
                    enabled = !model.busy,
                    label = { Text(stringResource(context.label())) },
                    onClick = { change(draft.copy(contexts = if (checked) draft.contexts - context else draft.contexts + context)) },
                )
            }
        }
        Text(stringResource(Res.string.filters_action), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val options = FilterAction.entries.filter { it != FilterAction.UNKNOWN && (it != FilterAction.BLUR || model.supportsBlur) }
            options.forEach { action ->
                FilterChip(
                    selected = draft.action == action,
                    enabled = !model.busy,
                    label = { Text(stringResource(action.label())) },
                    onClick = { change(draft.copy(action = action)) },
                )
            }
        }
        Text(stringResource(Res.string.filters_duration), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Expiry.entries.filter { it != Expiry.KEEP || model.selected?.expiresAt != null }.forEach { expiry ->
                FilterChip(
                    selected = draft.expiry == expiry,
                    enabled = !model.busy,
                    label = { Text(stringResource(expiry.label())) },
                    onClick = { change(draft.copy(expiry = expiry)) },
                )
            }
        }
    }
}

@Composable
private fun FilterField(value: String, label: StringResource, enabled: Boolean, change: (String) -> Unit) {
    TackleTextField(
        value = value,
        onValueChange = change,
        enabled = enabled,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
    )
}

private fun FilterAction.label(): StringResource = when (this) {
    FilterAction.WARN -> Res.string.filters_warn
    FilterAction.HIDE -> Res.string.filters_hide
    FilterAction.BLUR -> Res.string.filters_blur
    FilterAction.UNKNOWN -> Res.string.filters_unsupported
}

private fun FilterContext.label(): StringResource = when (this) {
    FilterContext.HOME -> Res.string.filters_home
    FilterContext.PUBLIC -> Res.string.filters_public
    FilterContext.ACCOUNT -> Res.string.filters_account
    FilterContext.THREAD -> Res.string.filters_thread
    FilterContext.NOTIFICATIONS -> Res.string.filters_notifications
    FilterContext.UNKNOWN -> Res.string.filters_unsupported
}

private fun Expiry.label(): StringResource = when (this) {
    Expiry.KEEP -> Res.string.filters_keep
    Expiry.NEVER -> Res.string.filters_never
    Expiry.HOUR -> Res.string.filters_hour
    Expiry.DAY -> Res.string.filters_day
    Expiry.WEEK -> Res.string.filters_week
}
