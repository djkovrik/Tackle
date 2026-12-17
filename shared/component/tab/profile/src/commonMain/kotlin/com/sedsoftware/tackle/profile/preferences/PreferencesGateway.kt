package com.sedsoftware.tackle.profile.preferences

import com.sedsoftware.tackle.domain.model.UserPreferences

interface PreferencesGateway {
    val accountLabel: String
    var useServerPreferences: Boolean
    var preferences: UserPreferences
    suspend fun getPreferences(): UserPreferences
    suspend fun clearImageCaches()
}
