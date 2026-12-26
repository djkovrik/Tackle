package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ListsApiTest {
    private val legacy = """{"id":"001","title":"Old"}"""
    private val intermediate = """{"id":"003","title":"Other","replies_policy":"list"}"""
    private val friends = """{"id":"002","title":"Friends","replies_policy":"followed","exclusive":true}"""
    private val updated = """{"id":"002","title":"Коллеги","replies_policy":"none","exclusive":false}"""

    @Test
    fun ownedAndAccountListsPreserveIdsAndDistinguishUnsupportedSettingsFromFalse() = runTest {
        requests(
            Reply("GET lists", "[$legacy,$friends,$intermediate]"),
            Reply("GET lists/002", friends),
            Reply("GET lists/004", """{"id":"004","title":"Future","replies_policy":"unknown","exclusive":true}"""),
            Reply("GET accounts/009/lists", "[$friends]"),
            Reply("GET accounts/010/lists", "[]"),
        ) {
            val expected = MastodonList("002", "Friends", ListRepliesPolicy.FOLLOWED, true)
            assertThat(getLists()).isEqualTo(
                listOf(
                    MastodonList("001", "Old", null, null),
                    expected,
                    MastodonList("003", "Other", ListRepliesPolicy.LIST, null),
                )
            )
            assertThat(getList("002")).isEqualTo(expected)
            assertThat(getList("004")).isEqualTo(MastodonList("004", "Future", null, true))
            assertThat(getAccountLists("009").single()).isEqualTo(expected)
            assertThat(getAccountLists("010")).isEmpty()
        }
    }

    @Test
    fun writesOmitUnsupportedSettingsAndSendExplicitFalseWhenDisablingExclusion() = runTest {
        requests(
            Reply("POST lists", legacy, """{"title":"Old"}"""),
            Reply("PUT lists/001", legacy, """{"title":"Old"}"""),
            Reply("POST lists", intermediate, """{"title":"Other","replies_policy":"list"}"""),
            Reply("POST lists", friends, """{"title":"Friends","replies_policy":"followed","exclusive":true}"""),
            Reply("PUT lists/002", updated, """{"title":"Коллеги","replies_policy":"none","exclusive":false}"""),
            Reply("DELETE lists/002", "{}"),
        ) {
            val old = createList(ParamsList("Old"))
            assertThat(updateList(old.id, ParamsList("Old"))).isEqualTo(old)
            val other = createList(ParamsList("Other", ListRepliesPolicy.LIST))
            assertThat(other.exclusive).isNull()
            val created = createList(ParamsList("Friends", ListRepliesPolicy.FOLLOWED, true))
            assertThat(created).isEqualTo(MastodonList("002", "Friends", ListRepliesPolicy.FOLLOWED, true))
            val result = updateList(created.id, ParamsList("Коллеги", ListRepliesPolicy.NONE, false))
            assertThat(result).isEqualTo(MastodonList("002", "Коллеги", ListRepliesPolicy.NONE, false))
            deleteList(result.id)
        }
    }

    @Test
    fun memberPageCanRetryWithTheSameLinkCursorAndStopOnAnEmptyPage() = runTest {
        val account = File("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json").readText()
        val next = "GET lists/002/accounts?max_id=007"
        requests(
            Reply("GET lists/002/accounts", "[$account]", cursor = "00%37"),
            Reply(next, """{"error":"Unavailable"}""", code = HTTP_UNAVAILABLE),
            Reply(next, "[]"),
        ) {
            val page = getListAccounts("002")
            assertThat(page.items.single().username).isEqualTo("tackle")
            assertThat(page.nextMaxId).isEqualTo("007")
            val error = assertFailsWith<TackleException.RemoteServerException> { getListAccounts("002", page.nextMaxId) }
            assertThat(error.code).isEqualTo(HTTP_UNAVAILABLE)
            val last = getListAccounts("002", page.nextMaxId)
            assertThat(last.items).isEmpty()
            assertThat(last.nextMaxId).isNull()
        }
    }

    @Test
    fun readsUseCapturedSessionAndKeepOpaqueIdsInOnePathSegment() = runTest {
        requests(
            Reply("GET lists", "[]"),
            Reply("GET accounts/00%2F1/lists", "[]"),
            Reply("GET timelines/list/00%2F2?max_id=008", "[]"),
            captured = true,
        ) {
            getLists()
            getAccountLists("00/1")
            getListTimeline("00/2", "008", null, null, null)
        }
    }

    @Test
    fun managementPinsWritesAndVerificationToTheOriginalSessionAndOpaqueListId() = runTest {
        requests(
            Reply("POST lists", legacy, """{"title":"Old"}"""),
            Reply("PUT lists/00%2F1", legacy, """{"title":"Old"}"""),
            Reply("GET lists/00%2F1", legacy),
            Reply("GET lists/00%2F1/accounts", "[]"),
            Reply("DELETE lists/00%2F1/accounts", "{}", """{"account_ids":["009"]}"""),
            Reply("DELETE lists/00%2F1", "{}"),
            captured = true,
        ) {
            createList(ParamsList("Old"))
            updateList("00/1", ParamsList("Old"))
            getList("00/1")
            getListAccounts("00/1")
            removeListAccounts("00/1", listOf("009"))
            deleteList("00/1")
        }
    }

    @Test
    fun selectedListCanRetryAnEmptyTimelineWithoutLosingItsId() = runTest {
        val route = "GET timelines/list/002"
        requests(
            Reply("GET lists", "[$friends]"),
            Reply(route, """{"error":"Unavailable"}""", code = HTTP_UNAVAILABLE),
            Reply(route, "[]"),
        ) {
            val selected = getLists().single()
            suspend fun load() = getListTimeline(selected.id, maxId = null, sinceId = null, minId = null, limit = null)
            val error = assertFailsWith<TackleException.RemoteServerException> { load() }
            assertThat(error.code).isEqualTo(HTTP_UNAVAILABLE)
            val page = load()
            assertThat(page.items).isEmpty()
            assertThat(page.nextMaxId).isNull()
        }
    }

    @Test
    fun membershipChangesSendAccountIdsAndSurfaceRejectedAdds() = runTest {
        val body = """{"account_ids":["009","010"]}"""
        requests(
            Reply("POST lists/002/accounts", """{"error":"Record not found"}""", body, code = HTTP_NOT_FOUND),
            Reply("POST lists/002/accounts", "{}", body),
            Reply("DELETE lists/002/accounts", "{}", body),
        ) {
            val ids = listOf("009", "010")
            val error = assertFailsWith<TackleException.RemoteServerException> { addListAccounts("002", ids) }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
            assertThat(error.message).isEqualTo("Record not found")
            addListAccounts("002", ids)
            removeListAccounts("002", ids)
        }
    }

    @Test
    fun pickerUsesOnlyTheSelectedListAndOneOpaqueAccountId() = runTest {
        val body = """{"account_ids":["00/2"]}"""
        requests(
            Reply("POST lists/00%2F1/accounts", """{"error":"Rejected"}""", body, code = HTTP_UNPROCESSABLE),
            Reply("POST lists/00%2F1/accounts", "{}", body),
            Reply("GET accounts/00%2F2/lists", "[]"),
            Reply("DELETE lists/001/accounts", "{}", body),
            captured = true,
        ) {
            val ids = listOf("00/2")
            val rejection = assertFailsWith<TackleException.RemoteServerException> { addListAccounts("00/1", ids) }
            assertThat(rejection.code).isEqualTo(HTTP_UNPROCESSABLE)
            addListAccounts("00/1", ids)
            getAccountLists(ids.single())
            removeListAccounts("001", ids)
        }
    }

    private data class Reply(
        val route: String,
        val response: String,
        val body: String = "",
        val cursor: String? = null,
        val code: Int = HTTP_OK,
    )

    private suspend fun requests(vararg replies: Reply, captured: Boolean = false, block: suspend TackleAuthorizedApi.() -> Unit) {
        val queue = ConcurrentLinkedQueue(replies.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val bodies = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            calls.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            bodies.add(exchange.requestBody.use { it.readBytes().decodeToString() })
            val reply = queue.poll() ?: Reply("", "{}", code = HTTP_NOT_FOUND)
            reply.cursor?.let { exchange.responseHeaders.set("Link", """<https://other.example/page?max_id=$it>; rel="next"""") }
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = reply.response.encodeToByteArray()
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            if (captured) {
                val api = TackleAuthorizedApi({ error("replacement origin") }, { error("replacement token") })
                var current = true
                withContext(PostRequest("00/2", host, "token") { current }) {
                    api.block()
                    current = false
                    assertFailsWith<IllegalStateException> { api.getLists() }
                    assertFailsWith<IllegalStateException> { api.getAccountLists("00/1") }
                    assertFailsWith<IllegalStateException> { api.getListTimeline("00/2", null, null, null, null) }
                }
            } else {
                TackleAuthorizedApi({ host }, { "token" }).block()
            }
            assertThat(calls.toList()).isEqualTo(replies.map { it.route.replaceFirst(" ", " /api/v1/") + " Bearer token" })
            bodies.zip(replies.toList()).forEach { (body, reply) ->
                if (reply.body.isEmpty()) {
                    assertThat(body).isEmpty()
                } else {
                    assertThat(Json.parseToJsonElement(body)).isEqualTo(Json.parseToJsonElement(reply.body))
                }
            }
        } finally {
            server.stop(0)
        }
    }
}

private const val HTTP_UNPROCESSABLE = 422
