package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.scheduled.ScheduledApi

internal class ScheduledComponentApi(private val api: AuthorizedApi) : ScheduledApi {
    override suspend fun getScheduledStatuses(maxId: String?) = api.getScheduledStatuses(maxId)

    override suspend fun getScheduledStatus(id: String) = api.getScheduledStatus(id)

    override suspend fun updateScheduledStatus(id: String, scheduledAt: String) = api.updateScheduledStatus(id, scheduledAt)

    override suspend fun deleteScheduledStatus(id: String) = api.deleteScheduledStatus(id)
}
