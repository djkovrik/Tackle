package com.sedsoftware.tackle.scheduled.domain

import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.scheduled.ScheduledApi
import com.sedsoftware.tackle.scheduled.ScheduledSession

internal class ScheduledManager(private val api: ScheduledApi) {

    fun current(): Boolean = (api as? ScheduledSession)?.current() ?: true

    suspend fun loadPage(maxId: String?): Result<ScheduledStatusPage> =
        runCatching { api.getScheduledStatuses(maxId) }

    suspend fun load(id: String): Result<ScheduledStatus> =
        runCatching { api.getScheduledStatus(id).also { check(it.id == id) } }

    suspend fun reschedule(id: String, scheduledAt: String): Result<ScheduledStatus> =
        runCatching { api.updateScheduledStatus(id, scheduledAt).also { check(it.id == id) } }

    suspend fun delete(id: String): Result<Unit> =
        runCatching { api.deleteScheduledStatus(id) }
}
