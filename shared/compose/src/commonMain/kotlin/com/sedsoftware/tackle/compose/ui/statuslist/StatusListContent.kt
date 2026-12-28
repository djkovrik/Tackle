@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.statuslist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import com.sedsoftware.tackle.compose.designsystem.readyFade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.lazyitems.ChildItemsLifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.items.ChildItems
import com.arkivanov.decompose.router.items.Items.ActiveLifecycleState
import com.arkivanov.decompose.router.items.setActiveItems
import com.sedsoftware.tackle.compose.core.feedErrorMessage
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.LocalMulberryScheme
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.alternatetext.LocalMediaList
import com.sedsoftware.tackle.compose.ui.home.HomeViewport
import com.sedsoftware.tackle.compose.ui.status.PostDeletionFocus
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.content.StatusLoadMoreIndicator
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.feed_empty_title
import tackle.shared.compose.generated.resources.feed_failure_reason
import tackle.shared.compose.generated.resources.feed_failure_title
import tackle.shared.compose.generated.resources.feed_find_people
import tackle.shared.compose.generated.resources.feed_loading
import tackle.shared.compose.generated.resources.feed_page_failure
import tackle.shared.compose.generated.resources.feed_refresh_failure
import tackle.shared.compose.generated.resources.feed_retry_refresh
import tackle.shared.compose.generated.resources.feed_tag_empty
import tackle.shared.compose.generated.resources.home_bookmarks_empty
import tackle.shared.compose.generated.resources.home_favourites_empty
import tackle.shared.compose.generated.resources.list_timeline_empty
import tackle.shared.compose.generated.resources.profile_no_posts
import tackle.shared.compose.generated.resources.publications_empty
import tackle.shared.compose.generated.resources.status_home_timeline_empty

private fun Timeline.emptyMessage() = when (this) {
    is Timeline.Account -> Res.string.profile_no_posts
    is Timeline.List -> Res.string.list_timeline_empty
    Timeline.Bookmarks -> Res.string.home_bookmarks_empty
    Timeline.Favourites -> Res.string.home_favourites_empty
    is Timeline.Public -> Res.string.publications_empty
    is Timeline.HashTag -> Res.string.feed_tag_empty
    Timeline.Home -> Res.string.status_home_timeline_empty
}

private const val POSITION_SETTLE_MS = 500L

internal class FeedHeader(
    val overview: @Composable () -> Unit,
    val selector: @Composable () -> Unit,
    val origin: (String) -> Modifier,
    val placeholder: @Composable (StatusListComponent.Model, Modifier) -> Unit,
) {
    companion object {
        const val SELECTOR = 1
        const val ROWS = 2
    }
}

@Composable
internal fun StatusListContent(
    component: StatusListComponent,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    lazyListState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    onFindPeople: (() -> Unit)? = null,
    localPosition: State<Boolean>? = null,
    homeViewport: HomeViewport? = null,
    header: FeedHeader? = null,
    onPublicFeedAction: ((PublicFeedRestriction.Scope) -> Unit)? = null,
) {
    val model: StatusListComponent.Model by component.model.subscribeAsState()
    val childItems: ChildItems<Status, StatusComponent> by component.items.subscribeAsState()
    val focus = remember(component) { PostDeletionFocus(model.lastDeletedId) }
    focus.Track(childItems.items, model.lastDeletedId, lazyListState, if (header == null) 0 else FeedHeader.ROWS)

    val pullToRefreshState: PullToRefreshState = rememberPullToRefreshState()
    val refreshing = model.initialProgressVisible && childItems.items.isNotEmpty()
    val failureId = model.readFailureId
    val colors = LocalMulberryScheme.current
    val showRefreshMessage = model.refreshFailed && failureId != null && refreshMessageVisible(failureId)

    if (model.timeline == Timeline.Home) HomeMarker(component, model, childItems, lazyListState, localPosition)

    LaunchedEffect(component, model.loadMoreKey, model.lastItemId) {
        if (model.loadMoreKey == null) return@LaunchedEffect
        val lastItemId = model.lastItemId
        snapshotFlow {
            localPosition?.value != true &&
                (lastItemId == null || lazyListState.layoutInfo.visibleItemsInfo.lastOrNull()?.key == lastItemId)
        }.collect { atEnd ->
            if (atEnd) component.onLoadMoreRequest()
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = component::onPullToRefresh,
        modifier = modifier,
        state = pullToRefreshState,
        indicator = {
            Indicator(
                modifier = Modifier.align(Alignment.TopCenter),
                isRefreshing = refreshing,
                containerColor = colors.secondaryContainer,
                color = colors.onSecondaryContainer,
                state = pullToRefreshState
            )
        },
    ) {
        LazyColumn(
            modifier = listModifier.fillMaxSize().firstPageFade(model, header, localPosition, childItems.items.isEmpty()),
            contentPadding = contentPadding,
            state = lazyListState,
        ) {
            if (header != null) {
                item { header.overview() }
                stickyHeader { header.selector() }
                if (childItems.items.isEmpty()) item {
                    header.placeholder(model, focus.modifier(focusable = true))
                }
            }
            itemsIndexed(items = childItems.items, key = { _, status: Status -> status.id }) { index: Int, status: Status ->
                val row: @Composable () -> Unit = {
                    CompositionLocalProvider(LocalMediaList provides lazyListState) {
                        StatusContent(
                            component = component.items[status],
                            modifier = focus.modifier(status.id).then(header?.origin?.invoke(status.id) ?: Modifier),
                        )
                    }

                    if (index < childItems.items.lastIndex) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .alpha(alpha = 0.1f)
                        )
                    }

                    if (index == childItems.items.lastIndex) {
                        FeedFooter(model, component, showRefreshMessage)
                    }
                }
                when {
                    header != null -> Column(Modifier.testTag("public.post.${status.id}")) { row() }
                    homeViewport != null -> Column(homeViewport.track(status.id)) { row() }
                    model.timeline is Timeline.List -> Column(Modifier.testTag("list.post.${status.id}")) { row() }
                    else -> row()
                }
            }
        }

        if (header == null && childItems.items.isEmpty()) {
            FeedPlaceholder(model, component, onFindPeople, onPublicFeedAction, focus, Modifier.padding(contentPadding))
        } else if (showRefreshMessage) {
            MulberryTheme {
                MulberryMessage(
                    feedErrorMessage(model.readError, Res.string.feed_refresh_failure),
                    MessageKind.Error,
                    Modifier.align(Alignment.BottomCenter).padding(contentPadding).padding(16.dp),
                    MessageAction(stringResource(Res.string.common_retry)) { component.onRetryRead(failureId) },
                )
            }
        }
    }

    if (header != null) {
        EmbeddedRows(component, childItems.items, lazyListState)
    } else {
        ChildItemsLifecycleController(
            items = component.items,
            lazyListState = lazyListState,
            forwardPreloadCount = 1,
            backwardPreloadCount = 1,
            itemIndexConverter = { it },
        )
    }
}

@Composable
private fun Modifier.firstPageFade(
    model: StatusListComponent.Model,
    header: FeedHeader?,
    localPosition: State<Boolean>?,
    empty: Boolean,
): Modifier {
    val restoring = model.hasMarker || model.restoreId != null || localPosition?.value == true
    return readyFade(
        waiting = !restoring && header == null && model.initialProgressVisible && empty,
        ready = !restoring && !empty,
    )
}

// The sticky selector is always in visibleItemsInfo. Using its index as the start of
// Decompose's visible range would keep every row above the reading point resumed.
@Composable
private fun EmbeddedRows(component: StatusListComponent, rows: List<Status>, state: LazyListState) {
    val visible by remember(state) {
        derivedStateOf {
            val first = state.firstVisibleItemIndex - FeedHeader.ROWS
            val last = (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) - FeedHeader.ROWS
            first..last
        }
    }
    DisposableEffect(component, rows, visible) {
        component.items.setActiveItems {
            buildMap {
                for (index in visible.first - 1..visible.last + 1) {
                    val row = rows.getOrNull(index) ?: continue
                    put(row, if (index in visible) ActiveLifecycleState.RESUMED else ActiveLifecycleState.CREATED)
                }
            }
        }
        onDispose { }
    }
}

@Composable
private fun FeedFooter(model: StatusListComponent.Model, component: StatusListComponent, showRefreshMessage: Boolean) {
    val failureId = model.readFailureId
    if (model.loadMoreProgressVisible) {
        StatusLoadMoreIndicator()
    } else if (failureId != null && model.refreshFailed && !showRefreshMessage) {
        // Automatic paging is suspended until refresh succeeds. Keep an explicit keyboard path after timeout.
        MulberryTheme {
            MulberryButton(
                stringResource(Res.string.feed_retry_refresh),
                onClick = { component.onRetryRead(failureId) },
                priority = ButtonPriority.Text,
            )
        }
    } else if (failureId != null && !model.refreshFailed) {
        MulberryTheme {
            MulberryPageFailure(
                feedErrorMessage(model.readError, Res.string.feed_page_failure),
                MessageAction(stringResource(Res.string.common_retry)) { component.onRetryRead(failureId) },
            )
        }
    }
}

@Composable
private fun FeedPlaceholder(
    model: StatusListComponent.Model,
    component: StatusListComponent,
    onFindPeople: (() -> Unit)?,
    onPublicFeedAction: ((PublicFeedRestriction.Scope) -> Unit)?,
    focus: PostDeletionFocus,
    modifier: Modifier = Modifier,
) = MulberryTheme {
    val failureId = model.readFailureId
    val restriction = model.publicFeedRestriction
    when {
        failureId != null -> MulberryFailure(
            stringResource(Res.string.feed_failure_title),
            feedErrorMessage(model.readError, Res.string.feed_failure_reason),
            MessageAction(stringResource(Res.string.common_retry)) { component.onRetryRead(failureId) },
            StatePlacement.Screen,
            modifier,
        )
        model.initialProgressVisible || model.loadMoreKey != null ->
            MulberryLoading(stringResource(Res.string.feed_loading), StatePlacement.Screen, modifier)
        model.emptyPlaceholderVisible && !model.failed && restriction != null && onPublicFeedAction != null ->
            RestrictedFeed(
                restriction = restriction,
                modifier = modifier,
                headingModifier = focus.modifier(focusable = true),
                onAction = {
                    if (component.model.value == model && component.items.value.items.isEmpty()) {
                        onPublicFeedAction(restriction.scope)
                    }
                },
            )
        model.emptyPlaceholderVisible -> MulberryEmpty(
            title = stringResource(if (model.timeline is Timeline.List) model.timeline.emptyMessage() else Res.string.feed_empty_title),
            description = if (model.timeline is Timeline.List) null else stringResource(model.timeline.emptyMessage()),
            placement = StatePlacement.Screen,
            modifier = modifier,
            headingModifier = focus.modifier(focusable = true),
            action = if (model.timeline == Timeline.Home && onFindPeople != null) {
                MessageAction(stringResource(Res.string.feed_find_people), onFindPeople)
            } else null,
        )
    }
}

private const val REFRESH_MESSAGE_MS = 10_000L

@Composable
private fun refreshMessageVisible(failureId: Long): Boolean {
    // A retained tab must not announce an old failure again after navigation.
    var announced by rememberSaveable { mutableStateOf<Long?>(null) }
    var visible by remember(failureId) { mutableStateOf(announced != failureId) }
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        REFRESH_MESSAGE_MS, containsIcons = true, containsText = true, containsControls = true,
    ) ?: REFRESH_MESSAGE_MS
    LaunchedEffect(failureId) {
        announced = failureId
        delay(timeout)
        visible = false
    }
    return visible
}

@Preview
@Composable
private fun StatusListContentInitialLoadingPreview() {
    TackleScreenPreview {
        StatusListContent(
            component = StatusListComponentPreview(
                initialProgressVisible = true,
            )
        )
    }
}

@Preview
@Composable
private fun StatusListContentEmptyPreview() {
    TackleScreenPreview {
        StatusListContent(
            component = StatusListComponentPreview(
                emptyPlaceholderVisible = true,
            )
        )
    }
}

@Preview
@Composable
private fun StatusListContentNoLoadingPreview() {
    TackleScreenPreview {
        StatusListContent(
            component = StatusListComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1"),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2"),
                    StatusPreviewStubs.status.copy(id = "3"),
                )
            )
        )
    }
}

@Preview
@Composable
private fun StatusListContentLoadMorePreview() {
    TackleScreenPreview {
        StatusListContent(
            component = StatusListComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1"),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2"),
                    StatusPreviewStubs.status.copy(id = "3"),
                ),
                loadMoreProgressVisible = true,
            )
        )
    }
}

@Composable
private fun HomeMarker(
    component: StatusListComponent,
    model: StatusListComponent.Model,
    childItems: ChildItems<Status, StatusComponent>,
    lazyListState: LazyListState,
    localPosition: State<Boolean>?,
) {
    val target = model.restoreId
    val index = if (target == null) -1 else childItems.items.indexOfFirst { it.id == target }
    LaunchedEffect(component, target, index, model.hasMarker, localPosition) {
        if (target != null) {
            // Decompose can publish the model before its child items.
            if (index >= 0) {
                lazyListState.scrollToItem(index)
                component.onRestored()
            }
        } else {
            snapshotFlow {
                val id = if (lazyListState.isScrollInProgress) null
                else lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
                id to (localPosition?.value == true)
            }
                // A short list can clamp scrollToItem to a newer row. Do not advance on layout alone.
                .dropWhile { it.first == null }
                .drop(if (model.hasMarker) 1 else 0)
                .collectLatest { (id, local) ->
                    if (id == null || local) return@collectLatest
                    delay(POSITION_SETTLE_MS)
                    if (localPosition?.value != true) component.onPositionChanged(id)
                }
        }
    }
}
