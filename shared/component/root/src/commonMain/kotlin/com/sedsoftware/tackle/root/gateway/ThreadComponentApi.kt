package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.thread.ThreadGateway

internal class ThreadComponentApi(private val api: AuthorizedApi) : ThreadGateway {
    override suspend fun getStatus(id: String) = api.getStatus(id)
    override suspend fun getStatusContext(id: String) = api.getStatusContext(id)
}
