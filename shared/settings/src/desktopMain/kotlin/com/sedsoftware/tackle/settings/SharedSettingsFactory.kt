package com.sedsoftware.tackle.settings

import com.russhwolf.settings.PreferencesSettings
import com.russhwolf.settings.Settings
import com.sedsoftware.tackle.settings.internal.DeletionSettings
import java.util.prefs.Preferences

@Suppress("FunctionName")
fun SharedSettingsFactory(): Settings = desktopSettings(Preferences.userRoot())

internal fun desktopSettings(delegate: Preferences): Settings {
    return object : DeletionSettings, Settings by PreferencesSettings(delegate) {
        override fun checkpoint(key: String, step: Int) {
            if (step == 0) remove(key) else putInt(key, step)
            delegate.flush()
        }

        override fun erase(keys: Set<String>, revisionKey: String, revision: Long) {
            keys.forEach(::remove)
            putLong(revisionKey, revision)
            delegate.flush()
        }
    }
}
