package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.EditGateway
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class EditComponentApi(
    private val api: AuthorizedApi,
    private val settings: TackleSettings,
    private val database: TackleDatabase,
) : EditGateway {
    private val host = settings.domainNormalized
    private val token = settings.token
    private val invalid = MutableStateFlow(false)

    override val ownId = settings.ownId
    override val sessionValid: Boolean
        get() = !invalid.value && ownId.isNotBlank() && ownId == settings.ownId &&
            host == settings.domainNormalized && token == settings.token

    override fun invalidateSource() {
        invalid.value = true
    }

    override suspend fun limits(): EditGateway.Limits {
        check(sessionValid)
        val config = database.getCachedInstanceInfo().first().config
        return EditGateway.Limits(
            maxCharacters = config.statuses.maxCharacters.takeIf { it > 0 } ?: -1,
            reservedPerUrl = config.statuses.charactersReservedPerUrl,
            minPollSeconds = config.polls.minExpiration,
        )
    }

    override suspend fun getStatus(id: String) = request(id) { api.getStatus(id) }
    override suspend fun getStatusSource(id: String) = request(id) { api.getStatusSource(id) }
    override suspend fun updateStatus(id: String, edit: StatusUpdate) = request(id) { api.updateStatus(id, edit) }

    // The store survives Activity recreation. Its request job ends when the route is disposed.
    private suspend fun <T> request(id: String, block: suspend () -> T): T {
        val context = currentCoroutineContext()
        return withContext(PostRequest(id, host, token) { context.isActive && sessionValid }) {
            check(sessionValid)
            block().also { check(sessionValid) }
        }
    }
}
