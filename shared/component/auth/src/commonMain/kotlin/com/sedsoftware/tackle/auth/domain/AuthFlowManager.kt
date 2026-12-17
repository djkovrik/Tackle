package com.sedsoftware.tackle.auth.domain

import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.auth.model.ObtainedCredentials
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.Application
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import com.sedsoftware.tackle.utils.extension.isUnauthorized
import com.sedsoftware.tackle.utils.extension.toNormalizedUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

private const val INSTANCE_REFRESH_TIMEOUT_MS = 2_000L

internal class AuthFlowManager(
    private val api: AuthComponentGateways.Api,
    private val database: AuthComponentGateways.Database,
    private val settings: AuthComponentGateways.Settings,
    private val tools: AuthComponentGateways.Tools,
) {
    private val clientAppData: AppClientData by lazy {
        tools.getClientData()
    }

    suspend fun getInstanceInfo(url: String): Result<Instance> = runCatching {
        val response = api.getServerInfo(url)
        database.cacheInstanceInfo(response)
        return@runCatching response
    }.onFailure {
        if (it is CancellationException) throw it
    }

    suspend fun verifyCredentials(refreshInstance: Boolean = true): Result<Boolean> = runCatching {
        if (settings.domainNormalized.isEmpty() || settings.token.isEmpty()) {
            throw TackleException.MissedRegistrationData
        }

        val response: Account = api.verifyCredentials()
        if (response.id.isBlank() || response.acct.isBlank()) {
            clearCredentials()
            return@runCatching false
        }

        settings.ownAvatar = response.avatarStatic
        settings.ownUsername = response.acct
        settings.ownId = response.id
        // Use verified posting defaults until /preferences returns. Older instances expose these in source.
        response.source?.let { source ->
            val saved = settings.preferences
            val visibility = StatusVisibility.entries.firstOrNull { it.name == source.privacy.name && it != StatusVisibility.UNKNOWN }
            settings.preferences = saved.copy(
                visibility = visibility ?: saved.visibility,
                sensitive = if (visibility != null) source.sensitive else saved.sensitive,
                language = source.language.ifBlank { saved.language },
            )
        }

        return@runCatching true
    }.onFailure {
        if (it is CancellationException) throw it
        if (it.isUnauthorized) clearCredentials()
    }.onSuccess { valid ->
        if (valid && refreshInstance) refreshCachedInstance()
    }

    private suspend fun refreshCachedInstance() {
        // A failed refresh must leave the verified session and the last usable editor limits intact.
        runCatching {
            val instance = withTimeoutOrNull(INSTANCE_REFRESH_TIMEOUT_MS) {
                api.getServerInfo(settings.domainNormalized)
            } ?: return

            if (instance.domain == settings.domainShort && instance.config.statuses.maxCharacters > 0) {
                database.cacheInstanceInfo(instance)
            }
        }.onFailure {
            if (it is CancellationException || it !is Exception) throw it
        }
    }

    suspend fun authenticate(domain: String, registration: OAuthRegistration? = null): Result<Boolean> =
        createApp(domain).fold(
            onSuccess = { startAuthFlow(it, registration) },
            onFailure = { Result.failure(it) },
        )

    suspend fun createApp(domain: String): Result<ObtainedCredentials> = runCatching {
        clearCredentials()
        settings.domainNormalized = domain.toNormalizedUrl()
        settings.domainShort = domain

        val response: Application = api.createApp(clientAppData)
        currentCoroutineContext().ensureActive()

        settings.clientId = response.clientId
        settings.clientSecret = response.clientSecret

        return@runCatching ObtainedCredentials(
            clientId = response.clientId,
            clientSecret = response.clientSecret,
        )
    }.onFailure {
        if (it is CancellationException) throw it
    }

    suspend fun startAuthFlow(credentials: ObtainedCredentials, registration: OAuthRegistration? = null): Result<Boolean> = runCatching {
        val accessToken = api.startAuthFlow(
            id = credentials.clientId,
            secret = credentials.clientSecret,
            uri = clientAppData.uri,
            scopes = clientAppData.scopes,
            registration = registration,
        )

        currentCoroutineContext().ensureActive()
        if (accessToken.isBlank()) {
            clearCredentials()
            return@runCatching false
        }
        settings.token = accessToken
        true
    }.onFailure {
        clearCredentials()
        if (it is CancellationException) throw it
    }

    suspend fun openRegistration(url: String, instance: Instance, inviteCode: String?): Result<Unit> = runCatching {
        val target = when {
            inviteCode != null -> "$url/invite/$inviteCode"
            else -> instance.registrationUrl?.takeIf { REGISTRATION_URL.matches(it) } ?: "$url/auth/sign_up"
        }
        tools.openUrl(target)
    }.onFailure {
        if (it is CancellationException) throw it
    }

    fun clearCredentials() {
        settings.token = ""
        settings.clientId = ""
        settings.clientSecret = ""
        settings.ownId = ""
        settings.ownUsername = ""
        settings.ownAvatar = ""
    }

    fun getTextInputEndDelay(): Long = tools.getTextInputEndDelay()

    private companion object {
        val REGISTRATION_URL = Regex("""https://[a-zA-Z0-9.-]+(?::[0-9]+)?(?:[/?#][^\s\\]*)?""")
    }
}
