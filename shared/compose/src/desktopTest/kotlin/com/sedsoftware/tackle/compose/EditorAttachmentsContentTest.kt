@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.EditorAttachmentsContent
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class EditorAttachmentsContentTest {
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
        onNodeWithContentDescription("Retry").performClick()
        onNodeWithContentDescription("Delete").performClick()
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
        onAllNodesWithContentDescription("Delete")[0].performClick()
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
