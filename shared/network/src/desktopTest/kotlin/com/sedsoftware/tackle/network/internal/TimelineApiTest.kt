package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sun.net.httpserver.HttpServer
import io.ktor.http.headersOf
import java.io.File
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray

class TimelineApiTest {

    @Test
    fun homeTimelineShouldReuseTheNextCursorOnTheAuthenticatedInstance() = runTest {
        checkPagination("timelines/home") { maxId ->
            getHomeTimeline(maxId = maxId, sinceId = null, minId = null, limit = 2)
        }
    }

    @Test
    fun savedTimelinesUseRelationIdsInsteadOfStatusIds() = runTest {
        checkPagination("favourites") { maxId -> favourites(ParamsPagination(maxId = maxId, limit = 2)) }
        checkPagination("bookmarks") { maxId -> bookmarks(ParamsPagination(maxId = maxId, limit = 2)) }
    }

    @Test
    fun publicTimelineShouldKeepLocalAndRemoteFiltersOnTheirRespectivePages() = runTest {
        checkPagination("timelines/public") { maxId ->
            getPublicTimeline(local = null, remote = null, onlyMedia = null, maxId = maxId, sinceId = null, minId = null, limit = 2)
        }
        checkPagination("timelines/public", listOf("local=true")) { maxId ->
            getPublicTimeline(local = true, remote = null, onlyMedia = null, maxId = maxId, sinceId = null, minId = null, limit = 2)
        }
        checkPagination("timelines/public", listOf("remote=true")) { maxId ->
            getPublicTimeline(local = null, remote = true, onlyMedia = null, maxId = maxId, sinceId = null, minId = null, limit = 2)
        }
    }

    @Test
    fun explicitMediaFlagIsStillSerializedWhenRequested() = runTest {
        checkPagination("timelines/public", listOf("local=true", "only_media=false")) { maxId ->
            getPublicTimeline(local = true, remote = null, onlyMedia = false, maxId = maxId, sinceId = null, minId = null, limit = 2)
        }
    }

    @Test
    fun hashtagTimelineShouldKeepTheTagWithoutItsHashOnBothPages() = runTest {
        checkPagination("timelines/tag/новости") { maxId ->
            getHashTagTimeline(
                hashTag = "#новости",
                local = null,
                remote = null,
                onlyMedia = null,
                maxId = maxId,
                sinceId = null,
                minId = null,
                limit = 2,
            )
        }
    }

    @Test
    fun listTimelineShouldKeepTheListIdOnBothPages() = runTest {
        checkPagination("timelines/list/42") { maxId ->
            getListTimeline(listId = "42", maxId = maxId, sinceId = null, minId = null, limit = 2)
        }
    }

    @Test
    fun accountSectionsKeepTheirFilterAndLocalAccountIdAcrossPages() = runTest {
        val filters = mapOf(
            ProfileSection.POSTS to "exclude_replies=true",
            ProfileSection.REPLIES to "exclude_replies=false",
            ProfileSection.MEDIA to "only_media=true",
            ProfileSection.PINNED to "pinned=true",
        )
        filters.forEach { (section, filter) ->
            checkPagination("accounts/003/statuses", listOf(filter)) { maxId ->
                accountStatuses("003", section, ParamsPagination(maxId = maxId, limit = 2))
            }
        }
    }

    @Test
    fun featuredTagUsesTheLocalAuthorAndTagInsteadOfSectionFiltersOnBothPages() = runTest {
        checkPagination("accounts/003/statuses", listOf("tagged=новости")) { maxId ->
            accountStatuses("003", ProfileSection.POSTS, ParamsPagination(maxId = maxId, limit = 2), tagged = "новости")
        }
    }

    @Test
    fun rowActionsUseTheOriginalServerAndTokenAndRejectAnExpiredSession() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v1_timelines_home.json").readText()
        val body = Json.parseToJsonElement(fixture).jsonArray.first().toString().encodeToByteArray()
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI.path} $auth")
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(HTTP_OK, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ error("replacement origin") }, { error("replacement token") })
            val host = "http://127.0.0.1:${server.address.port}"
            var current = true
            withContext(PostRequest("003", host, "original") { current }) {
                api.favouriteStatus("003")
                api.bookmarkStatus("003")
                api.boostStatus("003")
                api.pinStatus("003")
                api.muteStatus("003")
                current = false
                kotlin.test.assertFailsWith<IllegalStateException> { api.unbookmarkStatus("003") }
            }
            val paths = listOf("favourite", "bookmark", "reblog", "pin", "mute")
            assertThat(requests.toList()).isEqualTo(paths.map { "POST /api/v1/statuses/003/$it Bearer original" })
        } finally {
            server.stop(0)
        }
    }

    private suspend fun checkPagination(
        path: String,
        filters: List<String> = emptyList(),
        load: suspend TackleAuthorizedApi.(String?) -> StatusPage,
    ) {
        val fixture = File("src/commonTest/resources/responses/api_v1_timelines_home.json").readText()
        val statuses = Json.parseToJsonElement(fixture).jsonArray
        val previous = "<https://other.example/home?min_id=123>; rel=\"prev\""
        val next = "<https://other.example/home?limit=1&max_id=00%37>; rel=\"next\""
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val query = exchange.requestURI.query.split('&').sorted()
            requests.add("${exchange.requestMethod} ${exchange.requestURI.path} $auth $query")
            val first = requests.size == 1
            exchange.responseHeaders.set("Link", if (first) "$previous, $next" else previous)
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = "[${statuses[if (first) 0 else 1]}]".encodeToByteArray()
            exchange.sendResponseHeaders(HTTP_OK, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            val account = path.startsWith("accounts/")
            val api = TackleAuthorizedApi(
                { if (account) error("Must use the captured origin") else host },
                { if (account) error("Must use the captured token") else "token" },
            )
            suspend fun read(cursor: String?) = if (account) {
                withContext(PostRequest("003", host, "token") { true }) { api.load(cursor) }
            } else api.load(cursor)
            val first = read(null)
            assertThat(first.items.single().id).isEqualTo("114675588373872069")
            assertThat(first.nextMaxId).isEqualTo("007")
            assertThat(first.prevMinId).isEqualTo("123")

            val second = read(first.nextMaxId)
            assertThat(second.items.single().id).isEqualTo("114661298611318729")
            assertThat(second.nextMaxId).isNull()
            val prefix = "GET /api/v1/$path Bearer token"
            val query = filters + "limit=2"
            assertThat(requests.toList()).isEqualTo(
                listOf("$prefix ${query.sorted()}", "$prefix ${(query + "max_id=007").sorted()}")
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun cursorShouldRequireAValidNextLinkAndSupportSeparateHeaders() {
        assertThat(headersOf().nextMaxId()).isNull()
        assertThat(headersOf("Link", "broken; rel=next").nextMaxId()).isNull()
        assertThat(headersOf("Link", "<https://example.org/?max_id=>; rel=next").nextMaxId()).isNull()
        val links = listOf("<https://example.org/?max_id=1>; rel=prev", "<https://example.org/?max_id=a%2Fb>; rel=next")
        assertThat(headersOf("Link" to links).nextMaxId()).isEqualTo("a/b")
    }
}
