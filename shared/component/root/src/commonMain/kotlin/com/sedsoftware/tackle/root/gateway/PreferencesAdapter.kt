package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.PreferencesGateway
import kotlinx.coroutines.CancellationException

internal class PreferencesAdapter(
    private val settings: TackleSettings,
    private val api: AuthorizedApi,
    private val tools: TacklePlatformTools,
) : PreferencesGateway {
    private val domain = settings.domainNormalized
    private val owner = settings.ownId
    private val token = settings.token
    override val accountLabel = "@${settings.ownUsername}@${settings.domainShort}"

    override var preferences: UserPreferences
        get() = settings.preferences
        set(value) {
            ensureActiveAccount()
            settings.preferences = value
        }

    override var useServerPreferences: Boolean
        get() = settings.useServerPreferences
        set(value) {
            ensureActiveAccount()
            settings.useServerPreferences = value
        }

    override suspend fun getPreferences(): UserPreferences {
        ensureActiveAccount()
        return api.getPreferences().also { ensureActiveAccount() }
    }

    override suspend fun clearImageCaches() {
        ensureActiveAccount()
        tools.clearImageCaches()
    }

    private fun ensureActiveAccount() {
        if (settings.domainNormalized != domain || settings.ownId != owner || settings.token != token) {
            throw CancellationException("Account changed")
        }
    }
}
