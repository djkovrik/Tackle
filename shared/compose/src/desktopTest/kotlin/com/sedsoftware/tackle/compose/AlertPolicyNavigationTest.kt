@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRule.ACCEPT
import com.sedsoftware.tackle.domain.model.AlertRule.DROP
import com.sedsoftware.tackle.domain.model.AlertRule.FILTER
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.assertIs
import com.sedsoftware.tackle.root.WindowClose
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

class AlertPolicyNavigationTest : QueueNavigationFixture() {
    private val initial = AlertPolicy(ACCEPT, FILTER, DROP, ACCEPT, FILTER)
    private var server = initial
    private var pending: CompletableDeferred<AlertPolicy>? = null
    private val writes = mutableListOf<AlertPolicy>()

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun alertPolicy(): AlertPolicy {
            trace += "read"
            check(!failRead)
            return server
        }

        override suspend fun updateAlertPolicy(policy: AlertPolicy): AlertPolicy {
            trace += "write"
            writes += policy
            return pending?.await() ?: policy
        }
    }

    private fun ComposeUiTest.rules(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Уведомления" else "Notifications").performClick()
        enter("alerts-menu")
        onNodeWithText(if (ru) "Правила" else "Rules").assertIsFocused().key(Key.Enter)
        onNodeWithTag("alerts-policy-notFollowing").assertIsDisplayed()
    }

    private fun ComposeUiTest.pick(field: String, rule: String) {
        val row = onNodeWithTag("alerts-policy-$field")
        row.performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithTag("alerts-policy-$field-$rule").performClick()
        row.assertIsFocused()
    }

    @Test
    fun retainedRulesReplacePendingPostDeleteWithOneDecision() = mounted { root ->
        rules()
        pick("notFollowing", "DROP")
        val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
        runOnIdle { main.onTabClick(MainScreenTab.HOME) }
        confirmDialog()
        val stale = onNodeWithText("Delete").action()
        runOnIdle { root.windowClose.request { error("lost policy") } }
        onNodeWithText("Delete post?").assertDoesNotExist()
        onNodeWithText("Stay").assertIsFocused().key(Key.Escape)
        runOnIdle {
            stale()
            root.assertNoQueuedExit()
            assertTrue(calls.isEmpty() && writes.isEmpty())
        }
    }

    @Test
    fun oneWindowDecisionCoversRetainedRulesAndTheActiveEditor() = mounted { root ->
        rules()
        pick("notFollowing", "DROP")
        val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
        runOnIdle { main.onTabClick(MainScreenTab.HOME) }
        onNodeWithContentDescription("Write a post").performClick()
        onNodeWithTag("editor:input").performTextInput("Private draft")
        val close = root.windowClose
        var exits = 0
        val first = runOnIdle {
            repeat(2) { close.request { exits++ } }
            close.prompt.value as WindowClose.Prompt.Confirm
        }
        assertEquals(setOf(WindowClose.Form.NotificationRules, WindowClose.Form.Editor), first.forms)
        onNodeWithText("Unsaved notification rules will be lost.").assertIsDisplayed()
        onNodeWithText("Your unsent post will be lost.").assertIsDisplayed()
        onNodeWithText("Stay").assertIsFocused().performClick()
        runOnIdle {
            close.request { exits++ }
            first.discard()
            assertEquals(0, exits)
        }
        onNodeWithText("Close without saving").performClick()
        runOnIdle {
            assertEquals(1, exits)
            assertTrue(writes.isEmpty())
        }
    }

    @Test
    fun retainedRulesProtectWindowAndDeferPushUntilConfirmedSave() = mounted { root ->
        rules()
        pick("notFollowing", "DROP")
        enter("alerts-feed-tab")
        onNodeWithTag("alerts-policy-keep").assertIsDisplayed()
        val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
        runOnIdle {
            root.windowClose.request { error("dirty exit") }
            val decision = assertIs<WindowClose.Prompt.Confirm>(root.windowClose.prompt.value)
            assertEquals(setOf(WindowClose.Form.NotificationRules), decision.forms)
            decision.stay()
            decision.discard()
        }
        onNodeWithTag("alerts-policy-keep").assertDoesNotExist()
        runOnIdle { main.onTabClick(MainScreenTab.HOME) }
        runOnIdle {
            root.windowClose.request { error("hidden draft") }
            assertIs<WindowClose.Prompt.Confirm>(root.windowClose.prompt.value).stay()
            root.openPushNotifications { true }
            assertIs<MainComponent.Child.HomeTab>(main.childStack.value.active.instance)
            main.onTabClick(MainScreenTab.NOTIFICATIONS)
            pending = CompletableDeferred()
        }
        enter("alerts-save")
        runOnIdle {
            root.windowClose.request { error("pending exit") }
            assertIs<WindowClose.Prompt.Saving>(root.windowClose.prompt.value)
            root.openPushNotifications { true }
        }
        onNodeWithTag("alerts-policy").assertIsDisplayed()
        runOnIdle { checkNotNull(pending).complete(writes.single()) }
        onNodeWithTag("alerts-menu").assertIsDisplayed()
        runOnIdle {
            assertIs<WindowClose.Prompt.Idle>(root.windowClose.prompt.value)
            assertEquals(listOf(initial.copy(notFollowing = DROP)), writes)
        }
    }

    @Test
    fun stalePushWhileChoosingCannotInterruptOrReplaceANewerVisit() = mounted { root ->
        rules()
        enter("alerts-policy-newAccounts")
        var current = true
        runOnIdle { root.openPushNotifications { current } }
        onNodeWithTag("alerts-policy-newAccounts-DROP").assertIsSelected()
        runOnIdle { current = false }
        enter("alerts-policy-cancel")
        onNodeWithTag("alerts-policy-newAccounts").assertIsFocused()
        assertTrue(writes.isEmpty())
        runOnIdle { root.openPushNotifications { true } }
        onNodeWithTag("alerts-menu").assertIsDisplayed()
    }

    @Test
    fun rejectedDraftSurvivesAndOnlyLatestVersionCanBeSubmitted() = mounted {
        rules()
        pick("notFollowers", "DROP")
        enter("alerts-policy-newAccounts")
        enter("alerts-policy-cancel")
        pick("privateMentions", "FILTER")
        val draft = initial.copy(notFollowers = DROP, privateMentions = FILTER)
        val submit = onNodeWithTag("alerts-save").action()
        val gate = CompletableDeferred<AlertPolicy>()
        runOnIdle {
            pending = gate
            submit()
            submit()
        }
        runOnIdle {
            assertEquals(listOf(draft), writes)
            gate.completeExceptionally(RemoteServerException(null, 422, "Rejected"))
        }
        val retry = onNodeWithTag("alerts-save").action()
        runOnIdle { submit() }
        pick("newAccounts", "ACCEPT")
        runOnIdle {
            pending = null
            retry()
            assertEquals(listOf(draft), writes)
        }
        enter("alerts-save")
        onNodeWithTag("alerts-save").assertDoesNotExist()
        assertEquals(listOf(draft, draft.copy(newAccounts = ACCEPT)), writes)
        assertEquals(listOf("read", "write", "write"), trace)
    }

    @Test
    fun ambiguousReceiptAndThenFailedReadOnlyOfferReadsUntilReconciled() = mounted {
        rules()
        pick("limitedAccounts", "DROP")
        val draft = initial.copy(limitedAccounts = DROP)
        val submit = onNodeWithTag("alerts-save").action()
        runOnIdle {
            pending = CompletableDeferred<AlertPolicy>().apply {
                completeExceptionally(RemoteServerException(null, 503, "Receipt unavailable"))
            }
            submit()
        }
        val check = onNodeWithTag("alerts-policy-retry")
        runOnIdle {
            submit()
            failRead = true
        }
        check.performClick()
        runOnIdle {
            assertEquals(listOf("read", "write", "read"), trace)
            failRead = false
            server = draft
        }
        check.performClick()
        check.assertDoesNotExist()
        onNodeWithTag("alerts-save").assertDoesNotExist()
        assertEquals(listOf("read", "write", "read", "read"), trace)
        assertEquals(listOf(draft), writes)
    }

    @Test
    fun failedReceiptPreservesRemoteChangesAndNeedsNewConsentToResubmit() = mounted {
        rules()
        pick("privateMentions", "DROP")
        val submitted = initial.copy(privateMentions = DROP)
        val save = onNodeWithTag("alerts-save").action()
        runOnIdle {
            pending = CompletableDeferred<AlertPolicy>().apply {
                completeExceptionally(IllegalStateException("Connection lost"))
            }
            save()
        }
        val reconcile = onNodeWithTag("alerts-policy-retry").action()
        runOnIdle {
            server = initial.copy(limitedAccounts = ACCEPT)
            pending = null
            reconcile()
        }
        runOnIdle {
            save()
            reconcile()
            assertEquals(listOf("read", "write", "read"), trace)
            assertEquals(listOf(submitted), writes)
        }
        enter("alerts-save")
        assertEquals(listOf(submitted, server.copy(privateMentions = DROP)), writes)
        onNodeWithTag("alerts-save").assertDoesNotExist()
    }

    @Test
    fun serverNormalizationBecomesBaselineAndFailedRefreshCannotRepeatSuccessfulSave() = mounted {
        rules()
        pick("notFollowing", "FILTER")
        val save = onNodeWithTag("alerts-save").action()
        runOnIdle {
            server = initial.copy(newAccounts = ACCEPT)
            pending = CompletableDeferred(server)
            save()
        }
        onNodeWithTag("alerts-save").assertDoesNotExist()
        enter("alerts-policy-newAccounts")
        onNodeWithTag("alerts-policy-newAccounts-ACCEPT").assertIsSelected()
        enter("alerts-policy-cancel")
        runOnIdle { failRead = true }
        enter("alerts-policy-refresh")
        runOnIdle {
            save()
            failRead = false
        }
        onNodeWithTag("alerts-policy-retry").performClick()
        onNodeWithTag("alerts-save").assertDoesNotExist()
        assertEquals(listOf(initial.copy(notFollowing = FILTER)), writes)
        assertEquals(listOf("read", "write", "read", "read"), trace)
    }

    @Test
    fun dirtyRefreshAndBackGuardDiscardAndRejectRetainedPickerAndConfirmation() = mounted {
        rules()
        val row = onNodeWithTag("alerts-policy-notFollowers")
        enter("alerts-policy-notFollowers")
        val stalePick = onNodeWithTag("alerts-policy-notFollowers-ACCEPT").action()
        enter("alerts-policy-cancel")
        row.assertIsFocused().key(Key.Enter)
        runOnIdle { stalePick() }
        onNodeWithTag("alerts-policy-notFollowers-FILTER").assertIsSelected()
        onNodeWithTag("alerts-policy-notFollowers-DROP").performClick()
        enter("alerts-policy-refresh")
        val staleDiscard = onNodeWithTag("alerts-policy-discard").action()
        onNodeWithTag("alerts-policy-keep").assertIsFocused().key(Key.Enter)
        onNodeWithTag("alerts-policy-refresh").assertIsFocused()
        runOnIdle { assertTrue(systemBack.back()) }
        runOnIdle { staleDiscard() }
        onNodeWithTag("alerts-policy-keep").assertIsFocused().key(Key.Escape)
        onNodeWithTag("alerts-save").assertIsDisplayed()
        assertEquals(listOf("read"), trace)
        enter("alerts-policy-refresh")
        enter("alerts-policy-discard")
        onNodeWithTag("alerts-save").assertDoesNotExist()
        assertEquals(listOf("read", "read"), trace)
        pick("notFollowers", "DROP")
        enter("alerts-feed-tab")
        enter("alerts-policy-discard")
        onNodeWithTag("alerts-menu").assertIsFocused()
        assertTrue(writes.isEmpty())
    }

    @Test
    fun saveFromADifferentVisitCannotSubmitAnIdenticalDraft() = mounted { root ->
        rules()
        pick("notFollowing", "DROP")
        val save = onNodeWithTag("alerts-save").action()
        val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
        runOnIdle {
            main.onTabClick(MainScreenTab.HOME)
            save()
        }
        runOnIdle { main.onTabClick(MainScreenTab.NOTIFICATIONS) }
        onNodeWithTag("alerts-save").assertIsDisplayed()
        runOnIdle { save() }
        assertTrue(writes.isEmpty())
        enter("alerts-save")
        assertEquals(listOf(initial.copy(notFollowing = DROP)), writes)
    }

    @Test
    fun retainedSaveAfterAccountRoundTripCannotWriteEvenBeforeFirstSubmission() = mounted {
        rules()
        pick("newAccounts", "FILTER")
        val save = onNodeWithTag("alerts-save").action()
        runOnIdle {
            cycleAccount()
            save()
        }
        waitForIdle()
        assertEquals(credentials.token, account.token)
        assertEquals(listOf("read"), trace)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun returningCredentialsCannotReviveCallbacksOrDeliverLateUnauthorizedReceipt() = mounted { root ->
        rules()
        pick("notFollowing", "DROP")
        val main = root.childStack.value.active.instance
        val errors = mutableListOf<TackleException>()
        val collector = root.errorMessages.onEach { errors += it }.launchIn(CoroutineScope(Dispatchers.Unconfined))
        try {
            val gate = CompletableDeferred<AlertPolicy>()
            val save = onNodeWithTag("alerts-save").action()
            val refresh = onNodeWithTag("alerts-policy-refresh").action()
            runOnIdle {
                pending = gate
                save()
            }
            runOnIdle {
                cycleAccount()
                gate.completeExceptionally(RemoteServerException(null, 401, "Expired"))
                save()
                refresh()
            }
            waitForIdle()
            assertSame(main, root.childStack.value.active.instance)
            assertTrue(errors.isEmpty())
            assertEquals(credentials.token, account.token)
            assertEquals(listOf("read", "write"), trace)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun narrowKeyboardPickerReturnsToExactRuleInBothLocalesAndThemes() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            trace.clear()
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
                rules(ru)
                val fields = listOf("notFollowing", "notFollowers", "newAccounts", "privateMentions", "limitedAccounts")
                for (field in fields) {
                    val row = onNodeWithTag("alerts-policy-$field").performScrollTo().assertHeightIsAtLeast(56.dp)
                    val bounds = row.assertIsDisplayed().getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    row.requestFocus().key(Key.Enter)
                    val cancel = onNodeWithTag("alerts-policy-cancel")
                    cancel.performScrollTo().assertIsDisplayed().requestFocus().key(Key.Escape)
                    row.assertIsFocused()
                }
                val last = onNodeWithTag("alerts-policy-limitedAccounts")
                last.key(Key.Enter)
                onNodeWithTag("alerts-policy-limitedAccounts-DROP").requestFocus().key(Key.Enter)
                last.assertIsFocused()
                onNodeWithTag("alerts-save").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                enter("alerts-feed-tab")
                onNodeWithTag("alerts-policy-keep").assertIsFocused().key(Key.Enter)
                onNodeWithTag("alerts-feed-tab").assertIsFocused()
                assertEquals(listOf("read"), trace)
            }
        }
    }
}
