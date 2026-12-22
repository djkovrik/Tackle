@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.statuslist

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.lazyitems.ChildItemsLifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.items.ChildItems
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.content.StatusLoadMoreIndicator
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.home_bookmarks_empty
import tackle.shared.compose.generated.resources.home_favourites_empty
import tackle.shared.compose.generated.resources.list_timeline_empty
import tackle.shared.compose.generated.resources.publications_empty
import tackle.shared.compose.generated.resources.profile_no_posts
import tackle.shared.compose.generated.resources.profile_posts_error
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.status_home_timeline_empty

private fun Timeline.emptyMessage() = when (this) {
    is Timeline.Account -> Res.string.profile_no_posts
    is Timeline.List -> Res.string.list_timeline_empty
    Timeline.Bookmarks -> Res.string.home_bookmarks_empty
    Timeline.Favourites -> Res.string.home_favourites_empty
    is Timeline.Public -> Res.string.publications_empty
    else -> Res.string.status_home_timeline_empty
}

private const val POSITION_SETTLE_MS = 500L

@Composable
internal fun StatusListContent(
    component: StatusListComponent,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    lazyListState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
) {
    val model: StatusListComponent.Model by component.model.subscribeAsState()
    val childItems: ChildItems<Status, StatusComponent> by component.items.subscribeAsState()
    val pullToRefreshState: PullToRefreshState = rememberPullToRefreshState()
    val showRetry = model.failed && !model.positionFailed

    if (model.timeline == Timeline.Home) {
        val target = model.restoreId
        val index = if (target == null) -1 else childItems.items.indexOfFirst { it.id == target }
        LaunchedEffect(component, target, index, model.hasMarker) {
            if (target != null) {
                // Decompose can publish the model before its child items.
                if (index >= 0) {
                    lazyListState.scrollToItem(index)
                    component.onRestored()
                }
            } else {
                snapshotFlow {
                    if (lazyListState.isScrollInProgress) null
                    else lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
                }
                    // A short list can clamp scrollToItem to a newer row. Do not advance on layout alone.
                    .dropWhile { it == null }
                    .drop(if (model.hasMarker) 1 else 0)
                    .collectLatest { id ->
                        if (id != null) {
                            delay(POSITION_SETTLE_MS)
                            component.onPositionChanged(id)
                        }
                    }
            }
        }
    }

    LaunchedEffect(component, model.loadMoreKey, model.lastItemId) {
        if (model.loadMoreKey == null) return@LaunchedEffect
        val lastItemId = model.lastItemId
        snapshotFlow {
            lastItemId == null || lazyListState.layoutInfo.visibleItemsInfo.lastOrNull()?.key == lastItemId
        }.collect { atEnd ->
            if (atEnd) component.onLoadMoreRequest()
        }
    }

    PullToRefreshBox(
        isRefreshing = model.initialProgressVisible,
        onRefresh = component::onPullToRefresh,
        modifier = modifier,
        state = pullToRefreshState,
        indicator = {
            Indicator(
                modifier = Modifier.align(Alignment.TopCenter),
                isRefreshing = model.initialProgressVisible,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                state = pullToRefreshState
            )
        },
    ) {
        AnimatedVisibility(
            visible = model.emptyPlaceholderVisible && !showRetry,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                Text(
                    text = stringResource(model.timeline.emptyMessage()),
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(all = 32.dp),
                )
            }
        }

        LazyColumn(
            modifier = listModifier.fillMaxSize(),
            contentPadding = contentPadding,
            state = lazyListState,
        ) {
            itemsIndexed(items = childItems.items, key = { _, status: Status -> status.id }) { index: Int, status: Status ->
                StatusContent(
                    component = component.items[status],
                )

                if (index < childItems.items.lastIndex) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .alpha(alpha = 0.1f)
                    )
                }

                if (showRetry && index == childItems.items.lastIndex) {
                    PostsRetry(component::onRetry)
                }

                AnimatedVisibility(
                    visible = model.loadMoreProgressVisible && index == childItems.items.lastIndex,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                ) {
                    StatusLoadMoreIndicator()
                }
            }
        }
        if (showRetry && childItems.items.isEmpty()) {
            PostsRetry(component::onRetry, Modifier.align(Alignment.Center))
        }
    }

    ChildItemsLifecycleController(
        items = component.items,
        lazyListState = lazyListState,
        forwardPreloadCount = 1,
        backwardPreloadCount = 1,
        itemIndexConverter = { it },
    )
}

@Composable
private fun PostsRetry(retry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(Res.string.profile_posts_error))
        TextButton(onClick = retry) { Text(stringResource(Res.string.common_retry)) }
    }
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
