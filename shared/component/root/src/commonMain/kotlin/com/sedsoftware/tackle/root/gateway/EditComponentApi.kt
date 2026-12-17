package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.EditGateway
import kotlinx.coroutines.flow.first

internal class EditComponentApi(
    private val api: AuthorizedApi,
    private val settings: TackleSettings,
    private val database: TackleDatabase,
) : EditGateway {
    override val ownId: String get() = settings.ownId
    override suspend fun minPollSeconds() = database.getCachedInstanceInfo().first().config.polls.minExpiration
    override suspend fun getStatus(id: String) = api.getStatus(id)
    override suspend fun getStatusSource(id: String) = api.getStatusSource(id)
    override suspend fun updateStatus(id: String, edit: StatusUpdate) = api.updateStatus(id, edit)
}
