@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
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

class ImageViewerNavigationTest : NavigationTestSession() {
    private fun caption(n: Int) = when (n) {
        3 -> "Pier ".repeat(500).trimEnd()
        1, 5 -> "View $n"
        else -> " "
    }

    private val photos = (1..5).map {
        MediaAttachment(
            "photo-$it", MediaAttachmentType.IMAGE, "https://invalid.example/$it", "", "",
            caption(it), "", null,
        )
    }
    private val post = StatusPreviewStubs.status.copy(
        id = "42", mediaAttachments = photos, content = "Walk", contentAsPlainText = "Walk",
    )

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getMarker(timeline: MarkerTimeline): Marker? = null
        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) = Marker(lastReadId, 1)
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?) =
            StatusPage(listOf(post, post.copy(
                id = "41", mediaAttachments = listOf(photos.first().copy(
                    type = MediaAttachmentType.GIF, id = "gif", description = "Motion",
                )),
            )), null)
    }

    @Test
    fun swipeAndArrowsReadOnlyCurrentPhotoAndRestoreBothInvokers() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            for (dark in listOf(false, true)) {
                runSkikoComposeUiTest(size = Size(412f, 920f), density = Density(1f)) {
                    val lifecycle = LifecycleRegistry()
                    val root = runOnUiThread { createHomeRoot(lifecycle, version = 7).also { lifecycle.resume() } }
                    val settings = FileKitDialogSettings.createDefault()
                    try {
                        setContent {
                            CompositionLocalProvider(
                                LocalLifecycleOwner provides remember { TestAudioLifecycle() },
                                LocalInspectionMode provides true,
                                LocalFileKitDialogSettings provides settings,
                            ) { TackleTheme(systemIsDark = dark) { RootContent(root) } }
                        }
                        exerciseGallery(root)
                    } finally {
                        runOnUiThread { lifecycle.destroy() }
                    }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun ComposeUiTest.exerciseGallery(root: RootComponent) {
        val origin = onNodeWithContentDescription("Photo 1 of 5. View 1")
        origin.requestFocus()
        val offset = origin.getUnclippedBoundsInRoot().top
        origin.performClick()
        val close = onNodeWithContentDescription("Close viewer")
        val alt = onNodeWithContentDescription("ALT · Open photo description")
        onNodeWithText("1 of 5").assertExists()
        origin.performTouchInput { click() }
        close.assertDoesNotExist()
        alt.assertDoesNotExist()
        onNodeWithText("1 of 5").assertDoesNotExist()
        onNodeWithContentDescription("Download photo").assertDoesNotExist()
        origin.performTouchInput { click() }
        close.assertExists()
        for (number in 1..5) {
            onNodeWithText("$number of 5").assertExists()
            val caption = caption(number).takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            val frame = onNodeWithContentDescription("Photo $number of 5.$caption")
            frame.assertExists()
            if (caption.isEmpty()) {
                alt.assertDoesNotExist()
            } else {
                alt.requestFocus().performClick()
                val body = onNodeWithText(caption(number)).assertExists()
                onNodeWithText("Photo description").assertExists()
                onNodeWithContentDescription("Photo $number").assertDoesNotExist()
                runOnIdle {
                    val sheet = requireNotNull(root.alternateTextDialog.value.child).instance
                    assertEquals(caption(number), sheet.model.value.alternateText.descriptions.single().text)
                }
                val header = onNodeWithTag("AlternateClose").assertIsFocused()
                val start = body.getUnclippedBoundsInRoot().top
                if (number == 3) {
                    header.performKeyInput { pressKey(Key.PageDown) }
                    assertTrue(body.getUnclippedBoundsInRoot().top < start)
                } else {
                    assertTrue(start >= header.getUnclippedBoundsInRoot().bottom)
                }
                header.performKeyInput { pressKey(Key.Escape) }
                onNodeWithText("$number of 5").assertExists()
                alt.assertIsFocused()
            }
            if (number < 5) frame.performTouchInput { swipeLeft() }
        }
        close.requestFocus().performKeyInput { pressKey(Key.DirectionLeft) }
        onNodeWithText("4 of 5").assertExists()
        alt.assertDoesNotExist()
        close.performKeyInput { pressKey(Key.DirectionRight) }
        onNodeWithText("5 of 5").assertExists()
        runOnIdle {
            val viewer = root.childStack.value.active.instance as RootComponent.Child.ViewImage
            assertTrue(viewer.component.model.value.downloadInProgress.none { it })
        }
        alt.performClick()
        onNodeWithTag("AlternateClose").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        onNodeWithText("5 of 5").assertExists()
        alt.assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        close.assertDoesNotExist()
        origin.assertIsFocused()
        assertEquals(offset, origin.getUnclippedBoundsInRoot().top)
        val gif = onNodeWithContentDescription("Open GIF · Motion")
        gif.requestFocus().performKeyInput { pressKey(Key.Enter) }
        close.assertExists()
        onNodeWithText("1 of 1").assertDoesNotExist()
        close.requestFocus().performKeyInput { pressKey(Key.Escape) }
        gif.assertIsFocused()
    }
}
