package com.sedsoftware.tackle.network.internal

import kotlinx.datetime.Instant
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.api.PostRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class EmptyResponseTest {

    @Test
    fun attachmentRequestsStayInTheEditorsSessionEvenAcrossFileReads() = runTest {
        val denied = Response(HTTP_FORBIDDEN)
        val requests = withApi(denied, denied, denied, Response(HTTP_NO_CONTENT), bodies = ConcurrentLinkedQueue()) { host ->
            val api = TackleAuthorizedApi({ "$host/replacement" }, { "replacement" })
            var current = true
            val photo = PlatformFileWrapper("local.png", "png", "", "image/png", 1L, "1 B") { byteArrayOf(1) }
            withContext(PostRequest("media", host, "original") { current }) {
                assertFailsWith<TackleException.RemoteServerException> { api.sendFile(photo) }
                assertFailsWith<TackleException.RemoteServerException> { api.getFile("42") }
                assertFailsWith<TackleException.RemoteServerException> { api.updateFile("42", null, "Bridge", null) }
                api.deleteFile("42")
                assertFailsWith<IllegalStateException> {
                    api.sendFile(photo.copy(readBytes = { current = false; byteArrayOf(2) }))
                }
                assertFailsWith<IllegalStateException> { api.getFile("42") }
                assertFailsWith<IllegalStateException> { api.updateFile("42", null, "Lake", null) }
                assertFailsWith<IllegalStateException> { api.deleteFile("42") }
            }
        }
        assertThat(requests).isEqualTo(
            listOf(
                "POST /api/v2/media Bearer original",
                "GET /api/v1/media/42 Bearer original",
                "PUT /api/v1/media/42 Bearer original",
                "DELETE /api/v1/media/42 Bearer original",
            )
        )
    }

    @Test
    fun immediateAndScheduledPollFieldsAreExplicitAndAbsentFromPlainPosts() = runTest {
        val bodies = ConcurrentLinkedQueue<String>()
        val tenMinutesInSeconds = 600L
        val denied = Response(HTTP_FORBIDDEN)
        val expected = Json.parseToJsonElement("""{"options":["A","Б"],"expires_in":600,"multiple":true,"hide_totals":true}""")
        withApi(denied, denied, denied, denied, bodies = bodies) {
            for (scheduled in listOf(false, true)) {
                for (enabled in listOf(false, true)) {
                    val draft = NewStatusBundle.Builder().status("When?").scheduledAt(Instant.parse("2030-01-15T13:19:00Z"))
                    if (enabled) {
                        draft.pollOptions(listOf("A", "Б")).pollExpiresIn(tenMinutesInSeconds).pollAllowMultiple(true).pollHideTotals(true)
                            .spoilerText("Finale").sensitive(true)
                    }
                    assertFailsWith<TackleException.RemoteServerException> {
                        if (scheduled) sendStatusScheduled(draft.build()) else sendStatus(draft.build())
                    }
                    val body = Json.parseToJsonElement(bodies.remove()).jsonObject
                    assertThat(body["poll"]).isEqualTo(if (enabled) expected else null)
                    assertThat(body["spoiler_text"]).isEqualTo(if (enabled) JsonPrimitive("Finale") else null)
                    assertThat(body["sensitive"]).isEqualTo(JsonPrimitive(enabled))
                }
            }
        }
    }

    @Test
    fun immediateAndScheduledQuoteKeepOriginalIdAudienceAndPolicy() = runTest {
        val bodies = ConcurrentLinkedQueue<String>()
        val requests = withApi(Response(HTTP_FORBIDDEN), Response(HTTP_FORBIDDEN), bodies = bodies) {
            for (scheduled in listOf(false, true)) {
                val quote = NewStatusBundle.Builder().status("Synthetic").quotedStatusId("007")
                    .visibility(StatusVisibility.UNLISTED).quoteApprovalPolicy("followers")
                    .scheduledAt(Instant.parse("2030-01-15T13:19:00Z")).build()
                assertFailsWith<TackleException.RemoteServerException> {
                    if (scheduled) sendStatusScheduled(quote) else sendStatus(quote)
                }
                val body = Json.parseToJsonElement(bodies.remove()).jsonObject
                assertThat(body["visibility"]).isEqualTo(JsonPrimitive("unlisted"))
                assertThat(body["quoted_status_id"]).isEqualTo(JsonPrimitive("007"))
                assertThat(body["quote_approval_policy"]).isEqualTo(JsonPrimitive("followers"))
                assertThat(body["scheduled_at"]?.jsonPrimitive?.contentOrNull != null).isEqualTo(scheduled)
            }
        }
        assertThat(requests).isEqualTo(List(2) { "POST /api/v1/statuses Bearer token" })
    }

    @Test
    fun immediateAndScheduledSubmissionsCannotSwitchCredentialsBetweenAcceptanceAndIo() = runTest {
        val requests = withApi(Response(HTTP_FORBIDDEN), Response(HTTP_FORBIDDEN)) { host ->
            val api = TackleAuthorizedApi({ "$host/replacement" }, { "replacement" })
            for (scheduled in listOf(false, true)) {
                val bundle = NewStatusBundle.Builder().status("Synthetic").scheduledAt(Instant.parse("2030-01-15T13:19:00Z")).build()
                suspend fun submit() {
                    if (scheduled) api.sendStatusScheduled(bundle) else api.sendStatus(bundle)
                }
                var current = true
                val binding = PostRequest(bundle.idempotencyKey, host, "original") { current }
                val accepted = CompletableDeferred<Unit>()
                val resume = CompletableDeferred<Unit>()
                val pending = launch(binding) {
                    check(binding.current())
                    accepted.complete(Unit)
                    resume.await()
                    assertFailsWith<IllegalStateException> { submit() }
                }
                accepted.await()
                current = false
                resume.complete(Unit)
                pending.join()
                withContext(PostRequest(bundle.idempotencyKey, host, "original") { true }) {
                    assertFailsWith<TackleException.RemoteServerException> { submit() }
                }
            }
        }
        assertThat(requests).isEqualTo(List(2) { "POST /api/v1/statuses Bearer original" })
    }

    @Test
    fun deleteAcceptsEmptyAndJsonSuccessesAfterExplicitRetry() = runTest {
        val requests = withApi(
            Response(HTTP_FORBIDDEN),
            Response(HTTP_NO_CONTENT),
            Response(HTTP_OK),
            Response(HTTP_OK, """{"id":"44","text":"Deleted"}"""),
        ) {
            val failure = assertFailsWith<TackleException.RemoteServerException> {
                deleteStatus("42", deleteMedia = true)
            }
            assertThat(failure.code).isEqualTo(HTTP_FORBIDDEN)
            deleteStatus("42", deleteMedia = true)
            deleteStatus("43", deleteMedia = false)
            deleteStatus("44", deleteMedia = true)
        }

        assertThat(requests).isEqualTo(
            listOf(
                "DELETE /api/v1/statuses/42?delete_media=true Bearer token",
                "DELETE /api/v1/statuses/42?delete_media=true Bearer token",
                "DELETE /api/v1/statuses/43?delete_media=false Bearer token",
                "DELETE /api/v1/statuses/44?delete_media=true Bearer token",
            )
        )
    }

    @Test
    fun deleteCannotUseAReplacementSessionEvenForTheSameId() = runTest {
        val received = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            received.add("${exchange.requestMethod} ${exchange.requestURI} ${exchange.requestHeaders.getFirst("Authorization")}")
            exchange.sendResponseHeaders(HTTP_NO_CONTENT, -1)
            exchange.close()
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            var generation = 1
            val api = TackleAuthorizedApi({ "$host/replacement" }, { "replacement" })
            val binding = PostRequest("42", host, "original") { generation == 1 }
            val entered = CompletableDeferred<Unit>()
            val proceed = CompletableDeferred<Unit>()
            val pending = launch(binding) {
                check(binding.current())
                entered.complete(Unit)
                proceed.await()
                assertFailsWith<IllegalStateException> { api.deleteStatus("42", true) }
            }
            entered.await()
            generation++
            proceed.complete(Unit)
            pending.join()
            assertThat(received.isEmpty()).isEqualTo(true)
            withContext(PostRequest("42", host, "original") { true }) {
                assertFailsWith<IllegalStateException> { api.deleteStatus("43", true) }
                api.deleteStatus("42", true)
            }
            assertThat(received.toList()).isEqualTo(listOf("DELETE /api/v1/statuses/42?delete_media=true Bearer original"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun editSourceAndWriteStayBoundToOriginalPostAndSession() = runTest {
        val edit = StatusUpdate("Revision", "", false, emptyList())
        val requests = withApi(Response(HTTP_FORBIDDEN), Response(HTTP_FORBIDDEN)) { host ->
            val api = TackleAuthorizedApi({ "$host/replacement" }, { "replacement" })
            var current = true
            withContext(PostRequest("42", host, "original") { current }) {
                assertFailsWith<IllegalStateException> { api.getStatusSource("43") }
                assertFailsWith<IllegalStateException> { api.updateStatus("43", edit) }
                assertFailsWith<TackleException.RemoteServerException> { api.getStatusSource("42") }
                assertFailsWith<TackleException.RemoteServerException> { api.updateStatus("42", edit) }
                current = false
                assertFailsWith<IllegalStateException> { api.getStatusSource("42") }
                assertFailsWith<IllegalStateException> { api.updateStatus("42", edit) }
            }
        }
        assertThat(requests).isEqualTo(
            listOf("GET /api/v1/statuses/42/source Bearer original", "PUT /api/v1/statuses/42 Bearer original")
        )
    }

    @Test
    fun quoteRequestsStayBoundToTheOriginalPostAndSession() = runTest {
        val requests = withApi(Response(HTTP_OK, "[]"), Response(HTTP_FORBIDDEN), Response(HTTP_FORBIDDEN)) { host ->
            val api = TackleAuthorizedApi({ "$host/replacement" }, { "replacement" })
            var current = true
            withContext(PostRequest("42", host, "original") { current }) {
                assertFailsWith<IllegalStateException> { api.revokeQuote("43", "42") }
                api.getQuotes("42", "cursor")
                assertFailsWith<TackleException.RemoteServerException> { api.updateQuotePolicy("42", "public") }
                assertFailsWith<TackleException.RemoteServerException> { api.revokeQuote("42", "43") }
                current = false
                assertFailsWith<IllegalStateException> { api.getQuotes("42", null) }
                assertFailsWith<IllegalStateException> { api.updateQuotePolicy("42", "public") }
                assertFailsWith<IllegalStateException> { api.revokeQuote("42", "43") }
            }
        }
        assertThat(requests).isEqualTo(
            listOf(
                "GET /api/v1/statuses/42/quotes?max_id=cursor Bearer original",
                "PUT /api/v1/statuses/42/interaction_policy Bearer original",
                "POST /api/v1/statuses/42/quotes/43/revoke Bearer original",
            )
        )
    }

    @Test
    fun searchStillRequiresJsonForEmptySuccesses() = runTest {
        val query = SearchRequestBundle(query = "test", type = "accounts")
        withApi(Response(HTTP_OK), Response(HTTP_NO_CONTENT)) {
            assertFailsWith<TackleException.SerializationException> { search(query) }
            assertFailsWith<TackleException.SerializationException> { search(query) }
        }
    }

    private suspend fun withApi(
        vararg responses: Response,
        bodies: ConcurrentLinkedQueue<String>? = null,
        test: suspend TackleAuthorizedApi.(String) -> Unit,
    ): List<String> {
        val queue = ConcurrentLinkedQueue(responses.toList())
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            bodies?.add(exchange.requestBody.bufferedReader().use { it.readText() })
            val response = queue.remove()
            val bytes = response.body?.encodeToByteArray()
            if (bytes != null) exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(response.code, bytes?.size?.toLong() ?: -1L)
            exchange.responseBody.use { if (bytes != null) it.write(bytes) }
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            TackleAuthorizedApi({ host }, { "token" }).test(host)
            return requests.toList()
        } finally {
            server.stop(0)
        }
    }

    private data class Response(val code: Int, val body: String? = null)
}
