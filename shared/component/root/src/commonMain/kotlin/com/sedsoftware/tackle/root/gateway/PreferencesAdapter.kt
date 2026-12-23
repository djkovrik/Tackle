package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.PreferencesGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal class PreferencesAdapter(
    private val settings: TackleSettings,
    private val api: AuthorizedApi,
    private val tools: TacklePlatformTools,
) : PreferencesGateway {
    override val sessionRevision = (settings as? SessionRevisionSource)?.sessionRevision
    private val revision = sessionRevision?.value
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
        return withContext(PostRequest(owner, domain, token, ::isCurrent)) {
            api.getPreferences().also { ensureActiveAccount() }
        }
    }

    override suspend fun clearImageCaches() {
        ensureActiveAccount()
        tools.clearImageCaches()
    }

    override fun isCurrent(): Boolean =
        sessionRevision?.value == revision && settings.domainNormalized == domain && settings.ownId == owner && settings.token == token

    private fun ensureActiveAccount() {
        if (!isCurrent()) {
            throw CancellationException("Account changed")
        }
    }
}
