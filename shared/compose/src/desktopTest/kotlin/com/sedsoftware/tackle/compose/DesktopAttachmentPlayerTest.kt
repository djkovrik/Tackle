package com.sedsoftware.tackle.compose

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.media.DesktopAttachmentPlayer
import com.sedsoftware.tackle.compose.ui.media.DesktopMediaRuntime
import com.sedsoftware.tackle.compose.ui.media.WithAudioLifecycle
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_unavailable
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DesktopAttachmentPlayerTest {
    private val play = runBlocking { getString(Res.string.media_play) }
    private val unavailable = runBlocking { getString(Res.string.media_unavailable) }

    @Test
    fun audioWaitsForPlayAndResetsWhenTheRowIsReused() = runComposeUiTest {
        val starts = AtomicInteger()
        val runtime = DesktopMediaRuntime {
            starts.incrementAndGet()
            error("No toolkit found")
        }
        val audio = mutableStateOf(attachment(MediaAttachmentType.AUDIO, "https://example.org/first.mp3"))
        setContent { WithAudioLifecycle { TackleTheme { DesktopAttachmentPlayer(audio.value, runtime) } } }

        onNodeWithContentDescription(play).assertIsDisplayed()
        assertEquals(0, starts.get())
        onNodeWithContentDescription(play).performClick()
        awaitFallback()
        assertEquals(1, starts.get())

        runOnIdle { audio.value = audio.value.copy(url = "https://example.org/second.mp3") }
        onNodeWithText(unavailable).assertDoesNotExist()
        onNodeWithContentDescription(play).assertIsDisplayed().performClick()
        awaitFallback()
        assertEquals(1, starts.get())
    }

    @Test
    fun reopeningVideoAfterNativeLibraryFailureKeepsFallbackAvailable() = runComposeUiTest {
        val starts = AtomicInteger()
        val runtime = DesktopMediaRuntime {
            starts.incrementAndGet()
            throw UnsatisfiedLinkError("Missing media library")
        }
        val video = mutableStateOf<MediaAttachment?>(attachment(MediaAttachmentType.VIDEO, "https://example.org/video.mp4"))
        setContent { WithAudioLifecycle { TackleTheme { video.value?.let { DesktopAttachmentPlayer(it, runtime) } } } }

        awaitFallback()
        runOnIdle { video.value = null }
        onNodeWithText(unavailable).assertDoesNotExist()
        runOnIdle { video.value = attachment(MediaAttachmentType.GIFV, "https://example.org/loop.mp4") }
        awaitFallback()
        assertEquals(1, starts.get())
    }

    @Test
    fun localFileUrlIsRejectedBeforeRuntimeStartup() = runComposeUiTest {
        val starts = AtomicInteger()
        val runtime = DesktopMediaRuntime {
            starts.incrementAndGet()
            error("Unexpected runtime startup")
        }
        val video = attachment(MediaAttachmentType.VIDEO, "file://localhost/video.mp4")
        setContent { WithAudioLifecycle { TackleTheme { DesktopAttachmentPlayer(video, runtime) } } }
        awaitFallback()
        assertEquals(0, starts.get())
    }

    @Test
    fun successfulRuntimeStartupIsSharedAcrossPlayers() {
        var starts = 0
        val runtime = DesktopMediaRuntime { starts++ }
        assertTrue(runtime.available)
        assertTrue(runtime.available)
        assertEquals(1, starts)
    }

    private fun attachment(type: MediaAttachmentType, url: String) =
        MediaAttachment("id", type, url, "", "", "", "", null)

    private fun ComposeUiTest.awaitFallback() {
        waitUntil(timeoutMillis = FALLBACK_TIMEOUT_MS) { onAllNodesWithText(unavailable).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(unavailable).assertIsDisplayed()
    }

    private companion object {
        const val FALLBACK_TIMEOUT_MS = 5_000L
    }
}
