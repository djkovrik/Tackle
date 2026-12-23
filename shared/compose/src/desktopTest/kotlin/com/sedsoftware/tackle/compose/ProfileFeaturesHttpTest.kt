@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProfileFeaturesHttpTest : AlertsHttpSession() {
    private val owner = Credentials("2", "fixture", "user2")
    private val reader = Credentials("1", "reader", "user1")
    override var credentials = owner
    private val tags = "/api/v1/featured_tags"
    private val profile = "GET /api/v1/accounts/2"
    private val add = "Add #Kotlin"
    private val remove = "Stop featuring #Kotlin"
    private val lost = Reply("""{"error":"Receipt unavailable"}""", HTTP_UNAVAILABLE)

    init {
        replies["GET /api/v1/profile"] = { Reply("""{"locked":false}""") }
    }

    private fun serveProfile() {
        val old = """{"id":"88","name":"Books"}"""
        val created = """{"id":"87","name":"Kotlin"}"""
        var records = "[$old]"
        var missingRead = false
        replies["GET $tags"] = {
            if (missingRead) {
                missingRead = false
                Reply("""{"error":"Not found"}""", HTTP_NOT_FOUND)
            } else Reply(records)
        }
        replies["GET $tags/suggestions"] = { Reply("""[{"id":"43","name":"Kotlin","url":"https://example.org/tags/Kotlin"}]""") }
        replies["POST $tags"] = {
            records = "[$old,$created]"
            Reply(created)
        }
        replies["DELETE $tags/87"] = {
            records = "[$old]"
            missingRead = true
            lost
        }
        replies["GET /api/v1/accounts/lookup?acct=user2"] = {
            Reply(account(2).replace("\"locked\":false", "\"locked\":false,\"show_featured\":true"))
        }
        replies["$profile/featured_tags"] = { Reply(records) }
        replies["$profile/statuses"] = { Reply("[]") }
    }

    @Test
    fun recentNameCreatesAnIndependentRecordAndLostDeleteReconcilesBeforePublicReopen() {
        serveProfile()
        asAccount(owner) {
            section("featured")
            target(add).performClick()
            target(remove).assertExists()
            onNodeWithContentDescription(add).assertDoesNotExist()
            assertEquals(listOf("GET $tags", "GET $tags/suggestions", "POST $tags name=Kotlin"), management())
        }
        asAccount(reader) {
            openAuthor()
            awaitTag("public.tag.1")
            val chip = onNodeWithTag("public.tag.1").assertTextContains("#Kotlin")
            chip.performScrollTo().performClick()
            awaitCall("$profile/statuses?tagged=Kotlin")
            assertEquals(
                listOf("$profile/statuses?tagged=Kotlin"),
                calls.filter { "tagged=" in it }.map { it.substringBefore('&') },
            )
            assertTrue(calls.none { it.startsWith("GET /api/v1/timelines/tag/") })
            runOnIdle { assertTrue(systemBack.back()) }
            chip.assertIsFocused()
            assertEquals(1, calls.count { it == "$profile/featured_tags" })
        }
        asAccount(owner) {
            section("featured")
            target(remove).performClick()
            onNodeWithText("Remove #Kotlin from your profile?").assertExists()
            cancelThenInvokeStaleConfirm()
            assertTrue(calls.none { it.startsWith("DELETE ") })
            target(remove).assertIsFocused().performClick()
            click("feature.confirm")
            awaitTag("feature.retry")
            assertEquals("DELETE $tags/87", management().last())
            click("feature.retry")
            awaitCall("GET $tags", count = 3) // initial read, suggestions, failed reconciliation
            awaitTag("feature.retry")
            onNodeWithContentDescription(remove).assertExists()
            click("feature.retry")
            target(add).assertExists()
            onNodeWithContentDescription(remove).assertDoesNotExist()
            assertEquals(
                listOf("GET $tags", "GET $tags/suggestions", "DELETE $tags/87", "GET $tags", "GET $tags"),
                management(),
            )
        }
        asAccount(reader) {
            openAuthor()
            onNodeWithTag("public.tag.1").assertDoesNotExist()
            onNodeWithText("#Kotlin").assertDoesNotExist()
            assertEquals(1, calls.count { it == "$profile/featured_tags" })
        }
    }

    @Test
    fun endorsementsReconcileByOpaqueIdAndRequireExplicitRetryForUnchangedMembership() {
        val list = "GET /api/v1/endorsements"
        val next = "$list?max_id=009"
        val lookup = "GET /api/v1/accounts/lookup?acct=alex@remote.example"
        val endorse = "POST /api/v1/accounts/007/endorse"
        val unendorse = "POST /api/v1/accounts/007/unendorse"
        val original = account(7)
        val alex = account(3).replace("user3", "alex").replace("\"id\":\"3\"", "\"id\":\"007\"")
            .replace("\"acct\":\"alex\"", "\"acct\":\"alex@remote.example\"")
        val stop = "Stop recommending @alex@remote.example"
        var endorsed = false
        replies[list] = {
            if (endorsed) Reply("[$original]", link = """<https://example.org/api/v1/endorsements?max_id=009>; rel="next"""")
            else Reply("[$original]")
        }
        replies[next] = { Reply("[$alex]") }
        replies[lookup] = { Reply(alex) }
        replies[endorse] = {
            endorsed = true
            lost
        }
        replies[unendorse] = {
            if (calls.count { it == unendorse } == 1) lost else {
                endorsed = false
                Reply("""{"id":"007","endorsed":false}""")
            }
        }
        asAccount(owner) {
            section("endorsements")
            val address = " @alex@remote.example "
            submit(address)
            awaitTag("feature.retry")
            onNodeWithTag("feature.input").assertTextContains(address)
            onNodeWithTag("reactions.row.7").assertExists()
            onNodeWithTag("reactions.row.007").assertDoesNotExist()
            click("feature.retry")
            awaitTag("reactions.row.007")
            submit(address)
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasTestTag("feature.input")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("reactions.row.007").assertExists()
            target(stop).performClick()
            onNodeWithText("@alex@remote.example will", substring = true).assertExists()
            cancelThenInvokeStaleConfirm()
            assertTrue(unendorse !in calls)
            target(stop).assertIsFocused().performClick()
            click("feature.confirm")
            awaitTag("feature.retry")
            onNodeWithTag("reactions.row.007").assertExists()
            click("feature.retry")
            awaitCall(next, count = 2)
            awaitTag("feature.retry")
            assertEquals(1, calls.count { it == unendorse })
            click("feature.retry")
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasTestTag("reactions.row.007")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("reactions.row.7").assertExists()
            assertEquals(
                listOf(list, lookup, endorse, list, next, lookup, unendorse, list, next, unendorse),
                calls.filter {
                    it.startsWith(list) || it.startsWith("GET /api/v1/accounts/lookup") || it.startsWith("POST /api/v1/accounts/")
                },
            )
        }
    }

    @Test
    fun lostRemovalThenAddingTheSameIdRequiresARealWriteAfterChecking() {
        val list = "GET /api/v1/endorsements"
        val lookup = "GET /api/v1/accounts/lookup?acct=alex@remote.example"
        val endorse = "POST /api/v1/accounts/007/endorse"
        val remove = "POST /api/v1/accounts/007/unendorse"
        val alex = account(3).replace("user3", "alex").replace("\"id\":\"3\"", "\"id\":\"007\"")
            .replace("\"acct\":\"alex\"", "\"acct\":\"alex@remote.example\"")
        var endorsed = true
        replies[list] = { Reply(if (endorsed) "[$alex]" else "[]") }
        replies[lookup] = { Reply(alex) }
        replies[remove] = {
            endorsed = false
            lost
        }
        replies[endorse] = {
            endorsed = true
            Reply("""{"id":"007","endorsed":true}""")
        }
        asAccount(owner) {
            section("endorsements")
            target("Stop recommending @alex@remote.example").performClick()
            click("feature.confirm")
            awaitTag("feature.retry")
            click("feature.cancel")
            submit("alex@remote.example")
            awaitTag("feature.retry")
            onNodeWithTag("reactions.row.007").assertDoesNotExist()
            assertEquals(listOf(list, remove, lookup, list), calls.filter { it in setOf(list, remove, lookup, endorse) })
            click("feature.retry")
            awaitTag("reactions.row.007")
            assertEquals(1, calls.count { it == endorse })
            assertTrue(endorsed)
        }
    }

    private fun management() = calls.filter { tags in it }

    private fun asAccount(user: Credentials, block: ComposeUiTest.() -> Unit) {
        credentials = user
        calls.clear()
        withAlerts {
            onNodeWithContentDescription("Profile").performClick()
            block()
        }
    }

    private fun ComposeUiTest.section(id: String) {
        onNodeWithTag("profile.$id").performScrollTo().performClick()
    }

    private fun ComposeUiTest.openAuthor() {
        section("lookup")
        onNodeWithTag("profile.address").performTextReplacement("user2")
        onNodeWithTag("profile.address").performImeAction()
        awaitTag("public.tag.0")
        onNodeWithTag("public.tag.0").assertTextContains("#Books")
        assertTrue(management().isEmpty())
    }

    private fun ComposeUiTest.submit(value: String) {
        click("feature.open")
        onNodeWithTag("feature.input").assertIsFocused().performTextReplacement(value)
        click("feature.submit")
    }

    private fun ComposeUiTest.target(label: String): SemanticsNodeInteraction {
        val matcher = hasContentDescription(label)
        waitUntil(timeoutMillis = timeoutMs) { onAllNodes(matcher and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        return onNode(matcher).performScrollTo()
    }

    private fun ComposeUiTest.cancelThenInvokeStaleConfirm() {
        val stale = checkNotNull(onNodeWithTag("feature.confirm").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        onNodeWithTag("feature.cancel").assertIsFocused().performClick()
        runOnIdle { stale() }
    }
}
