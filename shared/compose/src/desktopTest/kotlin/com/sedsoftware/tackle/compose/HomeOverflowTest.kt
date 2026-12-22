@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.custom.navigation.AdaptiveNavigation
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.preview.HomeOverflowSample
import com.sedsoftware.tackle.compose.preview.sampleBadgeText
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.home.HomeCreateButton
import com.sedsoftware.tackle.compose.ui.home.HomePanel
import com.sedsoftware.tackle.compose.ui.home.HomeScroll
import com.sedsoftware.tackle.compose.ui.home.HomeTabContent
import com.sedsoftware.tackle.compose.ui.home.HomeToolbar
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal fun ComposeUiTest.openHomeSection(label: String) {
    onNodeWithContentDescription("Home menu").performClick()
    onNodeWithText(label).performScrollTo().performClick()
}

class HomeOverflowTest {
    private val calls = mutableListOf<String>()
    private val home = object : HomeTabComponent by HomeTabComponentPreview(emptyList()) {
        override fun onInboxClick() { calls.add("Inbox") }
        override fun onListsClick() { calls.add("Lists") }
        override fun onFavouritesClick() { calls.add("Favourites") }
        override fun onBookmarksClick() { calls.add("Bookmarks") }
        override fun onScheduledPostsClick() { calls.add("Scheduled") }
        override fun onInstanceClick() { calls.add("About this server") }
        override fun onNewPostClick() { calls.add("Create") }
    }

    @Test
    fun keyboardWrapsAcrossAllGroupsAndEscapeReturnsWithoutNavigation() = runComposeUiTest {
        setContent { TackleScreenPreview { MulberryTheme { HomeToolbar(home, 320.dp, 600.dp) } } }
        val trigger = onNodeWithContentDescription("Home menu")
        trigger.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).requestFocus().performKeyInput { pressKey(Key.Enter) }
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Home menu")).assertExists()
        val first = onNodeWithText("Inbox")
        val last = onNodeWithText("About this server")
        first.assertIsFocused().performKeyInput { pressKey(Key.DirectionUp) }
        last.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        first.assertIsFocused().performKeyInput { pressKey(Key.MoveEnd) }
        last.assertIsFocused().performKeyInput { pressKey(Key.MoveHome) }
        first.assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        first.assertDoesNotExist()
        trigger.assertIsFocused().performClick()
        for (label in listOf("Inbox", "Lists", "Favourites", "Bookmarks")) {
            onNodeWithText(label).assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        }
        onNodeWithText("Scheduled").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        trigger.assertIsFocused()
        runOnIdle { assertEquals(listOf("Scheduled"), calls) }
    }

    @Test
    fun eachOpeningAcceptsOnlyOneActivationEvenWithAStaleClick() = runComposeUiTest {
        setContent { TackleScreenPreview { MulberryTheme { HomeToolbar(home, 320.dp, 600.dp) } } }
        val labels = listOf("Inbox", "Lists", "Favourites", "Bookmarks", "Scheduled", "About this server", "Inbox")
        for (label in labels) {
            onNodeWithContentDescription("Home menu").performClick()
            onNodeWithText(label).assertHeightIsAtLeast(48.dp).performSemanticsAction(SemanticsActions.OnClick) {
                it()
                it()
            }
            onNodeWithText(label).assertDoesNotExist()
            onNodeWithContentDescription("Home menu").assertIsFocused()
        }
        runOnIdle { assertEquals(labels, calls) }
    }

    @Test
    fun largeRussianAndEnglishLabelsWrapAndRemainReachable() = runSkikoComposeUiTest(
        size = Size(320f, 360f), density = Density(1f, 1.6f),
    ) {
        val labels = listOf("Запланированные публикации на сервере", "Scheduled posts on this server")
        val groups = labels.map { listOf(MenuCommand(it, AtlasIcon.EDITOR_SCHEDULED) {}) }
        setContent {
            TackleScreenPreview { MulberryTheme { HomePanel(groups, 320.dp, 180.dp, {}, {}) } }
        }
        for (label in labels) {
            val results = mutableListOf<TextLayoutResult>()
            onNodeWithText(label).performScrollTo().assertIsDisplayed()
            onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            assertTrue(results.single().lineCount > 1)
            assertFalse(results.single().hasVisualOverflow)
        }
    }

    @Test
    fun previewOnlyCountsExposeExactTotalsInBothPlaces() = runComposeUiTest {
        assertEquals(null, sampleBadgeText(null))
        assertEquals(null, sampleBadgeText(0))
        assertEquals("99", sampleBadgeText(99))
        assertEquals("99+", sampleBadgeText(100))
        var count by mutableStateOf<Int?>(null)
        setContent { HomeOverflowSample(count, 1f) }
        for (value in listOf(null, 0, 99, 100)) {
            runOnIdle { count = value }
            onAllNodes(hasContentDescription("Unread ·", substring = true), useUnmergedTree = true)
                .assertCountEquals(if (value == null || value == 0) 0 else 2)
            if (value != null && value > 0) {
                onAllNodes(hasContentDescription("Unread · $value"), useUnmergedTree = true).assertCountEquals(2)
            }
        }
    }

    @Test
    fun actualTimelineHidesAndRestoresCreateOnOppositeSwipes() = runSkikoComposeUiTest(
        size = Size(320f, 600f), density = Density(1f),
    ) {
        val statuses = List(20) { StatusPreviewStubs.status.copy(id = "post-$it") }
        val component = HomeTabComponentPreview(statuses)
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleScreenPreview { HomeTabContent(component) }
            }
        }
        val button = onNodeWithContentDescription("Write a post")
        val list = onNode(hasScrollToIndexAction())
        button.assertIsDisplayed()
        list.performTouchInput { swipeUp() }
        button.assertIsNotDisplayed()
        list.performTouchInput { swipeDown() }
        button.assertIsDisplayed()
    }

    @Test
    fun createTracksDirectionalDistanceAndKeepsKeyboardFocus() = runComposeUiTest {
        val scroll = HomeScroll(LazyListState(), Density(1f))
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column {
                        HomeToolbar(home, 320.dp, 600.dp)
                        HomeCreateButton(scroll.visible, home::onNewPostClick)
                    }
                }
            }
        }
        val button = onNodeWithContentDescription("Write a post")
        runOnIdle {
            scroll.update(24f, nearTop = true)
            scroll.update(15f, nearTop = false)
            scroll.update(-1f, nearTop = false)
            scroll.update(15f, nearTop = false)
        }
        button.assertIsDisplayed().assertWidthIsAtLeast(56.dp).assertHeightIsAtLeast(56.dp)
        runOnIdle { scroll.update(1f, nearTop = false) }
        button.assertIsNotDisplayed()
        runOnIdle { scroll.update(-15f, nearTop = false) }
        button.assertIsNotDisplayed()
        runOnIdle { scroll.update(-1f, nearTop = false) }
        button.requestFocus().assertIsFocused()
        runOnIdle { scroll.update(16f, nearTop = false) }
        button.assertIsDisplayed().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        onNodeWithContentDescription("Home menu").requestFocus()
        button.assertIsNotDisplayed()
        runOnIdle { scroll.update(-1f, nearTop = true) }
        button.assertIsDisplayed()
        runOnIdle { assertEquals(listOf("Create"), calls) }
    }

    @Test
    fun focusReturnsAfterHomeLeavesCompositionForADestination() = runComposeUiTest {
        var away by mutableStateOf(false)
        val component = object : HomeTabComponent by home {
            override fun onListsClick() { away = true }
        }
        setContent {
            val screens = rememberSaveableStateHolder()
            if (!away) screens.SaveableStateProvider("home") {
                TackleScreenPreview { MulberryTheme { HomeToolbar(component, 320.dp, 600.dp) } }
            }
        }
        val trigger = onNodeWithContentDescription("Home menu")
        trigger.performClick()
        onNodeWithText("Lists").performClick()
        trigger.assertDoesNotExist()
        runOnIdle { away = false }
        trigger.assertIsFocused()
        onNodeWithText("Lists").assertDoesNotExist()
    }

    @Test
    fun reducedMotionDoesNotWaitForTheSlide() = runComposeUiTest {
        var show by mutableStateOf(true)
        setContent { TackleScreenPreview { MulberryTheme { HomeCreateButton(show, {}, reduceMotion = true) } } }
        val button = onNodeWithContentDescription("Write a post")
        button.assertIsDisplayed()
        mainClock.autoAdvance = false
        runOnIdle { show = false }
        mainClock.advanceTimeBy(64L)
        button.assertIsNotDisplayed()
        runOnIdle { show = true }
        mainClock.advanceTimeBy(64L)
        button.assertIsDisplayed()
    }

    @Test
    fun lastRetryClearsCreateButtonAndBottomInset() = runSkikoComposeUiTest(
        size = Size(320f, 600f), density = Density(1f),
    ) {
        val statuses = List(12) { StatusPreviewStubs.status.copy(id = "post-$it") }
        val component = object : HomeTabComponent by home {
            override val homeTimeline = StatusListComponentPreview(statuses, failed = true)
        }
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleScreenPreview {
                    AdaptiveNavigation(MainScreenTab.HOME, {}, bars = WindowInsets(bottom = 24)) {
                        HomeTabContent(component)
                    }
                }
            }
        }
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToIndex(statuses.lastIndex)
        val bottom = onNodeWithContentDescription("Write a post").getUnclippedBoundsInRoot()
        val tabs = onNodeWithTag("MainBottom").getUnclippedBoundsInRoot()
        assertEquals(576.dp, tabs.bottom)
        assertEquals(16.dp, tabs.top - bottom.bottom)
        assertEquals(16.dp, 320.dp - bottom.right)
        val retry = onNodeWithText("Retry").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(tabs.top - retry.bottom >= 80.dp)
    }

    @Test
    fun hiddenButtonCanStillBeReachedWithTabAndActivated() = runComposeUiTest {
        val scroll = HomeScroll(LazyListState(), Density(1f))
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column {
                        HomeToolbar(home, 320.dp, 600.dp)
                        HomeCreateButton(scroll.visible, home::onNewPostClick)
                    }
                }
            }
        }
        val button = onNodeWithContentDescription("Write a post")
        button.assertIsDisplayed()
        runOnIdle { scroll.update(40f, nearTop = false) }
        mainClock.advanceTimeBy(300L)
        button.assertIsNotDisplayed()
        onNodeWithContentDescription("Home menu").requestFocus().performKeyInput { pressKey(Key.Tab) }
        button.assertIsFocused().assertIsDisplayed().performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals(listOf("Create"), calls) }
    }

    @Test
    fun unrelatedNestedMovementAndProgrammaticScrollDoNotHideCreate() {
        val list = LazyListState(firstVisibleItemIndex = 5)
        val scroll = HomeScroll(list, Density(1f))
        val movement = Offset(0f, -60f)
        scroll.onPostScroll(movement, Offset.Zero, NestedScrollSource.SideEffect)
        assertTrue(scroll.visible)
        scroll.onPreScroll(movement, NestedScrollSource.UserInput)
        scroll.onPostScroll(movement, Offset.Zero, NestedScrollSource.UserInput)
        assertTrue(scroll.visible)
    }
}
