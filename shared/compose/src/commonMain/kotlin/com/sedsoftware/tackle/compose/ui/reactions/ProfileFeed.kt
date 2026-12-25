package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.core.feedErrorMessage
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.ui.statuslist.FeedHeader
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.statuslist.StatusListComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.feed_failure_reason
import tackle.shared.compose.generated.resources.feed_loading
import tackle.shared.compose.generated.resources.profile_section_failure
import tackle.shared.compose.generated.resources.profile_section_media
import tackle.shared.compose.generated.resources.profile_section_pinned
import tackle.shared.compose.generated.resources.profile_section_posts
import tackle.shared.compose.generated.resources.profile_section_replies

@OptIn(ExperimentalDecomposeApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ProfileFeed(
    component: AccountProfileComponent,
    model: AccountProfileComponent.Model,
    overview: @Composable (LazyListState) -> Unit,
) {
    val feed = model.feed ?: return
    val items by feed.items.subscribeAsState()
    val scroll = rememberSaveable(saver = profilePosition(items.items)) {
        LazyListState(if (model.selection == 0) 0 else FeedHeader.SELECTOR)
    }
    val focus = remember { FocusRequester() }
    var handled by rememberSaveable { mutableIntStateOf(0) }
    val jump = model.selection != handled
    LaunchedEffect(model.selection) {
        if (jump && scroll.firstVisibleItemIndex == 0) scroll.scrollToItem(FeedHeader.SELECTOR)
    }
    val current = remember(feed, model.visit, model.selection) {
        SelectedFeed(feed) { component.isCurrentSection(model) }
    }
    val origin = remember(feed, model.visit) { feed.takeThreadOrigin() }
    var restoring by remember(origin) { mutableStateOf(origin != null) }
    val targets = remember(origin) { mutableMapOf<String, FocusRequester>() }
    LaunchedEffect(origin) {
        if (origin != null) {
            withFrameNanos { }
            val visible = scroll.layoutInfo.visibleItemsInfo
            val bar = visible.firstOrNull { it.index == FeedHeader.SELECTOR }
            val edge = bar?.let { it.offset + it.size } ?: 0
            val closest = visible.filter { it.key is String && targets.containsKey(it.key) && it.offset + it.size > edge }
                .minByOrNull { if (it.key == origin.first) -1 else kotlin.math.abs(it.index - FeedHeader.ROWS - origin.second) }
            val requester = targets[closest?.key as? String]
            if (requester == null || !requester.requestFocus()) {
                if (bar != null) focus.requestFocus()
            }
            withFrameNanos { }
            restoring = false
        }
    }
    val behavior = if (restoring || model.returnFocus != null) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides behavior) {
        StatusListContent(
            component = current,
            lazyListState = scroll,
            listModifier = Modifier.testTag("public.scroll"),
            header = FeedHeader(
                origin = { id ->
                    if (restoring) Modifier.focusRequester(targets.getOrPut(id) { FocusRequester() }) else Modifier
                },
                overview = { overview(scroll) },
                selector = {
                    ProfileSections(model.section, model.postsMode, focus, if (jump) model.selection else 0) {
                        component.onSectionClick(it, model)
                    }
                    LaunchedEffect(model.selection) {
                        if (model.selection != handled) {
                            handled = model.selection
                        }
                    }
                },
                placeholder = { state, modifier ->
                    SectionState(model.section, state, modifier) { failure ->
                        if (component.isCurrentSection(model) && feed.model.value.readFailureId == failure) {
                            focus.requestFocus()
                            current.onRetryRead(failure)
                        }
                    }
                },
            ),
        )
    }
}

// Bind delayed UI callbacks to this visit. Hidden stores can finish reads but cannot start another page.
private class SelectedFeed(
    private val feed: StatusListComponent,
    private val current: () -> Boolean,
) : StatusListComponent by feed {
    override fun onLoadMoreRequest() {
        if (current()) feed.onLoadMoreRequest()
    }

    override fun onPullToRefresh() {
        if (current()) feed.onPullToRefresh()
    }

    override fun onRetryRead(failureId: Long) {
        if (current()) feed.onRetryRead(failureId)
    }
}

// Save the first post visible below the pinned selector, including partial clipping.
// A thread can remove earlier posts while this screen is off the stack's front.
private fun profilePosition(posts: List<Status>) = listSaver<LazyListState, Any>(
    save = { state ->
        val visible = state.layoutInfo.visibleItemsInfo
        val bar = visible.firstOrNull { it.index == FeedHeader.SELECTOR }
        val edge = bar?.let { it.offset + it.size } ?: 0
        val anchor = visible.firstOrNull { it.key is String && it.index >= FeedHeader.ROWS && it.offset + it.size > edge }
        if (state.firstVisibleItemIndex == 0 || anchor == null) {
            listOf("", state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
        } else {
            listOf(anchor.key, anchor.index, -anchor.offset)
        }
    },
    restore = { saved ->
        val id = saved[0] as String
        val index = saved[1] as Int
        val offset = saved[2] as Int
        val row = posts.indexOfFirst { it.id == id }
        when {
            id.isEmpty() -> LazyListState(index, offset)
            row >= 0 -> LazyListState(row + FeedHeader.ROWS, offset)
            else -> LazyListState(index.coerceAtMost(posts.size + FeedHeader.SELECTOR))
        }
    },
)

@Composable
private fun SectionState(
    section: ProfileSection,
    state: StatusListComponent.Model,
    modifier: Modifier = Modifier,
    retry: (Long) -> Unit,
) {
    val failure = state.readFailureId
    val empty = when (section) {
        ProfileSection.MEDIA -> Res.string.profile_section_media
        ProfileSection.PINNED -> Res.string.profile_section_pinned
        ProfileSection.REPLIES -> Res.string.profile_section_replies
        else -> Res.string.profile_section_posts
    }
    when {
        failure != null -> MulberryFailure(
            stringResource(Res.string.profile_section_failure, stringResource(section.feedTitle())),
            feedErrorMessage(state.readError, Res.string.feed_failure_reason),
            MessageAction(stringResource(Res.string.common_retry)) { retry(failure) },
            StatePlacement.Embedded,
        )
        state.emptyPlaceholderVisible -> MulberryEmpty(
            stringResource(empty), null, StatePlacement.Embedded, headingModifier = modifier,
        )
        else -> MulberryLoading(stringResource(Res.string.feed_loading), StatePlacement.Embedded)
    }
}
