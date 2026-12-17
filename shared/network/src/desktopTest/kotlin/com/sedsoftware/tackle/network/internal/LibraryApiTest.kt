package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline.HOME
import com.sedsoftware.tackle.domain.model.MarkerTimeline.NOTIFICATIONS
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class LibraryApiTest {

    @Test
    fun markersUseIndependentFormFieldsAndReadBackAfterConflict() = runTest {
        val home = """{"home":{"last_read_id":"009","version":2,"updated_at":"2026-01-01T00:00:00Z"}}"""
        val notifications = """{"notifications":{"last_read_id":"007","version":1}}"""
        withServer(
            Reply("GET /api/v1/markers?timeline[]=home", "{}"),
            Reply("POST /api/v1/markers home[last_read_id]=008", """{"error":"Conflict"}""", HTTP_CONFLICT),
            Reply("GET /api/v1/markers?timeline[]=home", home),
            Reply("GET /api/v1/markers?timeline[]=notifications", notifications),
            Reply("POST /api/v1/markers notifications[last_read_id]=007", notifications),
            Reply("POST /api/v1/markers home[last_read_id]=009", home),
            Reply("POST /api/v1/markers home[last_read_id]=010", notifications),
        ) {
            assertThat(getMarker(HOME)).isNull()
            val conflict = assertFailsWith<TackleException.RemoteServerException> { saveMarker(HOME, "008") }
            assertThat(conflict.code).isEqualTo(HTTP_CONFLICT)
            assertThat(getMarker(HOME)).isEqualTo(Marker("009", 2))
            assertThat(getMarker(NOTIFICATIONS)).isEqualTo(Marker("007", 1))
            assertThat(saveMarker(NOTIFICATIONS, "007")).isEqualTo(Marker("007", 1))
            assertThat(saveMarker(HOME, "009")).isEqualTo(Marker("009", 2))
            assertFailsWith<TackleException.SerializationException> { saveMarker(HOME, "010") }
        }
    }

    @Test
    fun emptyPageKeepsThePreviousCursorForGapLoading() = runTest {
        withServer(
            Reply("GET /api/v1/timelines/home?min_id=005", "[]", link = "<https://other.example/?min_id=008>; rel=\"prev\""),
            Reply("GET /api/v1/timelines/home?min_id=008", "[]"),
        ) {
            val page = getHomeTimeline(maxId = null, sinceId = null, minId = "005", limit = null)
            assertThat(page.items).isEmpty()
            assertThat(page.prevMinId).isEqualTo("008")
            val end = getHomeTimeline(maxId = null, sinceId = null, minId = page.prevMinId, limit = null)
            assertThat(end.prevMinId).isNull()
        }
    }

    @Test
    fun restrictedRemoteFeedAllowsExplicitRetryWithoutLogoutOrBroaderFallback() = runTest {
        val request = "GET /api/v1/timelines/public?remote=true"
        withServer(Reply(request, """{"error":"Forbidden"}""", HTTP_FORBIDDEN), Reply(request, "[]")) {
            val failure = assertFailsWith<TackleException.RemoteServerException> {
                getPublicTimeline(null, true, null, null, null, null, null)
            }
            assertThat(failure.code).isEqualTo(HTTP_FORBIDDEN)
            assertThat(failure.action).isEqualTo(TackleException.Action.SHOW_MESSAGE)
            assertThat(getPublicTimeline(null, true, null, null, null, null, null).items).isEmpty()
        }
    }

    @Test
    fun savedTimelineRetriesSameCursorAfterAccessFailure() = runTest {
        val request = "GET /api/v1/bookmarks?max_id=002"
        val pagination = ParamsPagination(maxId = "002")
        withServer(Reply(request, """{"error":"Forbidden"}""", HTTP_FORBIDDEN), Reply(request, "[]")) {
            val failure = assertFailsWith<TackleException.RemoteServerException> { bookmarks(pagination) }
            assertThat(failure.code).isEqualTo(HTTP_FORBIDDEN)
            assertThat(bookmarks(pagination).items).isEmpty()
        }
    }

    private data class Reply(val request: String, val body: String, val code: Int = HTTP_OK, val link: String? = null)

    private suspend fun withServer(vararg replies: Reply, test: suspend TackleAuthorizedApi.() -> Unit) {
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val reply = replies.getOrNull(requests.size) ?: Reply("", "{}", HTTP_FORBIDDEN)
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val query = exchange.requestURI.query?.let { "?$it" }.orEmpty()
            val body = exchange.requestBody.use { URLDecoder.decode(it.readBytes().decodeToString(), "UTF-8") }
            val form = if (body.isEmpty()) "" else " $body"
            requests.add("$auth ${exchange.requestMethod} ${exchange.requestURI.path}$query$form")
            val bytes = reply.body.encodeToByteArray()
            reply.link?.let { exchange.responseHeaders.set("Link", it) }
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "active" }).test()
            assertThat(requests.toList()).isEqualTo(replies.map { "Bearer active ${it.request}" })
        } finally {
            server.stop(0)
        }
    }
}
