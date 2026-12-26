package com.sedsoftware.tackle.scheduled

import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage

interface ScheduledApi {
    suspend fun getScheduledStatuses(maxId: String?): ScheduledStatusPage
    suspend fun getScheduledStatus(id: String): ScheduledStatus
    suspend fun updateScheduledStatus(id: String, scheduledAt: String): ScheduledStatus
    suspend fun deleteScheduledStatus(id: String)
}

interface ScheduledSession {
    fun current(): Boolean
}
