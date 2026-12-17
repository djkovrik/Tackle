package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class StatusActionsApiTest {
    private val account = File("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json").readText()

    @Test
    fun quotePagesFollowLinkAndPreserveStatusIds() = runTest {
        val path = "/api/v1/statuses/003/quotes"
        val fixture = quoteFixture("003", "004")
        checkRequests(mapOf(path to "[$fixture]", "$path?max_id=007" to "[]")) {
            val first = getQuotes("003")
            assertThat(first.items.single().id).isEqualTo("004")
            assertThat(first.items.single().quote?.quotedStatusId).isEqualTo("003")
            assertThat(first.nextMaxId).isEqualTo("007")
            val last = getQuotes("003", first.nextMaxId)
            assertThat(last.items).isEmpty()
            assertThat(last.nextMaxId).isNull()
        }
    }

    @Test
    fun favouritesUseTheServerCursorInsteadOfAnAccountId() = runTest {
        checkPages("statuses/003/favourited_by") { cursor -> getFavouritedBy("003", cursor) }
    }

    @Test
    fun boostsUseTheServerCursorInsteadOfAnAccountId() = runTest {
        checkPages("statuses/003/reblogged_by") { cursor -> getRebloggedBy("003", cursor) }
    }

    @Test
    fun endorsementsFollowTheServerCursor() = runTest {
        checkPages("endorsements") { cursor -> getEndorsements(cursor) }
    }

    @Test
    fun endorsementsAcceptAccountsWithoutGroupFlag() = runTest {
        val legacy = JsonObject(Json.parseToJsonElement(account).jsonObject - "group")
        checkRequests(mapOf("/api/v1/endorsements" to "[$legacy]")) {
            assertThat(getEndorsements().items.single().group).isEqualTo(false)
        }
    }

    @Test
    fun emptyEndorsementsHaveNoNextPage() = runTest {
        checkRequests(mapOf("/api/v1/endorsements" to "[]")) {
            val page = getEndorsements()
            assertThat(page.items).isEmpty()
            assertThat(page.nextMaxId).isNull()
        }
    }

    @Test
    fun unavailableEndorsementsKeepTheServerCode() = runTest {
        val error = """{"error":"Record not found"}"""
        checkRequests(mapOf("/api/v1/endorsements" to error), HTTP_NOT_FOUND) {
            val failure = assertFailsWith<TackleException.RemoteServerException> { getEndorsements() }
            assertThat(failure.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun bothAccountListsUseTheRelationshipCursorInsteadOfAnAccountId() = runTest {
        checkPages("accounts/003/followers") { cursor -> accountConnections("003", followers = true, maxId = cursor) }
        checkPages("accounts/003/following") { cursor -> accountConnections("003", followers = false, maxId = cursor) }
    }

    @Test
    fun lookupReturnsLocalIdsForBothMovedAccountAndDestination() = runTest {
        val acct = "old@remote.example"
        val destination = Json.parseToJsonElement(account).jsonObject
        val original = JsonObject(destination + mapOf(
            "id" to JsonPrimitive("003"),
            "acct" to JsonPrimitive(acct),
            "moved" to destination,
        ))
        checkRequests(mapOf("/api/v1/accounts/lookup?acct=$acct" to original.toString())) {
            val result = lookupAccount(acct)
            assertThat(result.id).isEqualTo("003")
            assertThat(result.moved?.id).isEqualTo("111111111111111")
            assertThat(result.moved?.moved).isNull()
        }
    }

    @Test
    fun missingAccountKeepsTheCodeForRemoteResolution() = runTest {
        val error = """{"error":"Record not found"}"""
        checkRequests(mapOf("/api/v1/accounts/lookup?acct=unknown@remote.example" to error), HTTP_NOT_FOUND) {
            val failure = assertFailsWith<TackleException.RemoteServerException> { lookupAccount("unknown@remote.example") }
            assertThat(failure.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    private suspend fun checkPages(resource: String, load: suspend TackleAuthorizedApi.(String?) -> AccountPage) {
        val path = "/api/v1/$resource"
        checkRequests(mapOf(path to "[$account]", "$path?max_id=007" to "[]")) {
            val first = load(null)
            assertThat(first.items.single().id).isEqualTo("111111111111111")
            assertThat(first.nextMaxId).isEqualTo("007")
            val last = load(first.nextMaxId)
            assertThat(last.items).isEmpty()
            assertThat(last.nextMaxId).isNull()
        }
    }

    @Test
    fun profilePollAndLanguagePairsUseTheSignedInInstance() = runTest {
        val poll = """{"id":"006","votes_count":2,"voted":true,"own_votes":[0],"options":[{"title":"Rain","votes_count":2}]}"""
        val responses = mapOf(
            "/api/v1/accounts/111111111111111" to account,
            "/api/v1/polls/006" to poll,
            "/api/v1/instance/translation_languages" to """{"en":["ru","de"],"de":["en"]}""",
        )
        checkRequests(responses) {
            assertThat(getAccount("111111111111111").username).isEqualTo("tackle")
            val refreshed = getPoll("006")
            assertThat(refreshed.options.single().votesCount).isEqualTo(2L)
            assertThat(refreshed.ownVotes).isEqualTo(listOf(0))
            assertThat(getTranslationLanguages()).isEqualTo(mapOf("en" to listOf("ru", "de"), "de" to listOf("en")))
        }
    }

    @Test
    fun inaccessibleStatusAndUnavailablePollKeepTheServerCode() = runTest {
        val error = """{"error":"Record not found"}"""
        val responses = mapOf("/api/v1/statuses/003/favourited_by" to error, "/api/v1/polls/006" to error)
        checkRequests(responses, HTTP_NOT_FOUND) {
            val status = assertFailsWith<TackleException.RemoteServerException> { getFavouritedBy("003") }
            val poll = assertFailsWith<TackleException.RemoteServerException> { getPoll("006") }
            assertThat(status.code).isEqualTo(HTTP_NOT_FOUND)
            assertThat(poll.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    private suspend fun checkRequests(
        responses: Map<String, String>,
        code: Int = HTTP_OK,
        block: suspend TackleAuthorizedApi.() -> Unit,
    ) {
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path + exchange.requestURI.query?.let { "?$it" }.orEmpty()
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} $path $auth")
            if (exchange.requestURI.query == null && responses.containsKey("$path?max_id=007")) {
                exchange.responseHeaders.set("Link", """<https://example.org$path?max_id=007>; rel="next"""")
            }
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = responses[path].orEmpty().encodeToByteArray()
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).block()
            assertThat(requests.toList()).isEqualTo(responses.keys.map { "GET $it Bearer token" })
        } finally {
            server.stop(0)
        }
    }
}
