package com.sedsoftware.tackle.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.russhwolf.settings.Settings
import com.russhwolf.settings.SharedPreferencesSettings
import com.sedsoftware.tackle.settings.internal.DeletionSettings

@Suppress("FunctionName")
fun SharedSettingsFactory(context: Context): Settings {
    val delegate: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
    return object : DeletionSettings, Settings by SharedPreferencesSettings(delegate) {
        override fun checkpoint(key: String, step: Int) {
            val editor = delegate.edit()
            if (step == 0) editor.remove(key) else editor.putInt(key, step)
            check(editor.commit()) { "Cannot persist deletion progress" }
        }

        override fun erase(keys: Set<String>, revisionKey: String, revision: Long) {
            val editor = delegate.edit()
            keys.forEach { editor.remove(it) }
            check(editor.putLong(revisionKey, revision).commit()) { "Cannot erase settings" }
        }
    }
}
