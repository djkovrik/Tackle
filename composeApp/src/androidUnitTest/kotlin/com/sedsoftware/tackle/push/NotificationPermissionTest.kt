package com.sedsoftware.tackle.push

import com.sedsoftware.tackle.compose.ui.notifications.PushPermissionAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationPermissionTest {
    @Test
    fun initialRequestDismissalAndRationaleRemainExplicitChoices() {
        val missing = notificationAccess(missingRuntimePermission = true, appEnabled = false, channelBlocked = false)
        assertEquals(PushPermissionAction.REQUEST, permissionAction(missing, showRationale = false, attempted = false))
        assertEquals(PushPermissionAction.RETRY, permissionAction(missing, showRationale = false, attempted = true))
        // Android can still recommend a rationale after process restart without local attempt history.
        for (attempted in listOf(false, true)) {
            assertEquals(PushPermissionAction.RATIONALE, permissionAction(missing, showRationale = true, attempted))
        }
        assertTrue(missing.canRequest())
        assertTrue(PushPermissionAction.RETRY.canRequest())
        assertTrue(PushPermissionAction.RATIONALE.canRequest())
    }

    @Test
    fun androidSwitchesTakePrecedenceOverStaleRequestHistory() {
        val app = notificationAccess(missingRuntimePermission = false, appEnabled = false, channelBlocked = true)
        val channel = notificationAccess(missingRuntimePermission = false, appEnabled = true, channelBlocked = true)
        val granted = notificationAccess(missingRuntimePermission = false, appEnabled = true, channelBlocked = false)
        assertEquals(PushPermissionAction.APP_SETTINGS, app)
        assertEquals(PushPermissionAction.CHANNEL_SETTINGS, channel)
        assertEquals(PushPermissionAction.GRANTED, granted)
        for (access in listOf(app, channel, granted)) {
            assertEquals(access, permissionAction(access, showRationale = true, attempted = true))
            assertFalse(access.canRequest())
        }
    }
}
