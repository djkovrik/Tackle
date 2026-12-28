package com.sedsoftware.tackle.settings.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.settings.desktopSettings
import java.util.UUID
import java.util.prefs.Preferences
import kotlin.test.Test

class DeletionSettingsTest {
    @Test
    fun reopeningBeforeAndAfterErasePreservesOnlyTheCheckpointAndUnrelatedPreferences() {
        val node = Preferences.userRoot().node("tackle-test-" + UUID.randomUUID())
        try {
            fun reopen() = TackleSettingsInternal(desktopSettings(node))
            node.put("external", "unchanged")
            reopen().apply {
                token = "test"
                deletionStep = 1
            }
            reopen().apply {
                assertThat(deletionStep).isEqualTo(1)
                assertThat(token).isEqualTo("test")
                eraseSettings()
            }
            reopen().apply {
                assertThat(token).isEqualTo("")
                assertThat(deletionStep).isEqualTo(1)
                deletionStep = 0
            }
            assertThat(reopen().deletionStep).isEqualTo(0)
            assertThat(node.get("external", "")).isEqualTo("unchanged")
        } finally {
            node.removeNode()
        }
    }
}
