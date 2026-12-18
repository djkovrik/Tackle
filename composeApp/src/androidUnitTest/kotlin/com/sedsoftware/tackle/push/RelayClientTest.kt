package com.sedsoftware.tackle.push

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RelayClientTest {
    private val origin = "https://relay.example:8443"
    private val endpoint = "$origin/v1/webpush/opaque_route-1"

    @Test
    fun enrollRotateAndRevokeUseOnlyInstallationCredentials() = runBlocking {
        var calls = 0
        val engine = MockEngine { request ->
            assertEquals("$origin/v1/installations/test_id-1", request.url.toString())
            assertEquals("Bearer management", request.headers[HttpHeaders.Authorization])
            val index = calls++
            assertEquals(if (index == 0) "beta" else null, request.headers["X-Enroll-Code"])
            if (index < 2) {
                assertEquals(HttpMethod.Put, request.method)
                val body = request.body as TextContent
                assertEquals(ContentType.Application.Json, body.contentType)
                val expected = buildJsonObject {
                    put("fcmToken", if (index == 0) "first" else "rotated")
                    put("vapidPublicKey", "vapid")
                }
                assertEquals(expected, Json.parseToJsonElement(body.text))
                val status = if (index == 0) HttpStatusCode.Created else HttpStatusCode.OK
                respond("""{"endpoint":"$endpoint"}""", status)
            } else {
                assertEquals(HttpMethod.Delete, request.method)
                respond("", HttpStatusCode.NoContent)
            }
        }
        HttpClient(engine).use { client ->
            val relay = RelayClient("$origin/", client)
            assertEquals(endpoint, relay.put("test_id-1", "management", "first", "vapid", "beta"))
            assertEquals(endpoint, relay.put("test_id-1", "management", "rotated", "vapid"))
            repeat(2) { relay.delete("test_id-1", "management") }
            assertEquals(4, calls)
        }
    }

    @Test
    fun rejectsForeignOriginsPathsAndMalformedResponses() = runBlocking {
        val replies = listOf(
            "https://relay.example/v1/webpush/wrong-port",
            "https://relay.example.attacker.example:8443/v1/webpush/route",
            "http://relay.example:8443/v1/webpush/route",
            "$origin/v1/webpush/",
            "$endpoint?param=1",
            "$endpoint#fragment",
            "$endpoint/subpath",
            "$endpoint%2F",
            "$origin/v1/webpush/..",
        ).map { """{"endpoint":"$it"}""" } + listOf("{}", "invalid")
        val queue = replies.iterator()
        val engine = MockEngine { respond(queue.next()) }
        HttpClient(engine).use { client ->
            val relay = RelayClient(origin, client)
            repeat(replies.size) {
                assertFailsWith<IOException> { relay.put("id", "management", "token", "vapid") }
            }
            assertEquals(replies.size, engine.requestHistory.size)
        }
    }

    @Test
    fun rejectsUnsafeDestinationsBeforeSendingAndRedactsErrors() = runBlocking {
        val engine = MockEngine { respond("secret diagnostics", HttpStatusCode.Unauthorized) }
        HttpClient(engine).use { client ->
            for (unsafe in listOf("", "http://relay.example", "$origin/path", "https://user@relay.example")) {
                assertFailsWith<IOException> { RelayClient(unsafe, client).delete("id", "management") }
            }
            val relay = RelayClient(origin, client)
            assertFailsWith<IOException> { relay.delete("../other", "management") }
            assertEquals(0, engine.requestHistory.size)
            val error = assertFailsWith<IOException> { relay.put("id", "management", "token", "vapid") }
            assertEquals("Push relay request failed", error.message)
            assertNull(error.cause)
            assertFailsWith<IOException> { relay.delete("id", "management") }
            assertEquals(2, engine.requestHistory.size)
        }
    }
}
