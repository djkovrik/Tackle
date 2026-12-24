package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.notifications.LocalPushController
import com.sedsoftware.tackle.compose.ui.notifications.NotificationsTabContent
import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import com.sedsoftware.tackle.compose.ui.notifications.PushSettings
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.push_title
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PushSettingsTest {
    private val pushTitle = runBlocking { getString(Res.string.push_title) }

    @Test
    fun noEntryWhenHostHasNoPush() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { NotificationsTabContent(NotificationsTabComponentPreview(initialSection = Section.ALERTS)) }
            }
        }
        onNodeWithTag("alerts-menu").performClick()
        onNodeWithText(pushTitle).assertDoesNotExist()
    }

    @Test
    fun entryRefreshesAvailableControllerOnlyWhenChosen() = runComposeUiTest {
        val controller = FakePushController()
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalPushController provides controller) {
                TackleTheme { NotificationsTabContent(NotificationsTabComponentPreview(initialSection = Section.ALERTS)) }
            }
        }
        onNodeWithTag("alerts-menu").performClick()
        assertEquals(0, controller.refreshes)
        onNodeWithText(pushTitle).performClick()
        onNodeWithTag("push-close").performClick()
        assertEquals(1, controller.refreshes)
    }

    @Test
    fun optInRequiresPermissionAndCodeThenOnlyChangesPushChoices() = runComposeUiTest {
        val controller = FakePushController()
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { PushSettings(controller) {} }
            }
        }
        onNodeWithTag("push-permission").assertDoesNotExist()
        onNodeWithTag("push-submit").assertDoesNotExist()
        runOnIdle { controller.state.value = PushState(PushStatus.PERMISSION) }
        onNodeWithTag("push-code").assertDoesNotExist()
        onNodeWithTag("push-permission").performClick()
        onNodeWithTag("push-submit").assertIsNotEnabled()
        onNodeWithTag("push-types").performScrollTo().performClick()
        onNodeWithTag("push-poll").performScrollTo().performClick()
        onNodeWithTag("push-done").performClick()
        onNodeWithTag("push-source").performScrollTo().performClick()
        onNodeWithTag("push-followed").performScrollTo().performClick()
        onNodeWithTag("push-code").performScrollTo().performTextInput("fixture")
        onNodeWithTag("push-submit").assertIsEnabled().performClick()
        onNodeWithTag("push-code").assertDoesNotExist()
        onNodeWithTag("push-submit").assertDoesNotExist()
        onNodeWithTag("push-types").performScrollTo().performClick()
        onNodeWithTag("push-mention").performScrollTo().performClick()
        onNodeWithTag("push-done").performClick()
        onNodeWithTag("push-submit").performClick()
        runOnIdle {
            val current = controller.state.value
            assertEquals(setOf("poll", "follow", "reblog", "favourite"), current.alerts)
            assertEquals("followed", current.policy)
            controller.state.value = current.copy(
                status = PushStatus.BLOCKED, busy = true, permission = PushPermissionAction.CHANNEL_SETTINGS,
            )
        }
        onNodeWithTag("push-submit").assertDoesNotExist()
        onNodeWithTag("push-disable").assertIsNotEnabled()
        runOnIdle { controller.state.value = controller.state.value.copy(busy = false) }
        onNodeWithTag("push-disable").performScrollTo().performClick()
        onNodeWithTag("push-confirm").performClick()
        runOnIdle { assertEquals(listOf("permission", "enable", "update", "disable"), controller.calls) }
    }

    @Test
    fun requestAndBothRetriesOfferSettingsWithoutAutomaticRequestsOrEnrollment() = runComposeUiTest {
        val controller = FakePushController()
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { PushSettings(controller) {} }
            }
        }
        val actions = listOf(PushPermissionAction.REQUEST, PushPermissionAction.RATIONALE, PushPermissionAction.RETRY)
        for (status in listOf(PushStatus.PERMISSION, PushStatus.BLOCKED)) {
            for (action in actions) {
                runOnIdle {
                    controller.calls.clear()
                    controller.state.value = PushState(status, permission = action)
                }
                onNodeWithTag("push-permission").assertIsEnabled()
                onNodeWithTag("push-code").assertDoesNotExist()
                if (status == PushStatus.BLOCKED) onNodeWithTag("push-disable").assertIsEnabled()
                runOnIdle { assertEquals(emptyList<String>(), controller.calls) }
                onNodeWithTag("push-settings").performScrollTo().performClick()
                runOnIdle { assertEquals(listOf("settings"), controller.calls) }
                onNodeWithTag("push-permission").performScrollTo().performClick()
                onNodeWithTag("push-permission").assertDoesNotExist()
                onNodeWithTag("push-settings").assertDoesNotExist()
                if (status == PushStatus.BLOCKED) {
                    onNodeWithTag("push-submit").assertDoesNotExist()
                } else {
                    onNodeWithTag("push-submit").assertIsNotEnabled()
                }
                runOnIdle { assertEquals(listOf("settings", "permission"), controller.calls) }
            }
        }
    }

    @Test
    fun disabledAppOrChannelOnlyOffersSettingsAndPreservesExistingOptOut() = runComposeUiTest {
        val controller = FakePushController()
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { PushSettings(controller) {} }
            }
        }
        for (status in listOf(PushStatus.PERMISSION, PushStatus.BLOCKED)) {
            for (action in listOf(PushPermissionAction.APP_SETTINGS, PushPermissionAction.CHANNEL_SETTINGS)) {
                runOnIdle {
                    controller.calls.clear()
                    controller.state.value = PushState(status, permission = action)
                }
                onNodeWithTag("push-permission").assertDoesNotExist()
                onNodeWithTag("push-submit").assertDoesNotExist()
                onNodeWithTag("push-settings").performScrollTo().performClick()
                runOnIdle { assertEquals(listOf("settings"), controller.calls) }
                if (status == PushStatus.BLOCKED) {
                    onNodeWithTag("push-disable").performScrollTo().performClick()
                    onNodeWithTag("push-confirm").performClick()
                    runOnIdle { assertEquals(listOf("settings", "disable"), controller.calls) }
                } else {
                    onNodeWithTag("push-disable").assertDoesNotExist()
                }
            }
        }
    }

    private class FakePushController : PushController {
        override val state = MutableStateFlow(PushState(PushStatus.UNAVAILABLE))
        val calls = mutableListOf<String>()

        var refreshes = 0
        override fun refresh() {
            refreshes++
        }

        override fun permission() {
            calls += "permission"
            val status = if (state.value.status == PushStatus.BLOCKED) PushStatus.ON else PushStatus.OFF
            state.value = PushState(status, permission = PushPermissionAction.GRANTED)
        }

        override fun openSettings() {
            calls += "settings"
        }

        override fun enable(code: String, alerts: Set<String>, policy: String) {
            check(code == "fixture")
            calls += "enable"
            state.value = PushState(PushStatus.ON, alerts, policy, permission = PushPermissionAction.GRANTED)
        }

        override fun update(alerts: Set<String>, policy: String) {
            calls += "update"
            state.value = PushState(PushStatus.ON, alerts, policy, permission = PushPermissionAction.GRANTED)
        }

        override fun disable() {
            calls += "disable"
            state.value = PushState(PushStatus.PERMISSION)
        }
    }
}
