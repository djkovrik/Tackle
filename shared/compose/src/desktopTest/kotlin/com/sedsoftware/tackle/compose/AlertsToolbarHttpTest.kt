@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AlertsToolbarHttpTest : AlertsHttpSession() {
    private val all = "GET /api/v2/notifications"
    private val mentions = "$all?types[]=mention"
    private val count = "$all/unread_count?exclude_types[]=follow_request"
    private val clear = "POST /api/v1/notifications/clear"
    private val read = "GET /api/v1/markers?timeline[]=notifications"
    private val save = "POST /api/v1/markers notifications[last_read_id]=93"
    private val types = listOf("mention", "favourite", "follow_request")
    private val events = types.mapIndexed { index, type -> group((93 - index).toString(), type, type = type) }

    private fun feed() {
        replies["$all/unread_count"] = { Reply("""{"count":3}""") }
        replies[all] = { Reply(if (clear in calls) groups() else groups(events)) }
        replies[mentions] = { Reply(if (clear in calls) groups() else groups(events.take(1))) }
        replies[count] = {
            val unread = if (clear in calls || save in calls) 0 else types.count { it != "follow_request" }
            Reply("""{"count":$unread}""")
        }
    }

    @Test
    fun filteredClearRequiresConsentRemovesOtherTypesAndLeavesDedicatedFollowRequestPending() {
        feed()
        replies[clear] = { Reply("{}") }
        val pending = "GET /api/v1/follow_requests"
        replies[pending] = { Reply("[${account()}]") }
        withAlerts {
            awaitTag("alerts-unread")
            onNodeWithTag("alerts-unread").assertTextEquals("2")
            awaitTag("alerts-row-favourite")
            choose("alerts-queues", "Follow requests")
            awaitCall(pending)
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("Actor 2")).fetchSemanticsNodes().isNotEmpty() }
            click("alerts-feed-tab")
            onNodeWithTag("alerts-unread").assertTextEquals("2")
            choose("alerts-types", "Mentions")
            awaitCall(mentions)
            awaitCall(count, 2)
            awaitTag("alerts-row-mention")
            onNodeWithTag("alerts-row-favourite").assertDoesNotExist()
            onNodeWithTag("alerts-unread").assertTextEquals("2")
            click("alerts-menu")
            onNodeWithText("Mark all read").assertDoesNotExist()
            onNodeWithText("Rules").performKeyInput { pressKey(Key.Escape) }
            choose("alerts-menu", "Clear all")
            onNodeWithText("Clear all notifications, including other types? This can’t be undone.").assertIsDisplayed()
            onNodeWithTag("alerts-cancel").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            onNodeWithTag("alerts-row-mention").assertIsDisplayed()
            assertTrue(calls.none { it.startsWith("POST") })
            choose("alerts-menu", "Clear all")
            click("alerts-confirm")
            awaitCall(clear)
            awaitCall(count, 3)
            choose("alerts-types", "All types")
            awaitCall(count, 4)
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("No notifications here yet.")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("alerts-row-favourite").assertDoesNotExist()
            onNodeWithTag("alerts-unread").assertDoesNotExist()
            choose("alerts-queues", "Follow requests")
            awaitCall(pending, 2)
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasText("Actor 2")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Accept").assertIsDisplayed()
            assertEquals(listOf(clear), calls.filter { it.startsWith("POST") })
            assertEquals(listOf(all, pending, mentions, clear, all, pending), calls.filter { it in setOf(all, mentions, clear, pending) })
            assertEquals(List(4) { count }, calls.filter { it.contains("/unread_count") })
        }
    }

    @Test
    fun markAllUsesOnlyNotificationsAndKnownZeroHidesActionEvenWithRows() {
        feed()
        replies["POST /api/v1/markers"] = { Reply("""{"notifications":{"last_read_id":"93","version":1}}""") }
        withAlerts {
            awaitTag("alerts-unread")
            choose("alerts-menu", "Mark all read")
            awaitCall(count, 2)
            waitUntil(timeoutMillis = timeoutMs) { onAllNodes(hasTestTag("alerts-unread")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("alerts-row-mention").assertIsDisplayed()
            click("alerts-menu")
            onNodeWithText("Mark all read").assertDoesNotExist()
            assertEquals(listOf(read, read, save), calls.filter { it == read || it.startsWith("POST") })
        }
    }

    @Test
    fun legacyUnsupportedCountStillAllowsSafeMarkAndFollowRequestFilter() {
        val legacy = "GET /api/v1/notifications"
        val unread = "$legacy/unread_count?exclude_types[]=follow_request"
        replies[all] = { Reply("{}", HTTP_NOT_FOUND) }
        replies[legacy] = { Reply("""[{"id":"93","type":"follow_request","account":${account()},"created_at":"2024-01-03T11:12:13.000Z"}]""") }
        replies[unread] = { Reply("{}", HTTP_NOT_FOUND) }
        replies["POST /api/v1/markers"] = { Reply("""{"notifications":{"last_read_id":"93","version":1}}""") }
        withAlerts {
            awaitCall(unread)
            onNodeWithTag("alerts-unread").assertDoesNotExist()
            choose("alerts-menu", "Mark all read")
            awaitCall(unread, 2)
            choose("alerts-types", "Follow requests")
            awaitCall("$legacy?types[]=follow_request")
            awaitCall(unread, 3)
            awaitTag("alerts-row-93")
            assertEquals(List(3) { unread }, calls.filter { it.contains("/unread_count") })
            assertEquals(listOf(save), calls.filter { it.startsWith("POST") })
        }
    }

    @Test
    fun lostClearResponseReconcilesBeforeAnyNewConfirmation() {
        feed()
        replies[clear] = { Reply("""{"error":"Lost response"}""", HTTP_UNAVAILABLE) }
        withAlerts {
            awaitTag("alerts-unread")
            choose("alerts-menu", "Clear all")
            click("alerts-confirm")
            awaitCall(count, 2)
            click("alerts-menu")
            onNodeWithText("Clear all").assertDoesNotExist()
            assertEquals(listOf(all, clear, all), calls.filter { it == all || it.startsWith("POST") })
        }
    }
}
