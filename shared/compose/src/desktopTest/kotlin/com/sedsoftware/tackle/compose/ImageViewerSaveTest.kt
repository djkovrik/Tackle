@file:Suppress("MagicNumber")

@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.test.swipeLeft
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.media.ImageViewerContent
import com.sedsoftware.tackle.domain.ComponentOutput

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.ui.media.savePhoto
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentDefault
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.photo_download
import tackle.shared.compose.generated.resources.status_photo_position
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageViewerSaveTest {
    private val images = listOf("first.jpg?size=full", "second.png#preview", "third.png").map {
        MediaAttachment(it, MediaAttachmentType.IMAGE, "https://example.invalid/$it", "", "", "", "", null)
    }

    private fun imageBytes(format: String, rgb: Int): ByteArray {
        val image = java.awt.image.BufferedImage(3, 2, java.awt.image.BufferedImage.TYPE_INT_RGB)
        image.setRGB(1, 1, rgb)
        val output = java.io.ByteArrayOutputStream()
        check(javax.imageio.ImageIO.write(image, format, output))
        return output.toByteArray()
    }

    @Test
    fun suspendedPickerPinsFilenameBytesAndProgressWhileSelectionChanges() = runBlocking {
        val download = getString(Res.string.photo_download)
        val position = getString(Res.string.status_photo_position, 1, images.size)
        val files = mapOf(images[0].url to imageBytes("jpg", 0xff0000), images[1].url to imageBytes("png", 0x00ff00))
        val lifecycle = LifecycleRegistry()
        val requests = mutableListOf<String>()
        val finishFirst = CompletableDeferred<Unit>()
        val api = object : ViewMediaComponentGateways.Api {
            override suspend fun downloadFile(url: String, write: suspend (Flow<ByteArray>) -> Unit): Flow<Float> = flow {
                requests.add(url)
                if (url == images.first().url) {
                    emit(0.4f)
                    finishFirst.await()
                }
                write(flowOf(files.getValue(url)))
                emit(1f)
            }
        }
        val dispatchers = object : TackleDispatchers {
            override val main = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
            override val unconfined = Dispatchers.Unconfined
        }
        val errors = mutableListOf<ComponentOutput>()
        val viewer = ViewMediaComponentDefault(
            DefaultComponentContext(lifecycle), DefaultStoreFactory(), api, images, 0, {}, dispatchers, errors::add,
        )
        lifecycle.resume()
        val first = File.createTempFile("viewer-first", ".jpg")
        val second = File.createTempFile("viewer-second", ".png")
        try {
            val destination = CompletableDeferred<PlatformFile>()
            runSkikoComposeUiTest {
                var fail = true
                setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        TackleTheme {
                            ImageViewerContent(viewer, chooseFile = { name, extension ->
                                if (fail) throw java.io.IOException("Picker failed")
                                assertEquals("first" to "jpg", name to extension)
                                destination.await()
                            })
                        }
                    }
                }
                val save = onNodeWithContentDescription(download)
                save.performClick()
                runOnIdle {
                    assertTrue(errors.single() is ComponentOutput.Common.ErrorCaught)
                    assertTrue(requests.isEmpty())
                    fail = false
                }
                save.performClick()
                val frame = onNodeWithContentDescription(position)
                frame.performClick()
                save.assertDoesNotExist()
                frame.performTouchInput { swipeLeft() }
                runOnIdle {
                    assertEquals(1, viewer.model.value.selectedIndex)
                    assertTrue(requests.isEmpty())
                    destination.complete(PlatformFile(first.absolutePath))
                }
                waitUntil { requests.isNotEmpty() }
            }
            assertEquals(listOf(images[0].url), requests)
            assertEquals(listOf(0.4f, 0f, 0f), viewer.model.value.downloadProgress)
            viewer.savePhoto(images[1]) { _, _ -> null }
            assertEquals(1, requests.size)
            viewer.savePhoto(images[1]) { name, extension ->
                assertEquals("second" to "png", name to extension)
                PlatformFile(second.absolutePath)
            }
            assertTrue(files.getValue(images[1].url).contentEquals(second.readBytes()))
            assertEquals(listOf(false, true, false), viewer.model.value.downloadCompleted)
            finishFirst.complete(Unit)
            assertTrue(files.getValue(images[0].url).contentEquals(first.readBytes()))
            assertEquals(listOf(true, true, false), viewer.model.value.downloadCompleted)
            viewer.onSelectNewItem(2)
            viewer.savePhoto(images[2]) { _, _ ->
                viewer.onBack()
                PlatformFile(first.absolutePath)
            }
            assertEquals(images.take(2).map { it.url }, requests)
        } finally {
            lifecycle.destroy()
            first.delete()
            second.delete()
        }
    }
}
