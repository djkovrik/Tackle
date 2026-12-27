package com.sedsoftware.tackle.push

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessagingAutoInitTest {
    @Test
    fun unconfiguredBuildClearsPersistedOptInBeforeSessionRestore() {
        var enabled = true
        val unconfigured = MessagingAutoInit(true, "") { enabled = it }
        unconfigured.onStartup()
        assertFalse(enabled)
        unconfigured.onEnrollmentChanged(true)
        assertFalse(enabled)
        enabled = true
        unconfigured.onEnrollmentChanged(false)
        assertFalse(enabled)
    }

    @Test
    fun configuredBuildPreservesOptInAndFollowsEnrollmentChanges() {
        val writes = mutableListOf<Boolean>()
        val messaging = MessagingAutoInit(true, "https://relay.invalid") { writes.add(it) }
        assertTrue(messaging.configured)
        messaging.onStartup()
        assertTrue(writes.isEmpty())
        messaging.onEnrollmentChanged(true)
        messaging.onStartup()
        messaging.onEnrollmentChanged(false)
        assertEquals(listOf(true, false), writes)
    }

    @Test
    fun missingDefaultFirebaseAppNeverTouchesMessaging() {
        for (origin in listOf("", "https://relay.invalid")) {
            val missing = MessagingAutoInit(false, origin) { error("Unexpected access to Firebase Messaging") }
            assertFalse(missing.configured)
            missing.onStartup()
            missing.onEnrollmentChanged(false)
            missing.onEnrollmentChanged(true)
        }
    }
}
