package com.sedsoftware.tackle.main.viewmedia.domain

import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.sink
import kotlinx.coroutines.flow.Flow
import kotlinx.io.buffered

internal class FileDownloadManager(
    private val api: ViewMediaComponentGateways.Api,
) {
    suspend fun downloadFile(url: String, destination: PlatformFile): Flow<Float> =
        api.downloadFile(url) { chunks ->
            destination.sink().buffered().use { sink ->
                chunks.collect { sink.write(it) }
            }
        }
}
