@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.sedsoftware.tackle.compose.ui.media.VideoViewerContent
import kotlinx.coroutines.CompletableDeferred
import io.github.vinceglb.filekit.PlatformFile
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.media.LocalVideoSurface
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import com.sedsoftware.tackle.compose.ui.media.VideoDriver
import com.sedsoftware.tackle.compose.ui.media.VideoPlayback
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.root.RootComponent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VideoViewerNavigationTest : NavigationTestSession() {
    private val longCaption = "Second ferry ".repeat(550).trimEnd()
    private val clip = MediaAttachment("v", MediaAttachmentType.VIDEO, "https://example.invalid/item?q=1", "", "", "Ferry", "", null)
    private val loop = clip.copy(id = "g", type = MediaAttachmentType.GIFV, description = "", url = "https://example.invalid/loop.mp4")
    private val post = StatusPreviewStubs.status.copy(
        id = "42", mediaAttachments = listOf(clip), content = "Walk", contentAsPlainText = "Walk",
    )
    private val opened = mutableListOf<VideoPlayback>()
    private val released = mutableListOf<VideoPlayback>()
    private val commands = mutableListOf<String>()
    private val driver = object : VideoDriver {
        override fun play() { commands.add("play") }
        override fun pause() { commands.add("pause") }
        override fun mute(muted: Boolean) { commands.add("mute $muted") }
        override fun seek(ms: Long) { commands.add("seek $ms") }
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getMarker(timeline: MarkerTimeline): Marker? = null
        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) = Marker(lastReadId, 1)
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?) =
            StatusPage(
                listOf(
                    post,
                    post.copy(id = "41", mediaAttachments = listOf(loop)),
                    post.copy(id = "40", mediaAttachments = listOf(clip.copy(description = longCaption))),
                    post.copy(id = "39", mediaAttachments = listOf(loop.copy(type = MediaAttachmentType.GIF, description = "Spinner"))),
                ), null,
            )
    }

    @Test
    fun homePostOpensOwnSessionAndRestoresBothInvokers() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            runSkikoComposeUiTest(size = Size(412f, 1720f), density = Density(1f)) {
                val lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle, version = 7).also { lifecycle.resume() } }
                val owner = TestAudioLifecycle()
                val settings = FileKitDialogSettings.createDefault()
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalLifecycleOwner provides owner,
                            LocalInspectionMode provides true,
                            LocalFileKitDialogSettings provides settings,
                            LocalVideoSurface provides { session ->
                                DisposableEffect(session) {
                                    opened.add(session)
                                    session.ready(driver)
                                    session.report(15000.0, 30000.0, true)
                                    onDispose { released.add(session) }
                                }
                            },
                        ) { TackleTheme { RootContent(root) } }
                    }
                    exerciseViewer(root, owner)
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun pickerCancelsPendingFrameTapEvenIfNoFileIsChosen() {
        val previous = Locale.getDefault()
        val pending = CompletableDeferred<PlatformFile?>()
        var dialogs = 0
        try {
            Locale.setDefault(Locale.ENGLISH)
            runSkikoComposeUiTest(size = Size(412f, 920f), density = Density(1f)) {
                val lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle, version = 7).also { lifecycle.resume() } }
                val owner = TestAudioLifecycle()
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalLifecycleOwner provides owner,
                            LocalInspectionMode provides true,
                            LocalVideoSurface provides { session ->
                                DisposableEffect(session) {
                                    opened.add(session)
                                    session.ready(driver)
                                    onDispose { released.add(session) }
                                }
                            },
                        ) {
                            val stack by root.childStack.subscribeAsState()
                            TackleTheme {
                                val child = stack.active.instance
                                if (child is RootComponent.Child.ViewVideo) {
                                    VideoViewerContent(child.component, chooseFile = { _, _ ->
                                        dialogs++
                                        pending.await()
                                    })
                                } else RootContent(root)
                            }
                        }
                    }
                    onNodeWithContentDescription("Play video · Ferry").performClick()
                    onNodeWithContentDescription("Hide controls").performTouchInput {
                        click(androidx.compose.ui.geometry.Offset(width * .85f, center.y))
                    }
                    onNodeWithContentDescription("Download attachment").performClick()
                    runOnIdle { assertEquals(1, dialogs) }
                    mainClock.advanceTimeBy(600)
                    runOnIdle {
                        assertTrue(opened.single().state.visible)
                        pending.complete(null)
                    }
                    onNodeWithContentDescription("Close viewer").assertExists()
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun ComposeUiTest.exerciseViewer(root: RootComponent, owner: TestAudioLifecycle) {
        val origin = onNodeWithContentDescription("Play video · Ferry")
        origin.assertExists()
        runOnIdle { assertTrue(opened.isEmpty()) }
        origin.requestFocus().performKeyInput { pressKey(Key.Enter) }
        val close = onNodeWithContentDescription("Close viewer")
        val alt = onNodeWithContentDescription("ALT · Read description")
        val pause = onNodeWithContentDescription("Pause")
        val play = onNodeWithContentDescription("Play")
        val frame = onNodeWithContentDescription("Hide controls")
        val unmute = onNodeWithContentDescription("Unmute")
        close.assertExists()
        runOnIdle {
            val viewer = root.childStack.value.active.instance as RootComponent.Child.ViewVideo
            assertEquals(clip, viewer.component.model.value.attachments.single())
            assertEquals(listOf("mute true", "play"), commands)
        }
        onNodeWithContentDescription("Download attachment").assertExists()
        unmute.performClick()
        pause.performClick()
        frame.requestFocus().performKeyInput { pressKey(Key.DirectionLeft) }
        runOnIdle { opened.single().report(5000.0, 30000.0, true) }
        frame.performKeyInput { pressKey(Key.Spacebar) }
        onNodeWithContentDescription("Mute").assertExists()
        runOnIdle {
            assertEquals(listOf("pause", "seek 5000", "play"), commands.takeLast(3))
            owner.lifecycle.currentState = Lifecycle.State.CREATED
        }
        runOnIdle { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        play.assertExists()
        alt.requestFocus().performClick()
        onNodeWithText("Ferry").assertExists()
        onNodeWithText("Video description").assertExists()
        onNodeWithContentDescription("Photo 1").assertDoesNotExist()
        onNodeWithTag("AlternateClose").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        alt.assertIsFocused().performClick()
        onNodeWithText("Ferry").assertExists()
        runOnIdle { root.onBack() }
        alt.assertIsFocused()
        play.assertExists()
        close.requestFocus().performKeyInput { pressKey(Key.Escape) }
        origin.assertIsFocused()
        runOnIdle {
            assertTrue(opened.single().closed)
            assertEquals(opened, released)
        }
        origin.performClick()
        unmute.assertExists()
        runOnIdle {
            opened.first().fail()
            opened.first().togglePlay()
            assertEquals(listOf("mute true", "play"), commands.takeLast(2))
        }
        frame.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .85f, center.y)) }
        mainClock.advanceTimeBy(500L)
        close.assertDoesNotExist()
        onNodeWithContentDescription("Show controls").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * .85f, center.y)) }
        mainClock.advanceTimeBy(500L)
        close.performClick()
        origin.assertIsFocused()
        val gif = onNodeWithContentDescription("Open GIF")
        gif.performClick()
        onNodeWithText("GIF").assertExists()
        alt.assertDoesNotExist()
        unmute.assertDoesNotExist()
        runOnIdle {
            opened.last().ended(30000.0, 30000.0)
            assertEquals(listOf("seek 0", "play"), commands.takeLast(2))
            root.onBack()
        }
        gif.assertIsFocused()
        checkPlayingDescription()
        val image = onNodeWithContentDescription("Open GIF · Spinner")
        image.performScrollTo().requestFocus().performKeyInput { pressKey(Key.Enter) }
        close.performClick()
        image.assertIsFocused()
        runOnIdle {
            assertEquals(listOf(clip, clip, loop, clip.copy(description = longCaption)), opened.map { it.item })
            assertEquals(opened, released)
            assertTrue(opened.all { it.closed })
        }
    }

    private fun ComposeUiTest.checkPlayingDescription() {
        val pause = onNodeWithContentDescription("Pause")
        val alt = onNodeWithContentDescription("ALT · Read description")
        val duplicate = onNodeWithContentDescription("Play video · $longCaption")
        duplicate.performScrollTo().requestFocus()
        val offset = duplicate.getUnclippedBoundsInRoot().top
        duplicate.performKeyInput { pressKey(Key.Enter) }
        pause.assertExists()
        val before = runOnIdle { commands.toList() }
        alt.performClick()
        val text = onNodeWithText(longCaption)
        val start = text.getUnclippedBoundsInRoot().top
        val header = onNodeWithTag("AlternateClose").assertIsFocused()
        header.performKeyInput { pressKey(Key.PageDown) }
        assertTrue(text.getUnclippedBoundsInRoot().top < start)
        header.performKeyInput { pressKey(Key.Escape) }
        pause.assertExists()
        onNodeWithContentDescription("Download attachment").assertExists()
        runOnIdle { assertEquals(before, commands) }
        alt.assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        duplicate.assertIsFocused()
        assertEquals(offset, duplicate.getUnclippedBoundsInRoot().top)
    }
}
