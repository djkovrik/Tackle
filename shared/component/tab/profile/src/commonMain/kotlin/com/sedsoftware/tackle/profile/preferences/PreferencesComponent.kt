package com.sedsoftware.tackle.profile.preferences

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.UserPreferences

interface PreferencesComponent {
    val model: Value<Model>
    fun onRefresh()
    fun onUseServerPreferencesChange(enabled: Boolean)
    fun onClearCache()

    data class Model(
        val accountLabel: String,
        val useServerPreferences: Boolean = true,
        val loading: Boolean = false,
        val loadFailed: Boolean = false,
        val clearing: Boolean = false,
        val clearFailed: Boolean = false,
        val cleared: Boolean = false,
        val preferences: UserPreferences = UserPreferences(),
    )
}
