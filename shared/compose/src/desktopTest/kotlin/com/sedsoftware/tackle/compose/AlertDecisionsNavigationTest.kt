@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import com.sedsoftware.tackle.main.model.MainScreenTab
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRequestPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

abstract class QueueNavigationFixture : PostCommandsFixture() {
    protected fun ComposeUiTest.assertCenteredDecisions(batch: Boolean = false) {
        val list = onNodeWithTag("alerts-requests").getUnclippedBoundsInRoot()
        val acceptNode = onNodeWithTag(if (batch) "alerts-accept-selected" else "alerts-accept-007")
        if (!batch) acceptNode.performScrollTo()
        val accept = acceptNode.assertIsDisplayed().getUnclippedBoundsInRoot()
        val reject = onNodeWithTag(if (batch) "alerts-dismiss-selected" else "alerts-dismiss-request-007")
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        fun centered(left: Float, right: Float) {
            assertEquals((list.left + list.right).value, left + right, 1f)
        }
        for (button in listOf(reject, accept)) {
            assertTrue(button.left >= list.left && button.right <= list.right && button.bottom - button.top >= 48.dp)
        }
        if (reject.top == accept.top) {
            assertTrue(accept.left - reject.right >= 8.dp)
            centered(reject.left.value, accept.right.value)
        } else {
            assertTrue(accept.top - reject.bottom >= 8.dp)
            centered(reject.left.value, reject.right.value)
            centered(accept.left.value, accept.right.value)
        }
    }
    protected val first = AlertRequest("007", other.account, 37)
    protected val second = AlertRequest("Z-8", other.account.copy(id = "61", acct = "zero@example.org"), 9)
    protected val third = AlertRequest("a-03", other.account.copy(id = "72", acct = "bee@example.org"), 1)
    protected var page = AlertRequestPage(listOf(first, second, third), null)
    protected val trace = mutableListOf<String>()
    protected var extra: AlertRequestPage? = null
    protected var feed = "group"
    protected val feedReads = mutableListOf<String>()
    protected var failRead = false
    protected var receipt: CompletableDeferred<Unit>? = null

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

    protected fun cycleAccount() {
        account.token = "account-b"
        account.token = credentials.token
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun alerts(type: String?, maxId: String?, grouped: Boolean): AlertPage =
            AlertPage(listOf(Alert(feed, "999", "follow", listOf(other.account))), null).also { feedReads += feed }

        override suspend fun unreadAlerts(grouped: Boolean) = 3

        override suspend fun getAccount(id: String) = other.account.copy(id = id, showFeatured = false).also { trace += "profile $id" }

        override suspend fun alertRequests(maxId: String?): AlertRequestPage {
            trace += "read $maxId"
            check(!failRead) { "Queue unavailable" }
            return if (maxId == "shift") checkNotNull(extra) else page
        }

        override suspend fun alertRequest(id: String) = page.items.single { it.id == id }

        override suspend fun respondToAlertRequest(id: String, accept: Boolean) {
            trace += "single $accept $id"
            receipt?.await()
        }

        override suspend fun respondToAlertRequests(ids: List<String>, accept: Boolean) {
            trace += "bulk $accept $ids"
            receipt?.await()
        }

        override suspend fun alertRequestsMerged() = true.also { trace += "merged" }
    }

    protected fun ComposeUiTest.open(root: RootComponent, ru: Boolean = false) = run {
        onNodeWithContentDescription(if (ru) "Уведомления" else "Notifications").performClick()
        onNodeWithTag("alerts-queues").performClick()
        onNodeWithText(if (ru) "Запросы уведомлений" else "Notification requests").performScrollTo().performClick()
        onNodeWithTag("alerts-requests").assertIsDisplayed()
        val main = root.childStack.value.active.instance as RootComponent.Child.Main
        (main.component.childStack.value.active.instance as MainComponent.Child.NotificationsTab).component.alertRequests
    }

    protected fun ComposeUiTest.enter(tag: String) {
        onNodeWithTag(tag).assertIsDisplayed().requestFocus().assertIsFocused().key(Key.Enter)
    }

    protected fun ComposeUiTest.selectPair() {
        enter("alerts-select-mode")
        for (id in listOf("Z-8", "007")) {
            val choice = onNodeWithTag("alerts-select-$id")
            choice.performScrollTo().performClick()
            choice.assertIsOn().assertIsSelected()
        }
        assertCenteredDecisions(batch = true)
    }

}

class QueueVisitTest : QueueNavigationFixture() {
    @Test
    fun singleDecisionsStayCenteredBeforeAndAfterExpansionAtLargeType() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) { root ->
                val queue = open(root, ru)
                assertCenteredDecisions()
                onNodeWithTag("alerts-view-007").performScrollTo().performClick()
                assertCenteredDecisions()
                assertEquals(first.id, queue.model.value.detail?.id)
                enter("alerts-dismiss-request-007")
                onNodeWithTag("alerts-cancel").assertIsFocused().key(Key.Enter)
                onNodeWithTag("alerts-dismiss-request-007").assertIsFocused()
            }
        }
    }

    @Test
    fun inactiveQueueCannotAcceptFromProfileOrAnotherTab() = mounted { root ->
        val queue = open(root)
        val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
        val accept = onNodeWithTag("alerts-accept-007").action()
        runOnIdle {
            queue.onAccountClick("2")
            accept()
            queue.onDecision("007", true)
        }
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle { assertTrue(systemBack.back()) }
        val next = onNodeWithTag("alerts-accept-007").action()
        runOnIdle {
            accept()
            main.onTabClick(MainScreenTab.HOME)
            next()
            queue.onDecision("007", true)
        }
        runOnIdle { main.onTabClick(MainScreenTab.NOTIFICATIONS) }
        onNodeWithTag("alerts-accept-007").assertIsDisplayed()
        runOnIdle { next() }
        assertEquals(listOf("read null", "profile 2"), trace)
    }

    @Test
    fun refreshFollowsShiftedSelectionAtomicallyAndRejectsCursorCycles() = mounted { root ->
        val queue = open(root)
        runOnIdle {
            queue.onSelectMode(true)
            queue.onToggle(third.id)
            page = AlertRequestPage(listOf(first.copy(id = "new"), first, second), "shift")
            queue.onRefresh()
        }
        runOnIdle {
            assertTrue(queue.model.value.failed)
            assertEquals(listOf(first, second, third), queue.model.value.items)
            extra = AlertRequestPage(listOf(first), "shift")
            queue.onRetry()
        }
        runOnIdle {
            assertTrue(queue.model.value.failed)
            assertEquals(setOf(third.id), queue.model.value.selected)
            extra = AlertRequestPage(listOf(third), null)
            queue.onRetry()
        }
        onNodeWithTag("alerts-select-a-03").performScrollTo().assertIsSelected()
        assertEquals(4, queue.model.value.items.size)
        assertEquals(listOf("read null") + List(3) { listOf("read null", "read shift") }.flatten(), trace)
    }

    @Test
    fun profileBackRestoresClippedRequestAndFocusedActor() {
        page = AlertRequestPage((1..30).map {
            first.copy(id = "req-$it", account = other.account.copy(id = "actor-$it"))
        }, null)
        mounted { root ->
            open(root)
            val list = onNodeWithTag("alerts-requests")
            list.performScrollToIndex(12)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 29f) }
            val row = onNodeWithTag("alerts-actor-actor-13")
            fun offset() = row.getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
            val before = offset()
            assertTrue(before < 0.dp)
            row.performTouchInput { click(center) }
            onNodeWithContentDescription("Profile actions").assertIsDisplayed()
            runOnIdle { assertTrue(systemBack.back()) }
            row.assertIsFocused()
            assertEquals(before, offset())
            assertEquals(listOf("read null", "profile actor-13"), trace)
        }
    }

}

class AlertDecisionsNavigationTest : QueueNavigationFixture() {
    @Test
    fun profileBackAndImmediateAcceptUseDifferentTargetsEvenOnTheSameRow() = mounted { root ->
        val queue = open(root)
        val main = root.childStack.value.active.instance
        onNodeWithText("Notifications · 37").assertIsDisplayed()
        enter("alerts-actor-2")
        runOnIdle { assertIs<RootComponent.Child.AccountProfile>(root.childStack.value.active.instance) }
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle { assertTrue(systemBack.back()) }
        assertSame(main, root.childStack.value.active.instance)
        onNodeWithTag("alerts-actor-2").assertIsFocused()
        enter("alerts-accept-007")
        onNodeWithTag("alerts-confirm").assertDoesNotExist()
        onNodeWithTag("alerts-accept-007").assertDoesNotExist()
        assertEquals(1, queue.model.value.decisionCount)
        assertEquals(true, queue.model.value.accepted)
        assertEquals(listOf("read null", "profile 2", "single true 007", "merged"), trace)
    }

    @Test
    fun cancelledRejectAndRepeatedConfirmationCannotSendAnExtraRequest() = mounted { root ->
        val queue = open(root)
        enter("alerts-dismiss-request-007")
        val old = onNodeWithTag("alerts-confirm").action()
        onNodeWithTag("alerts-cancel").assertIsFocused().key(Key.Escape)
        onNodeWithTag("alerts-dismiss-request-007").assertIsFocused().key(Key.Enter)
        runOnIdle { assertTrue(systemBack.back()) }
        onNodeWithTag("alerts-dismiss-request-007").assertIsFocused().key(Key.Enter)
        val current = onNodeWithTag("alerts-confirm").action()
        runOnIdle {
            old()
            assertEquals(listOf("read null"), trace)
            current()
            current()
        }
        onNodeWithTag("alerts-dismiss-request-007").assertDoesNotExist()
        assertEquals(false, queue.model.value.accepted)
        assertEquals(1, queue.model.value.decisionCount)
        assertEquals(listOf("read null", "single false 007"), trace)
    }

    @Test
    fun batchShowsExactActionAndOpaqueIdsInSelectionOrderAndBlocksCompetingWrites() = mounted { root ->
        val queue = open(root)
        selectPair()
        enter("alerts-dismiss-selected")
        onNodeWithTag("alerts-confirm-title").assertTextEquals("Reject requests (2)?")
        val cancelled = onNodeWithTag("alerts-confirm").action()
        onNodeWithTag("alerts-cancel").performClick()
        enter("alerts-accept-selected")
        onNodeWithTag("alerts-confirm-title").assertTextEquals("Accept requests (2)?")
        onNodeWithText("Z-8").assertIsDisplayed()
        onNodeWithText("007").assertIsDisplayed()
        onNodeWithText("a-03").assertDoesNotExist()
        val send = onNodeWithTag("alerts-confirm").action()
        val pending = CompletableDeferred<Unit>()
        runOnIdle {
            cancelled()
            assertEquals(listOf("read null"), trace)
            receipt = pending
            send()
            send()
            queue.onDecision("a-03", true)
            queue.onBatchDecision(false)
            queue.onToggle("007")
            queue.onRefresh()
            assertTrue(queue.model.value.loading)
            assertEquals(listOf("Z-8", "007"), queue.model.value.selected.toList())
            pending.complete(Unit)
        }
        waitForIdle()
        assertEquals(listOf("read null", "read null", "bulk true [Z-8, 007]", "merged"), trace)
        onNodeWithText("Requests processed · 2").assertIsDisplayed()
        assertEquals(2, queue.model.value.decisionCount)
        assertEquals(listOf(third), queue.model.value.items)
    }

    @Test
    fun freshPageDropsOnlyMissingSelectionAndInvalidatesThePreviousPrompt() = mounted { root ->
        val queue = open(root)
        selectPair()
        enter("alerts-dismiss-selected")
        val old = onNodeWithTag("alerts-confirm").action()
        runOnIdle {
            page = AlertRequestPage(listOf(third, second), null)
            queue.onRefresh()
        }
        onNodeWithTag("alerts-confirm").assertDoesNotExist()
        onNodeWithTag("alerts-select-007").assertDoesNotExist()
        onNodeWithTag("alerts-select-Z-8").assertIsOn().assertIsSelected()
        assertEquals(setOf("Z-8"), queue.model.value.selected)
        enter("alerts-dismiss-selected")
        runOnIdle { old() }
        assertEquals(listOf("read null", "read null"), trace)
        onNodeWithText("Z-8").assertIsDisplayed()
        onNodeWithText("007").assertDoesNotExist()
        onNodeWithTag("alerts-confirm").performClick()
        assertEquals(listOf("read null", "read null", "read null", "bulk false [Z-8]"), trace)
    }

    @Test
    fun failedBulkReceiptRequiresReadBeforeAnyNewDecisionEvenWhenReconciliationFails() = mounted { root ->
        val queue = open(root)
        selectPair()
        enter("alerts-dismiss-selected")
        val obsolete = onNodeWithTag("alerts-confirm").action()
        runOnIdle {
            receipt = CompletableDeferred<Unit>().also { it.completeExceptionally(IllegalStateException("Lost reply")) }
            obsolete()
        }
        onNodeWithText("Check queue").assertIsDisplayed()
        runOnIdle {
            assertTrue(queue.model.value.reconcile)
            queue.onDecision("007", true)
            queue.onBatchDecision(false)
            obsolete()
            failRead = true
        }
        onNodeWithTag("alerts-retry").performClick()
        runOnIdle {
            assertTrue(queue.model.value.reconcile && queue.model.value.failed)
            assertEquals(setOf("Z-8", "007"), queue.model.value.selected)
            queue.onDecision("007", true)
            failRead = false
            // Only the first ID reached the server before the connection dropped.
            page = AlertRequestPage(listOf(first, third), null)
            receipt = null
        }
        onNodeWithTag("alerts-retry").performClick()
        // The surviving selection is visible even before the reconciliation read settles.
        waitUntil(timeoutMillis = 5_000) {
            onAllNodesWithTag("alerts-select-Z-8").fetchSemanticsNodes().isEmpty()
        }
        onNodeWithTag("alerts-select-007").assertIsSelected()
        onNodeWithTag("alerts-select-Z-8").assertDoesNotExist()
        val reads = listOf("read null", "read null", "bulk false [Z-8, 007]", "read null", "read null")
        assertEquals(reads, trace)
        enter("alerts-dismiss-selected")
        runOnIdle { obsolete() }
        assertEquals(reads, trace)
        onNodeWithTag("alerts-confirm").performClick()
        onNodeWithText("Requests processed · 1").assertIsDisplayed()
        assertEquals(reads + listOf("read null", "bulk false [007]"), trace)
    }

    @Test
    fun queueDecisionBlocksWindowEvenWithoutPolicyDraft() = mounted { root ->
        open(root)
        val gate = CompletableDeferred<Unit>()
        runOnIdle { receipt = gate }
        enter("alerts-accept-007")
        runOnIdle {
            root.assertSavingTwice()
            gate.completeExceptionally(IllegalStateException("missing receipt"))
        }
        runOnIdle {
            root.assertNoQueuedExit()
            assertEquals(1, trace.count { it == "single true 007" })
        }
    }

    @Test
    fun lostSingleReceiptAndEmptyFreshQueueDoNotRepeatAccept() = mounted { root ->
        val queue = open(root)
        val pending = CompletableDeferred<Unit>()
        runOnIdle { receipt = pending }
        val accept = onNodeWithTag("alerts-accept-007").action()
        runOnIdle {
            accept()
            accept()
            feed = "after-merge"
            page = AlertRequestPage(emptyList(), null)
            pending.completeExceptionally(IllegalStateException("Lost reply"))
        }
        onNodeWithTag("alerts-retry").performClick()
        runOnIdle { accept() }
        assertTrue(queue.model.value.items.isEmpty())
        assertEquals(null, queue.model.value.accepted)
        assertEquals(0, queue.model.value.decisionCount)
        assertEquals("after-merge", feedReads.last())
        assertEquals(listOf("read null", "single true 007", "read null", "merged"), trace)
    }

    @Test
    fun retainedQueueAndSameIdAfterReconciliationRequireFreshActions() = mounted { root ->
        open(root)
        val beforeLeaving = onNodeWithTag("alerts-accept-007").action()
        onNodeWithTag("alerts-feed-tab").performClick()
        onNodeWithTag("alerts-queues").performClick()
        onNodeWithText("Notification requests").performClick()
        val beforeReading = onNodeWithTag("alerts-accept-007").action()
        runOnIdle {
            beforeLeaving()
            assertEquals(listOf("read null"), trace)
            receipt = CompletableDeferred<Unit>().also { it.completeExceptionally(IllegalStateException("Lost reply")) }
            beforeReading()
        }
        onNodeWithTag("alerts-retry").performClick()
        onNodeWithTag("alerts-accept-007").assertIsDisplayed()
        runOnIdle {
            receipt = null
            beforeReading()
            assertEquals(listOf("read null", "single true 007", "read null"), trace)
        }
        enter("alerts-accept-007")
        assertEquals(listOf("read null", "single true 007", "read null", "single true 007", "merged"), trace)
    }

    @Test
    fun failedRefreshAndRetryKeepClippedRowSelectionAndKeyboardTrigger() {
        page = AlertRequestPage((1..30).map {
            first.copy(id = "req-$it", account = other.account.copy(id = "actor-$it"))
        }, null)
        mounted { root ->
            open(root)
            enter("alerts-select-mode")
            val list = onNodeWithTag("alerts-requests")
            list.performScrollToIndex(12)
            val selected = onNodeWithTag("alerts-select-req-13")
            selected.performClick()
            list.performScrollToIndex(12)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            fun offset() = selected.assertIsSelected().getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
            val anchor = offset()
            runOnIdle { failRead = true }
            enter("alerts-refresh")
            onNodeWithTag("alerts-refresh").assertIsFocused()
            assertEquals(anchor, offset())
            runOnIdle { failRead = false }
            enter("alerts-retry")
            assertEquals(anchor, offset())
            assertEquals(listOf("read null", "read null", "read null"), trace)
        }
    }

    @Test
    fun failedAppendRetriesOriginalCursorWithoutClearingSelection() {
        page = AlertRequestPage(listOf(first, second), "cursor:002")
        mounted { root ->
            val queue = open(root)
            selectPair()
            runOnIdle { failRead = true }
            enter("alerts-more")
            onNodeWithTag("alerts-retry").assertIsFocused()
            onNodeWithTag("alerts-select-Z-8").assertIsSelected()
            runOnIdle {
                failRead = false
                page = AlertRequestPage(listOf(third), null)
            }
            onNodeWithTag("alerts-retry").key(Key.Enter)
            onNodeWithTag("alerts-select-a-03").assertIsDisplayed()
            assertEquals(listOf("Z-8", "007"), queue.model.value.selected.toList())
            assertEquals(listOf("read null", "read cursor:002", "read cursor:002"), trace)
        }
    }

    @Test
    fun previousSessionCannotOpenProfileAcceptOrConfirmAfterCredentialsReturn() = mounted { root ->
        open(root)
        val main = root.childStack.value.active.instance
        val actor = onNodeWithTag("alerts-actor-2").action()
        val accept = onNodeWithTag("alerts-accept-007").action()
        enter("alerts-dismiss-request-007")
        val confirm = onNodeWithTag("alerts-confirm").action()
        runOnIdle {
            cycleAccount()
            confirm()
            accept()
            actor()
        }
        waitForIdle()
        assertSame(main, root.childStack.value.active.instance)
        assertEquals(listOf("read null"), trace)
        assertEquals(credentials.token, account.token)
        runOnIdle { visitClock.scheduler.advanceUntilIdle() }
        val replacement = assertIs<RootComponent.Child.Main>(root.childStack.value.active.instance)
        kotlin.test.assertNotSame(main, replacement)
        runOnIdle {
            confirm()
            accept()
            actor()
        }
        assertSame(replacement, root.childStack.value.active.instance)
        assertEquals(listOf("read null"), trace)
    }

    @Test
    fun lateUnauthorizedDecisionCannotLogOutReplacementOrPublishRootError() = mounted { root ->
        val queue = open(root)
        val main = root.childStack.value.active.instance
        val errors = mutableListOf<TackleException>()
        val collector = root.errorMessages.onEach { errors += it }.launchIn(CoroutineScope(Dispatchers.Unconfined))
        try {
            val pending = CompletableDeferred<Unit>()
            runOnIdle { receipt = pending }
            enter("alerts-accept-007")
            runOnIdle {
                assertTrue(queue.model.value.loading)
                cycleAccount()
                pending.completeExceptionally(TackleException.RemoteServerException("Old session", 401, "Expired"))
            }
            waitForIdle()
            assertSame(main, root.childStack.value.active.instance)
            assertTrue(errors.isEmpty())
            assertTrue(!queue.model.value.reconcile && !queue.model.value.failed)
            assertEquals(credentials.token, account.token)
            assertEquals(listOf("read null", "single true 007"), trace)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun narrowConfirmationIsReachableByKeyboardInBothLanguagesAndThemes() {
        val opaque = "007-Long-".repeat(8)
        page = AlertRequestPage(listOf(first.copy(id = opaque), second), null)
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            trace.clear()
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) { root ->
                open(root, ru)
                enter("alerts-select-mode")
                onNodeWithTag("alerts-select-$opaque").performScrollTo().requestFocus().key(Key.Enter)
                onNodeWithTag("alerts-select-$opaque").assertIsSelected().assertIsOn()
                enter("alerts-dismiss-selected")
                val title = if (ru) "Отклонить запросы (1)?" else "Reject requests (1)?"
                onNodeWithTag("alerts-confirm-title").assertTextEquals(title).assertIsDisplayed()
                onNodeWithText(opaque).performScrollTo().assertIsDisplayed()
                for (tag in listOf("alerts-confirm", "alerts-cancel")) {
                    val bounds = onNodeWithTag(tag).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                }
                onNodeWithTag("alerts-cancel").assertIsFocused().key(Key.Enter)
                onNodeWithTag("alerts-dismiss-selected").assertIsFocused()
                enter("alerts-accept-selected")
                onNodeWithText(opaque).performScrollTo().assertIsDisplayed()
                onNodeWithTag("alerts-confirm").performScrollTo().assertIsDisplayed()
                onNodeWithTag("alerts-cancel").performScrollTo().assertIsFocused().key(Key.Enter)
                assertEquals(listOf("read null"), trace)
            }
        }
    }
}
