package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.notifications.NotificationsTabContent
import com.sedsoftware.tackle.compose.ui.notifications.PushController
import com.sedsoftware.tackle.compose.ui.notifications.PushSettings
import com.sedsoftware.tackle.compose.ui.notifications.PushState
import com.sedsoftware.tackle.compose.ui.notifications.PushStatus
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PushSettingsTest {
    @Test
    fun noEntryWhenHostHasNoPush() = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                TackleTheme { NotificationsTabContent(NotificationsTabComponentPreview()) }
            }
        }
        onNodeWithTag("push-open").assertDoesNotExist()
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
        onNodeWithTag("push-poll").performScrollTo().performClick()
        onNodeWithTag("push-followed").performScrollTo().performClick()
        onNodeWithTag("push-code").performScrollTo().performTextInput("fixture")
        onNodeWithTag("push-submit").performScrollTo().assertIsEnabled().performClick()
        onNodeWithTag("push-code").assertDoesNotExist()
        onNodeWithTag("push-submit").assertIsNotEnabled()
        onNodeWithTag("push-mention").performScrollTo().performClick()
        onNodeWithTag("push-submit").performScrollTo().performClick()
        runOnIdle {
            val current = controller.state.value
            assertEquals(setOf("poll", "follow", "reblog", "favourite"), current.alerts)
            assertEquals("followed", current.policy)
            controller.state.value = current.copy(status = PushStatus.BLOCKED, busy = true)
        }
        onNodeWithTag("push-submit").assertDoesNotExist()
        onNodeWithTag("push-disable").performScrollTo().performClick()
        runOnIdle { assertEquals(listOf("permission", "enable", "update", "disable"), controller.calls) }
    }

    private class FakePushController : PushController {
        override val state = MutableStateFlow(PushState(PushStatus.UNAVAILABLE))
        val calls = mutableListOf<String>()

        override fun refresh() = Unit

        override fun permission() {
            calls += "permission"
            state.value = PushState(PushStatus.OFF)
        }

        override fun enable(code: String, alerts: Set<String>, policy: String) {
            check(code == "fixture")
            calls += "enable"
            state.value = PushState(PushStatus.ON, alerts, policy)
        }

        override fun update(alerts: Set<String>, policy: String) {
            calls += "update"
            state.value = PushState(PushStatus.ON, alerts, policy)
        }

        override fun disable() {
            calls += "disable"
            state.value = PushState(PushStatus.PERMISSION)
        }
    }
}
