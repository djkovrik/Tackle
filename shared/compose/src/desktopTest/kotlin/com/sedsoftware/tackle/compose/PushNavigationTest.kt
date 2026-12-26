@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.notifications.LocalPushController
import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.push_app_settings
import tackle.shared.compose.generated.resources.push_ask
import tackle.shared.compose.generated.resources.push_channel_settings
import tackle.shared.compose.generated.resources.push_rationale
import tackle.shared.compose.generated.resources.push_retry
import tackle.shared.compose.generated.resources.push_subscribed
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PushNavigationTest : QueueNavigationFixture() {
    private val initial = PushState(PushStatus.ON, setOf("mention"), permission = PushPermissionAction.GRANTED)
    private val state = MutableStateFlow(initial)
    private var expectedCode = "fixture"
    private val writes = mutableListOf<Write>()
    private data class Write(val epoch: Long, val alerts: Set<String>, val policy: String)

    // Responses are delivered by the test, so callbacks can be replayed both before and after a receipt.
    private val host = object : PushController {
        override val state = this@PushNavigationTest.state

        override fun refresh() {
            trace += "read"
            if (state.value.reconcile) state.value = state.value.copy(busy = true)
        }

        override fun permission() {
            trace += "request"
        }

        override fun openSettings() {
            trace += "settings"
        }

        override fun enable(code: String, alerts: Set<String>, policy: String) {
            check(code == expectedCode)
            trace += "enable"
            record(alerts, policy)
        }

        override fun update(alerts: Set<String>, policy: String) {
            trace += "update"
            record(alerts, policy)
        }

        private fun record(alerts: Set<String>, policy: String) {
            writes += Write(state.value.sessionEpoch, alerts, policy)
            state.value = state.value.copy(busy = true)
        }

        override fun disable() {
            trace += "disable"
            state.value = state.value.copy(busy = true)
        }
    }

    private fun ComposeUiTest.choosePush(ru: Boolean = false) {
        enter("alerts-menu")
        onNodeWithText(if (ru) "Push-уведомления" else "Push notifications").requestFocus().assertIsFocused().key(Key.Enter)
        onNodeWithTag("push-close").assertIsFocused()
    }

    private fun push(
        initialState: PushState = initial,
        narrow: Boolean = false,
        ru: Boolean = false,
        dark: Boolean = false,
        block: ComposeUiTest.() -> Unit,
    ) {
        state.value = initialState
        trace.clear()
        writes.clear()
        mounted(
            sheet = narrow, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
            wrap = { content -> CompositionLocalProvider(LocalPushController provides host) { content() } },
        ) {
            onNodeWithContentDescription(if (ru) "Уведомления" else "Notifications").performClick()
            assertTrue(trace.isEmpty())
            choosePush(ru)
            assertEquals(listOf("read"), trace)
            block()
        }
    }

    @Test
    fun hostWithoutControllerKeepsRulesAndOmitsPush() = mounted {
        onNodeWithContentDescription("Notifications").performClick()
        enter("alerts-menu")
        onNodeWithText("Rules").assertIsFocused()
        onNodeWithText("Push notifications").assertDoesNotExist()
    }

    @Test
    fun deniedAndDismissedRequestsWaitForExplicitRetryAndGrantDoesNotEnroll() = push(PushState(PushStatus.PERMISSION)) {
        val request = onNodeWithTag("push-permission")
        onNodeWithText(runBlocking { getString(Res.string.push_ask) }, substring = true).assertIsDisplayed()
        val outcomes = listOf(
            PushPermissionAction.RATIONALE to Res.string.push_rationale,
            PushPermissionAction.RETRY to Res.string.push_retry,
        )
        for ((index, outcome) in outcomes.withIndex()) {
            val (next, explanation) = outcome
            request.performClick()
            runOnIdle { state.value = state.value.copy(permission = next) }
            onNodeWithText(runBlocking { getString(explanation) }, substring = true).assertIsDisplayed()
            request.assertIsEnabled()
            onNodeWithTag("push-code").assertDoesNotExist()
            assertEquals(index + 1, trace.count { it == "request" })
        }
        request.performClick()
        runOnIdle { state.value = initial.copy(status = PushStatus.OFF) }
        request.assertDoesNotExist()
        onNodeWithTag("push-submit").assertIsNotEnabled()
        assertEquals(listOf("read", "request", "request", "request"), trace)
        onNodeWithTag("push-code").performTextInput(" fixture ")
        val enroll = onNodeWithTag("push-submit").action()
        runOnIdle {
            enroll()
            enroll()
        }
        onNodeWithTag("push-close").assertIsNotEnabled()
        runOnIdle { state.value = state.value.copy(busy = false, failed = true) }
        onNodeWithTag("push-submit").assertIsNotEnabled()
        runOnIdle { enroll() }
        assertEquals(listOf(Write(0, setOf("mention"), "all")), writes)
    }

    @Test
    fun appAndChannelSettingsDoNotChangeSubscriptionUntilFreshConfirmation() =
        push(initial.copy(status = PushStatus.PERMISSION, permission = PushPermissionAction.APP_SETTINGS)) {
            onNodeWithText(runBlocking { getString(Res.string.push_app_settings) }, substring = true).assertIsDisplayed()
            onNodeWithText(runBlocking { getString(Res.string.push_subscribed) }).assertDoesNotExist()
            onNodeWithTag("push-disable").assertDoesNotExist()
            onNodeWithTag("push-permission").assertDoesNotExist()
            enter("push-settings")
            runOnIdle { state.value = initial.copy(status = PushStatus.BLOCKED, permission = PushPermissionAction.CHANNEL_SETTINGS) }
            onNodeWithText(runBlocking { getString(Res.string.push_channel_settings) }, substring = true).assertIsDisplayed()
            onNodeWithText(runBlocking { getString(Res.string.push_subscribed) }).assertIsDisplayed()
            onNodeWithTag("push-permission").assertDoesNotExist()
            enter("push-settings")
            enter("push-disable")
            val stale = onNodeWithTag("push-confirm").action()
            enter("push-keep")
            enter("push-disable")
            runOnIdle { stale() }
            assertEquals(listOf("read", "settings", "settings"), trace)
            val confirm = onNodeWithTag("push-confirm").action()
            runOnIdle {
                confirm()
                confirm()
            }
            assertEquals(listOf("read", "settings", "settings", "disable"), trace)
        }

    @Test
    fun cancelRestoresConfirmedChoicesAndReopeningDoesNotReviveStaleCommands() = push {
        enter("push-types")
        onNodeWithTag("push-mention").assertIsOn().performClick()
        onNodeWithTag("push-done").assertIsNotEnabled()
        enter("push-poll")
        enter("push-cancel")
        onNodeWithTag("push-submit").assertDoesNotExist()
        enter("push-types")
        onNodeWithTag("push-mention").assertIsOn()
        onNodeWithTag("push-poll").assertIsOff().performClick()
        enter("push-done")
        enter("push-source")
        enter("push-none")
        val submit = onNodeWithTag("push-submit").action()
        enter("push-close")
        val leave = onNodeWithTag("push-leave").action()
        enter("push-keep")
        enter("push-close")
        runOnIdle { leave() }
        enter("push-leave")
        onNodeWithTag("alerts-menu").assertIsFocused()
        choosePush()
        onNodeWithTag("push-submit").assertDoesNotExist()
        enter("push-types")
        onNodeWithTag("push-poll").assertIsOff()
        enter("push-cancel")
        enter("push-source")
        onNodeWithTag("push-all").assertIsSelected()
        enter("push-none")
        runOnIdle { submit() }
        assertEquals(listOf("read", "read"), trace)
        enter("push-submit")
        assertEquals(listOf(Write(0, setOf("mention"), "none")), writes)
    }

    @Test
    fun sameFrameTextAndStaleVisitAreIndependent() = push(initial.copy(status = PushStatus.OFF)) {
        fun edit() = checkNotNull(onNodeWithTag("push-code").fetchSemanticsNode().config[SemanticsActions.SetText].action)
        val stale = edit()
        runOnIdle { stale(AnnotatedString("old")) }
        enter("push-close")
        enter("push-leave")
        choosePush()
        val current = edit()
        expectedCode = "ab"
        runOnIdle {
            current(AnnotatedString("a"))
            current(AnnotatedString("ab"))
            stale(AnnotatedString("stale"))
        }
        enter("push-submit")
        assertEquals(listOf("read", "read", "enable"), trace)
    }

    @Test
    fun conflictPreservesBothChoicesUntilNewConsent() = push {
        enter("push-source")
        enter("push-follower")
        enter("push-types")
        enter("push-poll")
        enter("push-done")
        val old = onNodeWithTag("push-submit").action()
        runOnIdle { old() }
        runOnIdle {
            state.value = initial.copy(alerts = setOf("status"), policy = "none", failed = true, conflict = true)
        }
        onNodeWithTag("push-submit").assertIsEnabled()
        runOnIdle { old() }
        assertEquals(1, writes.size)
        enter("push-submit")
        assertEquals(List(2) { Write(0, setOf("mention", "poll"), "follower") }, writes)
    }

    @Test
    fun pendingAndRejectedUpdatesKeepOnlyLatestConsentAndSaveBothCategoriesTogether() = push {
        enter("push-source")
        enter("push-followed")
        val sourceOnly = onNodeWithTag("push-submit").action()
        enter("push-types")
        enter("push-mention")
        onNodeWithTag("push-done").assertIsNotEnabled()
        enter("push-poll")
        enter("push-done")
        val save = onNodeWithTag("push-submit").action()
        runOnIdle {
            sourceOnly()
            assertTrue(writes.isEmpty())
            save()
            save()
        }
        val expected = Write(0, setOf("poll"), "followed")
        onNodeWithTag("push-close").assertIsNotEnabled()
        onNodeWithTag("push-disable").assertIsNotEnabled()
        runOnIdle { state.value = initial.copy(failed = true) }
        onNodeWithTag("push-submit").assertIsEnabled()
        runOnIdle { save() }
        assertEquals(listOf(expected), writes)
        enter("push-submit")
        runOnIdle { state.value = initial.copy(alerts = expected.alerts, policy = expected.policy) }
        onNodeWithTag("push-submit").assertDoesNotExist()
        assertEquals(listOf(expected, expected), writes)
        assertEquals(listOf("read", "update", "update"), trace)
    }

    @Test
    fun uncertainWriteAllowsOnlyReadUntilServerConfirms() = push {
        enter("push-source")
        enter("push-follower")
        val save = onNodeWithTag("push-submit").action()
        runOnIdle { save() }
        onNodeWithTag("push-close").assertIsNotEnabled()
        val uncertain = initial.copy(failed = true, reconcile = true)
        runOnIdle { state.value = uncertain }
        val read = onNodeWithTag("push-check").action()
        runOnIdle {
            save()
            read()
            read()
        }
        onNodeWithTag("push-close").assertIsNotEnabled()
        runOnIdle { state.value = uncertain }
        enter("push-check")
        runOnIdle { state.value = initial.copy(policy = "follower") }
        onNodeWithTag("push-submit").assertDoesNotExist()
        runOnIdle {
            save()
            read()
        }
        assertEquals(listOf("read", "update", "read", "read"), trace)
        assertEquals(listOf(Write(0, setOf("mention"), "follower")), writes)
    }

    @Test
    fun accountRoundTripBeforeRecompositionInvalidatesCapturedSave() = push {
        enter("push-source")
        enter("push-followed")
        val save = onNodeWithTag("push-submit").action()
        runOnIdle {
            cycleAccount()
            state.value = initial.copy(sessionEpoch = 1)
            state.value = initial.copy(sessionEpoch = 2)
            save()
        }
        waitForIdle()
        assertEquals(credentials.token, account.token)
        onNodeWithTag("push-submit").assertDoesNotExist()
        assertTrue(writes.isEmpty())
        enter("push-source")
        enter("push-followed")
        runOnIdle { save() }
        assertTrue(writes.isEmpty())
        enter("push-submit")
        assertEquals(listOf(Write(2, setOf("mention"), "followed")), writes)
    }

    @Test
    fun narrowKeyboardPickersRestoreExactRowAndReachLastTypeAcrossLocalesAndThemes() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            push(narrow = true, ru = ru, dark = dark) {
                for (tag in listOf("push-source", "push-types")) {
                    val row = onNodeWithTag(tag).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    val bounds = row.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    row.requestFocus().assertIsFocused().key(Key.Enter)
                    onNodeWithTag("push-cancel").assertIsDisplayed().requestFocus().key(Key.Escape)
                    row.assertIsFocused().key(Key.Enter)
                    if (tag == "push-source") {
                        onNodeWithTag("push-follower").performScrollTo().requestFocus().key(Key.Enter)
                    } else {
                        val last = onNodeWithTag("push-admin.report").performScrollTo().assertIsDisplayed()
                        last.requestFocus().assertIsFocused().key(Key.Enter)
                        last.assertIsOn()
                        enter("push-done")
                    }
                    row.assertIsFocused()
                }
                enter("push-submit")
                assertEquals(listOf(Write(0, setOf("mention", "admin.report"), "follower")), writes)
            }
        }
    }
}
