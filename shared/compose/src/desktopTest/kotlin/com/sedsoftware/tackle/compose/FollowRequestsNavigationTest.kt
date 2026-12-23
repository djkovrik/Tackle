@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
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
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class FollowRequestsNavigationTest : QueueNavigationFixture() {
    private var incoming = AccountPage(listOf(first.account, second.account), null)
    private var older = AccountPage(emptyList(), null)
    private var read: CompletableDeferred<List<Relationship>>? = null
    private var relationship = Relationship("2", requestedBy = true)

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getFollowRequests(maxId: String?) = load("incoming", maxId)
        override suspend fun getFollowRequestNotifications(maxId: String?) = load("history", maxId)

        override suspend fun getRelationships(ids: List<String>): List<Relationship> {
            trace += "check $ids"
            return read?.await() ?: ids.map { relationship.copy(id = it) }
        }

        override suspend fun respondToFollowRequest(id: String, accept: Boolean): Relationship {
            trace += "decide $id $accept"
            receipt?.await()
            relationship = Relationship(id, requestedBy = false, followedBy = accept)
            return relationship
        }

        override suspend fun follow(id: String, options: FollowOptions?): Relationship {
            trace += "unexpected follow $id"
            error("A follow request never implies following back")
        }
    }

    private fun load(source: String, cursor: String?): AccountPage {
        trace += "$source $cursor"
        return if (cursor == null) incoming else older
    }

    private fun ComposeUiTest.openFollow(profile: Boolean = false, ru: Boolean = false) {
        if (profile) {
            onNodeWithContentDescription("Profile").performClick()
            onNodeWithTag("profile.followRequests").performScrollTo().requestFocus().key(Key.Enter)
        } else {
            onNodeWithContentDescription(if (ru) "Уведомления" else "Notifications").performClick()
            onNodeWithTag("alerts-queues").performClick()
            onNodeWithText(if (ru) "Заявки на подписку" else "Follow requests").performScrollTo().performClick()
        }
        onNodeWithTag("follow-requests").assertIsDisplayed()
    }

    @Test
    fun bothEntriesReturnFromActualProfileToClippedSecondPageAndOriginalTab() {
        incoming = incoming.copy(nextMaxId = "007")
        older = AccountPage((1..30).map { other.account.copy(id = "actor-$it") }, "009")
        for (profile in listOf(false, true)) {
            trace.clear()
            mounted { root ->
                openFollow(profile)
                val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
                val tab = main.childStack.value.active.instance
                if (profile) assertIs<MainComponent.Child.ProfileTab>(tab) else assertIs<MainComponent.Child.NotificationsTab>(tab)
                enter("follow-notifications")
                enter("follow-more")
                val list = onNodeWithTag("follow-requests")
                list.performScrollToIndex(14)
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 29f) }
                val row = onNodeWithTag("follow-actor-actor-13")
                fun offset() = row.getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
                val before = offset()
                assertTrue(before < 0.dp)
                val stale = onNodeWithTag("follow-accept-actor-13").action()
                row.performTouchInput { click(center) }
                onNodeWithContentDescription("Profile actions").assertIsDisplayed()
                runOnIdle {
                    val details = assertIs<RootComponent.Child.AccountProfile>(root.childStack.value.active.instance)
                    assertEquals("actor-13", details.component.model.value.account?.id)
                    stale()
                    assertTrue(systemBack.back())
                }
                row.assertIsFocused()
                assertEquals(before, offset())
                onNodeWithTag("follow-notifications").assertIsSelected()
                assertSame(tab, main.childStack.value.active.instance)
                runOnIdle { stale() }
                val loads = trace.filterNot { it.startsWith("check") }
                assertEquals(listOf("incoming null", "history null", "history 007", "profile actor-13"), loads)
                runOnIdle { assertTrue(systemBack.back()) }
                onNodeWithTag(if (profile) "profile.followRequests" else "alerts-queues").assertIsFocused()
            }
        }
    }

    @Test
    fun immediateAcceptSerializesDecisionsAndSourcesThenProfileReadsConfirmedRelationship() = mounted { root ->
        openFollow()
        val pending = CompletableDeferred<Unit>()
        val competing = onNodeWithTag("follow-reject-61").action()
        val switch = onNodeWithTag("follow-notifications").action()
        val accept = onNodeWithTag("follow-accept-2").action()
        runOnIdle {
            receipt = pending
            accept()
            accept()
            competing()
            switch()
        }
        onNodeWithTag("follow-confirm").assertDoesNotExist()
        onNodeWithTag("follow-notifications").assertIsNotEnabled()
        onNodeWithTag("follow-reject-61").assertIsNotEnabled()
        assertEquals(listOf("incoming null", "decide 2 true"), trace)
        runOnIdle { pending.complete(Unit) }
        onNodeWithTag("follow-status-2").assertTextEquals("Accepted")
        onNodeWithTag("follow-actor-2").assertIsFocused().key(Key.Enter)
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle {
            val profile = assertIs<RootComponent.Child.AccountProfile>(root.childStack.value.active.instance)
            assertEquals(relationship, profile.component.model.value.relationship)
            assertTrue(systemBack.back())
        }
        onNodeWithTag("follow-status-2").assertTextEquals("Accepted")
        assertEquals(listOf("incoming null", "decide 2 true", "profile 2", "check [2]"), trace)
    }

    @Test
    fun cancelledAndSupersededRejectionCannotConfirmEvenForSameAccount() = mounted {
        openFollow(profile = true)
        enter("follow-reject-2")
        val old = onNodeWithTag("follow-confirm").action()
        onNodeWithTag("follow-cancel").assertIsFocused().key(Key.Escape)
        onNodeWithTag("follow-reject-2").assertIsFocused().key(Key.Enter)
        runOnIdle { assertTrue(systemBack.back()) }
        onNodeWithTag("follow-reject-2").assertIsFocused().key(Key.Enter)
        val send = onNodeWithTag("follow-confirm").action()
        runOnIdle {
            old()
            assertEquals(listOf("incoming null"), trace)
            send()
            send()
        }
        onNodeWithTag("follow-status-2").assertTextEquals("Rejected")
        assertEquals(listOf("incoming null", "decide 2 false"), trace)
    }

    @Test
    fun sameAccountAcrossSourceBackAndCredentialsRequiresFreshActions() = mounted { root ->
        openFollow()
        val main = root.childStack.value.active.instance
        val incomingAccept = onNodeWithTag("follow-accept-2").action()
        enter("follow-notifications")
        val historyAccept = onNodeWithTag("follow-accept-2").action()
        runOnIdle {
            incomingAccept()
            assertTrue(systemBack.back())
        }
        onNodeWithTag("alerts-queues").performClick()
        onNodeWithText("Follow requests").performClick()
        onNodeWithTag("follow-accept-2").assertIsDisplayed()
        runOnIdle { historyAccept() }
        val actor = onNodeWithTag("follow-actor-2").action()
        val accept = onNodeWithTag("follow-accept-2").action()
        enter("follow-reject-2")
        val confirm = onNodeWithTag("follow-confirm").action()
        runOnIdle {
            cycleAccount()
            confirm()
            accept()
            actor()
        }
        waitForIdle()
        assertSame(main, root.childStack.value.active.instance)
        onNodeWithTag("follow-confirm-title", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("follow-actor-2", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("alerts-queues").assertIsDisplayed()
        assertTrue(trace.none { it.startsWith("decide") || it.startsWith("profile") })
        assertEquals(credentials.token, account.token)
    }

    @Test
    fun oldUnauthorizedWriteOrReadCannotReachRootAfterCredentialsReturn() {
        for (checking in listOf(false, true)) {
            trace.clear()
            read = null
            mounted { root ->
                openFollow()
                val main = root.childStack.value.active.instance
                val errors = mutableListOf<TackleException>()
                val collector = root.errorMessages.onEach { errors += it }.launchIn(CoroutineScope(Dispatchers.Unconfined))
                try {
                    val pending = CompletableDeferred<Unit>()
                    runOnIdle { receipt = pending }
                    enter("follow-accept-2")
                    val check = CompletableDeferred<List<Relationship>>()
                    if (checking) {
                        runOnIdle {
                            read = check
                            pending.completeExceptionally(IllegalStateException("No receipt"))
                        }
                        enter("follow-reconcile-2")
                        assertEquals("check [2]", trace.last())
                    }
                    runOnIdle {
                        cycleAccount()
                        val late = TackleException.RemoteServerException("Previous session", 401, "Expired")
                        if (checking) check.completeExceptionally(late) else pending.completeExceptionally(late)
                    }
                    waitForIdle()
                    assertSame(main, root.childStack.value.active.instance)
                    assertTrue(errors.none { it is TackleException.RemoteServerException && it.code == 401 })
                    assertEquals(credentials.token, account.token)
                    assertEquals(1, trace.count { it.startsWith("decide") })
                } finally {
                    collector.cancel()
                }
            }
        }
    }

    @Test
    fun pendingDecisionAcrossBackAndOtherEntryIgnoresUnauthorizedReplyUntilExplicitRead() = mounted { root ->
        openFollow()
        val main = root.childStack.value.active.instance
        val errors = mutableListOf<TackleException>()
        val collector = root.errorMessages.onEach { errors += it }.launchIn(CoroutineScope(Dispatchers.Unconfined))
        try {
            val pending = CompletableDeferred<Unit>()
            runOnIdle { receipt = pending }
            enter("follow-accept-2")
            runOnIdle { assertTrue(systemBack.back()) }
            openFollow(profile = true)
            onNodeWithTag("follow-notifications").assertIsNotEnabled()
            onNodeWithTag("follow-accept-61").assertIsNotEnabled()
            runOnIdle {
                relationship = Relationship("2", followedBy = true, requestedBy = false)
                pending.completeExceptionally(TackleException.RemoteServerException("Previous visit", 401, "Expired"))
            }
            onNodeWithTag("follow-reconcile-2").assertIsDisplayed()
            assertSame(main, root.childStack.value.active.instance)
            assertTrue(errors.isEmpty())
            assertEquals(listOf("incoming null", "decide 2 true"), trace)
            enter("follow-reconcile-2")
            onNodeWithTag("follow-status-2").assertTextEquals("Accepted")
            assertEquals(listOf("incoming null", "decide 2 true", "check [2]"), trace)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun profileVisitFencesLateUnauthorizedDecisionAndKeepsTheQueueForReadOnlyRecovery() = mounted { root ->
        openFollow(profile = true)
        val pending = CompletableDeferred<Unit>()
        runOnIdle { receipt = pending }
        enter("follow-accept-2")
        enter("follow-actor-61")
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle {
            pending.completeExceptionally(TackleException.RemoteServerException("Previous visit", 401, "Expired"))
            assertIs<RootComponent.Child.AccountProfile>(root.childStack.value.active.instance)
            assertTrue(systemBack.back())
        }
        onNodeWithTag("follow-actor-61").assertIsFocused()
        enter("follow-reconcile-2")
        onNodeWithTag("follow-accept-2").assertIsDisplayed()
        assertEquals(listOf("incoming null", "decide 2 true", "profile 61", "check [61]", "check [2]"), trace)
    }

    @Test
    fun ambiguousAcceptRequiresFreshActionEvenIfReadShowsPending() = mounted {
        openFollow()
        val stale = onNodeWithTag("follow-accept-2").action()
        runOnIdle {
            receipt = CompletableDeferred<Unit>().also { it.completeExceptionally(IllegalStateException("Lost")) }
            stale()
        }
        enter("follow-reconcile-2")
        onNodeWithTag("follow-accept-2").assertIsDisplayed()
        runOnIdle {
            receipt = null
            stale()
        }
        assertEquals(listOf("incoming null", "decide 2 true", "check [2]"), trace)
        enter("follow-accept-2")
        onNodeWithTag("follow-status-2").assertTextEquals("Accepted")
        assertEquals(2, trace.count { it == "decide 2 true" })
    }

    @Test
    fun narrowRejectAddressesTheRightAccountAndRestoresKeyboardFocusWithoutWriting() {
        val handle = "alex@" + "long-domain.".repeat(5) + "org"
        incoming = AccountPage(listOf(other.account.copy(acct = handle)), null)
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            trace.clear()
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
                openFollow(ru = ru)
                onNodeWithTag("follow-reject-2").performScrollTo().requestFocus().key(Key.Enter)
                val title = if (ru) "Отклонить заявку на подписку от @$handle?" else "Reject the follow request from @$handle?"
                onNodeWithTag("follow-confirm-title").assertTextEquals(title)
                for (tag in listOf("follow-confirm", "follow-cancel")) {
                    val bounds = onNodeWithTag(tag).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp && bounds.bottom - bounds.top >= 48.dp)
                }
                onNodeWithTag("follow-cancel").assertIsFocused().key(Key.Enter)
                onNodeWithTag("follow-reject-2").assertIsFocused()
                assertEquals(listOf("incoming null"), trace)
            }
        }
    }
}
