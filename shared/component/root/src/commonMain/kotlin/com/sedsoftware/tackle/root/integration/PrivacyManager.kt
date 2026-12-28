package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Model
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import com.sedsoftware.tackle.root.PrivacyLinks
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

// Acknowledgements only. No second copy of credentials or registration data.
private const val STARTED = 1
private const val WEB_PUSH = 2
private const val RELAY = 4
private const val MESSAGING = 8
private const val INSTALLATION = 16
private const val REPORTS = 32
private const val REVOKED = 64
private const val LOCAL = 128
private const val REQUEST_MS = 10_000L

internal class PrivacyManager(
    private val settings: TackleSettings,
    private val oauth: OAuthApi,
    private val database: TackleDatabase,
    private val tools: TacklePlatformTools,
) {
    val pending: Boolean get() = settings.deletionStep != 0

    fun start() {
        // A failed SharedPreferences commit can already be visible to readers in this process.
        // Reconfirm durability even when resuming from a nonzero in-memory checkpoint.
        settings.deletionStep = settings.deletionStep or STARTED
    }

    fun initial() = Model(
        server = if (pending) "" else origin(settings.domainNormalized)?.removePrefix("https://").orEmpty(),
        stage = if (pending) Stage.DELETING else Stage.IDLE,
        android = tools.supportsFirebaseDeletion,
    )

    suspend fun cacheBytes() = runCatching { tools.imageCacheBytes() }.getOrNull()

    suspend fun open(action: Action): Stage {
        val url = when (action) {
            Action.POLICY -> PrivacyLinks.POLICY
            Action.DELETION -> PrivacyLinks.DELETION
            Action.CHILD_SAFETY -> PrivacyLinks.CHILD_SAFETY
            Action.REPORT -> PrivacyLinks.REPORT
            Action.CONTACT -> PrivacyLinks.CONTACT
            Action.ACCOUNT_SETTINGS, Action.CONFIRM -> {
                val host = origin(settings.domainNormalized) ?: return Stage.LINK_FAILED
                host + if (action == Action.CONFIRM) "/settings/delete" else "/auth/edit"
            }
            else -> return Stage.IDLE
        }
        return when {
            attempt { tools.openUrlAndAwaitResult(url) } -> Stage.IDLE
            url.startsWith("mailto:") -> Stage.MAIL_FAILED
            else -> Stage.LINK_FAILED
        }
    }

    // Null means local cleanup finished. Never infer that providers erased historical data.
    suspend fun erase(localOnly: Boolean): Stage? {
        check(pending)
        val stopped = attempt { tools.stopPushForDeletion() }
        val local = localOnly || done(LOCAL)
        if (!local && !stopped) return Stage.PARTIAL
        if (!done(LOCAL)) {
            val web = !local && step(WEB_PUSH, tools::deleteWebPush)
            val relay = !local && step(RELAY, tools::deleteRelay)
            val token = !local && step(MESSAGING, tools::deleteMessagingToken)
            val installation = token && step(INSTALLATION, tools::deleteInstallation)
            val reports = step(REPORTS, tools::discardReports)
            // Web Push needs a live access token for retries. Other providers have independent credentials.
            val revoked = (web || local) && step(REVOKED, ::revoke)
            val complete = listOf(web, relay, installation, reports, revoked).all { it }
            if (!local && !complete) return Stage.PARTIAL
            settings.deletionStep = settings.deletionStep or LOCAL
        }

        return eraseLocal()
    }

    private suspend fun eraseLocal(): Stage? {
        if (!done(REPORTS)) attempt { tools.discardReports() }
        val images = attempt { tools.clearImageCaches() }
        val files = attempt { tools.erasePrivateFiles() }
        val records = attempt { database.eraseDatabase() }
        val preferences = attempt { settings.eraseSettings() }
        if (listOf(images, files, records, preferences).any { !it }) return Stage.LOCAL_FAILED
        settings.deletionStep = 0
        return null
    }

    private suspend fun revoke() {
        if (settings.token.isBlank()) return
        val host = checkNotNull(origin(settings.domainNormalized))
        check(settings.clientId.isNotBlank() && settings.clientSecret.isNotBlank())
        oauth.revokeToken(host, settings.clientId, settings.clientSecret, settings.token)
    }

    private fun done(flag: Int) = settings.deletionStep and flag != 0

    private suspend fun step(flag: Int, block: suspend () -> Unit): Boolean {
        if (done(flag)) return true
        if (!attempt(block)) return false
        settings.deletionStep = settings.deletionStep or flag
        return true
    }

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        withTimeout(REQUEST_MS) { block() }
        true
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        false
    }
}

private val dnsLabel = Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?")
private const val MAX_PORT = 65535
private const val MAX_HOST = 253

internal fun origin(value: String): String? {
    val authority = value.removePrefix("https://").removeSuffix("/")
    val host = authority.substringBefore(':')
    if (!value.startsWith("https://") || host.length > MAX_HOST || !host.split('.').all(dnsLabel::matches)) return null
    if (':' in authority) {
        val port = authority.substringAfter(':')
        if (!port.all { it in '0'..'9' } || (port.toIntOrNull() ?: 0) !in 1..MAX_PORT) return null
    }
    return "https://$authority"
}
