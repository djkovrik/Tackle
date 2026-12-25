@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FollowRequestsHttpTest : AlertsHttpSession() {
    override val networkRelationships = true
    private val incoming = "GET /api/v1/follow_requests"
    private val history = "GET /api/v1/notifications?types[]=follow_request"
    private val relationships = "GET /api/v1/accounts/relationships?id[]=23"
    private val authorize = "POST /api/v1/follow_requests/23/authorize"
    private val reject = "POST /api/v1/follow_requests/24/reject"

    private fun relation(id: Int, pending: Boolean? = false, accepted: Boolean = false) =
        """{"id":"$id","following":false,"requested":false,"followed_by":$accepted,"requested_by":$pending,"blocking":false}"""

    private fun queueCalls() = calls.filter {
        it.startsWith("POST") || it.contains("/follow_requests") || it.contains("/relationships") ||
            it.startsWith("GET /api/v1/notifications")
    }

    private fun ComposeUiTest.awaitOutcome(id: Int, text: String) {
        val outcome = hasTestTag("follow-status-$id") and hasText(text)
        waitUntil(timeoutMillis = timeoutMs) { onAllNodes(outcome).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun notificationIdsNeverBecomeDecisionTargetsAndNeitherDecisionTouchesFeedOrMarker() {
        fun event(id: Int) = """{"id":"event-$id","type":"follow_request","account":${account(id)}}"""
        replies[history] = { Reply("[${event(23)},${event(24)},${event(23)}]") }
        val batch = "$relationships&id[]=24"
        replies[batch] = { Reply("[${relation(24, true)},${relation(23, true)}]") }
        replies[authorize] = { Reply(relation(23, accepted = true)) }
        replies[reject] = { Reply(relation(24)) }
        withAlerts {
            awaitTag("alerts-unread")
            choose("alerts-queues", "Follow requests")
            click("follow-notifications")
            click("follow-accept-23")
            awaitOutcome(23, "Accepted")
            click("follow-reject-24")
            click("follow-cancel")
            assertEquals(listOf(incoming, history, batch, authorize), queueCalls())
            click("follow-reject-24")
            click("follow-confirm")
            awaitOutcome(24, "Rejected")
            click("alerts-feed-tab")
            onNodeWithTag("alerts-unread").assertTextEquals("3")
            assertEquals(listOf(incoming, history, batch, authorize, reject), queueCalls())
            assertEquals(1, calls.count { it == "GET /api/v2/notifications" })
            assertEquals(1, calls.count { it == "GET /api/v1/markers?timeline[]=notifications" })
            assertTrue(calls.none { it.contains("/notifications/requests") })
        }
    }

    @Test
    fun missingRequestedByDoesNotProveRejection() {
        val check = relationships.replace("23", "24")
        replies[incoming] = { Reply("[${account(24)}]") }
        replies[reject] = { Reply(relation(24, pending = null)) }
        replies[check] = { Reply("[${relation(24, pending = true)}]") }
        withAlerts {
            awaitTag("alerts-unread")
            choose("alerts-queues", "Follow requests")
            click("follow-reject-24")
            click("follow-confirm")
            awaitTag("follow-reconcile-24")
            assertEquals(listOf(incoming, reject), queueCalls())
            click("follow-reconcile-24")
            awaitTag("follow-reject-24")
            assertEquals(listOf(incoming, reject, check), queueCalls())
        }
    }

    @Test
    fun notFoundRequiresSuccessfulReadAndNewActionEvenAfterFailedAndInconclusiveChecks() {
        replies[incoming] = { Reply("[${account(23)}]") }
        replies[authorize] = {
            if (calls.count { it == authorize } == 1) Reply("""{"error":"Missing"}""", HTTP_NOT_FOUND)
            else Reply(relation(23, accepted = true))
        }
        replies[relationships] = {
            when (calls.count { it == relationships }) {
                1 -> Reply("""{"error":"Offline"}""", HTTP_UNAVAILABLE)
                2 -> Reply("[${relation(23, pending = null)}]")
                else -> Reply("[${relation(23, pending = true)}]")
            }
        }
        withAlerts {
            choose("alerts-queues", "Follow requests")
            click("follow-accept-23")
            awaitTag("follow-reconcile-23")
            onNodeWithTag("follow-notifications").assertIsNotEnabled()
            repeat(3) { index ->
                click("follow-reconcile-23")
                awaitCall(relationships, index + 1)
            }
            awaitTag("follow-accept-23")
            val reads = listOf(incoming, authorize) + List(3) { relationships }
            assertEquals(reads, queueCalls())
            click("follow-accept-23")
            awaitOutcome(23, "Accepted")
            assertEquals(reads + authorize, queueCalls())
        }
    }

    @Test
    fun wrongAccountReceiptThenConfirmedAbsenceRetainsSurvivingRowAndCursor() {
        val next = "$incoming?max_id=007"
        replies[incoming] = {
            Reply("[${account(23)},${account(24)}]", link = """<https://example.org/api/v1/follow_requests?max_id=007>; rel="next"""")
        }
        replies[next] = { Reply("[${account(25)}]") }
        replies[authorize] = { Reply(relation(24, accepted = true)) }
        replies[relationships] = { Reply("[${relation(23)}]") }
        withAlerts {
            choose("alerts-queues", "Follow requests")
            click("follow-accept-23")
            click("follow-reconcile-23")
            awaitOutcome(23, "No longer pending")
            click("follow-more")
            awaitTag("follow-actor-25")
            onNodeWithTag("follow-status-23").assertTextEquals("No longer pending")
            onNodeWithTag("follow-accept-24").assertExists()
            assertEquals(listOf(incoming, authorize, relationships, next), queueCalls())
        }
    }
}
