package com.sedsoftware.tackle.compose.ui.explore

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.discover.ExploreTabs
import com.sedsoftware.tackle.compose.ui.reactions.AccountRow
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchComponent.Model
import com.sedsoftware.tackle.search.SearchType
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.explore_people
import tackle.shared.compose.generated.resources.explore_posts
import tackle.shared.compose.generated.resources.explore_tags
import tackle.shared.compose.generated.resources.history_sensitive
import tackle.shared.compose.generated.resources.publications_tab_all
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.search_all_category
import tackle.shared.compose.generated.resources.search_collections
import tackle.shared.compose.generated.resources.search_empty
import tackle.shared.compose.generated.resources.search_error
import tackle.shared.compose.generated.resources.search_full_text_hint
import tackle.shared.compose.generated.resources.search_hint
import tackle.shared.compose.generated.resources.search_loading
import tackle.shared.compose.generated.resources.search_page_error

private const val OVERVIEW_LIMIT = 2

private fun SearchType.title() = when (this) {
    SearchType.ALL -> Res.string.publications_tab_all
    SearchType.ACCOUNTS -> Res.string.explore_people
    SearchType.STATUSES -> Res.string.explore_posts
    SearchType.HASHTAGS -> Res.string.explore_tags
}

private sealed class ResultRow(val id: String) {
    class Header(val title: StringResource, val more: SearchType?, id: String) : ResultRow("header-$id")
    class Person(val account: Account) : ResultRow("person-${account.id}")
    class Tag(val name: String) : ResultRow("tag-$name")
    class Post(val status: Status) : ResultRow("post-${status.id}")
    class Collection(val value: AccountCollection) : ResultRow("collection-${value.id}")
    data object Hint : ResultRow("hint")
}

private fun Model.rows(): List<ResultRow> = buildList {
    val overview = type == SearchType.ALL
    fun <T> group(category: SearchType, matches: List<T>, row: (T) -> ResultRow) {
        if (matches.isEmpty() || (!overview && type != category)) return
        if (overview) {
            // A speculative offset for filtered posts is not evidence of a third visible match.
            val more = category.takeIf { matches.size > OVERVIEW_LIMIT }
            add(ResultRow.Header(category.title(), more, category.name))
        }
        (if (overview) matches.take(OVERVIEW_LIMIT) else matches).mapTo(this, row)
    }
    if (showFullTextHint) add(ResultRow.Hint)
    group(SearchType.ACCOUNTS, results.accounts) { ResultRow.Person(it) }
    group(SearchType.HASHTAGS, results.hashtags) { ResultRow.Tag(it.name) }
    group(SearchType.STATUSES, results.statuses) { ResultRow.Post(it) }
    if (overview && results.collections.isNotEmpty()) {
        add(ResultRow.Header(Res.string.search_collections, null, "collections"))
        results.collections.mapTo(this) { ResultRow.Collection(it) }
    }
}

private fun position(rows: List<ResultRow>) = listSaver<LazyListState, Any>(
    save = { state ->
        val index = state.firstVisibleItemIndex
        listOf(index, state.firstVisibleItemScrollOffset, rows.getOrNull(index)?.id.orEmpty())
    },
    restore = { saved ->
        val row = rows.indexOfFirst { it.id == saved[2] }
        LazyListState(if (row < 0) saved[0] as Int else row, saved[1] as Int)
    },
)

@Composable
internal fun SearchResults(search: SearchComponent, model: Model) {
    val tabs = remember { SearchType.entries.map { FocusRequester() } }
    ExploreTabs(SearchType.entries.map { it.title() }, model.type.ordinal, tabs) {
        search.onTypeSelected(SearchType.entries[it])
    }
    key(model.query, model.type) {
        SearchList(search, model) { type ->
            tabs[type.ordinal].requestFocus()
            search.onTypeSelected(type)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchList(search: SearchComponent, model: Model, select: (SearchType) -> Unit) {
    val rows = remember(model) { model.rows() }
    val state = rememberSaveable(saver = position(rows)) { LazyListState() }
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var returning by remember { mutableStateOf(origin) }
    val returnFocus = remember { FocusRequester() }
    val reveal = if (returning != null) PreserveRowOffset else LocalBringIntoViewSpec.current
    LaunchedEffect(returning) {
        val target = returning ?: return@LaunchedEffect
        // Only restore a row in the first viewport. A smaller window can put it below the fold.
        withFrameNanos { }
        if (state.layoutInfo.visibleItemsInfo.any { it.key == target }) {
            returnFocus.requestFocus()
            withFrameNanos { }
        }
        origin = null
        returning = null
    }
    val more = model.type in model.hasMore
    val settled = !model.loading && !model.failed
    val empty = !more && rows.none { it !== ResultRow.Hint }
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
        LazyColumn(Modifier.fillMaxSize().testTag("search.results"), state = state) {
            if (!model.submitted) item { Message(Res.string.search_hint) }
            if (model.submitted && empty && settled) {
                item { Message(Res.string.search_empty) }
            }
            items(rows, key = { it.id }) { row ->
                ResultItem(row, returnFocus.takeIf { returning == row.id }, select) {
                    origin = row.id
                    when (row) {
                        is ResultRow.Person -> search.onAccountClicked(row.account.id)
                        is ResultRow.Tag -> search.onTagClicked(row.name)
                        is ResultRow.Post -> search.onStatusClicked(row.status.id)
                        is ResultRow.Collection -> search.onCollectionClicked(row.value.id)
                        else -> Unit
                    }
                }
            }
            item("footer") { Footer(search, model, more) }
        }
    }
}

@Composable
private fun ResultItem(row: ResultRow, focus: FocusRequester?, select: (SearchType) -> Unit, open: () -> Unit) {
    val modifier = if (focus != null) Modifier.focusRequester(focus) else Modifier
    when (row) {
        ResultRow.Hint -> Message(Res.string.search_full_text_hint)
        is ResultRow.Header -> Header(row, select)
        is ResultRow.Person -> AccountRow(row.account, modifier.heightIn(min = 64.dp), open)
        is ResultRow.Post -> Column {
            SearchPost(row.status, modifier.testTag(row.id).padding(horizontal = 16.dp), open)
            HorizontalDivider()
        }
        is ResultRow.Tag, is ResultRow.Collection -> Column {
            val tag = row is ResultRow.Tag
            val label = when {
                row is ResultRow.Tag -> "#${row.name}"
                row is ResultRow.Collection && !row.value.sensitive -> row.value.name
                else -> stringResource(Res.string.history_sensitive)
            }
            Box(
                modifier.fillMaxWidth().testTag(row.id).clickable(role = Role.Button, onClick = open)
                    .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    label, style = MaterialTheme.typography.titleMedium,
                    color = if (tag) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun Header(row: ResultRow.Header, select: (SearchType) -> Unit) {
    val title = stringResource(row.title)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        row.more?.let { type ->
            val label = stringResource(Res.string.search_all_category, title)
            TextButton(onClick = { select(type) }, modifier = Modifier.semantics { contentDescription = label }) {
                Text(stringResource(Res.string.publications_tab_all) + " ›", Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
private fun Footer(search: SearchComponent, model: Model, more: Boolean) {
    when {
        model.loading -> MulberryLoading(stringResource(Res.string.search_loading), StatePlacement.Embedded)
        model.failed -> MulberryPageFailure(
            stringResource(if (more) Res.string.search_page_error else Res.string.search_error),
            MessageAction(stringResource(Res.string.common_retry), search::onRetry),
        )
        more -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MulberryButton(
                stringResource(Res.string.reactions_load_more), { search.onLoadMore(model.type) }, priority = ButtonPriority.Text,
            )
        }
    }
}

@Composable
private fun Message(resource: StringResource) {
    Text(
        stringResource(resource),
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, TackleShapes.control)
            .padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
    )
}
