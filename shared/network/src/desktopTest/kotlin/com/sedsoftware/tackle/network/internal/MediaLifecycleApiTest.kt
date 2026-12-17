package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.fail

class MediaLifecycleApiTest {

    @Test
    fun updateThenPublishUsesTheSameAttachment() = runTest {
        val media = """{"id":"003","description":"Sunset","meta":{"focus":{"x":0.5,"y":-0.5}}}"""
        val post = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val requests = serve(Reply(media), Reply(post)) { url ->
            val api = TackleAuthorizedApi({ url }, { "token" })
            val updated = api.updateFile("003", null, "Sunset", "0.5,-0.5")
            assertThat(updated.description).isEqualTo("Sunset")
            assertThat(updated.meta?.focus?.y).isEqualTo(-0.5f)
            api.sendStatus(NewStatusBundle.Builder().mediaIds(listOf(updated.id)).build())
        }
        assertThat(requests.map { it.route }).isEqualTo(listOf("PUT /api/v1/media/003", "POST /api/v1/statuses"))
        assertThat(requests.map { it.auth }).isEqualTo(listOf("Bearer token", "Bearer token"))
        assertThat(requests.first().field("description")).isEqualTo("Sunset")
        assertThat(requests.first().field("focus")).isEqualTo("0.5,-0.5")
        val status = Json.parseToJsonElement(requests.last().body).jsonObject
        assertThat(status.getValue("media_ids").toString()).isEqualTo("""["003"]""")
    }

    @Test
    fun clearMetadataAndDeleteUnattachedUpload() = runTest {
        val requests = serve(Reply("""{"id":"003"}"""), Reply("", HTTP_NO_CONTENT), Reply("{}", HTTP_NOT_FOUND)) { url ->
            val api = TackleAuthorizedApi({ url }, { "token" })
            api.updateFile("003", null, "", "0.0,0.0")
            api.deleteFile("003")
            val error = assertFailsWith<TackleException.RemoteServerException> { api.deleteFile("003") }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
        assertThat(requests.first().field("description")).isEqualTo("")
        assertThat(requests.first().field("focus")).isEqualTo("0.0,0.0")
        requests.drop(1).forEach {
            assertThat(it.route).isEqualTo("DELETE /api/v1/media/003")
            assertThat(it.auth).isEqualTo("Bearer token")
        }
    }

    @Test
    fun downloadWithoutLengthCompletesOnlyAfterWriteAndCanBeRepeated() = runTest {
        val content = "video data"
        val requests = serve(Reply(content, chunked = true), Reply(content)) { url ->
            val api = TackleUnauthorizedApi({ url }, { "private" })
            val saved = mutableListOf<String>()
            val download = api.downloadFile("$url/video") { chunks ->
                saved.add(chunks.toList().joinToString("") { it.decodeToString() })
            }
            assertThat(download.toList()).isEqualTo(listOf(1f))
            assertThat(download.toList().last()).isEqualTo(1f)
            assertThat(saved).isEqualTo(listOf(content, content))
        }
        requests.forEach {
            assertThat(it.route).isEqualTo("GET /video")
            assertThat(it.auth).isNull()
        }
    }

    @Test
    fun largeChunkedResponseIsWrittenInBoundedChunks() = runTest {
        val chunkLimit = 64 * 1024
        val content = "abc".repeat(chunkLimit)
        serve(Reply(content, chunked = true)) { url ->
            val api = TackleUnauthorizedApi({ url }, { "" })
            var count = 0
            api.downloadFile("$url/large") { chunks ->
                chunks.collect { part ->
                    assertThat(part.size in 1..chunkLimit).isTrue()
                    assertThat(part.decodeToString()).isEqualTo(content.substring(count, count + part.size))
                    count += part.size
                }
            }.collect { if (it == 1f) assertThat(count).isEqualTo(content.length) }
            assertThat(count).isEqualTo(content.length)
        }
    }

    @Test
    fun emptyChunkedFileAndWriteFailureNeverReportCompletion() = runTest {
        serve(Reply("", chunked = true), Reply("data")) { url ->
            val api = TackleUnauthorizedApi({ url }, { "" })
            assertFailsWith<TackleException.DownloadableFileEmpty> {
                api.downloadFile("$url/empty") { fail("Unexpected write") }.collect()
            }
            val progress = mutableListOf<Float>()
            assertFailsWith<IllegalStateException> {
                api.downloadFile("$url/file") { error("Write failed") }.toList(progress)
            }
            assertThat(progress.contains(1f)).isEqualTo(false)
        }
    }

    private suspend fun serve(vararg replies: Reply, action: suspend (String) -> Unit): List<Request> {
        val requests = ConcurrentLinkedQueue<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.readBytes().decodeToString()
            requests.add(Request("${exchange.requestMethod} ${exchange.requestURI}", auth, body))
            val reply = replies[requests.size - 1]
            val bytes = reply.body.encodeToByteArray()
            val size = when {
                reply.chunked -> 0L
                bytes.isEmpty() -> -1L
                else -> bytes.size.toLong()
            }
            exchange.sendResponseHeaders(reply.code, size)
            exchange.responseBody.use { if (bytes.isNotEmpty()) it.write(bytes) }
        }
        server.start()
        return try {
            action("http://127.0.0.1:${server.address.port}")
            requests.toList()
        } finally {
            server.stop(0)
        }
    }

    private data class Request(val route: String, val auth: String?, val body: String) {
        fun field(name: String): String =
            body.split(body.substringBefore("\r\n"))
                .single { it.contains("name=$name") || it.contains("name=\"$name\"") }
                .substringAfter("\r\n\r\n")
                .removeSuffix("\r\n")
    }
    private data class Reply(val body: String, val code: Int = HTTP_OK, val chunked: Boolean = false)
}
