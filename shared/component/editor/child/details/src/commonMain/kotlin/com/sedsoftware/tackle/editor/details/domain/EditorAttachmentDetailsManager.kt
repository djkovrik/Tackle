package com.sedsoftware.tackle.editor.details.domain

import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsGateways
import kotlinx.coroutines.CancellationException

class EditorAttachmentDetailsManager(
    private val api: EditorAttachmentDetailsGateways.Api,
) {

    suspend fun updateFile(id: String, description: String?, focus: Pair<Float, Float>?): Result<MediaAttachment> = runCatching {
        api.updateFile(
            id = id,
            description = description,
            focus = focus?.let { (x, y) -> "$x,$y" },
        )
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun getFile(id: String): Result<MediaAttachment> = runCatching {
        api.getFile(id)
    }.onFailure { if (it is CancellationException) throw it }
}
