package com.sedsoftware.tackle.profile.preferences

import com.sedsoftware.tackle.domain.model.UserPreferences
import kotlinx.coroutines.flow.StateFlow

interface PreferencesGateway {
    val sessionRevision: StateFlow<Long>? get() = null
    fun isCurrent(): Boolean = true
    val accountLabel: String
    var useServerPreferences: Boolean
    var preferences: UserPreferences
    suspend fun getPreferences(): UserPreferences
    suspend fun clearImageCaches()
}
