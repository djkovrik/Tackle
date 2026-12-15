package com.sedsoftware.tackle.network.internal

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
    fun searchStillRequiresJsonForEmptySuccesses() = runTest {
        val query = SearchRequestBundle(query = "test", type = "accounts")
        withApi(Response(HTTP_OK), Response(HTTP_NO_CONTENT)) {
            assertFailsWith<TackleException.SerializationException> { search(query) }
            assertFailsWith<TackleException.SerializationException> { search(query) }
        }
    }

    private suspend fun withApi(vararg responses: Response, test: suspend TackleAuthorizedApi.() -> Unit): List<String> {
        val queue = ConcurrentLinkedQueue(responses.toList())
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            val response = queue.remove()
            val bytes = response.body?.encodeToByteArray()
            if (bytes != null) exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(response.code, bytes?.size?.toLong() ?: -1L)
            exchange.responseBody.use { if (bytes != null) it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).test()
            return requests.toList()
        } finally {
            server.stop(0)
        }
    }

    private data class Response(val code: Int, val body: String? = null)
}
