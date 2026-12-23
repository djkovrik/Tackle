package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PreferencesApiTest {
    @Test
    fun readsWithCurrentBearerTokenAndPreservesAuthorizationErrors() = runTest {
        val legacy = """{"posting:default:visibility":"private","posting:default:language":null,"reading:expand:media":"show_all"}"""
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            val (status, response) = when (auth) {
                "Bearer active" -> HTTP_OK to legacy
                "Bearer malformed" -> HTTP_OK to "[]"
                else -> HTTP_UNAUTHORIZED to """{"error":"Expired"}"""
            }
            val bytes = response.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            var token = "active"
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { token })
            assertThat(api.getPreferences()).isEqualTo(UserPreferences(visibility = StatusVisibility.PRIVATE, expandMedia = "show_all"))
            token = "expired"
            val failure = assertFailsWith<TackleException.RemoteServerException> { api.getPreferences() }
            assertThat(failure.code).isEqualTo(HTTP_UNAUTHORIZED)
            token = "malformed"
            assertFailsWith<TackleException.SerializationException> { api.getPreferences() }
            val scoped = TackleAuthorizedApi({ error("late origin") }, { error("late token") })
            val host = "http://127.0.0.1:${server.address.port}"
            withContext(PostRequest("owner", host, "active") { true }) { scoped.getPreferences() }
            withContext(PostRequest("owner", host, "active") { false }) {
                assertFailsWith<IllegalStateException> { scoped.getPreferences() }
            }
            assertThat(requests.toList()).isEqualTo(
                listOf(
                    "GET /api/v1/preferences Bearer active",
                    "GET /api/v1/preferences Bearer expired",
                    "GET /api/v1/preferences Bearer malformed",
                    "GET /api/v1/preferences Bearer active",
                )
            )
        } finally {
            server.stop(0)
        }
    }
}
