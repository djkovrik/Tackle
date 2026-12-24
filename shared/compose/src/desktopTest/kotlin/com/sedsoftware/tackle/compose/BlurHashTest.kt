@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.status.content.StatusAttachment
import com.sedsoftware.tackle.compose.widget.MediaPlaceholder
import com.sedsoftware.tackle.compose.widget.supportedBlurHash
import com.sun.net.httpserver.HttpServer
import java.awt.image.BufferedImage
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlurHashTest {
    @Test
    fun validatesBase83DimensionsChannelsAndShaderCapacity() {
        for (valid in listOf("00TI:j", "LEHV6nWB2yk8pyo0adR*.7kCMdnj", "UnE{@jt6M_oIAhjYs+ayT2WBf9ayRkkDXAj[")) {
            assertTrue(valid.supportedBlurHash(), valid)
        }
        for (bad in listOf("", "  ", "00TI:j!", "00TI j", "00~~~~", "100000~~", "Z" + "0".repeat(75))) {
            assertFalse(bad.supportedBlurHash(), bad)
        }
    }

    @Test
    fun missingAndMalformedHashesClearThePreviousPlaceholder() = runSkikoComposeUiTest {
        val value = mutableStateOf("00TI:j")
        setContent {
            Box(Modifier.size(48.dp).background(Color.Black).testTag("poster")) {
                MediaPlaceholder(value.value, Modifier.size(48.dp))
            }
        }
        fun pixel() = onNodeWithTag("poster").captureToImage().toPixelMap()[12, 12]
        assertTrue(pixel().red > .9f)
        for (hash in listOf("", "00~~~~", "0009dg")) {
            runOnIdle { value.value = hash }
            if (hash == "0009dg") assertTrue(pixel().green > .9f) else assertEquals(Color.Black, pixel())
        }
    }

    @Test
    fun concealedPhotoMakesNoRequestAndOnlyCurrentHashPrecedesLoadedPixels() =
        runSkikoComposeUiTest(size = Size(360f, 600f), density = Density(1f)) {
            val requests = AtomicInteger()
            val release = CountDownLatch(1)
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/photo") { exchange ->
                requests.incrementAndGet()
                release.await(20, TimeUnit.SECONDS)
                val image = BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB)
                for (i in 0 until 32) for (j in 0 until 32) image.setRGB(i, j, 0x0000ff)
                exchange.responseHeaders.add("Content-Type", "image/png")
                exchange.sendResponseHeaders(200, 0)
                exchange.responseBody.use { ImageIO.write(image, "png", it) }
            }
            server.start()
            try {
                val url = "http://127.0.0.1:${server.address.port}/photo"
                val photo = mutableStateOf(StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.first().copy(
                    id = "007", previewUrl = url, url = url, description = "", blurhash = "00TI:j",
                ))
                val hidden = mutableStateOf(true)
                setContent {
                    CompositionLocalProvider(LocalLifecycleOwner provides remember { TestAudioLifecycle() }) {
                        TackleTheme {
                            StatusAttachment(listOf(photo.value), true, hidden.value, {}, {}, {},
                                modifier = Modifier.width(320.dp).testTag("photo"))
                        }
                    }
                }
                fun sample() = onNodeWithTag("photo").captureToImage().toPixelMap().run { this[width / 2, height / 2] }
                waitForIdle()
                val concealed = sample()
                assertFalse(concealed.red > .9f && concealed.green < .1f)
                assertEquals(0, requests.get())
                runOnIdle { hidden.value = false }
                waitUntil(timeoutMillis = 5000) { requests.get() > 0 }
                assertTrue(sample().let { it.red > .9f && it.green < .1f }, sample().toString())
                runOnIdle { photo.value = photo.value.copy(id = "7", blurhash = "0009dg", previewUrl = "$url/7") }
                waitUntil(timeoutMillis = 5000) { sample().let { it.green > .9f && it.red < .1f } }
                release.countDown()
                waitUntil(timeoutMillis = 5000) { sample().let { it.blue > .9f && it.green < .1f } }
                mainClock.advanceTimeBy(1000)
                assertTrue(sample().let { it.blue > .9f && it.red < .1f })
                runOnIdle { hidden.value = true }
                waitForIdle()
                assertEquals(concealed, sample())
                assertEquals(2, requests.get())
            } finally {
                release.countDown()
                server.stop(0)
            }
        }
}
