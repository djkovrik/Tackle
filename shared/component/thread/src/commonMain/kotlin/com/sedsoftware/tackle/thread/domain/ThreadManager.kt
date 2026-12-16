package com.sedsoftware.tackle.thread.domain

import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.thread.ThreadGateway

internal class ThreadManager(private val gateway: ThreadGateway) {
    suspend fun load(statusId: String): Result<List<Status>> = runCatching {
        val focus = gateway.getStatus(statusId)
        val context = gateway.getStatusContext(statusId)
        val parents = context.ancestors.filterNot { it.id == focus.id }
        (parents + focus + context.descendants).distinctBy { it.id }
    }
}
