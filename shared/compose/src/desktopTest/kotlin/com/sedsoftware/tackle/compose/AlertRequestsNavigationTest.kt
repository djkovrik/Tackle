package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AlertRequestsNavigationTest : AlertsHttpSession() {
    private val requests = "/api/v1/notifications/requests"
    private val merged = "GET $requests/merged"
    private val feed = "GET /api/v2/notifications"
    private val policy = "/api/v2/notifications/policy"

    private fun request(id: Int, post: String = "null") =
        """{"id":"$id","account":${account(id)},"notifications_count":"1","last_status":$post}"""

    private fun prepareDecisions() {
        replies["GET $requests"] = { Reply("[${request(1)},${request(2)},${request(id = 3)}]") }
        replies["GET $requests/1"] = { Reply(request(1)) }
        replies["POST $requests/1/accept"] = { Reply("{}") }
        replies["POST $requests/accept"] = { Reply("{}") }
        replies[merged] = { Reply("""{"merged":${calls.count { it == merged } % 2 == 0}}""") }
        replies[feed] = {
            val completed = calls.count { it == merged } / 2
            Reply(groups(listOf(group("55", "round-$completed", type = "follow"))))
        }
    }

    @Test
    fun singleAndBatchEachWaitForMergeThenShowTheRefreshedFeed() {
        prepareDecisions()
        withAlerts {
            awaitTag("alerts-row-round-0")
            choose("alerts-queues", "Notification requests")
            click("alerts-view-1")
            awaitCall("GET $requests/1")
            click("alerts-accept-1")
            waitUntil(timeoutMillis = timeoutMs) { calls.count { it == feed } == 2 }
            click("alerts-feed-tab")
            awaitTag("alerts-row-round-1")
            choose("alerts-queues", "Notification requests")
            click("alerts-select-mode")
            click("alerts-select-2")
            click("alerts-select-3")
            click("alerts-accept-selected")
            click("alerts-confirm")
            val expectedLoads = 3
            waitUntil(timeoutMillis = timeoutMs) { calls.count { it == feed } == expectedLoads }
            click("alerts-feed-tab")
            awaitTag("alerts-row-round-2")
            val decisions = calls.filter { it == feed || it == merged || it.startsWith("POST $requests") }
            assertEquals(
                listOf(
                    feed, "POST $requests/1/accept", merged, merged, feed,
                    "POST $requests/accept id[]=2&id[]=3", merged, merged, feed,
                ),
                decisions,
            )
        }
    }

    @Test
    fun failedMergeCheckKeepsTheDecisionAndAllowsManualRefresh() {
        prepareDecisions()
        replies[merged] = { Reply("""{"error":"Offline"}""", HTTP_UNAVAILABLE) }
        withAlerts {
            awaitTag("alerts-row-round-0")
            choose("alerts-queues", "Notification requests")
            click("alerts-accept-1")
            val pending = "Accepted. Refresh your feed later to see the notifications."
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText(pending)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText(pending).assertIsDisplayed()
            onNodeWithTag("alerts-accept-1").assertDoesNotExist()
            click("alerts-feed-tab")
            choose("alerts-menu", "Refresh")
            waitUntil(timeoutMillis = timeoutMs) { calls.count { it == feed } == 2 }
            assertEquals(1, calls.count { it == "POST $requests/1/accept" })
        }
    }

    @Test
    fun policyAndDismissalsRemainSeparateFromFollowRequests() {
        prepareDecisions()
        val rules = """
            {"for_not_following":"accept","for_not_followers":"accept","for_new_accounts":"accept",
             "for_private_mentions":"drop","for_limited_accounts":"filter"}
        """.trimIndent()
        replies["GET $policy"] = { Reply(rules) }
        replies["PATCH $policy"] = { Reply(rules.replaceFirst("accept", "filter")) }
        replies["POST $requests/1/dismiss"] = { Reply("{}") }
        replies["POST $requests/dismiss"] = { Reply("{}") }
        withAlerts {
            awaitTag("alerts-row-round-0")
            choose("alerts-menu", "Rules")
            click("alerts-policy-notFollowing-FILTER")
            onNodeWithTag("alerts-save").performScrollTo()
            click("alerts-save")
            awaitCall("PATCH $policy for_not_following=filter")
            click("alerts-feed-tab")
            choose("alerts-queues", "Notification requests")
            click("alerts-dismiss-request-1")
            click("alerts-confirm")
            awaitCall("POST $requests/1/dismiss")
            click("alerts-select-mode")
            click("alerts-select-2")
            click("alerts-select-3")
            click("alerts-dismiss-selected")
            click("alerts-confirm")
            awaitCall("POST $requests/dismiss id[]=2&id[]=3")
            assertTrue(calls.none { it == merged || it.contains("/follow_requests") })
        }
    }

    @Test
    fun detailWithoutFiltersCannotRevealAStatusHiddenOrWarnedInTheRequestList() {
        val actions = listOf("hide", "warn", "")
        val rows = actions.mapIndexed { index, action ->
            val id = index + 1
            replies["GET $requests/$id"] = { Reply(request(id, status(id))) }
            request(id, status(id, action))
        }
        replies["GET $requests"] = { Reply(rows.joinToString(prefix = "[", postfix = "]")) }
        withAlerts {
            choose("alerts-queues", "Notification requests")
            awaitTag("alerts-view-1")
            actions.forEachIndexed { index, action ->
                val id = index + 1
                val tag = "alerts-view-$id"
                onNodeWithTag("alerts-requests").performScrollToIndex(index)
                click(tag)
                waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasTestTag(tag) and hasText("Collapse")).fetchSemanticsNodes().isNotEmpty() }
                assertTrue("GET $requests/$id" in calls)
                val preview = onNodeWithText("Post $id", substring = true, useUnmergedTree = true)
                if (action.isBlank()) preview.performScrollTo().assertIsDisplayed() else preview.assertDoesNotExist()
            }
        }
    }
}
