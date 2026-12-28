package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Confirmation
import com.sedsoftware.tackle.quotes.domain.QuotesSession
import kotlinx.coroutines.withTimeoutOrNull

private const val REVOCATION_TIMEOUT_MS = 10_000L

internal class SessionManager(
    private val settings: TackleSettings,
    private val oauth: OAuthApi,
    private val onSessionReady: (TackleSettings) -> Unit = {},
    private val onSessionEnded: (TackleSettings) -> Unit = {},
) {
    val sessionRevision = (settings as? SessionRevisionSource)?.sessionRevision
    private var blocksCurrent: () -> Boolean = { false }
    private var readerBlocks = mutableSetOf<String>()

    fun onAccountUnblocked(id: String) {
        blockedReaders().remove(id)
        quotesSession().unblock(id)
    }

    fun blockedReaders(): MutableSet<String> {
        if (!blocksCurrent()) {
            blocksCurrent = currentSessionCheck()
            readerBlocks = mutableSetOf()
        }
        return readerBlocks
    }

    private var quotes: QuotesSession? = null
    private var moderationChecks = mutableMapOf<String, Confirmation>()
    private var membershipChecks = mutableSetOf<Pair<String, String>>()
    private var uncertainEndorsements = mutableSetOf<String>()
    private var checksCurrent: () -> Boolean = { false }

    // Collection children can be dismissed and rebuilt before a missing receipt is reconciled.
    private fun refreshChecks() {
        if (!checksCurrent()) {
            val revision = sessionRevision?.value
            val active = currentSessionCheck()
            checksCurrent = { active() && sessionRevision?.value == revision }
            moderationChecks = mutableMapOf()
            membershipChecks = mutableSetOf()
            uncertainEndorsements = mutableSetOf()
        }
    }

    fun pendingModeration(): MutableMap<String, Confirmation> {
        refreshChecks()
        return moderationChecks
    }

    fun pendingMemberships(): MutableSet<Pair<String, String>> {
        refreshChecks()
        return membershipChecks
    }

    fun management(owner: String = settings.ownId): ProfileManagement {
        refreshChecks()
        val current = currentSessionCheck()
        return ProfileManagement(
            profileRequest { current() && owner.isNotBlank() && owner == settings.ownId },
            sessionRevision, settings.domainShort, owner, uncertainEndorsements,
        )
    }

    fun quotesSession(): QuotesSession {
        quotes?.takeIf { it.current() }?.let { return it }
        quotes?.close()
        val host = settings.domainNormalized
        val owner = settings.ownId
        val token = settings.token
        return QuotesSession(host, token) {
            host == settings.domainNormalized && owner == settings.ownId && token == settings.token
        }.also { quotes = it }
    }

    fun onDeleted(id: String) {
        quotes?.removed(id)
    }

    fun canRestore(revision: Long?): Boolean =
        revision == sessionRevision?.value && settings.token.isNotBlank() &&
            settings.domainNormalized.isNotBlank() && settings.ownId.isNotBlank()

    fun ready() = onSessionReady(settings)

    fun listRequest(accountId: String?): PostRequest {
        val revision = sessionRevision?.value
        val active = currentSessionCheck()
        return PostRequest(accountId.orEmpty(), settings.domainNormalized, settings.token) {
            active() && revision == sessionRevision?.value
        }
    }

    fun profileRequest(current: () -> Boolean) =
        com.sedsoftware.tackle.domain.api.PostRequest("profile", settings.domainNormalized, settings.token, current)

    fun currentSessionCheck(): () -> Boolean {
        val domain = settings.domainNormalized
        val owner = settings.ownId
        val token = settings.token
        val revision = sessionRevision?.value
        return {
            revision == sessionRevision?.value && domain == settings.domainNormalized && owner == settings.ownId && token == settings.token
        }
    }

    fun clearMemory() {
        quotes?.close()
        quotes = null
        blocksCurrent = { false }
        readerBlocks = mutableSetOf()
        moderationChecks = mutableMapOf()
        checksCurrent = { false }
        membershipChecks = mutableSetOf()
        uncertainEndorsements = mutableSetOf()
    }

    // Capture the old credentials before Auth can start a new session on another server.
    fun clear(revoke: Boolean): (suspend () -> Unit)? {
        val token = settings.token
        val domain = settings.domainNormalized
        val id = settings.clientId
        val secret = settings.clientSecret

        clearMemory()
        onSessionEnded(settings)
        settings.token = ""
        settings.vapidPublicKey = ""
        settings.standardPush = false
        settings.clientId = ""
        settings.clientSecret = ""
        settings.ownAvatar = ""
        settings.ownUsername = ""
        settings.emojiLastCachedTimestamp = ""
        settings.ownId = ""
        settings.domainShort = ""
        settings.domainNormalized = ""

        if (!revoke || token.isBlank()) return null
        return {
            check(domain.isNotBlank() && id.isNotBlank() && secret.isNotBlank())
            checkNotNull(withTimeoutOrNull(REVOCATION_TIMEOUT_MS) { oauth.revokeToken(domain, id, secret, token) })
        }
    }
}
