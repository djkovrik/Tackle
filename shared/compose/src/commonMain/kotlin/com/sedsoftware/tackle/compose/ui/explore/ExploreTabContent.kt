package com.sedsoftware.tackle.compose.ui.explore

import com.sedsoftware.tackle.compose.ui.discover.DiscoveryContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchComponent.Model
import com.sedsoftware.tackle.search.SearchType
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_warning_hint
import tackle.shared.compose.generated.resources.history_sensitive
import tackle.shared.compose.generated.resources.main_tab_explore
import tackle.shared.compose.generated.resources.publications_tab_all
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.reactions_posts
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.search_accounts
import tackle.shared.compose.generated.resources.search_clear
import tackle.shared.compose.generated.resources.search_collections
import tackle.shared.compose.generated.resources.search_empty
import tackle.shared.compose.generated.resources.search_error
import tackle.shared.compose.generated.resources.search_full_text_hint
import tackle.shared.compose.generated.resources.search_hashtags
import tackle.shared.compose.generated.resources.search_hint
import tackle.shared.compose.generated.resources.search_more_accounts
import tackle.shared.compose.generated.resources.search_more_hashtags
import tackle.shared.compose.generated.resources.search_more_posts
import tackle.shared.compose.generated.resources.search_placeholder
import tackle.shared.compose.generated.resources.search_query
import tackle.shared.compose.generated.resources.search_submit
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun ExploreTabContent(component: ExploreTabComponent, modifier: Modifier = Modifier) {
    val search = component.search
    val model by search.model.subscribeAsState()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                stringResource(Res.string.main_tab_explore),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 12.dp).semantics { heading() },
            )
            SearchInput(search, model)
            if (model.query.isBlank()) {
                DiscoveryContent(component.discovery)
            } else {
                SearchFilters(search, model)
                if (model.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (model.failed) SearchError(search::onRetry)
                key(model.query, model.type) {
                    SearchResults(search, model)
                }
            }
        }
    }
}

@Composable
private fun SearchInput(search: SearchComponent, model: Model) {
    val focus = LocalFocusManager.current
    val label = stringResource(Res.string.search_query)
    val enabled = model.query.isNotBlank() && !model.loading
    fun submit() {
        if (enabled) {
            focus.clearFocus()
            search.onSubmit()
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TackleTextField(
            value = model.query,
            onValueChange = search::onQueryChanged,
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.search_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = if (model.query.isNotEmpty()) {
                {
                    IconButton(onClick = { search.onQueryChanged("") }) {
                        Icon(Icons.Default.Close, stringResource(Res.string.search_clear))
                    }
                }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            modifier = Modifier.weight(1f).semantics { contentDescription = label }.onPreviewKeyEvent {
                if (it.key == Key.Enter || it.key == Key.NumPadEnter) {
                    if (it.type == KeyEventType.KeyUp) submit()
                    true
                } else false
            },
        )
        FilledIconButton(onClick = ::submit, enabled = enabled) {
            Icon(Icons.Default.Search, stringResource(Res.string.search_submit))
        }
    }
}

@Composable
private fun SearchFilters(search: SearchComponent, model: Model) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchType.entries.forEach { type ->
            FilterChip(
                selected = model.type == type,
                onClick = { search.onTypeSelected(type) },
                label = { Text(stringResource(type.title())) },
            )
        }
    }
}

@Composable
private fun SearchError(retry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(Res.string.search_error),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = retry) { Text(stringResource(Res.string.common_retry)) }
    }
}

@Composable
private fun SearchResults(search: SearchComponent, model: Model) {
    val results = model.results
    val empty = results.accounts.isEmpty() && results.statuses.isEmpty() && results.hashtags.isEmpty() && results.collections.isEmpty()
    val finished = model.submitted && !model.loading && !model.failed
    LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize()) {
        if (!model.submitted) item { Hint(stringResource(Res.string.search_hint)) }
        if (finished && empty && model.hasMore.isEmpty()) {
            item {
                Text(
                    stringResource(Res.string.search_empty),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        if (model.showFullTextHint) item { Hint(stringResource(Res.string.search_full_text_hint)) }

        section(search, model, SearchType.ACCOUNTS, results.accounts.isNotEmpty()) {
            items(results.accounts, key = { "account-${it.id}" }) { account ->
                Identity(
                    account,
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { search.onAccountClicked(account.id) }
                        .padding(vertical = 10.dp),
                )
            }
        }
        section(search, model, SearchType.STATUSES, results.statuses.isNotEmpty()) {
            items(results.statuses, key = { "post-${it.id}" }) { status ->
                SearchPost(status) { search.onStatusClicked(status.id) }
            }
        }
        section(search, model, SearchType.HASHTAGS, results.hashtags.isNotEmpty()) {
            items(results.hashtags, key = { "tag-${it.name}" }) { tag ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { search.onTagClicked(tag.name) }
                        .heightIn(min = 48.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("#${tag.name}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (results.collections.isNotEmpty()) {
            item { SectionTitle(stringResource(Res.string.search_collections)) }
            items(results.collections, key = { "collection-${it.id}" }) { collection ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { search.onCollectionClicked(collection.id) }
                        .heightIn(min = 48.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (collection.sensitive) stringResource(Res.string.history_sensitive) else collection.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    HorizontalDivider()
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() },
    )
}

private fun LazyListScope.section(
    search: SearchComponent,
    model: Model,
    type: SearchType,
    hasItems: Boolean,
    rows: LazyListScope.() -> Unit,
) {
    if (!hasItems && type !in model.hasMore) return
    if (model.type == SearchType.ALL) item { SectionTitle(stringResource(type.title())) }
    rows()
    if (type in model.hasMore) item {
        TextButton(onClick = { search.onLoadMore(type) }, enabled = !model.loading && !model.failed) {
            Text(
                stringResource(
                    when (type) {
                        SearchType.ACCOUNTS -> Res.string.search_more_accounts
                        SearchType.STATUSES -> Res.string.search_more_posts
                        SearchType.HASHTAGS -> Res.string.search_more_hashtags
                        SearchType.ALL -> error("Only typed searches can paginate")
                    }
                )
            )
        }
    }
}

private fun SearchType.title() = when (this) {
    SearchType.ALL -> Res.string.publications_tab_all
    SearchType.ACCOUNTS -> Res.string.search_accounts
    SearchType.STATUSES -> Res.string.reactions_posts
    SearchType.HASHTAGS -> Res.string.search_hashtags
}

@Composable
internal fun SearchPost(status: Status, open: () -> Unit) {
    val post = status.reblog ?: status
    val filtered = status.activeFilters(FilterContext.PUBLIC).any { it.filter.filterAction != FilterAction.BLUR }
    val label = stringResource(Res.string.thread_open)
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = label, onClick = open)
            .heightIn(min = 48.dp).padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "@${post.account.acct}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val warning = post.spoilerText.isNotBlank() && !LocalReadingPreferences.current.expandSpoilers
        if (warning && !filtered) {
            Text(
                stringResource(Res.string.editor_warning_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val summary = when {
            filtered -> stringResource(Res.string.quotes_filtered)
            warning -> post.spoilerText
            post.contentAsPlainText.isNotBlank() -> post.contentAsPlainText
            post.mediaAttachments.isNotEmpty() -> stringResource(Res.string.scheduled_media)
            else -> stringResource(Res.string.quotes_open)
        }
        Text(summary, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        modifier = Modifier.padding(vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
