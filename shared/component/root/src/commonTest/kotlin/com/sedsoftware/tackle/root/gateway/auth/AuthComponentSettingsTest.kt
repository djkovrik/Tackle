package com.sedsoftware.tackle.root.gateway.auth

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.root.integration.SessionSettings
import kotlin.test.Test

class AuthComponentSettingsTest {
    @Test
    fun invalidatingCredentialsDeactivatesTheOldSessionBeforeClearingItsTokenOnce() {
        val settings = SessionSettings()
        val sessions = mutableListOf<String>()
        val gateway = AuthComponentSettings(settings) { sessions += it.token }
        gateway.vapidPublicKey = "instance-key"
        gateway.standardPush = true
        assertThat(settings.vapidPublicKey).isEqualTo("instance-key")
        assertThat(settings.standardPush).isEqualTo(true)

        gateway.token = ""
        gateway.token = ""
        gateway.token = "second"
        assertThat(sessions).isEqualTo(listOf("first"))
        assertThat(settings.emojiLastCachedTimestamp).isEqualTo("")
        assertThat(settings.token).isEqualTo("second")
    }
}
