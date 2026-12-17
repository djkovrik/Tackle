package com.sedsoftware.tackle.root.gateway.media

import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import kotlinx.coroutines.flow.Flow

internal class ViewMediaComponentApi(
    private val api: UnauthorizedApi,
) : ViewMediaComponentGateways.Api {

    override suspend fun downloadFile(url: String, write: suspend (Flow<ByteArray>) -> Unit) = api.downloadFile(url, write)
}
