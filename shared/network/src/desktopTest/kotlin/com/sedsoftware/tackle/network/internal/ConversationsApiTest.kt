package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ConversationsApiTest : JsonBasedTest() {
    private val rows = responseFromFile<JsonArray>("src/commonTest/resources/responses/api_v1_conversations.json")
    private val first = rows.first().jsonObject
    private val read = JsonObject(first + ("unread" to JsonPrimitive(false)))
    private val unavailable = """{"error":"Unavailable"}"""

    @Test
    fun retriesWithTheLinkCursorOnTheConfiguredInstance() = runTest {
        val next = "GET conversations?max_id=007"
        requests(
            Reply("GET conversations", rows.toString(), link = """<https://other.example/page?max_id=00%37>; rel="next""""),
            Reply(next, unavailable, HTTP_UNAVAILABLE),
            Reply(next, "[]"),
        ) {
            val page = conversations()
            assertThat(page.conversations.map { it.id }).isEqualTo(listOf("0042", "0041"))
            assertThat(page.conversations.first().lastStatus?.id).isEqualTo("309")
            assertThat(page.conversations.last().lastStatus).isNull()
            assertThat(page.nextMaxId).isEqualTo("007")
            val failure = assertFailsWith<TackleException.RemoteServerException> { conversations(page.nextMaxId) }
            assertThat(failure.code).isEqualTo(HTTP_UNAVAILABLE)
            val last = conversations(page.nextMaxId)
            assertThat(last.conversations).isEmpty()
            assertThat(last.nextMaxId).isNull()
        }
    }

    @Test
    fun readAndRemovalUseConversationIdAndLeaveTheLastPostAccessible() = runTest {
        requests(
            Reply("GET conversations", rows.toString()),
            Reply("POST conversations/0042/read", unavailable, HTTP_UNAVAILABLE),
            Reply("POST conversations/0042/read", read.toString()),
            Reply("DELETE conversations/0042", unavailable, HTTP_UNAVAILABLE),
            Reply("DELETE conversations/0042", "{}"),
            Reply("GET conversations", "[${rows.last()}]"),
            Reply("GET statuses/309", first.getValue("last_status").toString()),
        ) {
            val item = conversations().conversations.first()
            val readFailure = assertFailsWith<TackleException.RemoteServerException> { readConversation(item.id) }
            assertThat(readFailure.code).isEqualTo(HTTP_UNAVAILABLE)
            val updated = readConversation(item.id)
            assertThat(updated.unread).isFalse()
            assertThat(updated.id).isEqualTo(item.id)
            val deleteFailure = assertFailsWith<TackleException.RemoteServerException> { deleteConversation(updated.id) }
            assertThat(deleteFailure.code).isEqualTo(HTTP_UNAVAILABLE)
            deleteConversation(updated.id)
            assertThat(conversations().conversations.single().id).isEqualTo("0041")
            assertThat(getStatus(requireNotNull(updated.lastStatus).id).id).isEqualTo("309")
        }
    }

    @Test
    fun missingConversationAndExpiredSessionKeepTheirHttpCodes() = runTest {
        requests(
            Reply("DELETE conversations/0041", """{"error":"Not found"}""", HTTP_NOT_FOUND),
            Reply("GET conversations", """{"error":"Invalid token"}""", HTTP_UNAUTHORIZED),
        ) {
            val missing = assertFailsWith<TackleException.RemoteServerException> { deleteConversation("0041") }
            assertThat(missing.code).isEqualTo(HTTP_NOT_FOUND)
            val expired = assertFailsWith<TackleException.RemoteServerException> { conversations() }
            assertThat(expired.code).isEqualTo(HTTP_UNAUTHORIZED)
        }
    }

    @Test
    fun inboxRequestsKeepTheCapturedHostAndTokenTogether() = runTest {
        requests(
            Reply("GET conversations", rows.toString()),
            Reply("POST conversations/0042/read", read.toString()),
            Reply("DELETE conversations/0042", "{}"),
            pinned = true,
        ) {
            val id = conversations().conversations.first().id
            readConversation(id)
            deleteConversation(id)
        }
    }

    private data class Reply(val route: String, val body: String, val code: Int = HTTP_OK, val link: String? = null)

    private suspend fun requests(vararg replies: Reply, pinned: Boolean = false, block: suspend TackleAuthorizedApi.() -> Unit) {
        val queue = ConcurrentLinkedQueue(replies.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            calls.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            val reply = queue.poll() ?: Reply("", "{}", HTTP_NOT_FOUND)
            reply.link?.let { exchange.responseHeaders.set("Link", it) }
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = reply.body.encodeToByteArray()
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            if (pinned) {
                withContext(PostRequest("inbox", host, "token") { true }) {
                    TackleAuthorizedApi({ error("unexpected host lookup") }, { error("unexpected token lookup") }).block()
                }
            } else {
                TackleAuthorizedApi({ host }, { "token" }).block()
            }
            assertThat(calls.toList()).isEqualTo(replies.map { it.route.replaceFirst(" ", " /api/v1/") + " Bearer token" })
        } finally {
            server.stop(0)
        }
    }
}
