package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import kotlinx.coroutines.withTimeoutOrNull

private const val REVOCATION_TIMEOUT_MS = 10_000L

internal class SessionManager(
    private val settings: TackleSettings,
    private val oauth: OAuthApi,
    private val onSessionReady: (TackleSettings) -> Unit = {},
    private val onSessionEnded: (TackleSettings) -> Unit = {},
) {
    fun ready() = onSessionReady(settings)

    fun currentSessionCheck(): () -> Boolean {
        val domain = settings.domainNormalized
        val owner = settings.ownId
        val token = settings.token
        return { domain == settings.domainNormalized && owner == settings.ownId && token == settings.token }
    }

    // Capture the old credentials before Auth can start a new session on another server.
    fun clear(revoke: Boolean): (suspend () -> Unit)? {
        val token = settings.token
        val domain = settings.domainNormalized
        val id = settings.clientId
        val secret = settings.clientSecret

        onSessionEnded(settings)
        settings.token = ""
        settings.vapidPublicKey = ""
        settings.standardPush = false
        settings.clientId = ""
        settings.clientSecret = ""
        settings.ownAvatar = ""
        settings.ownUsername = ""
        settings.ownId = ""
        settings.emojiLastCachedTimestamp = ""
        settings.domainShort = ""
        settings.domainNormalized = ""

        if (!revoke || token.isBlank()) return null
        return {
            check(domain.isNotBlank() && id.isNotBlank() && secret.isNotBlank())
            checkNotNull(withTimeoutOrNull(REVOCATION_TIMEOUT_MS) { oauth.revokeToken(domain, id, secret, token) })
        }
    }
}
