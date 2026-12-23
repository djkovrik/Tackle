package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import java.io.File
import java.net.HttpURLConnection.HTTP_BAD_METHOD
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class DiscoveryApiTest {

    @Test
    fun trendsUseOffsetAndLinkTimelineKeepsTheEntireUrlAcrossCursorPages() = runTest {
        val timeline = File("src/commonTest/resources/responses/api_v1_timelines_home.json").readText()
        val statuses = "[${Json.parseToJsonElement(timeline).jsonArray.first()}]"
        val article = "https://news.example/story?q=a+b&lang=en#intro"
        val links = """
            [{"url":"$article","title":"News","description":"","type":"link","authors":[],"image":null,
              "provider_name":"News","provider_url":"","html":"","width":0,"height":0,"history":[]}]
        """.trimIndent()
        val calls = requests(Reply("[$tag]"), Reply(statuses), Reply(links), Reply(statuses, next = true), Reply("[]")) {
            assertThat(getTrendingTags(0, 1).single().name).isEqualTo("новости")
            val status = getTrendingStatuses(1, 1).single()
            assertThat(status.id).isEqualTo("114675588373872069")
            val link = getTrendingLinks(2, 1).single()
            assertThat(link.url).isEqualTo(article)
            val page = getLinkTimeline(link.url, null, 1)
            assertThat(page.items.single().id).isEqualTo(status.id)
            assertThat(page.nextMaxId).isEqualTo("007")
            assertThat(getLinkTimeline(link.url, page.nextMaxId, 1).nextMaxId).isNull()
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/trends/tags Bearer token [limit=1, offset=0]",
                "GET /api/v1/trends/statuses Bearer token [limit=1, offset=1]",
                "GET /api/v1/trends/links Bearer token [limit=1, offset=2]",
                "GET /api/v1/timelines/link Bearer token [limit=1, url=$article]",
                "GET /api/v1/timelines/link Bearer token [limit=1, max_id=007, url=$article]",
            )
        )
    }

    @Test
    fun directoryFiltersAndSuggestedAccountsUseTheirRespectiveApiVersions() = runTest {
        val account = File("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json").readText()
        val suggestions = """[{"sources":["staff"],"account":$account}]"""
        val calls = requests(Reply("[$account]"), Reply("[]"), Reply(suggestions), Reply("{}", HTTP_UNAUTHORIZED), Reply("")) {
            val profile = getDirectory(0, 1, local = true, active = true).single()
            assertThat(getDirectory(1, 1, local = false, active = false).size).isEqualTo(0)
            val suggestion = getSuggestions(2).single()
            assertThat(suggestion.id).isEqualTo(profile.id)
            val error = assertFailsWith<TackleException.RemoteServerException> { dismissSuggestion(suggestion.id) }
            assertThat(error.code).isEqualTo(HTTP_UNAUTHORIZED)
            dismissSuggestion(suggestion.id)
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/directory Bearer token [limit=1, local=true, offset=0, order=active]",
                "GET /api/v1/directory Bearer token [limit=1, local=false, offset=1, order=new]",
                "GET /api/v2/suggestions Bearer token [limit=2]",
                "DELETE /api/v1/suggestions/111111111111111 Bearer token []",
                "DELETE /api/v1/suggestions/111111111111111 Bearer token []",
            )
        )
    }

    @Test
    fun tagsUseTheNameForChangesAndTheLinkCursorForFollowedPages() = runTest {
        val followed = tag.replace("false", "true")
        val calls = requests(Reply(tag), Reply(followed), Reply("[$followed]", next = true), Reply("[]"), Reply(tag)) {
            val info = getTag("#новости")
            assertThat(info.following).isEqualTo(false)
            val updated = followTag(info.name)
            assertThat(updated.following).isEqualTo(true)
            val page = getFollowedTags(null, 1)
            assertThat(page.items.single()).isEqualTo(updated)
            assertThat(page.nextMaxId).isEqualTo("007")
            assertThat(getFollowedTags(page.nextMaxId, 1).nextMaxId).isNull()
            assertThat(unfollowTag(info.name)).isEqualTo(info)
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/tags/новости Bearer token []",
                "POST /api/v1/tags/новости/follow Bearer token []",
                "GET /api/v1/followed_tags Bearer token [limit=1]",
                "GET /api/v1/followed_tags Bearer token [limit=1, max_id=007]",
                "POST /api/v1/tags/новости/unfollow Bearer token []",
            )
        )
    }

    @Test
    fun missingObservationsDoNotDiscardNeighboringTagsOrInventZeroes() = runTest {
        val absent = tag.replace("\"history\":[],", "")
        val unknown = tag.replace("[]", "null")
        val days = (0..6).joinToString { """{"day":"${1728000000L + it * 86400L}","uses":"$it"}""" }
        val valid = tag.replace("[]", "[$days]")
        val missingIndex = 4
        val missing = valid.replace(",\"uses\":\"4\"", "")
        requests(Reply(absent), Reply(unknown), Reply("[$valid,$missing,$valid]")) {
            assertThat(getTag("новости").history.size).isEqualTo(0)
            assertThat(getTag("новости").history.size).isEqualTo(0)
            val tags = getTrendingTags(0, 3)
            assertThat(tags.map { it.history[missingIndex].uses }).isEqualTo(listOf("4", "", "4"))
        }
    }

    @Test
    fun tagTimelineUsesCapturedOriginAndTokenAndRejectsInvalidGeneration() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val reads = ConcurrentLinkedQueue<String>()
        server.createContext("/") { exchange ->
            reads.add("${exchange.requestURI.path} ${exchange.requestHeaders.getFirst("Authorization")}")
            exchange.sendResponseHeaders(HTTP_OK, 2)
            exchange.responseBody.use { it.write("[]".toByteArray()) }
        }
        server.start()
        try {
            var current = true
            val api = TackleAuthorizedApi({ error("replacement origin") }, { error("replacement token") })
            val session = com.sedsoftware.tackle.domain.api.PostRequest("topic", "http://127.0.0.1:${server.address.port}", "captured") { current }
            kotlinx.coroutines.withContext(session) {
                api.getHashTagTimeline("topic", null, null, null, null, null, null, limit = 1)
                current = false
                assertFailsWith<IllegalStateException> {
                    api.getHashTagTimeline("topic", null, null, null, null, null, null, limit = 1)
                }
            }
            assertThat(reads.toList()).isEqualTo(listOf("/api/v1/timelines/tag/topic Bearer captured"))
        } finally {
            server.stop(0)
        }
    }

    private val tag = """{"name":"новости","url":"https://example.org/tags/новости","history":[],"following":false}"""

    private data class Reply(val body: String, val code: Int = HTTP_OK, val next: Boolean = false)

    private suspend fun requests(vararg replies: Reply, block: suspend DiscoveryApi.() -> Unit): List<String> {
        val queue = ConcurrentLinkedQueue(replies.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val query = exchange.requestURI.rawQuery?.split('&').orEmpty().map { URLDecoder.decode(it, "UTF-8") }.sorted()
            calls.add("${exchange.requestMethod} ${exchange.requestURI.path} $auth $query")
            val reply = queue.poll() ?: Reply("{}", HTTP_BAD_METHOD)
            if (reply.next) exchange.responseHeaders.set("Link", "<https://other.example/?max_id=007>; rel=\"next\"")
            val bytes = reply.body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleDiscoveryApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).block()
            return calls.toList()
        } finally {
            server.stop(0)
        }
    }
}
