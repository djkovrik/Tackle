@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.AlertRequestPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class AlertsToolbarNavigationTest : PostCommandsFixture() {
    private var gate: CompletableDeferred<Unit>? = null
    private val trace = mutableListOf<String>()
    private var delayedCount: CompletableDeferred<Int>? = null
    private var marker: CompletableDeferred<Marker?>? = null
    private var clearing: CompletableDeferred<Unit>? = null

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun alerts(type: String?, maxId: String?, grouped: Boolean): AlertPage {
            trace += "feed $type $maxId"
            val ids = when {
                type == null -> 99 downTo 99
                maxId == null -> 98 downTo 95
                else -> 94 downTo 60
            }
            return AlertPage(
                ids.map { Alert("key-$it", it.toString(), type ?: "follow", listOf(other.account)) },
                if (type != null && maxId == null) "page2" else null,
            )
        }

        override suspend fun alert(key: String, grouped: Boolean): Alert {
            trace += "details $key"
            return Alert(key, "99", "follow", listOf(other.account))
        }

        override suspend fun unreadAlerts(grouped: Boolean): Int {
            trace += "unread"
            return delayedCount?.await() ?: 2
        }

        override suspend fun alertRequests(maxId: String?): AlertRequestPage {
            trace += "requests"
            gate?.await()
            val rows = if (gate == null) emptyList() else listOf(AlertRequest("007", other.account, 1))
            return AlertRequestPage(rows, null)
        }

        override suspend fun getFollowRequests(maxId: String?): AccountPage {
            trace += "follows"
            gate?.await()
            return AccountPage(listOf(other.account), null)
        }

        override suspend fun getMarker(timeline: MarkerTimeline): Marker? {
            if (timeline == MarkerTimeline.HOME) return Marker("42", 1)
            trace += "read"
            return marker?.await()
        }

        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String): Marker {
            trace += "save $timeline $lastReadId"
            return Marker(lastReadId, 2)
        }

        override suspend fun clearAlerts() {
            trace += "clear"
            clearing?.await()
        }
    }

    private fun ComposeUiTest.open(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Уведомления" else "Notifications").performClick()
        onNodeWithTag("alerts-row-key-99").assertIsDisplayed()
    }

    private fun ComposeUiTest.prompt() {
        onNodeWithTag("alerts-menu").performClick()
        onNodeWithText("Clear all").performScrollTo().performClick()
        onNodeWithTag("alerts-cancel").assertIsFocused()
    }

    private fun cycleAccount() {
        account.token = "account-b"
        account.token = credentials.token
    }

    @Test
    fun bothQueuesReturnToSamePartiallyVisiblePageTwoRowAndTriggerAcrossResize() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            trace.clear()
            val width = mutableStateOf(320.dp)
            mounted(
                sheet = true, width = 840f, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
                wrap = { content -> Box(Modifier.width(width.value)) { content() } },
            ) {
                open(ru)
                val types = onNodeWithTag("alerts-types")
                types.requestFocus().key(Key.Enter)
                // The first command has keyboard focus in the sheet.
                onNode(isFocused() and !hasTestTag("alerts-types")).key(Key.DirectionDown)
                onNode(isFocused() and !hasTestTag("alerts-types")).key(Key.Enter)
                val label = if (ru) "Упоминания" else "Mentions"
                types.assertTextEquals(label).assertIsFocused()
                val list = onNodeWithTag("alerts-feed")
                list.performScrollToIndex(3)
                onNodeWithTag("alerts-more").performScrollTo().performClick()
                list.performScrollToIndex(8)
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
                fun verifyAnchor() {
                    val row = onNodeWithTag("alerts-row-key-90").getUnclippedBoundsInRoot()
                    val top = list.getUnclippedBoundsInRoot().top
                    assertEquals(top - 17.dp, row.top)
                    assertTrue(row.bottom > top)
                    types.assertTextEquals(label)
                    onNodeWithTag("alerts-unread").assertTextEquals("2")
                }
                verifyAnchor()
                val queues = onNodeWithTag("alerts-queues")
                for (control in listOf(queues, types)) {
                    val bounds = control.assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                }
                queues.requestFocus().key(Key.Enter)
                onNodeWithText(if (ru) "Запросы уведомлений" else "Notification requests").assertIsFocused().key(Key.Enter)
                onNodeWithTag("alerts-requests").assertExists()
                runOnIdle { width.value = 840.dp }
                runOnIdle { assertTrue(systemBack.back()) }
                queues.assertIsFocused()
                verifyAnchor()
                queues.key(Key.Enter)
                onNodeWithText(if (ru) "Запросы уведомлений" else "Notification requests").key(Key.DirectionDown)
                onNodeWithText(if (ru) "Заявки на подписку" else "Follow requests").assertIsFocused().key(Key.Enter)
                runOnIdle { width.value = 320.dp }
                onNodeWithTag("alerts-feed-tab").assertIsFocused().key(Key.Escape)
                queues.assertIsFocused()
                verifyAnchor()
                assertEquals(
                    listOf("feed null null", "read", "unread", "feed mention null", "unread", "feed mention page2", "requests", "follows"),
                    trace,
                )
            }
        }
    }

    @Test
    fun cancelledAndDoubleInvokedConfirmationsCannotClearTwice() = mounted {
        open()
        prompt()
        val cancelled = onNodeWithTag("alerts-confirm").action()
        onNodeWithTag("alerts-cancel").key(Key.Escape)
        prompt()
        val confirmed = onNodeWithTag("alerts-confirm").action()
        runOnIdle {
            clearing = CompletableDeferred()
            cancelled()
            assertTrue("clear" !in trace)
            confirmed()
            confirmed()
        }
        runOnIdle { clearing!!.complete(Unit) }
        onNodeWithTag("alerts-row-key-99").assertDoesNotExist()
        assertEquals(listOf("feed null null", "read", "unread", "clear", "unread"), trace)
    }

    @Test
    fun returningToSameCredentialsRejectsLateUnreadAndOldConfirmation() {
        val pending = CompletableDeferred<Int>()
        delayedCount = pending
        mounted {
            open()
            prompt()
            val obsolete = onNodeWithTag("alerts-confirm").action()
            runOnIdle {
                cycleAccount()
                pending.complete(82)
                obsolete()
            }
            onNodeWithTag("alerts-unread").assertDoesNotExist()
            assertEquals(listOf("feed null null", "read", "unread"), trace)
        }
    }

    @Test
    fun actorAndEventCallbacksCannotOpenAnythingAfterSessionRevisionChanges() = mounted { root ->
        open()
        val actor = onNodeWithTag("alerts-actor-2").action()
        val details = onNodeWithTag("alerts-details-key-99").action()
        val main = root.childStack.value.active.instance
        runOnIdle {
            cycleAccount()
            actor()
            details()
        }
        waitForIdle()
        assertTrue(root.childStack.value.active.instance === main)
        assertEquals(listOf("feed null null", "read", "unread"), trace)
    }

    @Test
    fun sessionChangeDuringMarkerPreflightPreventsWriteEvenAfterReturningToA() = mounted {
        open()
        val pending = CompletableDeferred<Marker?>()
        runOnIdle { marker = pending }
        onNodeWithTag("alerts-menu").performClick()
        onNodeWithText("Mark all read").performClick()
        runOnIdle {
            assertEquals(2, trace.count { it == "read" })
            cycleAccount()
            pending.complete(null)
        }
        waitForIdle()
        assertEquals(listOf("feed null null", "read", "unread", "read"), trace)
    }

    @Test
    fun bothQueuesIgnoreLateRowsAfterAccountRoundTrip() = expiredQueues(false)

    @Test
    fun bothQueuesIgnoreLateUnauthorizedAfterAccountRoundTrip() = expiredQueues(true)

    private fun expiredQueues(unauthorized: Boolean) {
        for (follow in listOf(true, false)) {
            trace.clear()
            val deferred = CompletableDeferred<Unit>()
            gate = deferred
            mounted { root ->
                open()
                val main = root.childStack.value.active.instance as RootComponent.Child.Main
                val tab = (main.component.childStack.value.active.instance as MainComponent.Child.NotificationsTab).component
                onNodeWithTag("alerts-queues").performClick()
                onNodeWithText(if (follow) "Follow requests" else "Notification requests").performClick()
                runOnIdle {
                    assertEquals(if (follow) "follows" else "requests", trace.last())
                    cycleAccount()
                    if (unauthorized) deferred.completeExceptionally(RemoteServerException("Old session", 401, "Expired"))
                    else deferred.complete(Unit)
                }
                waitForIdle()
                runOnIdle {
                    assertTrue(root.childStack.value.active.instance === main)
                    assertTrue(tab.model.value.items.isEmpty() && !tab.model.value.failed)
                    assertTrue(tab.alertRequests.model.value.items.isEmpty() && !tab.alertRequests.model.value.failed)
                    tab.onRefresh()
                    tab.alertRequests.onRefresh()
                    tab.onDecision(other.account.id, true)
                    tab.alertRequests.onDecision("007", true)
                }
                waitForIdle()
                assertEquals(1, trace.count { it == "requests" || it == "follows" })
                assertEquals(credentials.token, account.token)
            }
        }
    }

    @Test
    fun narrowSheetOpensBothSelectorsAndReturnsKeyboardFocus() = mounted(sheet = true) {
        open()
        val types = onNodeWithTag("alerts-types")
        types.requestFocus().key(Key.Enter)
        onNode(isFocused() and !hasTestTag("alerts-types")).key(Key.DirectionDown)
        onNodeWithText("Mentions").assertIsFocused().assertIsDisplayed().key(Key.Enter)
        types.assertTextEquals("Mentions").assertIsFocused()
        val queues = onNodeWithTag("alerts-queues")
        queues.requestFocus().key(Key.Enter)
        val item = onNodeWithText("Notification requests").assertIsDisplayed().assertIsFocused()
        val bounds = item.getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
        item.key(Key.Enter)
        onNodeWithTag("alerts-feed-tab").assertIsFocused().key(Key.Escape)
        queues.assertIsFocused()
    }
}
