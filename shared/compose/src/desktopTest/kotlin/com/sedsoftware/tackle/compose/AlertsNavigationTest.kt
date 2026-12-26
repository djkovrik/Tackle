@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.requestFocus
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
class AlertsNavigationTest : AlertsHttpSession() {
    private val route = "GET /api/v2/notifications"
    private val read = "GET /api/v1/markers?timeline[]=notifications"
    private val write = "POST /api/v1/markers notifications[last_read_id]="
    private val newest = "1152921504606846977"
    private val previous = "1152921504606846976"
    private val key = "opaque-fox"
    private val postId = 309
    private val first = groups(listOf(group(newest, key, postId)), listOf(status(postId)))

    private fun marker(id: String) = Reply("""{"notifications":{"last_read_id":"$id","version":1}}""")

    @Test
    fun dismissGroupRequiresFreshConsentAfterCancellationAndFailure() {
        val dismiss = "POST /api/v2/notifications/$key/dismiss"
        replies[route] = { Reply(groups(listOf(group(newest, key, count = 8)))) }
        replies[dismiss] = {
            if (calls.count { it == dismiss } == 1) Reply("""{"error":"Offline"}""", HTTP_UNAVAILABLE) else Reply("{}")
        }
        withAlerts {
            awaitTag("alerts-row-$key")
            choose("alerts-dismiss-$key", "Dismiss")
            onNodeWithText("Dismiss this entire group of notifications?").assertIsDisplayed()
            click("alerts-cancel")
            assertTrue(dismiss !in calls)
            choose("alerts-dismiss-$key", "Dismiss")
            click("alerts-confirm")
            awaitCall(dismiss)
            awaitTag("alerts-dismiss-$key")
            onNodeWithTag("alerts-row-$key").assertIsDisplayed()
            choose("alerts-dismiss-$key", "Dismiss")
            assertEquals(1, calls.count { it == dismiss })
            click("alerts-confirm")
            awaitCall(dismiss, 2)
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("No notifications here yet.")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(listOf(dismiss, dismiss), calls.filter { it.startsWith("POST") })
        }
    }

    @Test
    fun linkRestoresAnchorThenConflictRetryThreadAndDismissUseDifferentIds() {
        val cursor = "007"
        val ids = 86 downTo 42
        val older = groups(ids.map { group("\"$it\"", "older-$it", it) }, ids.map { status(it) })
        replies[route] = { Reply(first, link = """<https://example.org/?max_id=00%37>; rel="next"""") }
        replies["$route?max_id=$cursor"] = { Reply(older) }
        replies[read] = { marker(if (calls.any { it.startsWith(write) }) previous else "65") }
        replies["POST /api/v1/markers"] = {
            if (calls.count { it.startsWith(write) } == 1) Reply("""{"error":"Conflict"}""", HTTP_CONFLICT) else marker(newest)
        }
        replies["GET /api/v1/statuses/$postId"] = { Reply(status(postId)) }
        replies["GET /api/v1/statuses/$postId/context"] = { Reply("""{"ancestors":[],"descendants":[]}""") }
        replies["POST /api/v2/notifications/$key/dismiss"] = { Reply("{}") }
        withAlerts {
            awaitTag("alerts-row-older-65")
            onNodeWithTag("alerts-row-older-65").assertIsDisplayed()
            onNodeWithTag("alerts-row-$key").assertDoesNotExist()
            assertTrue("$route?max_id=$cursor" in calls)
            assertTrue(calls.none { it.startsWith(write) })
            onNodeWithTag("alerts-feed").performScrollToIndex(0)
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            awaitCall(write, count = 2)
            val markers = calls.filter { it == read || it.startsWith("POST /api/v1/markers") }
            assertEquals(listOf(read, read, write + newest, read, write + newest), markers)
            assertTrue("GET /api/v1/markers?timeline[]=home" in calls)
            click("alerts-preview-$key")
            onNodeWithTag("alerts-thread-$key").requestFocus().performKeyInput { pressKey(Key.Enter) }
            awaitCall("GET /api/v1/statuses/$postId/context")
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("Selected post")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithTag("alerts-feed").performScrollToIndex(0)
            choose("alerts-dismiss-$key", "Dismiss")
            click("alerts-confirm")
            awaitCall("POST /api/v2/notifications/$key/dismiss")
            onNodeWithTag("alerts-feed").performScrollToIndex(ids.count() - 1)
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            assertEquals(2, calls.count { it.startsWith(write) })
        }
    }

    @Test
    fun hiddenAnchorUsesOlderVisibleNeighbourAndWarningRequiresReveal() {
        val rows = listOf(group("93", "warning", 13), group("92", "hidden", 12), group("91", "visible", 11))
        val posts = listOf(status(13, "warn"), status(12, reblog = status(22, "hide")), status(11, "hide", context = "home"))
        replies[read] = { marker("92") }
        replies[route] = { Reply(groups(rows, posts)) }
        withAlerts {
            awaitTag("alerts-row-visible")
            onNodeWithText("Post 11", substring = true).assertIsDisplayed()
            onNodeWithTag("alerts-feed").performScrollToIndex(0)
            onNodeWithTag("alerts-row-hidden").assertDoesNotExist()
            onNodeWithTag("alerts-details-hidden").assertDoesNotExist()
            onNodeWithText("Post 12", substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Post 22", substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Post 13", substring = true, useUnmergedTree = true).assertDoesNotExist()
            click("alerts-preview-warning")
            onNodeWithText("Rule warn").assertIsDisplayed()
            onNodeWithText("Post 13", substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Show").performClick()
            onNodeWithText("Post 13", substring = true).assertIsDisplayed()
            assertTrue(calls.none { it.startsWith("GET /api/v1/statuses/") })
        }
    }

    @Test
    fun unsupportedGroupsFallBackToIndividualWithBlurOnBoostedImage() {
        replies[route] = { Reply("""{"error":"Missing"}""", HTTP_NOT_FOUND) }
        val post = status(33, reblog = status(34, "blur"))
        replies["GET /api/v1/notifications"] = {
            Reply("""[{"id":"$newest","type":"mention","created_at":"2024-01-03T11:12:13.000Z","account":${account()},"status":$post}]""")
        }
        withAlerts {
            awaitTag("alerts-row-$newest")
            assertTrue(route in calls)
            assertTrue("GET /api/v1/notifications" in calls)
            click("alerts-preview-$newest")
            onNodeWithText("Post 34", substring = true).assertIsDisplayed()
            onNodeWithText("Rule blur").performScrollTo().assertIsDisplayed()
            onNodeWithContentDescription("Photo 34", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Show").performClick()
            onNodeWithContentDescription("Photo 34", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun legacyEventsForSamePostStaySeparateAndFetchOnlyTheChosenIndividual() {
        val legacy = "GET /api/v1/notifications"
        val item = """{"id":"$newest","type":"favourite","account":${account()},"status":${status(61)}}"""
        val second = item.replace(newest, previous)
        replies[route] = { Reply("{}", HTTP_NOT_FOUND) }
        replies[legacy] = { Reply("[$item,$second]") }
        replies["$legacy/$previous"] = { Reply(second) }
        withAlerts {
            awaitTag("alerts-details-$newest")
            click("alerts-details-$previous")
            awaitTag("alerts-participant-2")
            click("alerts-preview-$newest")
            onNodeWithTag("alerts-thread-$newest").assertExists()
            onNodeWithTag("alerts-thread-$previous").assertDoesNotExist()
            onNodeWithTag("alerts-participant-2").assertIsDisplayed()
            assertTrue("$legacy/$previous" in calls)
            assertTrue("$legacy/$newest" !in calls && calls.none { it.endsWith("/accounts") })
        }
    }

    @Test
    fun absentSampleAndMissingStatusDoNotDiscloseUnrelatedAccountsOrPostTargets() {
        val missing = group("83", "gone", 819, "reblog", count = 42)
        val payload = groups(listOf(missing), listOf(status(902))).replace("[${account()}]", "[${account(7)}]")
        replies[route] = { Reply(payload) }
        replies["$route/gone"] = { Reply(payload) }
        replies["$route/gone/accounts"] = { Reply("[]") }
        withAlerts {
            click("alerts-details-gone")
            awaitCall("$route/gone/accounts")
            onNodeWithText("· 42", substring = true).assertIsDisplayed()
            onNodeWithText("Actor", substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Post 902", substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithTag("alerts-actor-7").assertDoesNotExist()
            onNodeWithTag("alerts-participant-7").assertDoesNotExist()
            onNodeWithTag("alerts-preview-gone").assertDoesNotExist()
            onNodeWithTag("alerts-thread-gone").assertDoesNotExist()
            assertTrue(calls.none { it.startsWith("GET /api/v1/statuses/") || it.startsWith("GET /api/v1/accounts/") })
        }
    }

    @Test
    fun missingAnchorAndFilterChangesDoNotWriteUntilExplicitActionAndRetry() {
        replies[route] = { Reply(first) }
        replies[read] = { marker("5") }
        replies["POST /api/v1/markers"] = {
            if (calls.count { it.startsWith(write) } <= 2) Reply("""{"error":"Conflict"}""", HTTP_CONFLICT) else marker(newest)
        }
        withAlerts {
            awaitTag("alerts-row-$key")
            choose("alerts-types", "Mentions")
            awaitCall("$route?types[]=mention")
            awaitTag("alerts-row-$key")
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            choose("alerts-types", "All types")
            awaitTag("alerts-row-$key")
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            assertTrue(calls.none { it.startsWith(write) })
            choose("alerts-menu", "Mark all read")
            awaitTag("alerts-marker-retry")
            assertEquals(2, calls.count { it.startsWith(write) })
            click("alerts-marker-retry")
            awaitCall(write + newest, count = 3)
        }
    }

    @Test
    fun participantsUseTheirOwnPaginationAndOpenTheSelectedProfile() {
        val grouped = groups(listOf(group(newest, key, postId, "favourite", count = 8234)), listOf(status(postId)))
        replies[route] = { Reply(grouped) }
        replies["$route/$key"] = { Reply(grouped) }
        replies["$route/$key/accounts"] = { Reply("[${account(3)}]", link = """<https://example.org/?max_id=04>; rel="next"""") }
        replies["$route/$key/accounts?max_id=04"] = { Reply("[${account(2)}]") }
        replies["GET /api/v1/accounts/2"] = { Reply(account(2)) }
        replies["GET /api/v1/accounts/2/statuses"] = { Reply("[]") }
        withAlerts {
            awaitTag("alerts-details-$key")
            onNodeWithText("· 8234", substring = true).assertIsDisplayed()
            click("alerts-details-$key")
            awaitTag("alerts-participant-3")
            onNodeWithText("11:12:13 UTC", substring = true).assertIsDisplayed()
            click("alerts-more-accounts")
            awaitTag("alerts-participant-2")
            onNodeWithText("· 8234", substring = true).assertIsDisplayed()
            onNodeWithTag("alerts-thread-$key").assertDoesNotExist()
            click("alerts-participant-2")
            awaitCall("GET /api/v1/accounts/2")
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasContentDescription("Profile actions")).fetchSemanticsNodes().isNotEmpty() }
            assertTrue("$route/$key" in calls)
            assertTrue("$route/$key/accounts?max_id=04" in calls)
        }
    }

    @Test
    fun followRequestOpensSocialAndClearRequiresConfirmation() {
        replies[route] = { Reply(groups(listOf(group("58", "pending", type = "follow_request")))) }
        replies["POST /api/v1/notifications/clear"] = { Reply("{}") }
        withAlerts {
            click("alerts-follow-request-pending")
            awaitCall("GET /api/v1/follow_requests")
            onNodeWithText("Follow requests").assertIsDisplayed()
            click("alerts-feed-tab")
            choose("alerts-menu", "Clear all")
            assertTrue(calls.none { it.contains("/clear") })
            click("alerts-confirm")
            awaitCall("POST /api/v1/notifications/clear")
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("No notifications here yet.")).fetchSemanticsNodes().isNotEmpty() }
            assertTrue(calls.none { it.contains("/notifications/requests") })
        }
    }

    @Test
    fun failedReadCanRestoreLaterAndTheHomeMarkerStillAdvancesSeparately() {
        val ids = 52 downTo 32
        replies["GET /api/v1/timelines/home"] = { Reply(ids.joinToString(prefix = "[", postfix = "]") { status(it) }) }
        replies[route] = { Reply(groups(ids.map { group("$it", "item-$it", it) }, ids.map { status(it) })) }
        replies[read] = {
            when (calls.count { it == read }) {
                1 -> Reply("""{"error":"Offline"}""", HTTP_UNAVAILABLE)
                2 -> marker("38")
                else -> marker("99") // Another device already read beyond this page.
            }
        }
        replies["POST /api/v1/markers"] = { Reply("""{"home":{"last_read_id":"52","version":2}}""") }
        withAlerts {
            awaitTag("alerts-marker-retry")
            click("alerts-menu")
            onNodeWithText("Mark all read").assertDoesNotExist()
            onNodeWithText("Rules").performKeyInput { pressKey(Key.Escape) }
            click("alerts-marker-retry")
            awaitTag("alerts-row-item-38")
            click("alerts-menu")
            onNodeWithText("Mark all read").assertIsEnabled()
            onNodeWithText("Rules").performKeyInput { pressKey(Key.Escape) }
            onNodeWithTag("alerts-row-item-38").assertIsDisplayed()
            onNodeWithTag("alerts-feed").performScrollToIndex(0)
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            awaitCall(read, count = 3)
            assertTrue(calls.none { it.startsWith("POST /api/v1/markers") })
            onNodeWithContentDescription("Home").performClick()
            onNode(hasScrollToIndexAction()).performScrollToIndex(10)
            onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            awaitCall("POST /api/v1/markers home[last_read_id]=52")
            assertTrue(calls.none { it.startsWith(write) })
        }
    }
}
