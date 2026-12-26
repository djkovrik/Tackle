@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
class InstanceNavigationTest : NavigationTestSession() {
    override val mainDispatcher = Dispatchers.Main.immediate
    private val timeoutMs = 10.seconds.inWholeMilliseconds
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    override var credentials = super.credentials
        private set
    private val writes = CopyOnWriteArrayList<String>()
    private val readBy = mutableSetOf<String>()
    private val reactedBy = mutableSetOf<String>()
    private val policyFailures = ArrayDeque<Int>()
    private var longList = false
    private var failReload = false
    private var publishAll = false
    private val announcements = "/api/v1/announcements"
    private val dismiss = "POST $announcements/007/dismiss"
    private val reaction = "$announcements/007/reactions/👍"
    private val chip = "instance-reaction-007-👍"

    @Test
    fun publishedDocumentsExpandInsideTheServerOverview() = withServer(allDocuments = true) {
        enter("A") {
            clickOverview("instance-document-EXTENDED_DESCRIPTION")
            overview("Weekend rides")
            clickOverview("instance-document-PRIVACY_POLICY")
            overview("No tracking")
            clickOverview("instance-document-TERMS_OF_SERVICE")
            overview("No spam")
        }
    }

    @Test
    fun documentsFailIndependentlyAndPolicyCanBeRetriedInPlace() = withServer {
        enter("A") {
            overview("Cycling community")
            overview("Be kind")
            overview("Sign in again to continue.")
            overview("Too many requests. Try again later.")
            overview("Not published or not supported by this server.")
            clickOverview("instance-retry-PRIVACY_POLICY")
            overview("Couldn’t load this section.")
            clickOverview("instance-retry-PRIVACY_POLICY")
            clickOverview("instance-document-PRIVACY_POLICY")
            overview("No tracking")
            overview("Be kind")
            overview("Cycling community")
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithContentDescription("Home menu").assertIsDisplayed().assertIsFocused()
        }
    }

    @Test
    fun retryStaysVisibleAtEndOfListAndOnlyReloadsAfterAcknowledgedWrite() {
        longList = true
        withServer {
            enter("A") {
                click("instance-announcements")
                val list = onNodeWithTag("instance-announcements-list")
                list.performScrollToNode(hasTestTag(chip))
                click(chip)
                visible("Couldn’t load this section.")
                click("instance-retry-ANNOUNCEMENTS")
                awaitLoaded()
                list.performScrollToNode(hasTestTag(chip))
                onNodeWithTag(chip).assertIsSelected()
                assertEquals(listOf("A PUT $reaction"), writes.toList())
            }
        }
    }

    @Test
    fun readSurvivesNewSessionsAndReactionRetryOnlyChangesTheSignedInAccount() = withServer {
        enter("A") {
            openAnnouncements()
            click("instance-read-007")
            visible("Read")
            visible("Maintenance tonight")
            click(chip)
            visible("Couldn’t confirm your change.")
            onNodeWithTag(chip).assertIsNotSelected()
            assertEquals(listOf("A $dismiss", "A PUT $reaction"), writes.toList())
            click("instance-retry-write")
            awaitLoaded()
            assertEquals(listOf("A $dismiss", "A PUT $reaction"), writes.toList())
            click(chip)
            visible("👍 1")
            onNodeWithTag(chip).assertIsSelected()
        }
        enter("B") {
            openAnnouncements()
            visible("Unread")
            visible("👍 1")
            onNodeWithTag(chip).assertIsNotSelected()
        }
        enter("A") {
            openAnnouncements()
            visible("Read")
            onNodeWithTag("instance-read-007").assertDoesNotExist()
            onNodeWithTag(chip).assertIsSelected()
            click(chip)
            visible("👍")
            onNodeWithTag(chip).assertIsNotSelected()
        }
        enter("A") {
            openAnnouncements()
            visible("Read")
            visible("👍")
            onNodeWithTag(chip).assertIsNotSelected()
        }
        assertEquals(listOf("A $dismiss", "A PUT $reaction", "A PUT $reaction", "A DELETE $reaction"), writes.toList())
    }

    private fun ComposeUiTest.openAnnouncements() {
        click("instance-announcements")
        visible("Maintenance tonight")
    }

    private fun ComposeUiTest.click(tag: String) {
        waitUntil(timeoutMillis = timeoutMs) {
            onAllNodes(hasTestTag(tag) and isEnabled() and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag(tag).performClick()
    }

    private fun ComposeUiTest.visible(text: String) {
        waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(text).assertIsDisplayed()
    }

    private fun ComposeUiTest.overview(text: String) {
        onNodeWithTag("instance-overview-list").performScrollToNode(hasText(text, substring = true))
        onNodeWithText(text, substring = true).assertIsDisplayed()
    }

    private fun ComposeUiTest.clickOverview(tag: String) {
        onNodeWithTag("instance-overview-list").performScrollToNode(hasTestTag(tag))
        click(tag)
        awaitLoaded()
    }

    private fun ComposeUiTest.awaitLoaded() {
        waitUntil(timeoutMillis = timeoutMs) {
            onAllNodes(hasContentDescription("Refresh") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun enter(account: String, block: ComposeUiTest.() -> Unit) {
        credentials = Credentials(id = account, token = "session-$account", username = account)
        withSession(version = 10) {
            openHomeSection("About this server")
            awaitLoaded()
            block()
        }
    }

    override fun testSettings(instance: Instance, own: Account): TackleSettings =
        object : TackleSettings by super.testSettings(instance, own) {
            override var domainNormalized = "http://127.0.0.1:${server.address.port}"
        }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi {
        val token = credentials.token
        val network = NetworkModule(object : NetworkModuleDependencies {
            override val authFlowFactory: CodeAuthFlowFactory get() = error("Already signed in")
            override val domainProvider = { "http://127.0.0.1:${server.address.port}" }
            override val tokenProvider = { token }
        }).authorized
        return object : AuthorizedApi by default {
            override suspend fun getServerInfo() = network.getServerInfo()
            override suspend fun getInstanceDocument(document: InstanceDocument) = network.getInstanceDocument(document)
            override suspend fun getAnnouncements() = network.getAnnouncements()
            override suspend fun dismissAnnouncement(id: String) = network.dismissAnnouncement(id)
            override suspend fun addAnnouncementReaction(id: String, name: String) = network.addAnnouncementReaction(id, name)
            override suspend fun removeAnnouncementReaction(id: String, name: String) = network.removeAnnouncementReaction(id, name)
        }
    }

    private fun withServer(allDocuments: Boolean = false, block: () -> Unit) {
        publishAll = allDocuments
        if (!allDocuments) policyFailures.addAll(listOf(429, 503))
        server.createContext("/", ::respond)
        server.start()
        try {
            block()
        } finally {
            server.stop(0)
        }
    }

    private fun respond(exchange: HttpExchange) {
        val account = when (exchange.requestHeaders.getFirst("Authorization")) {
            "Bearer session-A" -> "A"
            "Bearer session-B" -> "B"
            else -> return exchange.reply(401)
        }
        val request = "${exchange.requestMethod} ${exchange.requestURI.path}"
        if (exchange.requestMethod != "GET") writes.add("$account $request")
        when (request) {
            "GET /api/v2/instance" -> exchange.reply(
                200,
                """{"domain":"example.org","title":"Club","version":"4.4.0","source_url":"","description":"Cycling community",
                    "rules":[{"id":"1","text":"Be kind"}]}""",
            )
            "GET /api/v1/instance/extended_description" ->
                if (publishAll) exchange.document("Weekend rides") else exchange.reply(401)
            "GET /api/v1/instance/terms_of_service" ->
                if (publishAll) exchange.document("No spam") else exchange.reply(404)
            "GET /api/v1/instance/privacy_policy" -> {
                val failure = policyFailures.removeFirstOrNull()
                if (failure != null) exchange.reply(failure) else exchange.document("No tracking")
            }
            "GET $announcements" -> if (failReload) {
                failReload = false
                exchange.reply(503)
            } else {
                exchange.reply(200, announcement(account))
            }
            dismiss -> {
                readBy.add(account)
                exchange.reply(200)
            }
            "PUT $reaction" -> if (!longList && writes.count { it == "$account $request" } == 1) {
                exchange.reply(503)
            } else {
                failReload = longList
                reactedBy.add(account)
                exchange.reply(200)
            }
            "DELETE $reaction" -> {
                reactedBy.remove(account)
                exchange.reply(200)
            }
            else -> exchange.reply(404)
        }
    }

    private fun announcement(account: String): String {
        val emoji = """{"name":"👍","count":${reactedBy.size},"me":${account in reactedBy}}"""
        val reactions = if (reactedBy.isEmpty()) "[]" else "[$emoji]"
        val earlier = if (longList) (1..30).joinToString(postfix = ",") {
            """{"id":"$it","content":"Previous notice $it","read":true}"""
        } else ""
        return """[$earlier{"id":"007","content":"<p>Maintenance tonight</p>","read":${account in readBy},"reactions":$reactions}]"""
    }

    private fun HttpExchange.document(text: String) = reply(200, """{"content":"<p>$text</p>"}""")

    private fun HttpExchange.reply(code: Int, json: String = "{}") {
        responseHeaders.set("Content-Type", "application/json")
        val bytes = json.encodeToByteArray()
        sendResponseHeaders(code, bytes.size.toLong())
        responseBody.use { it.write(bytes) }
    }
}
