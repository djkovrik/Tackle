package com.sedsoftware.tackle.profile.preferences.domain

import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import com.sedsoftware.tackle.profile.preferences.PreferencesGateway

internal class PreferencesManager(private val gateway: PreferencesGateway) {
    fun isCurrent(): Boolean = gateway.isCurrent()

    fun cached(): Model = Model(
        accountLabel = gateway.accountLabel,
        useServerPreferences = gateway.useServerPreferences,
        preferences = gateway.preferences,
    )

    suspend fun fetch(): Result<UserPreferences> = runCatching { gateway.getPreferences() }

    fun save(preferences: UserPreferences): UserPreferences = preferences.also { gateway.preferences = it }

    fun setEnabled(enabled: Boolean): Result<Unit> = runCatching { gateway.useServerPreferences = enabled }

    suspend fun clear(): Result<Unit> = runCatching { gateway.clearImageCaches() }
}
