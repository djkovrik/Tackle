package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException.FileNotAvailable
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.TackleException.SerializationException
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_ACCEPTED
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_PARTIAL
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.fail

private const val MAX_POLLS = 60
private const val UNPROCESSABLE = 422

class MediaUploadApiTest {

    private val file = PlatformFileWrapper("test.mp4", "mp4", "", "video/mp4", 4L, "4 B") { "test".encodeToByteArray() }
    private val pending = """{"id":"003","type":"video","url":null,"preview_url":"https://cdn/preview"}"""
    private val ready = """{"id":"003","type":"video","url":"https://cdn/video","preview_url":null}"""

    @Test
    fun readyUploadShouldNotPoll() = runTest {
        withMediaServer(listOf(HTTP_OK to ready)) {
            val ids = mutableListOf<String>()
            assertThat(sendFile(file, onAccepted = { ids.add(it) }).url).isEqualTo("https://cdn/video")
            assertThat(ids).isEqualTo(listOf("003"))
        }
    }

    @Test
    fun acceptedUploadShouldPollUntilFullFileIsAvailable() = runTest {
        withMediaServer(listOf(HTTP_ACCEPTED to pending, HTTP_PARTIAL to pending, HTTP_PARTIAL to "", HTTP_OK to ready)) {
            val media = sendFile(file)
            assertThat(media.id).isEqualTo("003")
            assertThat(media.url).isEqualTo("https://cdn/video")
        }
    }

    @Test
    fun malformedUploadOrMismatchedResultShouldFail() = runTest {
        withMediaServer(listOf(HTTP_ACCEPTED to """{"url":null}""")) {
            assertFailsWith<SerializationException> { sendFile(file) }
        }
        withMediaServer(listOf(HTTP_OK to pending)) {
            assertFailsWith<SerializationException> { sendFile(file) }
        }
        withMediaServer(listOf(HTTP_ACCEPTED to pending, HTTP_OK to ready.replace("003", "004"))) {
            assertFailsWith<SerializationException> { sendFile(file) }
        }
    }

    @Test
    fun processingShouldStopAfterPollingLimit() = runTest {
        val responses = listOf(HTTP_ACCEPTED to pending) + List(MAX_POLLS) { HTTP_PARTIAL to pending }
        withMediaServer(responses) {
            assertFailsWith<FileNotAvailable> { sendFile(file) }
        }
    }

    @Test
    fun failedProcessingShouldStopPollingAndKeepServerError() = runTest {
        withMediaServer(listOf(HTTP_ACCEPTED to pending, UNPROCESSABLE to """{"error":"Processing failed"}""")) {
            val error = assertFailsWith<RemoteServerException> { sendFile(file) }
            assertThat(error.code).isEqualTo(UNPROCESSABLE)
            assertThat(error.message).isEqualTo("Processing failed")
        }
    }

    @Test
    fun cancellationDuringProcessingShouldStopPolling() = runTest {
        val started = CompletableDeferred<Unit>()
        withMediaServer(listOf(HTTP_ACCEPTED to pending, HTTP_PARTIAL to pending), onPoll = { started.complete(Unit) }) {
            val progress = CompletableDeferred<Unit>()
            val ids = mutableListOf<String>()
            val upload = async {
                sendFile(file, onUpload = { if (it == 1f) progress.complete(Unit) }, onAccepted = { ids.add(it) })
            }
            select {
                started.onAwait {
                    assertThat(ids).isEqualTo(listOf("003"))
                    assertThat(progress.isCompleted).isEqualTo(true)
                    upload.cancelAndJoin()
                }
                upload.onAwait { fail("Upload completed before processing") }
            }
        }
    }

    private suspend fun withMediaServer(
        responses: List<Pair<Int, String>>,
        onPoll: () -> Unit = {},
        action: suspend TackleAuthorizedApi.() -> Unit,
    ) {
        val requests = ConcurrentLinkedQueue<String>()
        val bodies = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            bodies.add(exchange.requestBody.readBytes().decodeToString())
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            if (requests.size == 2) onPoll()
            val (code, body) = responses.getOrNull(requests.size - 1) ?: (UNPROCESSABLE to "{}")
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).action()
            val expected = listOf("POST /api/v2/media Bearer token") +
                List(responses.size - 1) { "GET /api/v1/media/003 Bearer token" }
            assertThat(requests.toList()).isEqualTo(expected)
            assertThat(bodies.first()).contains("test.mp4")
        } finally {
            server.stop(0)
        }
    }
}
