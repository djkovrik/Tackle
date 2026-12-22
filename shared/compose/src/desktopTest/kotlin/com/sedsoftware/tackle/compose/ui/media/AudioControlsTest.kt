package com.sedsoftware.tackle.compose.ui.media

import com.sedsoftware.tackle.compose.theme.TackleTheme
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.media_pause
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_seek
import tackle.shared.compose.generated.resources.media_stop
import kotlin.test.Test
import kotlin.test.assertEquals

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
