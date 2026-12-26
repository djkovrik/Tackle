package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ProfileLockApiTest {
    @Test
    fun manualApprovalReadsAndPatchesOnlyLockedOnTheSupportedEndpoint() = runTest {
        val unlocked = HTTP_OK to """{"locked":false,"note":"unchanged"}"""
        val locked = HTTP_OK to """{"locked":true}"""
        val responses = ConcurrentLinkedQueue(
            listOf(
                unlocked, locked, locked, unlocked, locked,
                HTTP_UNAUTHORIZED to """{"error":"Unauthorized"}""",
                HTTP_OK to "{}",
                unlocked, locked,
            )
        )
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.use { it.readBytes().decodeToString() }
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth [$body]")
            val (status, response) = responses.remove()
            val bytes = response.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            assertThat(api.getProfileLocked(PROFILE_VERSION)).isEqualTo(false)
            assertThat(api.updateProfileLocked(PROFILE_VERSION, true)).isEqualTo(true)
            assertThat(api.getProfileLocked(null)).isEqualTo(true)
            assertThat(api.updateProfileLocked(null, false)).isEqualTo(false)
            assertThat(api.getProfileLocked(LEGACY_VERSION)).isEqualTo(true)
            val failure = assertFailsWith<TackleException.RemoteServerException> { api.updateProfileLocked(LEGACY_VERSION, false) }
            assertThat(failure.code).isEqualTo(HTTP_UNAUTHORIZED)
            assertFailsWith<TackleException.SerializationException> { api.getProfileLocked(NEWER_VERSION) }
            assertThat(api.updateProfileLocked(NEWER_VERSION, true)).isEqualTo(false)
            val session = PostRequest("owner", "http://127.0.0.1:${server.address.port}", "original") { true }
            val replacement = TackleAuthorizedApi({ error("Read replacement host") }, { error("Read replacement token") })
            withContext(session) {
                assertThat(replacement.updateProfileLocked(PROFILE_VERSION, true)).isEqualTo(true)
            }
            assertThat(requests.toList()).isEqualTo(
                listOf(
                    "GET /api/v1/profile Bearer token []",
                    "PATCH /api/v1/profile Bearer token [locked=true]",
                    "GET /api/v1/accounts/verify_credentials Bearer token []",
                    "PATCH /api/v1/accounts/update_credentials Bearer token [locked=false]",
                    "GET /api/v1/accounts/verify_credentials Bearer token []",
                    "PATCH /api/v1/accounts/update_credentials Bearer token [locked=false]",
                    "GET /api/v1/profile Bearer token []",
                    "PATCH /api/v1/profile Bearer token [locked=true]",
                    "PATCH /api/v1/profile Bearer original [locked=true]",
                )
            )
        } finally {
            server.stop(0)
        }
    }

    private companion object {
        const val LEGACY_VERSION = 7
        const val PROFILE_VERSION = 8
        const val NEWER_VERSION = 9
    }
}
