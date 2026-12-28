package com.sedsoftware.tackle

import com.github.panpf.sketch.PlatformContext
import com.github.panpf.sketch.SingletonSketch
import com.github.panpf.sketch.Sketch
import com.github.panpf.sketch.cache.DiskCache
import com.github.panpf.sketch.request.ImageRequest
import com.github.panpf.sketch.request.ImageResult
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ImageCacheTest {
    @Test
    fun clearsActiveCachesAndDownloadsTheSameImageAgain() = runBlocking {
        val context = PlatformContext.INSTANCE
        val folder = Files.createTempDirectory("tackle-images")
        fun cache(name: String) = DiskCache.Builder(context, FileSystem.SYSTEM)
            .directory(folder.resolve(name).toOkioPath())
            .build()

        val image = ByteArrayOutputStream().apply {
            ImageIO.write(BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "png", this)
        }.toByteArray()
        val unrelated = folder.resolve("outside-cache.png")
        Files.write(unrelated, image)
        val hits = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/avatar.png") { exchange ->
            hits.incrementAndGet()
            exchange.responseHeaders.set("Content-Type", "image/png")
            exchange.sendResponseHeaders(200, image.size.toLong())
            exchange.responseBody.use { it.write(image) }
        }
        server.start()
        try {
            SingletonSketch.setSafe {
                Sketch.Builder(context)
                    .downloadCache(cache("downloads"))
                    .resultCache(cache("results"))
                    .build()
            }
            val sketch = SingletonSketch.get(context)
            val tools = PlatformToolsFactory()
            val request = ImageRequest(context, "http://127.0.0.1:${server.address.port}/avatar.png") {
                size(16, 16)
            }
            repeat(2) { assertIs<ImageResult.Success>(sketch.execute(request)) }
            assertEquals(1, hits.get())
            assertTrue(sketch.downloadCache.size > 0)
            assertTrue(withContext(Dispatchers.Main) { sketch.memoryCache.size > 0 })

            // The decoder can skip result caching for an untransformed bitmap.
            val editor = checkNotNull(sketch.resultCache.openEditor("transformed"))
            sketch.resultCache.fileSystem.write(editor.metadata) { writeUtf8("image/png") }
            sketch.resultCache.fileSystem.write(editor.data) { write(image) }
            editor.commit()
            assertTrue(sketch.resultCache.size > 0)

            assertEquals(sketch.downloadCache.size + sketch.resultCache.size, tools.imageCacheBytes())
            repeat(2) { tools.clearImageCaches() }
            assertEquals(0L, tools.imageCacheBytes())
            assertTrue(image.contentEquals(Files.readAllBytes(unrelated)))
            assertEquals(0L, sketch.downloadCache.size)
            assertEquals(0L, sketch.resultCache.size)
            assertEquals(0L, withContext(Dispatchers.Main) { sketch.memoryCache.size })
            assertIs<ImageResult.Success>(sketch.execute(request))
            assertEquals(2, hits.get())
        } finally {
            server.stop(0)
            withContext(Dispatchers.Main) { SingletonSketch.reset() }
            folder.toFile().deleteRecursively()
        }
    }
}
