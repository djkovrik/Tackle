package com.sedsoftware.tackle.push

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessagingAutoInitTest {
    @Test
    fun ordinaryBuildClearsPersistedOptInBeforeSessionRestore() {
        var enabled = true
        val ordinary = MessagingAutoInit(true, "") { enabled = it }
        ordinary.onStartup()
        assertFalse(enabled)
        ordinary.onEnrollmentChanged(true)
        assertFalse(enabled)
        enabled = true
        ordinary.onEnrollmentChanged(false)
        assertFalse(enabled)
    }

    @Test
    fun configuredBuildPreservesOptInAndFollowsEnrollmentChanges() {
        val writes = mutableListOf<Boolean>()
        val beta = MessagingAutoInit(true, "https://relay.invalid") { writes.add(it) }
        assertTrue(beta.configured)
        beta.onStartup()
        assertTrue(writes.isEmpty())
        beta.onEnrollmentChanged(true)
        beta.onStartup()
        beta.onEnrollmentChanged(false)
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
