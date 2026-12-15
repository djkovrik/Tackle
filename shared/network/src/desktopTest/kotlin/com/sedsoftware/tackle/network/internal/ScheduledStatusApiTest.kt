package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ScheduledStatusApiTest {

    @Test
    fun scheduledPostShouldKeepItsIdempotencyKeyOnRetryAndAcceptPublicParams() = runTest {
        val instant = Instant.parse("2030-01-15T13:19:00Z")
        val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        val bundle = NewStatusBundle.Builder()
            .status("Later")
            .scheduledAtDate(instant.toEpochMilliseconds())
            .scheduledAtHour(local.hour)
            .scheduledAtMinute(local.minute)
            .build()
        val requests = ConcurrentLinkedQueue<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders
            requests.add(
                Request(
                    "${exchange.requestMethod} ${exchange.requestURI}",
                    headers.getFirst("Authorization").orEmpty(),
                    headers.getFirst("Idempotency-Key").orEmpty(),
                    exchange.requestBody.bufferedReader().use { it.readText() },
                )
            )
            val (code, body) = if (requests.size == 1) {
                HTTP_UNAVAILABLE to """{"error":"Unavailable"}"""
            } else {
                HTTP_OK to """{"id":"42","scheduled_at":"$instant","params":{"text":"Later"},"media_attachments":[]}"""
            }
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            val error = assertFailsWith<TackleException.RemoteServerException> { api.sendStatusScheduled(bundle) }
            assertThat(error.code).isEqualTo(HTTP_UNAVAILABLE)
            val result = api.sendStatusScheduled(bundle)
            assertThat(result.id).isEqualTo("42")
            assertThat(result.scheduledAt).isEqualTo(local)
            assertThat(result.params.text).isEqualTo("Later")

            val first = requests.first()
            assertThat(requests.toList()).isEqualTo(listOf(first, first))
            assertThat(first.route).isEqualTo("POST /api/v1/statuses")
            assertThat(first.auth).isEqualTo("Bearer token")
            assertThat(first.key).isNotEmpty()
            val body = Json.parseToJsonElement(first.body).jsonObject
            assertThat(body.getValue("status").jsonPrimitive.content).isEqualTo("Later")
            assertThat(body.getValue("scheduled_at").jsonPrimitive.content).isEqualTo("2030-01-15T13:19:00")
        } finally {
            server.stop(0)
        }
    }

    private data class Request(val route: String, val auth: String, val key: String, val body: String)
}
