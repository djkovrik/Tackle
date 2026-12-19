package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException.Action
import com.sedsoftware.tackle.domain.TackleException.NetworkException
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_MOVED_TEMP
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.fail

private const val INSTANCE_LIMIT = 1500

class RemoteServerErrorTest {

    private val query = SearchRequestBundle(query = "test", type = "accounts")

    @Test
    fun rateLimitPreservesBothHeadersAndAllowsExplicitRetry() = runTest {
        val reset = "2030-01-15T13:19:00Z"
        withServer(
            Response(TOO_MANY_REQUESTS, """{"error":"Limited","error_description":"Try later"}""", retryAfter = "60", reset = reset),
            Response(HTTP_OK, """{"accounts":[],"statuses":[],"hashtags":[]}"""),
        ) { url ->
            val api = TackleAuthorizedApi({ url }, { "token" })
            val error = assertFailsWith<RemoteServerException> { api.search(query) }
            assertThat(error.code).isEqualTo(TOO_MANY_REQUESTS)
            assertThat(error.action).isEqualTo(Action.SHOW_MESSAGE)
            assertThat(error.message).isEqualTo("Limited")
            assertThat(error.description).isEqualTo("Try later")
            assertThat(error.retryAfter).isEqualTo("60")
            assertThat(error.rateLimitReset).isEqualTo(reset)
            assertThat(api.search(query).accounts).isEmpty()
        }
    }

    @Test
    fun rateLimitRetainsHttpDateOrMissingHeadersWithoutJson() = runTest {
        val date = "Tue, 15 Jan 2030 13:19:00 GMT"
        withServer(
            Response(TOO_MANY_REQUESTS, "Slow down", retryAfter = date),
            Response(TOO_MANY_REQUESTS, ""),
        ) { url ->
            val api = TackleAuthorizedApi({ url }, { "token" })
            val dated = assertFailsWith<RemoteServerException> { api.search(query) }
            assertThat(dated.retryAfter).isEqualTo(date)
            assertThat(dated.rateLimitReset).isNull()

            val missing = assertFailsWith<RemoteServerException> { api.search(query) }
            assertThat(missing.code).isEqualTo(TOO_MANY_REQUESTS)
            assertThat(missing.retryAfter).isNull()
            assertThat(missing.rateLimitReset).isNull()
        }
    }

    @Test
    fun onlyUnauthorizedTriggersLogout() = runTest {
        withServer(Response(HTTP_UNAUTHORIZED, "{}"), Response(HTTP_FORBIDDEN, "{}")) { url ->
            val api = TackleAuthorizedApi({ url }, { "token" })
            val unauthorized = assertFailsWith<RemoteServerException> { api.search(query) }
            assertThat(unauthorized.code).isEqualTo(HTTP_UNAUTHORIZED)
            assertThat(unauthorized.action).isEqualTo(Action.LOGOUT)
            val forbidden = assertFailsWith<RemoteServerException> { api.search(query) }
            assertThat(forbidden.code).isEqualTo(HTTP_FORBIDDEN)
            assertThat(forbidden.action).isEqualTo(Action.SHOW_MESSAGE)
        }
    }

    @Test
    fun publicInstanceResponseKeepsOriginSeparateFromAccountDomain() = runTest {
        val details = """
            {"domain":"example.org","title":"Example","version":"4.5.0","description":"","source_url":"",
             "configuration":{"statuses":{"max_characters":1500}}}
        """.trimIndent()
        withServer(Response(HTTP_OK, details)) { url ->
            val api = TackleUnauthorizedApi({ "https://previous.example" }, { "" })
            val info = api.getServerInfo(url)
            assertThat(info.apiOrigin).isEqualTo(url)
            assertThat(info.domain).isEqualTo("example.org")
            assertThat(info.config.statuses.maxCharacters).isEqualTo(INSTANCE_LIMIT)
        }
    }

    @Test
    fun instanceOnAnotherPortCannotSupplyLimitsForTheRequestedOrigin() = runTest {
        val details = """{"domain":"example.org","title":"Example","version":"4.5.0","description":"","source_url":""}"""
        withServer(Response(HTTP_OK, details)) { other ->
            withServer(Response(HTTP_MOVED_TEMP, "", location = "$other/api/v2/instance")) { url ->
                val api = TackleUnauthorizedApi({ url }, { "" })
                assertFailsWith<NetworkException> { api.getServerInfo(url) }
            }
        }
    }

    @Test
    fun downloadPropagatesRateLimitInsteadOfDeliveringErrorBody() = runTest {
        val reset = "2030-01-15T13:19:00Z"
        withServer(Response(TOO_MANY_REQUESTS, """{"error":"Limited"}""", reset = reset)) { url ->
            val api = TackleUnauthorizedApi({ url }, { "" })
            val error = assertFailsWith<RemoteServerException> {
                api.downloadFile("$url/image") { fail("Unexpected download") }.collect()
            }
            assertThat(error.code).isEqualTo(TOO_MANY_REQUESTS)
            assertThat(error.message).isEqualTo("Limited")
            assertThat(error.retryAfter).isNull()
            assertThat(error.rateLimitReset).isEqualTo(reset)
        }
    }

    private suspend fun withServer(vararg responses: Response, test: suspend (String) -> Unit) {
        val queue = ConcurrentLinkedQueue(responses.toList())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val response = queue.remove()
            val bytes = response.body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            response.location?.let { exchange.responseHeaders.set("Location", it) }
            response.retryAfter?.let { exchange.responseHeaders.set("Retry-After", it) }
            response.reset?.let { exchange.responseHeaders.set("X-RateLimit-Reset", it) }
            exchange.sendResponseHeaders(response.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            test("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    private data class Response(
        val code: Int,
        val body: String,
        val retryAfter: String? = null,
        val reset: String? = null,
        val location: String? = null,
    )

    private companion object {
        const val TOO_MANY_REQUESTS = 429
    }
}
