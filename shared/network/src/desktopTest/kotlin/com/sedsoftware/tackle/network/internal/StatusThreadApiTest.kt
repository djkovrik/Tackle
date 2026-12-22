package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.network.mapper.PollMapper
import com.sedsoftware.tackle.network.response.PollResponse
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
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
        checkRequests(HTTP_OK, mapOf("" to status("003"), "/context" to context)) {
            assertThat(getStatus("003").id).isEqualTo("003")
            val result = getStatusContext("003")
            assertThat(result.ancestors.map { it.id }).isEqualTo(listOf("2", "1"))
            assertThat(result.descendants.single().id).isEqualTo("4")
        }
    }

    @Test
    fun missingOrPrivateStatusShouldKeepNotFoundCodeForBothRequests() = runTest {
        val missing = """{"error":"Record not found"}"""
        checkRequests(HTTP_NOT_FOUND, mapOf("" to missing, "/context" to missing)) {
            val statusError = assertFailsWith<TackleException.RemoteServerException> { getStatus("003") }
            val contextError = assertFailsWith<TackleException.RemoteServerException> { getStatusContext("003") }
            assertThat(statusError.code).isEqualTo(HTTP_NOT_FOUND)
            assertThat(contextError.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun historyShouldUseBearerTokenAndKeepServerOrder() = runTest {
        val history = File("src/commonTest/resources/responses/api_v1_statuses_history.json").readText()
        checkRequests(HTTP_OK, mapOf("/history" to history)) {
            val revisions = getStatusHistory("003")
            assertThat(revisions.map { it.contentAsPlainText }).isEqualTo(listOf("First", "Second", "Current :sun:"))
        }
    }

    @Test
    fun inaccessibleHistoryShouldKeepNotFoundCode() = runTest {
        checkRequests(HTTP_NOT_FOUND, mapOf("/history" to """{"error":"Record not found"}""")) {
            val error = assertFailsWith<TackleException.RemoteServerException> { getStatusHistory("003") }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun authorSourceRetainsPlainTextAndWarning() = runTest {
        val source = """{"id":"003","text":"<literal> &amp;\n@friend","spoiler_text":"Rain"}"""
        checkRequests(HTTP_OK, mapOf("/source" to source)) {
            assertThat(getStatusSource("003")).isEqualTo(StatusSource("003", "<literal> &amp;\n@friend", "Rain"))
        }
        checkRequests(HTTP_NOT_FOUND, mapOf("/source" to """{"error":"Record not found"}""")) {
            val error = assertFailsWith<TackleException.RemoteServerException> { getStatusSource("003") }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun interactionPolicyAndRevocationTargetTheCorrectStatuses() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val policy = """{"automatic":["followers"],"manual":[],"current_user":"automatic"}"""
        val result = fixture.replaceFirst("{", """{"quote_approval":$policy,"quotes_count":2,""")
        val body = checkRequests(HTTP_OK, mapOf("/interaction_policy" to result), method = "PUT") {
            val updated = updateQuotePolicy("003", "followers")
            assertThat(updated.quoteApproval?.automatic).isEqualTo(listOf("followers"))
            assertThat(updated.quotesCount).isEqualTo(2)
        }
        assertThat(Json.parseToJsonElement(body)).isEqualTo(Json.parseToJsonElement("""{"quote_approval_policy":"followers"}"""))
        val path = "/quotes/004/revoke"
        checkRequests(HTTP_OK, mapOf(path to fixture), method = "POST") {
            assertThat(revokeQuote("003", "004").id).isEqualTo("113033510050960664")
        }
        checkRequests(HTTP_NOT_FOUND, mapOf(path to """{"error":"Record not found"}"""), method = "POST") {
            val error = assertFailsWith<TackleException.RemoteServerException> { revokeQuote("003", "004") }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun updatePreservesMediaOrderAndKeepsSensitivityIndependent() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val edit = StatusUpdate("Updated", "", true, listOf("02", "01"), language = "en")
        val body = checkRequests(HTTP_OK, mapOf("" to fixture), method = "PUT") {
            assertThat(updateStatus("003", edit).id).isEqualTo("113033510050960664")
        }
        val expected = """{"status":"Updated","spoiler_text":"","sensitive":true,"language":"en","media_ids":["02","01"]}"""
        assertThat(Json.parseToJsonElement(body)).isEqualTo(Json.parseToJsonElement(expected))
    }

    @Test
    fun updateSendsRemainingPollTimeAndPropagatesRejection() = runTest {
        val remainingSeconds = 3600L
        val deadline = Clock.System.now().epochSeconds + remainingSeconds
        val poll = PollMapper.map(Json.decodeFromString<PollResponse>(
            """{"multiple":true,"hide_totals":true,"options":[{"title":"A","votes_count":null},{"title":"B","votes_count":null}]}"""
        )).copy(expiresAtEpochMillis = deadline * 1000)
        val edit = StatusUpdate("Question", "CW", false, emptyList(), poll)
        val body = checkRequests(422, mapOf("" to """{"error":"Too long"}"""), method = "PUT") {
            val error = assertFailsWith<TackleException.RemoteServerException> { updateStatus("003", edit) }
            assertThat(error.code).isEqualTo(422)
        }
        val fields = Json.parseToJsonElement(body).jsonObject
        val duration = fields.getValue("poll").jsonObject.getValue("expires_in").jsonPrimitive.long
        assertThat(duration in (deadline - Clock.System.now().epochSeconds - 1)..remainingSeconds).isEqualTo(true)
        val expected = """
            {"status":"Question","spoiler_text":"CW","sensitive":false,
             "poll":{"options":["A","B"],"multiple":true,"hide_totals":true,"expires_in":$duration}}
        """
        assertThat(fields).isEqualTo(Json.parseToJsonElement(expected).jsonObject)
    }

    @Test
    fun editingTextKeepsHideTotalsIndependentOfMissingCounts() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val deadline = Clock.System.now().toEpochMilliseconds() + 3600000L
        for (hidden in listOf(false, true)) {
            for (count in listOf("", ""","votes_count":null""", ""","votes_count":0""")) {
                val raw = """{"hide_totals":$hidden,"options":[{"title":"A"$count},{"title":"B"$count}]}"""
                val poll = PollMapper.map(Json.decodeFromString<PollResponse>(raw)).copy(expiresAtEpochMillis = deadline)
                val edit = StatusUpdate("Changed", "", false, emptyList(), poll)
                val body = checkRequests(HTTP_OK, mapOf("" to fixture), method = "PUT") { updateStatus("003", edit) }
                val fields = Json.parseToJsonElement(body).jsonObject.getValue("poll").jsonObject
                assertThat(fields.getValue("hide_totals").jsonPrimitive.content).isEqualTo(hidden.toString())
            }
        }
    }

    private suspend fun checkRequests(
        code: Int,
        responses: Map<String, String>,
        method: String = "GET",
        action: suspend TackleAuthorizedApi.() -> Unit,
    ): String {
        val route = "/api/v1/statuses/003"
        val requests = ConcurrentLinkedQueue<String>()
        val bodies = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            bodies.add(exchange.requestBody.readBytes().decodeToString())
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            val body = responses[exchange.requestURI.path.removePrefix(route)].orEmpty()
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).action()
            assertThat(requests.toList()).isEqualTo(responses.keys.map { "$method $route$it Bearer token" })
            return bodies.first()
        } finally {
            server.stop(0)
        }
    }
}
