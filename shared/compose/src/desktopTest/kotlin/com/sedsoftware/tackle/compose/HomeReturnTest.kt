@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.home.HomeReturn
import com.sedsoftware.tackle.compose.ui.home.ReadingPlace
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeReturnTest : NavigationTestSession() {
    private val writes = mutableListOf<String>()
    private var reads = 0
    private val button = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?): StatusPage {
            reads++
            return default.getHomeTimeline(maxId, sinceId, minId, limit)
        }
    }

    @Test
    fun bothEntriesRestoreTheSamePartialRowWithoutAdvancingTheSharedMarker() = home {
        val author = onNodeWithText("Author 42")
        val list = onNode(hasScrollToIndexAction())
        val mounted = list.fetchSemanticsNode().id
        val actions = list.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(actions.any { it.label == "Back to top" })
        val original = author.assertIsDisplayed().getUnclippedBoundsInRoot().top
        val top = onNodeWithText("Back to top")
        top.assertDoesNotExist()
        wheel(0.5f)
        top.assertDoesNotExist()
        wheel(-0.25f)
        val anchor = author.assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertTrue(anchor < original)
        val tab = onNodeWithContentDescription("Home")
        val undo = onNodeWithText("Back to reading")
        repeat(2) { pass ->
            if (pass == 0) {
                top.assertIsDisplayed().assert(button).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
                    .requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            } else {
                tab.assertIsSelected().performClick()
            }
            onNodeWithText("Author 64").assertIsDisplayed()
            top.assertDoesNotExist()
            settle()
            assertLocal()
            tab.performClick() // Reselection at zero must not replace the anchor.
            undo.assertIsDisplayed().assert(button).assertHeightIsAtLeast(48.dp)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
                .performClick()
            undo.assertDoesNotExist()
            settle()
            assertEquals(mounted, list.fetchSemanticsNode().id)
            assertEquals(anchor, author.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            assertLocal()
        }
    }

    @Test
    fun expiryWhileStillAtTheTopStaysLocalUntilWheelInput() = home {
        expireAtTop()
        wheel(0.5f)
        settle()
        assertEquals(listOf("64"), writes)
        assertEquals(1, reads)
    }

    @Test
    fun pageDownResumesSavingAnEligibleRow() = home {
        expireAtTop()
        onAllNodes(hasAnyAncestor(hasScrollToIndexAction()) and hasClickAction())[0]
            .requestFocus().assertIsFocused().performKeyInput { pressKey(Key.PageDown) }
        settle()
        assertTrue(writes.single().toInt() in 43..63)
        assertEquals(1, reads)
    }

    @Test
    fun hoverAndFocusMustBothLeaveBeforeAFullNewInterval() = home {
        val undo = onNodeWithText("Back to reading")
        onNodeWithContentDescription("Home").performClick()
        undo.requestFocus().assertIsFocused().performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(8_000)
        undo.assertIsFocused().performMouseInput { moveTo(center) }
        onNodeWithContentDescription("Home menu").requestFocus().assertIsFocused()
        mainClock.advanceTimeBy(8_000)
        undo.assertIsDisplayed().requestFocus().assertIsFocused()
        onNode(hasScrollToIndexAction()).performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(8_000)
        undo.assertIsFocused()
        onNodeWithContentDescription("Home menu").requestFocus()
        mainClock.advanceTimeBy(6_500)
        undo.assertIsDisplayed()
        mainClock.advanceTimeBy(700)
        undo.assertDoesNotExist()
        assertLocal()
    }

    @Test
    fun returningFromAnotherTabKeepsThePositionAndDropsUndo() = home {
        val author = onNodeWithText("Author 42")
        wheel(0.5f)
        val anchor = author.assertIsDisplayed().getUnclippedBoundsInRoot().top
        val tab = onNodeWithContentDescription("Home")
        val explore = onNodeWithContentDescription("Explore")
        explore.performClick()
        tab.performClick()
        assertEquals(anchor, author.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        tab.performClick()
        onNodeWithText("Back to reading").assertIsDisplayed()
        explore.performClick()
        tab.performClick()
        onNodeWithText("Back to reading").assertDoesNotExist()
        settle()
        onNodeWithText("Author 64").assertIsDisplayed()
        assertLocal()
        wheel(0.5f)
        settle()
        assertEquals(listOf("64"), writes)
    }

    @Test
    fun feedFocusHidesJumpThatCouldCoverPostActions() = home {
        wheel(-0.25f)
        onNodeWithText("Back to top").assertIsDisplayed()
        onAllNodes(hasAnyAncestor(hasScrollToIndexAction()) and hasClickAction())[1]
            .requestFocus().assertIsFocused()
        onNodeWithText("Back to top").assertDoesNotExist()
    }

    @Test
    fun menuReturnPreservesPartialRow() = home {
        val author = onNodeWithText("Author 42")
        val original = author.getUnclippedBoundsInRoot().top
        wheel(0.5f)
        val anchor = author.getUnclippedBoundsInRoot().top
        assertTrue(anchor < original)
        openHomeSection("Scheduled")
        onNodeWithText("No scheduled posts").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        settle()
        assertEquals(anchor, author.getUnclippedBoundsInRoot().top)
        assertLocal()
    }

    @Test
    fun coldRestoreMeasuresMixedRowsAtOneScreenAndAfterResize() = runComposeUiTest {
        val list = LazyListState(1, 20)
        val home = HomeReturn(list).apply { upward = true }
        var height by mutableIntStateOf(600)
        setContent {
            LaunchedEffect(home) { home.observeViewport { it.toString() } }
            LazyColumn(Modifier.height(height.dp), state = list) {
                items(4, key = { it.toString() }) {
                    Box(home.viewport.track(it.toString()).height(if (it == 0) 100.dp else 900.dp))
                }
            }
        }
        waitForIdle()
        assertEquals(false, home.pastScreen)
        for (offset in 499..501) {
            runOnIdle { list.requestScrollToItem(1, offset) }
            waitForIdle()
            assertEquals(offset >= 500, home.pastScreen, "offset $offset")
        }
        runOnIdle { height = 602 }
        waitForIdle()
        assertEquals(false, home.pastScreen)
        runOnIdle { height = 601 }
        waitForIdle()
        assertTrue(home.pastScreen)
    }

    @Test
    fun interruptWheelBeforeDebounceAndUndoANewerAnchor() = home {
        val tab = onNodeWithContentDescription("Home")
        mainClock.autoAdvance = false
        wheel(-5f)
        mainClock.advanceTimeBy(48)
        val author = onNodeWithText("Author 42")
        val anchor = author.assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertTrue(anchor > 100.dp)
        val action = onNode(hasScrollToIndexAction()).fetchSemanticsNode().config[SemanticsActions.CustomActions].single()
        runOnIdle { action.action() }
        tab.performClick()
        mainClock.advanceTimeBy(1_000)
        onNodeWithText("Author 64").assertIsDisplayed()
        onNodeWithText("Back to reading").performClick()
        mainClock.advanceTimeBy(8_000)
        assertEquals(anchor, author.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        assertLocal()
        mainClock.autoAdvance = true
    }

    @Test
    fun undoResolvesTheCurrentKeyAndConsumesTheActionImmediately() {
        val list = LazyListState()
        val reading = HomeReturn(list)
        val rows = listOf("new", "a", "saved", "b").map { StatusPreviewStubs.status.copy(id = it) }
        val timeline = StatusListComponentPreview(rows)
        reading.place = ReadingPlace("saved", 17)
        val first = requireNotNull(reading.place)
        assertEquals(2, reading.consume(timeline, first))
        assertEquals(-1, reading.consume(timeline, first))
        val removed = ReadingPlace("removed", 21)
        reading.place = removed
        assertEquals(-1, reading.consume(timeline, first))
        assertEquals(removed, reading.place)
        assertEquals(-1, reading.consume(timeline, removed))
        assertEquals(null, reading.place)
    }

    private fun home(block: ComposeUiTest.() -> Unit) = withSession(writes = writes, ids = 64 downTo 28) {
        onNodeWithText("Author 42").assertIsDisplayed()
        settle()
        assertLocal()
        block()
    }

    private fun ComposeUiTest.wheel(delta: Float) {
        onNode(hasScrollToIndexAction()).performMouseInput {
            moveTo(center)
            scroll(delta)
        }
        waitForIdle()
    }

    private fun ComposeUiTest.expireAtTop() {
        onNodeWithContentDescription("Home").performClick()
        onNodeWithText("Back to reading").assertIsDisplayed()
        mainClock.advanceTimeBy(7_500)
        onNodeWithText("Back to reading").assertDoesNotExist()
        settle()
        onNodeWithText("Author 64").assertIsDisplayed()
        assertLocal()
    }

    private fun ComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    private fun assertLocal() {
        assertEquals(emptyList(), writes)
        assertEquals(1, reads)
    }
}
