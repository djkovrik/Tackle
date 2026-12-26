package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.AlertRule
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import com.sun.net.httpserver.HttpServer
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class AlertsApiTest : JsonBasedTest() {
    private val grouped = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v2_notifications.json")
    private val accounts = grouped.getValue("accounts").jsonArray
    private val post = grouped.getValue("statuses").jsonArray.single()
    private val single = JsonObject(grouped + ("notification_groups" to JsonArray(grouped.getValue("notification_groups").jsonArray.take(1))))
    private val next = """<https://other.example/?max_id=00%37>; rel="next""""
    private val v1 = "/api/v1/notifications"
    private val v2 = "/api/v2/notifications"
    private val request = "$v1/requests"
    private val key = "opaque%2Fgroup"
    private val unreadCount = 3
    private val requestCount = 12
    private val notificationId = "124000000000000049"

    @Test
    fun groupUsesOpaquePathAndLinkWhileMarkersUseNotificationId() = runTest {
        val marker = """{"notifications":{"last_read_id":$notificationId,"version":2}}"""
        withServer(
            Reply("GET $v2?types[]=quote", single.toString(), link = next),
            Reply("GET $v2?types[]=quote&max_id=007", single.toString()),
            Reply("GET $v2/$key", single.toString()),
            Reply("GET $v2/$key/accounts", accounts.toString(), link = next),
            Reply("GET $v2/$key/accounts?max_id=007", "[]"),
            Reply("GET $v2/unread_count?exclude_types[]=follow_request", """{"count":$unreadCount}"""),
            Reply("GET /api/v1/markers?timeline[]=notifications", marker),
            Reply("POST /api/v1/markers notifications[last_read_id]=$notificationId", marker),
            Reply("POST $v2/$key/dismiss", "{}"),
            Reply("POST $v1/clear", "{}"),
        ) {
            val page = alerts("quote")
            assertThat(page.grouped).isTrue()
            assertThat(alerts("quote", page.nextMaxId).nextMaxId).isNull()
            val row = page.items.single()
            assertThat(alert(row.key, row.grouped).status?.id).isEqualTo("124000000000000031")
            val participants = alertAccounts(row.key)
            assertThat(participants.items.single().id).isEqualTo("124000000000000021")
            assertThat(alertAccounts(row.key, participants.nextMaxId).items).isEmpty()
            assertThat(unreadAlerts(page.grouped)).isEqualTo(unreadCount)
            val timeline = MarkerTimeline.NOTIFICATIONS
            assertThat(getMarker(timeline)?.lastReadId).isEqualTo(notificationId)
            assertThat(saveMarker(timeline, row.notificationId).lastReadId).isEqualTo(notificationId)
            dismissAlert(row.key, row.grouped)
            clearAlerts()
        }
    }

    @Test
    fun legacyServerKeepsV1ForPagingAndActionsAndCanLackCount() = runTest {
        val legacy = """{"id":$notificationId,"type":"mention","account":${accounts.single()},"status":$post}"""
        withServer(
            Reply("GET $v2?types[]=mention", "{}", HTTP_NOT_FOUND),
            Reply("GET $v1?types[]=mention", "[$legacy]", link = next),
            Reply("GET $v1?types[]=mention&max_id=007", "[]"),
            Reply("GET $v1/$notificationId", legacy),
            Reply("GET $v1/unread_count?exclude_types[]=follow_request", "{}", HTTP_NOT_FOUND),
            Reply("POST $v1/$notificationId/dismiss", "{}"),
        ) {
            val page = alerts("mention")
            assertThat(page.grouped).isFalse()
            assertThat(alerts("mention", page.nextMaxId, page.grouped).items).isEmpty()
            val row = page.items.single()
            assertThat(row.grouped).isFalse()
            assertThat(alert(row.key, row.grouped).status?.filtered?.size).isEqualTo(1)
            assertThat(unreadAlerts(row.grouped)).isNull()
            dismissAlert(row.key, row.grouped)
        }
    }

    @Test
    fun unexpectedStatusesAndMissingLaterPageNeverSwitchProtocols() = runTest {
        val failures = listOf(HTTP_UNAUTHORIZED, HTTP_FORBIDDEN, HttpStatusCode.TooManyRequests.value, HTTP_UNAVAILABLE)
        withServer(
            Reply("GET $v2", "{}", HTTP_UNAUTHORIZED),
            Reply("GET $v2", "{}", HTTP_FORBIDDEN),
            Reply("GET $v2", "{}", HttpStatusCode.TooManyRequests.value),
            Reply("GET $v2", "{}", HTTP_UNAVAILABLE),
            Reply("GET $v2?max_id=007", "{}", HTTP_NOT_FOUND),
            Reply("GET $v2/unread_count?exclude_types[]=follow_request", "{}", HTTP_UNAVAILABLE),
        ) {
            failures.forEach { code ->
                assertThat(assertFailsWith<TackleException.RemoteServerException> { alerts() }.code).isEqualTo(code)
            }
            assertThat(assertFailsWith<TackleException.RemoteServerException> { alerts(maxId = "007") }.code).isEqualTo(HTTP_NOT_FOUND)
            assertThat(assertFailsWith<TackleException.RemoteServerException> { unreadAlerts(true) }.code).isEqualTo(HTTP_UNAVAILABLE)
        }
    }

    @Test
    fun policyAndRequestDetailsPreserveRulesAndLastStatus() = runTest {
        val policy = """{"for_not_following":"accept","for_not_followers":"filter","for_new_accounts":"drop",
                       "for_private_mentions":"accept","for_limited_accounts":"filter"}"""
        val form = "for_not_following=drop&for_not_followers=filter&for_new_accounts=drop&for_private_mentions=accept&for_limited_accounts=filter"
        val item = """{"id":"0042","notifications_count":"$requestCount","account":${accounts.single()},"last_status":$post}"""
        withServer(
            Reply("GET $v2/policy", policy),
            Reply("PATCH $v2/policy $form", policy.replaceFirst("accept", "drop")),
            Reply("GET $request", "[$item]", link = next),
            Reply("GET $request?max_id=007", "[]"),
            Reply("GET $request/0042", item),
        ) {
            val original = alertPolicy()
            assertThat(original.notFollowing).isEqualTo(AlertRule.ACCEPT)
            val updated = original.copy(notFollowing = AlertRule.DROP)
            assertThat(updateAlertPolicy(updated)).isEqualTo(updated)
            val page = alertRequests()
            assertThat(alertRequests(page.nextMaxId).items).isEmpty()
            val detail = alertRequest(page.items.single().id)
            assertThat(detail.count).isEqualTo(requestCount)
            assertThat(detail.lastStatus?.id).isEqualTo("124000000000000031")
        }
    }

    @Test
    fun decisionsUseSeparateRoutesAndMergeCanBePendingAfterEitherAccept() = runTest {
        val pending = Reply("GET $request/merged", """{"merged":false}""")
        val merged = Reply("GET $request/merged", """{"merged":true}""")
        withServer(
            Reply("POST $request/11/accept", "{}"),
            pending,
            merged,
            Reply("POST $request/12/dismiss", "{}"),
            Reply("POST $request/accept id[]=13&id[]=14", "{}"),
            pending,
            merged,
            Reply("POST $request/dismiss id[]=15&id[]=16", "{}"),
        ) {
            respondToAlertRequest("11", true)
            assertThat(alertRequestsMerged()).isFalse()
            assertThat(alertRequestsMerged()).isTrue()
            respondToAlertRequest("12", false)
            respondToAlertRequests(listOf("13", "14"), true)
            assertThat(alertRequestsMerged()).isFalse()
            assertThat(alertRequestsMerged()).isTrue()
            respondToAlertRequests(listOf("15", "16"), false)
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
            requests.add("$auth ${exchange.requestMethod} ${exchange.requestURI.rawPath}$query$form")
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
