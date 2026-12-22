package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.media_hide_controls
import tackle.shared.compose.generated.resources.media_mute
import tackle.shared.compose.generated.resources.media_pause
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_seek
import tackle.shared.compose.generated.resources.media_show_controls
import tackle.shared.compose.generated.resources.media_unavailable
import tackle.shared.compose.generated.resources.media_unmute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@Suppress("MagicNumber")
class VideoControlsTest {
    private val play = runBlocking { getString(Res.string.media_play) }
    private val pause = runBlocking { getString(Res.string.media_pause) }
    private val seek = runBlocking { getString(Res.string.media_seek) }
    private val mute = runBlocking { getString(Res.string.media_mute) }
    private val unmute = runBlocking { getString(Res.string.media_unmute) }
    private val hide = runBlocking { getString(Res.string.media_hide_controls) }
    private val show = runBlocking { getString(Res.string.media_show_controls) }
    private val owner = TestAudioLifecycle()
    private val original = MediaAttachment("id", MediaAttachmentType.VIDEO, "https://example.org/clip", "", "", "", "", null)
    private var source by mutableStateOf<MediaAttachment?>(original)
    private val opened = mutableListOf<VideoPlayback>()
    private val released = mutableListOf<VideoPlayback>()
    private val seeks = mutableListOf<Long>()

    @Test
    fun openingUsesExactSourceAndResetsMuteEvenWhenReusingTheSameUrl() = runComposeUiTest {
        mount()
        val signed = original.copy(url = original.url + ".mp4?v=1&sig=a%2Fb+Z")
        val loop = signed.copy(type = MediaAttachmentType.GIFV)
        val next = loop.copy(id = "next")
        val items = listOf(original, signed, loop, next, next)
        items.forEachIndexed { index, item ->
            if (index == items.lastIndex) runOnIdle { source = null }
            runOnIdle { source = item }
            if (item.type == MediaAttachmentType.GIFV) {
                onNodeWithContentDescription(unmute).assertDoesNotExist()
                onNodeWithContentDescription(mute).assertDoesNotExist()
            } else {
                onNodeWithContentDescription(unmute).assertHasClickAction().performClick()
                onNodeWithContentDescription(mute).assertHasClickAction()
            }
        }
        runOnIdle { source = null }
        runOnIdle {
            assertEquals(items, opened.map { it.item })
            assertEquals(opened, released)
            assertTrue(opened.all { it.closed })
        }
    }

    @Test
    fun silentVideoHasNoSoundActionAndBackgroundKeepsPlaybackPaused() = runComposeUiTest {
        mount(hasAudio = false)
        onNodeWithContentDescription(mute).assertDoesNotExist()
        onNodeWithContentDescription(unmute).assertDoesNotExist()
        onNodeWithContentDescription(pause).assertHasClickAction()
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        onNodeWithContentDescription(play).assertHasClickAction()
    }

    @Test
    fun destructionReleasesEvenIfTheViewerIsStillComposed() = runComposeUiTest {
        mount()
        onNodeWithContentDescription(pause).assertExists()
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.DESTROYED }
        onNodeWithContentDescription(pause).assertDoesNotExist()
        runOnIdle {
            assertTrue(opened.single().closed)
            assertEquals(opened, released)
            opened.single().skip(true)
            assertTrue(seeks.isEmpty())
        }
    }

    @Test
    fun controlsHideAfterThreeSecondsOfPlaybackAndStayVisibleWhenPaused() = runComposeUiTest {
        mount()
        onNodeWithContentDescription(pause).assertExists()
        mainClock.advanceTimeBy(2500)
        onNodeWithContentDescription(pause).assertExists()
        mainClock.advanceTimeBy(600)
        onNodeWithContentDescription(pause).assertDoesNotExist()
        onNodeWithContentDescription(show).assertHasClickAction().performClick()
        mainClock.advanceTimeBy(DOUBLE_TAP_MS + 50L)
        onNodeWithContentDescription(pause).performClick()
        mainClock.advanceTimeBy(4000)
        onNodeWithContentDescription(play).assertExists()
        onNodeWithContentDescription(seek).assertExists()
    }

    @Test
    fun failedSessionReleasesSurfaceAndRetryOpensMuted() = runComposeUiTest {
        val unavailable = runBlocking { getString(Res.string.media_unavailable) }
        val retry = runBlocking { getString(Res.string.common_retry) }
        mount()
        onNodeWithContentDescription(unmute).performClick()
        runOnIdle { opened.single().fail() }
        onNodeWithText(unavailable).assertExists()
        runOnIdle { assertEquals(opened, released) }
        onNodeWithText(retry).performClick()
        onNodeWithContentDescription(unmute).assertExists()
        runOnIdle { assertEquals(2, opened.size) }
    }

    @Test
    fun delayedTapCannotHideControlsAfterPause() = runComposeUiTest {
        mount()
        onNodeWithContentDescription(hide).performTouchInput { click(Offset(width * 0.85f, center.y)) }
        onNodeWithContentDescription(pause).performClick()
        mainClock.advanceTimeBy(500)
        onNodeWithContentDescription(play).assertExists()
    }

    @Test
    fun autoHideAndPendingTapDoNotToggleTwice() = runComposeUiTest {
        mount()
        onNodeWithContentDescription(pause).assertExists()
        mainClock.advanceTimeBy(2800)
        onNodeWithContentDescription(hide).performTouchInput { click(Offset(width * 0.85f, center.y)) }
        mainClock.advanceTimeBy(600)
        onNodeWithContentDescription(show).assertExists()
    }

    @Test
    fun doubleTapSeeksOnceWithoutTogglingThePanel() = runComposeUiTest {
        mount()
        onNodeWithContentDescription(pause).performClick()
        onNodeWithContentDescription(hide).performTouchInput {
            val rightSide = Offset(width * 0.85f, center.y)
            click(rightSide)
            advanceEventTime(95)
            click(rightSide)
        }
        mainClock.advanceTimeBy(500)
        onNodeWithContentDescription(play).assertExists()
        runOnIdle { assertEquals(listOf(25000L), seeks) }
    }

    @Test
    fun frameArrowsSeekOnceEachAndKeyboardUseKeepsControlsVisible() = runComposeUiTest {
        mount()
        val frame = onNodeWithContentDescription(hide)
        frame.requestFocus().performKeyInput { pressKey(Key.DirectionLeft) }
        runOnIdle { opened.single().report(5000.0, 30000.0, true) }
        frame.performKeyInput { pressKey(Key.DirectionRight) }
        runOnIdle { assertEquals(listOf(5000L, 15000L), seeks) }
        mainClock.advanceTimeBy(4000)
        onNodeWithContentDescription(pause).assertExists()
    }

    @Test
    fun shortGifCyclesDoNotRestartTheAutoHideTimer() = runComposeUiTest {
        source = original.copy(type = MediaAttachmentType.GIFV)
        mount(hasAudio = false)
        mainClock.autoAdvance = false
        repeat(3) {
            mainClock.advanceTimeBy(900)
            runOnIdle {
                val session = opened.single()
                val command = session.command
                session.ended(1000.0, 1000.0, command)
                session.ended(1000.0, 1000.0, command)
                assertTrue(session.state.advancing)
                session.report(100.0 + it, 1000.0, false)
            }
            mainClock.advanceTimeByFrame()
        }
        onNodeWithContentDescription(pause).assertExists()
        mainClock.advanceTimeBy(450)
        onNodeWithContentDescription(show).assertExists()
        runOnIdle { assertEquals(listOf(0L, 0L, 0L), seeks) }
    }

    private fun ComposeUiTest.mount(hasAudio: Boolean = true) {
        setContent {
            WithAudioLifecycle(owner) {
                TackleTheme {
                    source?.let { item ->
                        MobileVideo(item, Modifier.size(320.dp, 200.dp)) { session ->
                            DisposableEffect(session) {
                                opened.add(session)
                                session.ready(Fake())
                                session.report(15000.0, 30000.0, hasAudio)
                                onDispose { released.add(session) }
                            }
                        }
                    }
                }
            }
        }
    }

    private inner class Fake : VideoDriver {
        override fun play() = Unit
        override fun pause() = Unit
        override fun mute(muted: Boolean) = Unit
        override fun seek(ms: Long) { seeks.add(ms) }
    }

    @Test
    fun pauseBreaksThePendingPairOfSideTaps() = runComposeUiTest {
        mount()
        val frame = onNodeWithContentDescription(hide)
        frame.performTouchInput { click(Offset(width * 0.85f, center.y)) }
        onNodeWithContentDescription(pause).performClick()
        frame.performTouchInput { click(Offset(width * 0.85f, center.y)) }
        runOnIdle { assertTrue(seeks.isEmpty()) }
    }

    @Test
    fun heldSliderKeepsControlsUntilRelease() = runComposeUiTest {
        mount()
        val slider = onNodeWithContentDescription(seek)
        slider.performTouchInput {
            down(center)
            moveTo(Offset(width * 0.75f, center.y))
        }
        mainClock.advanceTimeBy(4000)
        slider.assertExists()
        runOnIdle { assertTrue(seeks.isEmpty()) }
        slider.performTouchInput { up() }
        runOnIdle { assertEquals(1, seeks.size) }
    }
}
