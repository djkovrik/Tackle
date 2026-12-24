package com.sedsoftware.tackle.compose.ui.statuslist

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenDefaults
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenTemplate
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.discover.TagHeader
import com.sedsoftware.tackle.compose.ui.reactions.title
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.statuslist.StatusListComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.home_bookmarks
import tackle.shared.compose.generated.resources.home_favourites
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun StatusWrappedListContent(
    component: StatusListComponent,
    modifier: Modifier = Modifier,
    title: String = "",
    tag: DiscoveryComponent? = null,
) {
    val model: StatusListComponent.Model by component.model.subscribeAsState()

    if (model.timeline is Timeline.List) {
        ListTimeline(component, title, modifier)
        return
    }

    val hashtag = model.timeline as? Timeline.HashTag
    if (tag != null && hashtag != null) {
        MulberryTheme {
            TackleScreenLayout(
                modifier = modifier,
                topBar = { TagHeader(tag, hashtag.hashtag, component::onBack) },
            ) { StatusListContent(component = component) }
        }
        return
    }

    MulberryTheme {
        TackleScreenTemplate(
            titleString = when (val timeline = model.timeline) {
                Timeline.Favourites -> stringResource(Res.string.home_favourites)
                Timeline.Bookmarks -> stringResource(Res.string.home_bookmarks)
                is Timeline.HashTag -> "#${timeline.hashtag}"
                is Timeline.Account -> timeline.tagged?.let { "#$it" } ?: stringResource(timeline.section.title())
                else -> ""
            },
            navigationDescription = stringResource(Res.string.status_content_description_back),
            navigationIcon = AtlasIcon.EDITOR_BACK,
            onNavigationClick = component::onBack,
            colors = TackleScreenDefaults.colors(
                headerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                headerContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            modifier = modifier,
        ) {
            StatusListContent(component = component)
        }
    }
}

@OptIn(ExperimentalDecomposeApi::class)
@Composable
private fun ListTimeline(component: StatusListComponent, title: String, modifier: Modifier = Modifier) {
    val posts by component.items.subscribeAsState()
    val state = rememberSaveable(saver = postPosition(posts.items)) { LazyListState() }
    MulberryTheme {
        TackleScreenLayout(
            modifier = modifier,
            topBar = { ListTimelineHeader(title, component::onBack) },
        ) {
            StatusListContent(component, lazyListState = state, listModifier = Modifier.testTag("list.timeline"))
        }
    }
}

// A thread can remove a post above the viewport, or the anchor itself.
private fun postPosition(posts: List<Status>) = listSaver<LazyListState, Any>(
    save = { state ->
        val index = state.firstVisibleItemIndex
        val key = state.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.key as? String
        listOf(key.orEmpty(), index, state.firstVisibleItemScrollOffset)
    },
    restore = { saved ->
        val index = posts.indexOfFirst { it.id == saved[0] }
        val fallback = (saved[1] as Int).coerceAtMost(posts.lastIndex.coerceAtLeast(0))
        if (index >= 0) LazyListState(index, saved[2] as Int) else LazyListState(fallback)
    },
)
