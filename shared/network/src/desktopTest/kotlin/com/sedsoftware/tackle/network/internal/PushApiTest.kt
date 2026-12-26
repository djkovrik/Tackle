package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.network.pushApi
import com.sun.net.httpserver.HttpServer
import io.ktor.http.HttpStatusCode
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PushApiTest {
    private val path = "/api/v1/push/subscription"
    private val endpoint = "https://relay.example/v1/webpush/opaque"
    private val legacy = """{"id":42,"endpoint":"$endpoint","alerts":{"mention":true},"server_key":"vapid"}"""
    private val modern = """
        {"id":"0042","endpoint":"$endpoint","standard":true,"alerts":{"mention":false,"admin.report":true},
         "server_key":"vapid","policy":"followed","future":{}}
    """.trimIndent()

    @Test
    fun pushSettingsSendOneSourceAndEverySwitchInOnePutThenOnlyRead() = runTest {
        val choices = mapOf(
            "mention" to false, "follow" to false, "reblog" to false, "favourite" to false,
            "follow_request" to false, "status" to false, "poll" to true, "update" to false,
            "admin.sign_up" to false, "admin.report" to true,
        )
        val calls = withServer(Reply(modern), Reply(modern)) { api ->
            api.update(choices, "followed")
            api.get()
        }
        assertThat(calls.map { it.route }).isEqualTo(listOf("PUT $path", "GET $path"))
        val expected = choices.entries.associate { (key, value) -> "data[alerts][$key]" to value.toString() }
        assertThat(calls.first().form).isEqualTo(expected + ("data[policy]" to "followed"))
        assertThat(calls.last().form.isEmpty()).isTrue()
    }

    @Test
    fun createReadUpdateDeleteUseSameLoginAndOnlyCreationTransmitsKeys() = runTest {
        val calls = withServer(Reply(modern), Reply(modern), Reply(modern), Reply("{}"), Reply("{}", HTTP_NOT_FOUND)) { api ->
            val created = api.create(endpoint, "p+key=", "a/b=", true)
            assertThat(created.id).isEqualTo("0042")
            assertThat(created.endpoint).isEqualTo(endpoint)
            assertThat(created.serverKey).isEqualTo("vapid")
            assertThat(created.standard).isTrue()
            assertThat(created.policy).isEqualTo("followed")
            assertThat(created.alerts).isEqualTo(mapOf("mention" to false, "admin.report" to true))
            assertThat(api.get()).isEqualTo(created)
            assertThat(api.update(created.alerts, "followed")).isEqualTo(created)
            api.delete()
            assertThat(api.get()).isNull()
        }
        assertThat(calls.map { it.route }).isEqualTo(listOf("POST $path", "GET $path", "PUT $path", "DELETE $path", "GET $path"))
        assertThat(calls.first().form).isEqualTo(
            mapOf(
                "subscription[endpoint]" to endpoint,
                "subscription[keys][p256dh]" to "p+key=",
                "subscription[keys][auth]" to "a/b=",
                "subscription[standard]" to "true",
                "data[alerts][mention]" to "true",
                "data[policy]" to "all",
            ),
        )
        assertThat(calls.single { it.route.startsWith("PUT") }.form).isEqualTo(
            mapOf("data[alerts][mention]" to "false", "data[alerts][admin.report]" to "true", "data[policy]" to "followed"),
        )
        assertThat(calls.filter { it.route.startsWith("GET") || it.route.startsWith("DELETE") }.all { it.form.isEmpty() }).isTrue()
    }

    @Test
    fun olderServersOmitStandardAndPolicyAndReturnNumericIds() = runTest {
        val calls = withServer(Reply(legacy)) { api ->
            val result = api.create(endpoint, "public", "auth", false)
            assertThat(result.id).isEqualTo("42")
            assertThat(result.standard).isFalse()
            assertThat(result.policy).isNull()
        }
        assertThat(calls.single().form.containsKey("subscription[standard]")).isFalse()
    }

    @Test
    fun appKeyProbeDoesNotInvalidateOAuthButSubscriptionAuthorizationErrorsArePreserved() = runTest {
        val denied = Reply("""{"error":"do not forward"}""", HTTP_UNAUTHORIZED)
        val app = Reply("""{"name":"Tackle","vapid_key":"key"}""")
        val calls = withServer(app, denied, denied, Reply("{}", HTTP_FORBIDDEN)) { api ->
            assertThat(api.appVapidPublicKey()).isEqualTo("key")
            assertThat(api.appVapidPublicKey()).isEqualTo("")
            val error = assertFailsWith<TackleException.RemoteServerException> { api.get() }
            assertThat(error.code).isEqualTo(HTTP_UNAUTHORIZED)
            assertThat(error.message).isNull()
            val forbidden = assertFailsWith<TackleException.RemoteServerException> { api.delete() }
            assertThat(forbidden.code).isEqualTo(HTTP_FORBIDDEN)
        }
        assertThat(calls.first().route).isEqualTo("GET /api/v1/apps/verify_credentials")
    }

    @Test
    fun rejectsCleartextAndRedirectsAndRedactsParserDiagnostics() = runTest {
        assertFailsWith<IllegalArgumentException> { pushApi("http://instance.example", "A") }
        val redirect = HttpStatusCode.TemporaryRedirect.value
        val calls = withServer(Reply("", redirect), Reply("sensitive response")) { api ->
            val error = assertFailsWith<TackleException.RemoteServerException> { api.create(endpoint, "public", "auth", true) }
            assertThat(error.code).isEqualTo(redirect)
            val malformed = assertFailsWith<TackleException.SerializationException> { api.get() }
            assertThat(malformed.cause?.message.orEmpty().contains("sensitive")).isFalse()
        }
        assertThat(calls.map { it.route }).isEqualTo(listOf("POST $path", "GET $path"))
    }

    private data class Reply(val body: String, val status: Int = HTTP_OK)
    private data class Call(val route: String, val form: Map<String, String>)

    private suspend fun withServer(vararg responses: Reply, block: suspend (PushApi) -> Unit): List<Call> {
        val calls = ConcurrentLinkedQueue<Call>()
        val replies = ConcurrentLinkedQueue(responses.toList())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val form = parseQueryString(exchange.requestBody.bufferedReader().readText())
            calls.add(Call("${exchange.requestMethod} ${exchange.requestURI}", form.entries().associate { it.key to it.value.single() }))
            val authorized = exchange.requestHeaders.getFirst("Authorization") == "Bearer A"
            val reply = if (authorized) replies.poll() ?: Reply("{}", HTTP_NOT_FOUND) else Reply("{}", HTTP_UNAUTHORIZED)
            if (reply.status == HttpStatusCode.TemporaryRedirect.value) exchange.responseHeaders.set("Location", "/other")
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = reply.body.encodeToByteArray()
            exchange.sendResponseHeaders(reply.status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            block(TacklePushApi("http://127.0.0.1:${server.address.port}", "A"))
            return calls.toList()
        } finally {
            server.stop(0)
        }
    }
}
