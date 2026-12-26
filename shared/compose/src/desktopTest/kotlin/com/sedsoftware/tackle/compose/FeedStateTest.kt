@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.home.HomeTabContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.compose.ui.statuslist.StatusWrappedListContent
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedStateTest {
    @Test
    fun firstReadRetriesBeforeOfferingSearchOnlyOnHome() = feedTest {
        val feed = Feed(StatusListComponentPreview(initialProgressVisible = true))
        var searches = 0
        val home = object : HomeTabComponent by HomeTabComponentPreview(emptyList()) {
            override val homeTimeline = feed
            override fun onFindPeopleClick() { searches++ }
        }
        setContent { TackleScreenPreview { HomeTabContent(home) } }
        onNodeWithContentDescription("Loading feed").assertIsDisplayed()
        onNodeWithText("Find people").assertDoesNotExist()
        runOnIdle {
            feed.model.value = feed.model.value.copy(initialProgressVisible = false, failed = true, readFailureId = 4)
        }
        onNodeWithText("Could not load the feed").assertIsDisplayed()
        onNodeWithText("Find people").assertDoesNotExist()
        onNodeWithText("Retry").performClick()
        onNodeWithContentDescription("Loading feed").assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf(4L), feed.retries)
            feed.model.value = feed.model.value.copy(initialProgressVisible = false, emptyPlaceholderVisible = true)
        }
        onNodeWithText("Retry").assertDoesNotExist()
        onNodeWithText("Find people").performClick()
        runOnIdle {
            assertEquals(1, searches)
            feed.model.value = feed.model.value.copy(timeline = Timeline.Bookmarks)
        }
        onNodeWithText("Find people").assertDoesNotExist()
    }

    @Test
    fun russianHomeOffersPeopleSearch() = feedTest(Locale.forLanguageTag("ru")) {
        val feed = StatusListComponentPreview(emptyPlaceholderVisible = true)
        var count = 0
        setContent { TackleScreenPreview { StatusListContent(feed, onFindPeople = { count++ }) } }
        onNodeWithText("В ленте пока нет постов").assertIsDisplayed()
        onNodeWithText("Найти людей").performClick()
        runOnIdle { assertEquals(1, count) }
    }

    @Test
    fun refreshKeepsInteriorOffsetAndOnlyPageRetryAppearsAtEnd() = feedTest {
        val rows = List(14) { StatusPreviewStubs.status.copy(id = "post-$it") }
        val feed = Feed(StatusListComponentPreview(rows))
        val list = LazyListState(4, 17)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleScreenPreview { StatusListContent(feed, lazyListState = list) }
            }
        }
        runOnIdle {
            feed.model.value = feed.model.value.copy(initialProgressVisible = true)
        }
        onNodeWithContentDescription("Loading feed").assertDoesNotExist()
        runOnIdle {
            feed.model.value = feed.model.value.copy(
                initialProgressVisible = false, failed = true, readFailureId = 8, refreshFailed = true,
            )
        }
        onNodeWithText("Could not refresh the feed").assertIsDisplayed()
        onNodeWithText("Retry").performClick()
        runOnIdle {
            assertEquals(4, list.firstVisibleItemIndex)
            assertEquals(17, list.firstVisibleItemScrollOffset)
            assertEquals(listOf(8L), feed.retries)
            feed.model.value = feed.model.value.copy(initialProgressVisible = false)
        }
        onNode(hasScrollToIndexAction()).performScrollToIndex(rows.lastIndex)
        runOnIdle { feed.model.value = feed.model.value.copy(failed = true, readFailureId = 9) }
        onNode(hasScrollToIndexAction()).performScrollToIndex(rows.lastIndex)
        onNodeWithText("Could not refresh the feed").assertDoesNotExist()
        onNodeWithText("Could not load more posts").assertIsDisplayed()
        onAllNodesWithText("Retry").assertCountEquals(1)
        onNodeWithText("Retry").performClick()
        onNodeWithContentDescription("Loading more posts").assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf(8L, 9L), feed.retries)
            assertEquals(rows.size, list.layoutInfo.totalItemsCount)
        }
    }

    @Test
    fun refreshMessageExpiresOncePerFailureAcrossTabReturn() = feedTest {
        val feed = Feed(StatusListComponentPreview(listOf(StatusPreviewStubs.status), refreshFailed = true))
        val active = mutableStateOf(true)
        setContent {
            val holder = rememberSaveableStateHolder()
            if (active.value) {
                holder.SaveableStateProvider("home") {
                    // Only substitute local avatars. The refresh timeout runs on the Compose clock.
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        TackleScreenPreview { StatusListContent(feed) }
                    }
                }
            }
        }
        val message = "Could not refresh the feed"
        onNodeWithText(message).assertIsDisplayed()
        runOnIdle { active.value = false }
        onNodeWithText(message).assertDoesNotExist()
        runOnIdle { active.value = true }
        onNodeWithText(message).assertDoesNotExist()
        runOnIdle { feed.model.value = feed.model.value.copy(readFailureId = 2) }
        onNodeWithText(message).assertIsDisplayed()
        mainClock.advanceTimeBy(10_100L)
        onNodeWithText(message).assertDoesNotExist()
        runOnIdle { assertEquals(emptyList(), feed.retries) }
        onNodeWithText("Retry refresh").performClick()
        runOnIdle { assertEquals(listOf(2L), feed.retries) }
    }

    @Test
    fun wrappedFavourites() = checkWrapped(Timeline.Favourites, "No favourites yet.")

    @Test
    fun wrappedBookmarks() = checkWrapped(Timeline.Bookmarks, "No bookmarks yet.")

    @Test
    fun wrappedTaggedPosts() = checkWrapped(Timeline.Account("7", ProfileSection.POSTS, tagged = "cycling"), "No posts to show")

    private fun checkWrapped(timeline: Timeline, empty: String) = feedTest {
        val feed = Feed(StatusListComponentPreview(timeline = timeline, failed = true))
        val rows = List(20) { index ->
            syntheticPost(index.toString(), "Saved post $index").copy(bookmarked = true, favourited = true)
        }
        val populated = StatusListComponentPreview(rows, timeline = timeline)
        val active = mutableStateOf(true)
        val current = mutableStateOf<StatusListComponent>(feed)
        setContent {
            val holder = rememberSaveableStateHolder()
            if (active.value) {
                holder.SaveableStateProvider("wrapped") {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        TackleScreenPreview { StatusWrappedListContent(current.value) }
                    }
                }
            }
        }
        onNodeWithText("Could not load the feed").assertIsDisplayed()
        onNodeWithText("Retry").performClick()
        runOnIdle {
            assertEquals(listOf(1L), feed.retries)
            feed.model.value = feed.model.value.copy(initialProgressVisible = false, emptyPlaceholderVisible = true)
        }
        onNodeWithText(empty, substring = true).assertIsDisplayed()
        onNodeWithText("Find people").assertDoesNotExist()
        runOnIdle { current.value = populated }
        onNode(hasScrollToIndexAction()).performScrollToIndex(7)
        val anchor = onNodeWithText("Saved post 7", useUnmergedTree = true)
        val top = anchor.assertIsDisplayed().getUnclippedBoundsInRoot().top
        runOnIdle { active.value = false }
        anchor.assertDoesNotExist()
        runOnIdle { active.value = true }
        assertEquals(top, anchor.assertIsDisplayed().getUnclippedBoundsInRoot().top)
    }

    @Test
    fun onlyFreshFirstPageFadesAndRestoredMarkerDoesNotAdvance() {
        for (restoring in listOf(false, true)) feedTest {
            val current = mutableStateOf<StatusListComponent>(StatusListComponentPreview(initialProgressVisible = true))
            val post = StatusPreviewStubs.status
            val preview = StatusListComponentPreview(listOf(post))
            val writes = mutableListOf<String>()
            val loaded = object : StatusListComponent by preview {
                override val model = MutableValue(preview.model.value.copy(hasMarker = restoring))
                override fun onPositionChanged(statusId: String) { writes.add(statusId) }
            }
            setContent {
                TackleScreenPreview {
                    CompositionLocalProvider(LocalReduceMotion provides false, LocalInspectionMode provides true) {
                        StatusListContent(current.value)
                    }
                }
            }
            fun pixels() = onRoot().captureToImage().toPixelMap().buffer
            waitForIdle()
            mainClock.autoAdvance = false
            current.value = loaded
            mainClock.advanceTimeBy(48)
            val first = pixels()
            mainClock.advanceTimeBy(1200)
            val settled = pixels()
            if (restoring) {
                assertContentEquals(first, settled)
                assertEquals(emptyList(), writes)
            } else {
                assertFalse(first.contentEquals(settled))
            }
        }
    }

    private class Feed(preview: StatusListComponentPreview) : StatusListComponent by preview {
        override val model = MutableValue(preview.model.value)
        val retries = mutableListOf<Long>()

        override fun onRetryRead(failureId: Long) {
            retries.add(failureId)
            val before = model.value
            val page = before.lastItemId != null && !before.refreshFailed
            model.value = before.copy(
                failed = false, readFailureId = null, refreshFailed = false,
                initialProgressVisible = !page, loadMoreProgressVisible = page,
            )
        }

        override fun onRetry() = error("Unexpected marker retry")
    }

    private fun feedTest(locale: Locale = Locale.ENGLISH, block: ComposeUiTest.() -> Unit) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(400f, 800f), density = Density(1f)) { block() }
        } finally {
            Locale.setDefault(original)
        }
    }
}
