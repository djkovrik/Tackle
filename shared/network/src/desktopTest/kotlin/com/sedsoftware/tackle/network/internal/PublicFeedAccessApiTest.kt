package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sun.net.httpserver.HttpServer
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class PublicFeedAccessApiTest {

    private val restricted = """{"configuration":{"timelines_access":{"live_feeds":{"local":"authenticated","remote":"disabled"}}}}"""
    private val open = """{"configuration":{"timelines_access":{"live_feeds":{"local":"authenticated","remote":"public"}}}}"""
    private val instance = "GET /api/v2/instance null"
    private val credentials = "GET /api/v1/accounts/verify_credentials Bearer A"

    @Test
    fun publicTimelineAndRoleUseCapturedHostAndTokenButInstanceRequestIsPublic() = runTest {
        val replies = listOf(Reply("[]"), Reply(restricted), Reply("""{"id":"007","role":{"permissions":"0"}}"""))
        val requests = serve(replies) {
            val page = getPublicTimeline(null, true, null, null, null, null, null)
            assertThat(page.items.size).isEqualTo(0)
            assertThat(page.publicFeedAccess).isNull()
            assertThat(publicFeedAccess()).isEqualTo(PublicFeedAccess(true, false))
        }
        assertThat(requests).isEqualTo(listOf("GET /api/v1/timelines/public?remote=true Bearer A", instance, credentials))
    }

    @Test
    fun legacyAndOpenServersSkipRoleRequestAndPublicUnauthorizedIsInconclusive() = runTest {
        val requests = serve(listOf(Reply("{}"), Reply(open), Reply("{}", HTTP_UNAUTHORIZED))) {
            assertThat(publicFeedAccess()).isNull()
            assertThat(publicFeedAccess()).isEqualTo(PublicFeedAccess(true, true))
            assertThat(publicFeedAccess()).isNull()
        }
        assertThat(requests).isEqualTo(listOf(instance, instance, instance))
    }

    @Test
    fun credentialUnauthorizedRemainsAnAuthenticatedError() = runTest {
        val requests = serve(listOf(Reply(restricted), Reply("{}", HTTP_UNAUTHORIZED))) {
            val error = assertFailsWith<TackleException.RemoteServerException> { publicFeedAccess() }
            assertThat(error.code).isEqualTo(HTTP_UNAUTHORIZED)
        }
        assertThat(requests).isEqualTo(listOf(instance, credentials))
    }

    @Test
    fun sessionChangeWhileFetchingSettingsPreventsCredentialsRead() = runTest {
        val requests = serve(listOf(Reply(restricted)), invalidate = true) {
            assertFailsWith<IllegalStateException> { publicFeedAccess() }
        }
        assertThat(requests).isEqualTo(listOf(instance))
    }

    private data class Reply(val body: String, val code: Int = HTTP_OK)

    private suspend fun serve(
        replies: List<Reply>,
        invalidate: Boolean = false,
        block: suspend TackleAuthorizedApi.() -> Unit,
    ): List<String> {
        val requests = ConcurrentLinkedQueue<String>()
        val queue = ConcurrentLinkedQueue(replies)
        val current = AtomicBoolean(true)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val token = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $token")
            val reply = queue.poll() ?: Reply("{}", HTTP_UNAUTHORIZED)
            if (invalidate) current.set(false)
            val bytes = reply.body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val api = TackleAuthorizedApi({ "$url/replacement" }, { "B" })
            withContext(PostRequest("timeline", url, "A", current::get)) { api.block() }
            return requests.toList()
        } finally {
            server.stop(0)
        }
    }
}
