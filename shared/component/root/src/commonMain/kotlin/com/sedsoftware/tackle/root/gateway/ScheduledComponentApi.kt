package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.root.gateway.editor.EditorTabComponentSettings
import com.sedsoftware.tackle.scheduled.ScheduledApi
import com.sedsoftware.tackle.scheduled.ScheduledSession
import kotlinx.coroutines.withContext

internal class ScheduledComponentApi(
    private val api: AuthorizedApi,
    private val session: EditorTabComponentSettings,
) : ScheduledApi, ScheduledSession {
    override fun current(): Boolean = session.isCurrentSession()

    private suspend fun <T> request(block: suspend () -> T): T {
        return withContext(session.request("scheduled")) {
            check(current())
            block()
        }
    }

    override suspend fun getScheduledStatuses(maxId: String?) = request { api.getScheduledStatuses(maxId) }

    override suspend fun getScheduledStatus(id: String) = request { api.getScheduledStatus(id) }

    override suspend fun updateScheduledStatus(id: String, scheduledAt: String) = request { api.updateScheduledStatus(id, scheduledAt) }

    override suspend fun deleteScheduledStatus(id: String) = request { api.deleteScheduledStatus(id) }
}
