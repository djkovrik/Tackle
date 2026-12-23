@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.coroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory

class FilterExpiryNavigationTest : PostCommandsFixture() {
    private val initial = Instant.parse("2099-12-04T15:17:23Z")
    private val changed = Instant.parse("2099-01-01T01:00:00Z")
    private var filter = Filter(
        "007", "Finale", listOf(FilterContext.HOME), initial, FilterAction.WARN,
        listOf(FilterKeyword("12", "recap", true)), emptyList(),
    )
    private var conflict: ((Filter) -> Filter)? = null
    private val writes = CopyOnWriteArrayList<String>()
    private val homeReads = mutableListOf<Filter>()
    private val wire = NetworkModule(object : NetworkModuleDependencies {
        override val authFlowFactory: CodeAuthFlowFactory get() = error("Signed in")
        override val domainProvider = { error("Expected scoped origin") }
        override val tokenProvider = { error("Expected scoped token") }
    }).authorized

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getFilters() = listOf(filter)

        override suspend fun getFilter(id: String) = filter.also { check(id == it.id) }

        override suspend fun updateFilter(id: String, update: FilterUpdate): Filter {
            // Complete the loopback exchange before yielding this fake API call to the Compose test clock.
            val session = requireNotNull(coroutineContext[PostRequest])
            filter = runBlocking(session) { wire.updateFilter(id, update) }
            conflict?.let { change ->
                conflict = null
                filter = change(filter)
                error("Lost update receipt")
            }
            return filter
        }

        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?): StatusPage {
            homeReads += filter
            val match = FilterResult(filter, listOf("recap"), emptyList())
            val matched = other.copy(contentAsPlainText = "Server match", filtered = listOf(match))
            val neighbor = own.copy(id = "39", contentAsPlainText = "Unmatched recap", filtered = emptyList())
            return StatusPage(listOf(matched, neighbor), null)
        }
    }

    private fun loopback(): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var deadline: Instant? = initial
        server.createContext("/") { exchange ->
            val form = exchange.requestBody.use { URLDecoder.decode(it.readBytes().decodeToString(), "UTF-8") }
            writes += "${exchange.requestMethod} ${exchange.requestURI} $form"
            val fields = form.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            when (fields["expires_in"]) {
                "" -> deadline = null
                "3600" -> deadline = changed
            }
            val reply = """
                {"id":"007","title":"${fields["title"]}","context":["home"],"filter_action":"${fields["filter_action"]}",
                 "expires_at":${deadline?.let { "\"$it\"" } ?: "null"},
                 "keywords":[{"id":"12","keyword":"recap","whole_word":true}]}
            """.trimIndent().encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, reply.size.toLong())
            exchange.responseBody.use { it.write(reply) }
        }
        server.start()
        return server
    }

    @Test
    fun editorPreservesReplacesAndClearsAbsoluteDeadlineAndHomeUsesFreshServerMatches() {
        val server = loopback()
        try {
            origin = "http://127.0.0.1:${server.address.port}"
            mounted { root ->
                fun selected() = assertIs<Child.Filters>(root.childStack.value.active.instance).component.model.value.selected
                onNodeWithText("Finale").assertIsDisplayed()
                onNodeWithText("Unmatched recap").assertIsDisplayed()
                onNodeWithContentDescription("Profile").performClick()
                onNodeWithTag("profile.filters").performScrollTo().performClick()
                val row = onNodeWithTag("filters.row.007")
                row.performClick()
                val first = "PUT /api/v2/filters/007 title=Finale&context[]=home&filter_action=hide"
                val renamed = first.replace("Finale", "Season")
                val expected = listOf(first, "$first&expires_in=3600", renamed, "$renamed&expires_in=")
                val save = onNodeWithTag("filter-save")

                edit()
                choose("NEVER", cancel = true)
                save.assertIsNotEnabled()
                onNodeWithTag("filter-action-HIDE").performScrollTo().performClick()
                val before = homeReads.size
                assertTrue(writes.isEmpty())
                save.performClick()
                runOnIdle {
                    assertEquals(expected.take(1), writes.toList())
                    assertEquals(initial, selected()?.expiresAt)
                    assertTrue(homeReads.size > before)
                    assertEquals(FilterAction.HIDE, homeReads.last().filterAction)
                    assertEquals(selected(), homeReads.last())
                }
                onNodeWithContentDescription("Close screen").performClick()
                row.assertIsFocused()
                onNodeWithContentDescription("Close screen").performClick()
                onNodeWithContentDescription("Home").performClick()
                onNodeWithText("Server match", useUnmergedTree = true).assertDoesNotExist()
                onNodeWithText("Finale").assertDoesNotExist()
                onNodeWithText("Unmatched recap").assertIsDisplayed()
                runOnIdle { assertEquals(listOf("39"), root.timeline().items.value.items.map { it.id }) }

                onNodeWithContentDescription("Profile").performClick()
                onNodeWithTag("profile.filters").performScrollTo().performClick()
                row.performClick()
                edit()
                choose("HOUR")
                assertEquals(expected.take(1), writes.toList())
                val submit = save.action()
                runOnIdle {
                    submit()
                    submit()
                }
                runOnIdle {
                    assertEquals(expected.take(2), writes.toList())
                    assertEquals(changed, selected()?.expiresAt)
                }
                edit()
                onNodeWithTag("filter-title").performTextReplacement("Season")
                runOnIdle { submit() }
                assertEquals(expected.take(2), writes.toList())
                save.performClick()
                runOnIdle {
                    assertEquals(expected.take(3), writes.toList())
                    assertEquals(changed, selected()?.expiresAt)
                }
                edit()
                choose("NEVER")
                assertEquals(expected.take(3), writes.toList())
                save.performClick()
                runOnIdle {
                    assertEquals(expected, writes.toList())
                    assertEquals(null, requireNotNull(selected()).expiresAt)
                }
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun changedDeadlineSurvivesConcurrentTitleEditAfterLostReceipt() = lostReceipt(true)

    @Test
    fun clearedDeadlineFocusesAvailableChoiceAfterLostReceipt() = lostReceipt(false)

    private fun lostReceipt(relative: Boolean) {
        val server = loopback()
        try {
            origin = "http://127.0.0.1:${server.address.port}"
            mounted {
                onNodeWithContentDescription("Profile").performClick()
                onNodeWithTag("profile.filters").performScrollTo().performClick()
                onNodeWithTag("filters.row.007").performClick()
                edit()
                if (relative) choose("HOUR")
                onNodeWithTag("filter-title").performTextReplacement("Mine")
                conflict = { it.copy(title = "Concurrent", expiresAt = if (relative) it.expiresAt else null) }
                val save = onNodeWithTag("filter-save")
                save.performClick()
                save.performClick()
                val duration = onNodeWithTag("filter-duration")
                duration.performScrollTo().performClick()
                val option = if (relative) "KEEP" else "NEVER"
                onNodeWithTag("filter-expiry-$option").assertIsSelected().assertIsFocused().key(Key.Escape)
                duration.assertIsFocused()
                val first = "PUT /api/v2/filters/007 title=Mine&context[]=home&filter_action=warn"
                assertEquals(listOf(if (relative) "$first&expires_in=3600" else first), writes.toList())
                if (relative) {
                    onNodeWithTag("filter-title").performTextReplacement("Final")
                    save.performClick()
                    runOnIdle {
                        assertEquals(2, writes.size)
                        assertEquals(first.replace("Mine", "Final"), writes.last())
                        assertEquals(changed, filter.expiresAt)
                    }
                }
            }
        } finally {
            server.stop(0)
        }
    }

    private lateinit var origin: String

    override fun testSettings(instance: Instance, own: Account) =
        super.testSettings(instance, own).apply { domainNormalized = origin }

    private fun ComposeUiTest.edit() {
        onNodeWithContentDescription("Filter actions").performClick()
        onNodeWithText("Edit filter").performClick()
        onNodeWithTag("filter-title").assertIsFocused()
    }

    private fun ComposeUiTest.choose(option: String, cancel: Boolean = false) {
        val duration = onNodeWithTag("filter-duration")
        duration.performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithTag("filter-expiry-KEEP").assertIsFocused().assertIsSelected()
        onNodeWithTag("filter-expiry-$option").performScrollTo().performClick()
        onNodeWithTag(if (cancel) "filter-cancel" else "filter-done").performClick()
        duration.assertIsFocused()
    }
}
