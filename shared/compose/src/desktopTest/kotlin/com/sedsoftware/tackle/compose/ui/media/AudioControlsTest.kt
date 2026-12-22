@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.runtime.CompositionLocalProvider
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalAudioPermission
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.media_pause
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_seek
import tackle.shared.compose.generated.resources.media_stop

@OptIn(ExperimentalTestApi::class)
class AudioControlsTest {
    private val positionMs = 300L
    private val durationMs = 12042.4
    private val calls = mutableListOf<String>()
    private val audio = MediaAttachment("id", MediaAttachmentType.AUDIO, "https://example.org/sound", "", "", "", "", null)
    private val play = runBlocking { getString(Res.string.media_play) }
    private val pause = runBlocking { getString(Res.string.media_pause) }
    private val seek = runBlocking { getString(Res.string.media_seek) }
    private val stop = runBlocking { getString(Res.string.media_stop) }
    private val retry = runBlocking { getString(Res.string.common_retry) }

    @Test
    fun backgroundReleasesAndForegroundDoesNotRestart() = runComposeUiTest {
        val owner = TestAudioLifecycle()
        val playback = AudioPlayback { Fake() }
        setContent { WithAudioLifecycle(owner) { TackleTheme { AudioControls(audio, playback) } } }
        onNodeWithContentDescription(play).performClick()
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.CREATED }
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        onNodeWithContentDescription(play).assertExists()
        runOnIdle { assertEquals(listOf(audio.url, "play", "release"), calls) }
    }

    @Test
    fun changingUrlAndRemovingRowReleaseExactlyOnce() = runComposeUiTest {
        var item by mutableStateOf<MediaAttachment?>(audio)
        val changed = audio.copy(url = audio.url + ".mp3?v=1&case=q")
        val playback = AudioPlayback { Fake() }
        setContent { WithAudioLifecycle { TackleTheme { item?.let { AudioControls(it, playback) } } } }
        onNodeWithContentDescription(play).performClick()
        onNodeWithContentDescription(pause).assertExists()
        runOnIdle { item = changed }
        onNodeWithContentDescription(play).performClick()
        runOnIdle { item = null }
        onNodeWithContentDescription(stop).assertDoesNotExist()
        runOnIdle { assertEquals(listOf(audio.url, "play", "release", changed.url, "play", "release"), calls) }
    }

    @Test
    fun seekNeedsKnownDurationAndRetryStartsFresh() = runComposeUiTest {
        lateinit var driver: Fake
        val playback = AudioPlayback { Fake().also { driver = it } }
        setContent { WithAudioLifecycle { TackleTheme { AudioControls(audio, playback) } } }
        onNodeWithContentDescription(play).performClick()
        onNodeWithContentDescription(seek).assertDoesNotExist()
        runOnIdle { driver.events.timeline(1, 0, positionMs, durationMs, true) }
        onNodeWithContentDescription(seek).assertExists()
        onNodeWithContentDescription(pause).performClick()
        onNodeWithContentDescription(play).performClick()
        runOnIdle { driver.events.failed() }
        onNodeWithContentDescription(retry).performClick()
        onNodeWithContentDescription(seek).assertDoesNotExist()
        onNodeWithContentDescription(stop).performClick()
        onNodeWithContentDescription(play).assertExists()
        runOnIdle { assertEquals(listOf(audio.url, "play", "pause", "play", "release", audio.url, "play", "release"), calls) }
    }

    @Test
    fun compactTransportDoesNotStartUntilPlayAndSeeksWhilePaused() = runSkikoComposeUiTest(
        size = Size(320f, 500f), density = Density(1f),
    ) {
        lateinit var driver: Fake
        var created = 0
        val playback = AudioPlayback {
            Fake().also {
                created++
                driver = it
            }
        }
        setContent {
            WithAudioLifecycle {
                TackleTheme { AudioControls(audio, playback, Modifier.testTag("panel")) }
            }
        }
        onNodeWithTag("panel").assertHeightIsEqualTo(56.dp)
        onNodeWithContentDescription(seek).assertDoesNotExist()
        runOnIdle { assertEquals(0, created) }
        onNodeWithContentDescription(play).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .requestFocus().performKeyInput { pressKey(Key.Enter) }
        runOnIdle { driver.events.timeline(1, 0, 3_000, 12_000.0, true) }
        onNodeWithText("0:03 / 0:12").assertIsDisplayed()
        onNodeWithTag("panel").assertHeightIsEqualTo(56.dp)
        onNodeWithContentDescription(pause).performClick()
        onNodeWithContentDescription(seek).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        runOnIdle {
            assertEquals(listOf(audio.url, "play", "pause", "seek 6000"), calls)
            driver.events.timeline(3, 0, 6_000, 12_000.0, true)
        }
        onNodeWithText("0:06 / 0:12").assertIsDisplayed()
        onNodeWithContentDescription(play).performClick()
        runOnIdle {
            assertEquals(1, created)
            driver.events.ended(4)
        }
        onNodeWithContentDescription(play).assertExists()
        onNodeWithContentDescription(seek).assertDoesNotExist()
        runOnIdle { assertEquals("release", calls.last()) }
    }

    @Test
    fun largeTextWrapsLongClockAndUnknownDurationRemovesSeek() = runSkikoComposeUiTest(
        size = Size(320f, 500f), density = Density(1f, 1.6f),
    ) {
        lateinit var driver: Fake
        val playback = AudioPlayback { Fake().also { driver = it } }
        setContent {
            WithAudioLifecycle {
                TackleTheme { AudioControls(audio, playback, Modifier.testTag("panel")) }
            }
        }
        onNodeWithContentDescription(play).performClick()
        runOnIdle { driver.events.timeline(1, 0, 360_000_000, 3_600_001_000.0, true) }
        onNodeWithText("100:00:00 / 1000:00:01").assertIsDisplayed()
        onNodeWithTag("panel").assertHeightIsAtLeast(64.dp)
        onNodeWithContentDescription(seek).assertWidthIsAtLeast(48.dp)
        runOnIdle { driver.events.timeline(1, 1, 1_000, Double.POSITIVE_INFINITY, true) }
        onNodeWithText("0:01 / --").assertIsDisplayed()
        onNodeWithContentDescription(seek).assertDoesNotExist()
        runOnIdle { driver.events.failed() }
        onNodeWithContentDescription(retry).assertIsDisplayed().performClick()
        onNodeWithContentDescription(stop).performClick()
        runOnIdle { assertEquals(listOf(audio.url, "play", "release", audio.url, "play", "release"), calls) }
    }

    @Test
    fun secondRowReleasesFirstBeforePreparing() = runComposeUiTest {
        val playback = AudioPlayback { Fake() }
        val other = audio.copy(id = "second", url = audio.url + "?hint=audio")
        setContent {
            WithAudioLifecycle {
                TackleTheme {
                    Column {
                        AudioControls(audio, playback)
                        AudioControls(other, playback)
                    }
                }
            }
        }
        runOnIdle { assertEquals(emptyList(), calls) }
        onAllNodesWithContentDescription(play)[0].performClick()
        onNodeWithContentDescription(play).performClick()
        onNodeWithContentDescription(pause).performClick()
        runOnIdle { assertEquals(listOf(audio.url, "play", "release", other.url, "play", "pause"), calls) }
    }

    @Test
    fun heldPlayAndRetryCannotTakeOwnershipAfterPermissionChanges() = runComposeUiTest {
        var allowed = true
        lateinit var driver: Fake
        val playback = AudioPlayback { Fake().also { driver = it } }
        val other = checkNotNull(playback.bind(audio.copy(id = "other", url = audio.url + "?other")))
        setContent {
            WithAudioLifecycle {
                CompositionLocalProvider(LocalAudioPermission provides { allowed }) {
                    TackleTheme { AudioControls(audio, playback) }
                }
            }
        }
        val start = checkNotNull(onNodeWithContentDescription(play).fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnIdle {
            other.play()
            allowed = false
            start()
            assertEquals(listOf(audio.url + "?other", "play"), calls)
            allowed = true
            start()
            assertEquals("play", calls.last())
            driver.events.failed()
        }
        val again = checkNotNull(onNodeWithContentDescription(retry).fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnIdle {
            other.play()
            val before = calls.toList()
            allowed = false
            again()
            assertEquals(before, calls)
            assertEquals(AudioPhase.Playing, other.reading.phase)
            allowed = true
            again()
            assertEquals(listOf("release", audio.url, "play"), calls.takeLast(3))
        }
    }

    @Test
    fun delayedSeekKeepsKeyboardFocusAndRejectsDuplicateCommands() = runComposeUiTest {
        lateinit var driver: Fake
        val playback = AudioPlayback { Fake().also { driver = it } }
        setContent { WithAudioLifecycle { TackleTheme { AudioControls(audio, playback) } } }
        onNodeWithContentDescription(play).performClick()
        runOnIdle { driver.events.timeline(1, 0, 3000, durationMs, true) }
        val bar = onNodeWithContentDescription(seek)
        bar.requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
        bar.assertIsFocused().performKeyInput { pressKey(Key.DirectionRight) }
        runOnIdle {
            assertEquals(1, calls.count { it.startsWith("seek ") })
            driver.events.timeline(2, 0, 4200, durationMs, true)
        }
        bar.assertIsFocused()
    }

    private inner class Fake : AudioDriver {
        lateinit var events: AudioDriver.Events

        override fun prepare(url: String, events: AudioDriver.Events) {
            calls.add(url)
            this.events = events
            events.ready()
        }

        override fun play(command: Long) {
            calls.add("play")
            events.playing(command)
        }

        override fun pause(command: Long) {
            calls.add("pause")
            events.paused(command)
        }

        override fun seek(milliseconds: Long, command: Long) {
            calls.add("seek $milliseconds")
        }

        override fun release(): Boolean {
            calls.add("release")
            events.failed()
            return true
        }
    }
}
