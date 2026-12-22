@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.EditorAttachmentsContent
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job

@OptIn(ExperimentalTestApi::class)
class EditorAttachmentsContentTest {
    @Test
    fun portraitPairKeepsBothActionsForEachPhotoAtLargeScale() {
        val previous = Locale.getDefault()
        try {
            for (locale in listOf(Locale.ENGLISH, Locale.forLanguageTag("ru"))) {
                Locale.setDefault(locale)
                for (width in listOf(320, 402, 411)) {
                    checkPair(width)
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun checkPair(width: Int) = runSkikoComposeUiTest(size = Size(width.toFloat(), 640f), density = Density(1f, 1.6f)) {
        val files = mutableStateOf(model(ready("one"), ready("two")))
        val details = mutableStateOf(false)
        val actions = mutableListOf<String>()
        setContent {
            TackleTheme {
                MulberryTheme {
                    EditorAttachmentsContent(
                        files.value,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        detailsVisible = details.value,
                        onEdit = {
                            actions.add("edit ${it.id}")
                            details.value = true
                        },
                        onDelete = { id ->
                            actions.add("remove $id")
                            files.value = files.value.copy(attachments = files.value.attachments.filterNot { it.id == id })
                        },
                    )
                }
            }
        }
        val bounds = listOf("one", "two").map { id ->
            val remove = onNodeWithTag("attachment:remove:$id")
            val alt = onNodeWithTag("attachment:alt:$id")
            for (button in listOf(remove, alt)) {
                button.assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                val box = button.getUnclippedBoundsInRoot()
                assertTrue(box.left >= 16.dp && box.right <= (width - 16).dp)
            }
            assertTrue(remove.getUnclippedBoundsInRoot().bottom <= alt.getUnclippedBoundsInRoot().top)
            alt.requestFocus().performKeyInput { pressKey(Key.Enter) }
            runOnIdle { assertTrue(details.value) }
            runOnIdle { details.value = false }
            alt.assertIsFocused()
            remove.getUnclippedBoundsInRoot()
        }
        assertEquals(bounds.first().top, bounds.last().top)
        assertTrue(bounds.first().right < bounds.last().left)
        onNodeWithTag("attachment:remove:one").performClick()
        onNodeWithTag("attachment:remove:two").assertIsFocused().performClick()
        runOnIdle { assertEquals(listOf("edit server-one", "edit server-two", "remove one", "remove two"), actions) }
    }

    private fun ready(id: String) = image(id) { png(Color.Red) }.copy(
        status = AttachedFile.Status.LOADED,
        serverCopy = MediaAttachment("server-$id", MediaAttachmentType.IMAGE, "", "", "", "Description $id", "", null),
    )

    @Test
    fun audioAndVideoShowFileTypeAndStatusBesideIndependentActions() = withEditor {
        val files = mutableStateOf(model())
        setContent {
            TackleTheme {
                MulberryTheme {
                    EditorAttachmentsContent(files.value, Modifier.width(288.dp))
                }
            }
        }
        for (type in listOf(MediaAttachmentType.AUDIO, MediaAttachmentType.VIDEO)) {
            val id = type.name.lowercase()
            val source = ready(id)
            val file = source.copy(
                file = source.file.copy(name = "recording-$id", mimeType = "$id/mp4"),
                serverCopy = source.serverCopy?.copy(type = type),
            )
            runOnIdle { files.value = model(file) }
            onNodeWithText("recording-$id").assertIsDisplayed()
            onNodeWithText("$id · Ready", ignoreCase = true).assertIsDisplayed()
            onNodeWithTag("attachment:alt:$id").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            onNodeWithTag("attachment:remove:$id").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            runOnIdle { files.value = model(file.copy(status = AttachedFile.Status.ERROR, serverCopy = null)) }
            onNodeWithText("$id · Upload error", ignoreCase = true).assertIsDisplayed()
            onNodeWithTag("attachment:retry:$id").assertIsDisplayed().assertWidthIsAtLeast(48.dp)
        }
    }

    @Test
    fun unreadableImageKeepsRetryAndDeleteAvailable() = withEditor {
        val finished = CompletableDeferred<Unit>()
        val attachment = image("broken") {
            currentCoroutineContext().job.invokeOnCompletion { finished.complete(Unit) }
            throw IOException("File no longer available")
        }.copy(status = AttachedFile.Status.ERROR)
        val actions = mutableListOf<String>()
        setContent {
            TackleTheme {
                EditorAttachmentsContent(
                    model = model(attachment),
                    onRetry = { actions.add("retry $it") },
                    onDelete = { actions.add("delete $it") },
                )
            }
        }
        waitUntil(timeoutMillis = 5_000) { finished.isCompleted }
        onNodeWithContentDescription("Retry upload of attachment 1, broken.png").performClick()
        onNodeWithContentDescription("Remove attachment 1, broken.png").performClick()
        runOnIdle { assertEquals(listOf("retry broken", "delete broken"), actions) }
    }

    @Test
    fun deletingFirstImagePreservesSecondPreviewWithoutReadingItAgain() = withEditor {
        val reads = AtomicInteger()
        val first = image("first") { png(Color.Red) }
        val second = image("second") {
            reads.incrementAndGet()
            png(Color.Blue)
        }
        val files = mutableStateOf(model(first, second))
        setContent {
            TackleTheme {
                EditorAttachmentsContent(files.value, container, onDelete = { id ->
                    files.value = files.value.copy(attachments = files.value.attachments.filterNot { it.id == id })
                })
            }
        }
        waitUntil(timeoutMillis = 5_000) { previewPixel(1) == Color.Red && previewPixel(3) == Color.Blue }
        onNodeWithTag("attachment:remove:first").performClick()
        waitUntil(timeoutMillis = 5_000) { previewPixel(2) == Color.Blue }
        runOnIdle { assertEquals(1, reads.get()) }
    }

    @Test
    fun replacingImageCancelsPreviousRead() = withEditor {
        val started = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val files = mutableStateOf(model(image("same") {
            started.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                cancelled.complete(Unit)
            }
        }))
        setContent { TackleTheme { EditorAttachmentsContent(files.value, container) } }
        waitUntil(timeoutMillis = 5_000) { started.isCompleted }
        runOnIdle { files.value = model(image("same") { png(Color.Red) }) }
        waitUntil(timeoutMillis = 5_000) { cancelled.isCompleted && previewPixel(2) == Color.Red }
    }

    @Test
    fun emptyImageUnderSameIdRestoresPlaceholder() = checkReplacement(byteArrayOf())

    @Test
    fun invalidImageUnderSameIdRestoresPlaceholder() = checkReplacement(byteArrayOf(1, 2, 3))

    private fun checkReplacement(replacement: ByteArray) = withEditor {
        val bytes = CompletableDeferred<ByteArray>()
        val files = mutableStateOf(model(image("same") { bytes.await() }))
        setContent { TackleTheme { EditorAttachmentsContent(files.value, container) } }
        val placeholder = previewPixel(2)
        bytes.complete(png(Color.Blue))
        waitUntil(timeoutMillis = 5_000) { previewPixel(2) == Color.Blue }
        val finished = CompletableDeferred<Unit>()
        runOnIdle {
            files.value = model(image("same") {
                currentCoroutineContext().job.invokeOnCompletion { finished.complete(Unit) }
                replacement
            })
        }
        waitUntil(timeoutMillis = 5_000) { finished.isCompleted }
        waitForIdle()
        assertEquals(placeholder, previewPixel(2))
    }

    private val container = Modifier.width(480.dp).testTag("attachments")

    private fun ComposeUiTest.previewPixel(quarter: Int): Color {
        val pixels = onNodeWithTag("attachments").captureToImage().toPixelMap()
        return pixels[pixels.width * quarter / 4, pixels.height / 3]
    }

    private fun model(vararg files: AttachedFile) = EditorAttachmentsComponent.Model(files.toList(), true, true)

    private fun image(id: String, read: suspend () -> ByteArray) = AttachedFile(
        id, PlatformFileWrapper("$id.png", "png", id, "image/png", 100L, "100 B", read), AttachedFile.Status.PENDING,
    )

    private fun png(color: Color): ByteArray {
        val image = BufferedImage(480, 240, BufferedImage.TYPE_INT_RGB)
        val graphics = image.createGraphics()
        graphics.color = java.awt.Color(color.toArgb())
        graphics.fillRect(0, 0, image.width, image.height)
        graphics.dispose()
        return ByteArrayOutputStream().apply { ImageIO.write(image, "png", this) }.toByteArray()
    }

    private fun withEditor(block: ComposeUiTest.() -> Unit) {
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            runComposeUiTest { block() }
        } finally {
            Locale.setDefault(locale)
        }
    }
}
