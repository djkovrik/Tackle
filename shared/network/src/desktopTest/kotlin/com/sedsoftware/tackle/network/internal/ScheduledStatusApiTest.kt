package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_NO_CONTENT
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

private const val HTTP_UNPROCESSABLE_ENTITY = 422

class ScheduledStatusApiTest {

    @Test
    fun replyShouldKeepParentAndVisibilityForImmediateAndScheduledPosts() = runTest {
        val bundle = NewStatusBundle.Builder()
            .status("@alex Hello")
            .inReplyToId("007")
            .visibility(StatusVisibility.DIRECT)
            .build()
        val response = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
            .replaceFirst("\"in_reply_to_id\": null", "\"in_reply_to_id\": \"007\"")
        val now = checkRequest("POST", HTTP_OK, response, "/api/v1/statuses") {
            assertThat(sendStatus(bundle).inReplyToId).isEqualTo("007")
        }
        val date = Instant.parse("2030-01-01T00:00:00Z").toEpochMilliseconds()
        val scheduled = bundle.copy(scheduledAtDate = date, scheduledAtHour = 12, scheduledAtMinute = 0)
        val later = checkRequest("POST", HTTP_OK, scheduledReply("\"007\""), "/api/v1/statuses") {
            assertThat(sendStatusScheduled(scheduled).params.inReplyToId).isEqualTo("007")
        }
        listOf(now, later).forEach { body ->
            val request = Json.parseToJsonElement(body).jsonObject
            assertThat(request["in_reply_to_id"]).isEqualTo(JsonPrimitive("007"))
            assertThat(request["visibility"]).isEqualTo(JsonPrimitive("direct"))
            assertThat(request["status"]).isEqualTo(JsonPrimitive("@alex Hello"))
        }
        assertThat(Json.parseToJsonElement(now).jsonObject["scheduled_at"]?.jsonPrimitive?.contentOrNull).isNull()
        assertThat(Json.parseToJsonElement(later).jsonObject.getValue("scheduled_at").jsonPrimitive.content).isNotEmpty()
    }

    @Test
    fun quotesKeepTheTargetAndPolicyForImmediateAndScheduledPosts() = runTest {
        val bundle = NewStatusBundle.Builder().status("Hello").quotedStatusId("007").quoteApprovalPolicy("followers").build()
        val now = checkRequest("POST", HTTP_OK, quoteFixture("007", "009"), "/api/v1/statuses") {
            assertThat(sendStatus(bundle).quote?.quotedStatusId).isEqualTo("007")
        }
        val date = Instant.parse("2030-01-01T00:00:00Z").toEpochMilliseconds()
        val scheduled = bundle.copy(scheduledAtDate = date, scheduledAtHour = 12, scheduledAtMinute = 0)
        val params = """"quoted_status_id":"007","quote_approval_policy":"followers","text":"Later""""
        val result = scheduledResponse.replace("\"text\":\"Later\"", params)
        val later = checkRequest("POST", HTTP_OK, result, "/api/v1/statuses") {
            val received = sendStatusScheduled(scheduled).params
            assertThat(received.quotedStatusId).isEqualTo("007")
            assertThat(received.quoteApprovalPolicy).isEqualTo("followers")
        }
        listOf(now, later).forEach { body ->
            val request = Json.parseToJsonElement(body).jsonObject
            assertThat(request["quoted_status_id"]).isEqualTo(JsonPrimitive("007"))
            assertThat(request["poll"]?.jsonPrimitive?.contentOrNull).isNull()
            assertThat(request["media_ids"]?.jsonPrimitive?.contentOrNull).isNull()
            assertThat(request["quote_approval_policy"]).isEqualTo(JsonPrimitive("followers"))
        }
    }

    @Test
    fun standalonePostShouldNotSendAnEmptyParentId() = runTest {
        val response = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val body = checkRequest("POST", HTTP_OK, response, "/api/v1/statuses") {
            sendStatus(NewStatusBundle.Builder().status("Hello").build())
        }
        assertThat(Json.parseToJsonElement(body).jsonObject["in_reply_to_id"]?.jsonPrimitive?.contentOrNull).isNull()
        assertThat(Json.parseToJsonElement(body).jsonObject["quoted_status_id"]).isNull()
        assertThat(Json.parseToJsonElement(body).jsonObject["quote_approval_policy"]).isNull()
    }

    @Test
    fun scheduledParentShouldAcceptNumericAndNullValues() = runTest {
        checkRequest("GET", HTTP_OK, scheduledReply("113033510050960664")) {
            assertThat(getScheduledStatus("42").params.inReplyToId).isEqualTo("113033510050960664")
        }
        checkRequest("GET", HTTP_OK, scheduledReply("null")) {
            assertThat(getScheduledStatus("42").params.inReplyToId).isEmpty()
        }
    }

    private fun scheduledReply(parent: String) =
        scheduledResponse.replace("\"text\":\"Later\"", "\"text\":\"Later\",\"in_reply_to_id\":$parent")

    @Test
    fun scheduledStatusShouldLoadByIdAndReportWhenNoLongerAvailable() = runTest {
        checkRequest("GET", HTTP_OK, scheduledResponse) {
            val status = getScheduledStatus("42")
            assertThat(status.id).isEqualTo("42")
            assertThat(status.params.text).isEqualTo("Later")
        }
        checkRequest("GET", HTTP_NOT_FOUND, missingResponse) {
            val error = assertFailsWith<TackleException.RemoteServerException> { getScheduledStatus("42") }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun updateShouldSendOnlyUtcTimeAndReturnServerTimeOrValidationFailure() = runTest {
        val timestamp = "2030-02-01T01:02:00Z"
        val body = checkRequest("PUT", HTTP_OK, scheduledResponse) {
            val status = updateScheduledStatus("42", timestamp)
            val serverTime = Instant.parse("2030-02-01T01:03:00Z").toLocalDateTime(TimeZone.currentSystemDefault())
            assertThat(status.scheduledAt).isEqualTo(serverTime)
        }
        assertThat(Json.parseToJsonElement(body)).isEqualTo(Json.parseToJsonElement("""{"scheduled_at":"$timestamp"}"""))
        checkRequest("PUT", HTTP_UNPROCESSABLE_ENTITY, """{"error":"Validation failed"}""") {
            val error = assertFailsWith<TackleException.RemoteServerException> { updateScheduledStatus("42", timestamp) }
            assertThat(error.code).isEqualTo(HTTP_UNPROCESSABLE_ENTITY)
        }
        checkRequest("PUT", HTTP_NOT_FOUND, missingResponse) {
            val error = assertFailsWith<TackleException.RemoteServerException> { updateScheduledStatus("42", timestamp) }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun cancelShouldAcceptEmptySuccessAndReportMissingPost() = runTest {
        checkRequest("DELETE", HTTP_OK, "{}") { deleteScheduledStatus("42") }
        checkRequest("DELETE", HTTP_NO_CONTENT, "") { deleteScheduledStatus("42") }
        checkRequest("DELETE", HTTP_NOT_FOUND, missingResponse) {
            val error = assertFailsWith<TackleException.RemoteServerException> { deleteScheduledStatus("42") }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    private val scheduledResponse = """{"id":"42","scheduled_at":"2030-02-01T01:03:00Z","params":{"text":"Later"},"media_attachments":[]}"""
    private val missingResponse = """{"error":"Record not found"}"""

    private suspend fun checkRequest(
        method: String,
        code: Int,
        response: String,
        path: String = "/api/v1/scheduled_statuses/42",
        action: suspend TackleAuthorizedApi.() -> Unit,
    ): String {
        val requests = ConcurrentLinkedQueue<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            val body = exchange.requestBody.bufferedReader().use { it.readText() }
            requests.add(Request("${exchange.requestMethod} ${exchange.requestURI}", auth, "", body))
            val bytes = response.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, if (bytes.isEmpty()) -1L else bytes.size.toLong())
            exchange.responseBody.use { if (bytes.isNotEmpty()) it.write(bytes) }
        }
        server.start()
        try {
            TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).action()
            val request = requests.single()
            assertThat(request.route).isEqualTo("$method $path")
            assertThat(request.auth).isEqualTo("Bearer token")
            return request.body
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun scheduledStatusesShouldRetryTheNextLinkCursorOnTheAuthenticatedInstance() = runTest {
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
            val (code, body) = when (requests.size) {
                1 -> {
                    exchange.responseHeaders.set("Link", "<https://other.example/?max_id=007>; rel=\"next\"")
                    HTTP_OK to """[{"id":"42","scheduled_at":"2030-01-15T13:19:00Z",
                        "params":{"text":"Later","media_ids":null,"sensitive":null},"media_attachments":[]}]"""
                }
                2 -> HTTP_UNAVAILABLE to """{"error":"Unavailable"}"""
                else -> HTTP_OK to "[]"
            }
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            val first = api.getScheduledStatuses(null)
            assertThat(first.items.single().id).isEqualTo("42")
            assertThat(first.items.single().params.text).isEqualTo("Later")
            assertThat(first.nextMaxId).isEqualTo("007")
            val error = assertFailsWith<TackleException.RemoteServerException> { api.getScheduledStatuses(first.nextMaxId) }
            assertThat(error.code).isEqualTo(HTTP_UNAVAILABLE)
            val last = api.getScheduledStatuses(first.nextMaxId)
            assertThat(last.items).isEmpty()
            assertThat(last.nextMaxId).isNull()
            val route = "GET /api/v1/scheduled_statuses"
            val next = "$route?max_id=007 Bearer token"
            assertThat(requests.toList()).isEqualTo(listOf("$route Bearer token", next, next))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun lostResponseRetryAndSeparateIdenticalPostsHaveDifferentSubmissionSemantics() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val keys = ConcurrentLinkedQueue<String>()
        val bodies = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/statuses") { exchange ->
            bodies.add(exchange.requestBody.use { it.readBytes().decodeToString() })
            keys.add(exchange.requestHeaders.getFirst("Idempotency-Key").orEmpty())
            // The first submission was accepted but the client did not receive its result.
            val code = if (keys.size == 1) HTTP_UNAVAILABLE else HTTP_OK
            val response = if (code == HTTP_OK) fixture else """{"error":"Unavailable"}"""
            val bytes = response.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            val text = "@alice@social.example @alice Hello"
            val first = NewStatusBundle.Builder().visibility(StatusVisibility.DIRECT).status(text).build()
            assertFailsWith<TackleException.RemoteServerException> { api.sendStatus(first) }
            api.sendStatus(first)
            val second = first.copy()
            api.sendStatus(second)
            assertThat(keys.first()).isNotEmpty()
            assertThat(keys.toList()).isEqualTo(listOf(first.idempotencyKey, first.idempotencyKey, second.idempotencyKey))
            assertThat(keys.distinct().size).isEqualTo(2)
            val request = Json.parseToJsonElement(bodies.distinct().single()).jsonObject
            assertThat(request["status"]).isEqualTo(JsonPrimitive(text))
            assertThat(request["visibility"]).isEqualTo(JsonPrimitive("direct"))
            assertThat(request["in_reply_to_id"]?.jsonPrimitive?.contentOrNull).isNull()
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun scheduledPostShouldKeepItsIdempotencyKeyOnRetryAndAcceptPublicParams() = runTest {
        val instant = Instant.parse("2030-01-15T13:19:00Z")
        val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
        val bundle = NewStatusBundle.Builder()
            .status("Later")
            .scheduledAtDate(local.date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
            .scheduledAtHour(local.hour)
            .scheduledAtMinute(local.minute)
            .build()
        val requests = ConcurrentLinkedQueue<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders
            requests.add(
                Request(
                    "${exchange.requestMethod} ${exchange.requestURI}",
                    headers.getFirst("Authorization").orEmpty(),
                    headers.getFirst("Idempotency-Key").orEmpty(),
                    exchange.requestBody.bufferedReader().use { it.readText() },
                )
            )
            val (code, body) = if (requests.size == 1) {
                HTTP_UNAVAILABLE to """{"error":"Unavailable"}"""
            } else {
                HTTP_OK to """{"id":"42","scheduled_at":"$instant","params":{"text":"Later"},"media_attachments":[]}"""
            }
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            val error = assertFailsWith<TackleException.RemoteServerException> { api.sendStatusScheduled(bundle) }
            assertThat(error.code).isEqualTo(HTTP_UNAVAILABLE)
            val result = api.sendStatusScheduled(bundle)
            assertThat(result.id).isEqualTo("42")
            assertThat(result.scheduledAt).isEqualTo(local)
            assertThat(result.params.text).isEqualTo("Later")

            val first = requests.first()
            assertThat(requests.toList()).isEqualTo(listOf(first, first))
            assertThat(first.route).isEqualTo("POST /api/v1/statuses")
            assertThat(first.auth).isEqualTo("Bearer token")
            assertThat(first.key).isNotEmpty()
            api.sendStatusScheduled(bundle.copy())
            assertThat(requests.map { it.key }.distinct().size).isEqualTo(2)
            val body = Json.parseToJsonElement(first.body).jsonObject
            assertThat(body["in_reply_to_id"]?.jsonPrimitive?.contentOrNull).isNull()
            assertThat(body.getValue("status").jsonPrimitive.content).isEqualTo("Later")
            assertThat(body.getValue("scheduled_at").jsonPrimitive.content).isEqualTo(instant.toString())
        } finally {
            server.stop(0)
        }
    }

    private data class Request(val route: String, val auth: String, val key: String, val body: String)
}
