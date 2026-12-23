@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
abstract class AlertsHttpSession : NavigationTestSession() {
    override val mainDispatcher = Dispatchers.Main.immediate
    protected val timeoutMs = 10.seconds.inWholeMilliseconds
    private lateinit var server: HttpServer
    protected val calls = CopyOnWriteArrayList<String>()
    protected open val networkRelationships = false
    protected val replies = mutableMapOf<String, () -> Reply>()

    protected data class Reply(val json: String, val code: Int = HTTP_OK, val link: String? = null)

    override fun testSettings(
        instance: com.sedsoftware.tackle.domain.model.Instance,
        own: com.sedsoftware.tackle.domain.model.Account,
    ) = object : com.sedsoftware.tackle.domain.api.TackleSettings by super.testSettings(instance, own) {
        override var domainNormalized = "http://127.0.0.1:${server.address.port}"
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi {
        val network = NetworkModule(object : NetworkModuleDependencies {
            override val authFlowFactory: CodeAuthFlowFactory get() = error("Already signed in")
            override val domainProvider = { "http://127.0.0.1:${server.address.port}" }
            override val tokenProvider = { "fixture" }
        })
        return object : AuthorizedApi by network.authorized {
            override suspend fun verifyCredentials() = default.verifyCredentials()
            override suspend fun getPreferences() = default.getPreferences()
            override suspend fun getRelationships(ids: List<String>) =
                if (networkRelationships) network.authorized.getRelationships(ids) else default.getRelationships(ids)
            override suspend fun getSafetyRelationship(id: String) = default.getSafetyRelationship(id)
            override suspend fun getFamiliarFollowers(id: String) = default.getFamiliarFollowers(id)
        }
    }

    protected fun withAlerts(block: ComposeUiTest.() -> Unit) {
        replies.putIfAbsent("GET /api/v1/markers?timeline[]=home") { Reply("""{"home":{"last_read_id":"42","version":1}}""") }
        replies.putIfAbsent("GET /api/v1/timelines/home") { Reply("[${status(42)}]") }
        replies.putIfAbsent("GET /api/v1/markers?timeline[]=notifications") { Reply("{}") }
        replies.putIfAbsent("GET /api/v1/follow_requests") { Reply("[]") }
        replies.putIfAbsent("GET /api/v2/notifications") { Reply(groups()) }
        replies.putIfAbsent("GET /api/v2/notifications/unread_count") { Reply("""{"count":3}""") }
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/", ::respond)
        server.start()
        try {
            withSession(version = 10) {
                awaitCall("GET /api/v1/markers?timeline[]=home")
                onNodeWithContentDescription("Notifications").performClick()
                runCatching { block() }.getOrElse { throw AssertionError("Observed HTTP calls: $calls", it) }
            }
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: HttpExchange) {
        val path = "${exchange.requestMethod} ${exchange.requestURI.path}"
        val query = exchange.requestURI.query?.let { "?$it" }.orEmpty()
        val body = exchange.requestBody.use { URLDecoder.decode(it.readBytes().decodeToString(), "UTF-8") }
        calls.add(path + query + if (body.isEmpty()) "" else " $body")
        val reply = (replies[path + query] ?: replies[path])?.invoke() ?: Reply("""{"error":"Not found"}""", HTTP_NOT_FOUND)
        reply.link?.let { exchange.responseHeaders.set("Link", it) }
        exchange.responseHeaders.set("Content-Type", "application/json")
        val bytes = reply.json.encodeToByteArray()
        exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    protected fun ComposeUiTest.awaitTag(tag: String) {
        waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
    }

    protected fun ComposeUiTest.click(tag: String) {
        waitUntil(timeoutMillis = timeoutMs) {
            onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(tag).performClick()
    }

    protected fun ComposeUiTest.choose(trigger: String, label: String) {
        click(trigger)
        val command = hasText(label) and hasAnyAncestor(isPopup())
        waitUntil(timeoutMillis = timeoutMs) { onAllNodes(command).fetchSemanticsNodes().isNotEmpty() }
        onNode(command).performScrollTo().performClick()
    }

    protected fun ComposeUiTest.awaitCall(prefix: String, count: Int = 1) {
        waitUntil(timeoutMillis = timeoutMs) { calls.count { it.startsWith(prefix) } >= count }
        waitForIdle()
    }

    protected fun account(id: Int = 2): String = """
        {"id":"$id","username":"user$id","acct":"user$id","display_name":"Actor $id","note":"",
         "avatar":"","avatar_static":"","header":"","header_static":"","locked":false,"fields":[],"emojis":[],"bot":false,
         "created_at":"2024-01-01T00:00:00.000Z","last_status_at":"2024-01-03","statuses_count":3,"followers_count":0,"following_count":0}
    """.trimIndent()

    protected fun status(id: Int, action: String = "", reblog: String = "null", context: String = "notifications"): String {
        val filter = """{"filter":{"id":"5","title":"Rule $action","context":["$context"],"filter_action":"$action"}}"""
        val filters = if (action.isBlank()) "" else ""","filtered":[$filter]"""
        val image = """{"id":"6","type":"image","url":"https://example.org/photo","description":"Photo $id"}"""
        return """
            {"id":"$id","uri":"https://example.org/users/test/statuses/$id","created_at":"2024-01-03T11:12:13.000Z",
             "account":${account()},"content":"<p>Post $id</p>","visibility":"public","sensitive":false,"spoiler_text":"",
             "reblogs_count":0,"favourites_count":0,"replies_count":0,"reblog":$reblog,
             "media_attachments":[${if (action == "blur") image else ""}]$filters}
        """.trimIndent()
    }

    protected fun group(id: String, key: String, post: Int? = null, type: String = "mention", count: Int = 1): String = """
        {"group_key":"$key","notifications_count":$count,"type":"$type","most_recent_notification_id":$id,
         "latest_page_notification_at":"2024-01-03T11:12:13.000Z","sample_account_ids":["2"],"status_id":$post}
    """.trimIndent()

    protected fun groups(rows: List<String> = emptyList(), posts: List<String> = emptyList()): String = """
        {"accounts":[${account()}],"statuses":[${posts.joinToString()}],"notification_groups":[${rows.joinToString()}]}
    """.trimIndent()
}
