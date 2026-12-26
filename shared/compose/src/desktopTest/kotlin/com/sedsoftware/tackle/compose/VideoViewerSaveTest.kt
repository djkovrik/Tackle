@file:Suppress("MagicNumber")

@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runSkikoComposeUiTest
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.media.VideoViewerContent
import com.sedsoftware.tackle.compose.ui.media.saveVideo
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentDefault
import io.github.vinceglb.filekit.PlatformFile
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_content_description_download
import tackle.shared.compose.generated.resources.status_content_downloaded

class VideoViewerSaveTest {
    private val video = MediaAttachment("v", MediaAttachmentType.VIDEO, "https://example.invalid/a.mp4?q=1#p", "", "", "", "", null)
    private val loop = video.copy(type = MediaAttachmentType.GIFV, url = "https://example.invalid/b")
    private val requests = mutableListOf<String>()
    private val errors = mutableListOf<ComponentOutput>()
    private val destination = CompletableDeferred<PlatformFile>()
    private val finish = CompletableDeferred<Unit>()
    private val bytes = byteArrayOf(1, 2, 3)
    private val api = object : ViewMediaComponentGateways.Api {
        override suspend fun downloadFile(url: String, write: suspend (Flow<ByteArray>) -> Unit): Flow<Float> = flow {
            requests.add(url)
            emit(0.4f)
            if (url == video.url) finish.await()
            write(flowOf(bytes))
            emit(1f)
        }
    }
    private val dispatchers = object : TackleDispatchers {
        override val main = Dispatchers.Unconfined
        override val io = Dispatchers.Unconfined
        override val unconfined = Dispatchers.Unconfined
    }

    @Test
    fun pickerFailureCancelAndSlowSaveDoNotRetargetTheDownload() = runBlocking {
        val lifecycle = LifecycleRegistry()
        val viewer = ViewMediaComponentDefault(
            DefaultComponentContext(lifecycle), DefaultStoreFactory(), api, listOf(video, loop), 0, {}, dispatchers, errors::add,
        )
        lifecycle.resume()
        val first = File.createTempFile("clip", ".mp4")
        val second = File.createTempFile("loop", ".bin")
        val download = getString(Res.string.status_content_description_download)
        val saved = getString(Res.string.status_content_downloaded)
        var attempts = 0
        try {
            runSkikoComposeUiTest {
                setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        TackleTheme {
                            VideoViewerContent(viewer, chooseFile = { name, extension ->
                                assertEquals("a" to "mp4", name to extension)
                                when (++attempts) {
                                    1 -> throw java.io.IOException("Picker failed")
                                    2 -> null
                                    else -> destination.await()
                                }
                            })
                        }
                    }
                }
                val save = onNodeWithContentDescription(download)
                save.performClick()
                save.performClick()
                save.performClick()
                save.assertIsNotEnabled()
                runOnIdle {
                    assertTrue(errors.single() is ComponentOutput.Common.ErrorCaught)
                    assertTrue(requests.isEmpty())
                    viewer.onSelectNewItem(1)
                    destination.complete(PlatformFile(first.absolutePath))
                }
                waitUntil { requests.isNotEmpty() }
                runOnIdle {
                    assertEquals(listOf(video.url), requests)
                    assertEquals(listOf(0.4f, 0f), viewer.model.value.downloadProgress)
                    viewer.onSelectNewItem(0)
                }
                onNodeWithText("40%").assertExists()
                runOnIdle { finish.complete(Unit) }
                onNodeWithContentDescription(saved).assertIsNotEnabled()
            }
            assertTrue(bytes.contentEquals(first.readBytes()))
            viewer.onSelectNewItem(1)
            try {
                viewer.saveVideo(loop) { _, _ -> throw CancellationException("Picker closed") }
                error("Cancellation was swallowed")
            } catch (_: CancellationException) {
                assertEquals(1, errors.size)
            }
            viewer.saveVideo(loop) { name, extension ->
                assertEquals("b" to "bin", name to extension)
                PlatformFile(second.absolutePath)
            }
            assertTrue(bytes.contentEquals(second.readBytes()))
            assertEquals(listOf(video.url, loop.url), requests)
            assertEquals(listOf(true, true), viewer.model.value.downloadCompleted)
        } finally {
            lifecycle.destroy()
            first.delete()
            second.delete()
        }
    }
}
