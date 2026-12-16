package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.io.File
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class StatusThreadApiTest {

    @Test
    fun statusAndContextShouldUseBearerTokenAndKeepServerOrder() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        fun status(id: String) = fixture.replaceFirst("113033510050960664", id)
        val context = """{"ancestors":[${status("2")},${status("1")}],"descendants":[${status("4")}]}"""
        checkThread(HTTP_OK, status("003"), context) {
            assertThat(getStatus("003").id).isEqualTo("003")
            val result = getStatusContext("003")
            assertThat(result.ancestors.map { it.id }).isEqualTo(listOf("2", "1"))
            assertThat(result.descendants.single().id).isEqualTo("4")
        }
    }

    @Test
    fun missingOrPrivateStatusShouldKeepNotFoundCodeForBothRequests() = runTest {
        val missing = """{"error":"Record not found"}"""
        checkThread(HTTP_NOT_FOUND, missing, missing) {
            val statusError = assertFailsWith<TackleException.RemoteServerException> { getStatus("003") }
            val contextError = assertFailsWith<TackleException.RemoteServerException> { getStatusContext("003") }
            assertThat(statusError.code).isEqualTo(HTTP_NOT_FOUND)
            assertThat(contextError.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    private suspend fun checkThread(
        code: Int,
        status: String,
        context: String,
        action: suspend TackleAuthorizedApi.() -> Unit,
    ) {
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            val body = if (exchange.requestURI.path.endsWith("/context")) context else status
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).action()
            val route = "GET /api/v1/statuses/003"
            assertThat(requests.toList()).isEqualTo(listOf("$route Bearer token", "$route/context Bearer token"))
        } finally {
            server.stop(0)
        }
    }
}
