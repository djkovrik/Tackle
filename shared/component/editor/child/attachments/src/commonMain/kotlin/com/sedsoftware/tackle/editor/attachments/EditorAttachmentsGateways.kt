package com.sedsoftware.tackle.editor.attachments

import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper

interface EditorAttachmentsGateways {
    interface Api {
        suspend fun sendFile(
            file: PlatformFileWrapper,
            onUpload: (Float) -> Unit = {},
            thumbnail: PlatformFileWrapper? = null,
            description: String? = null,
            focus: String? = null,
            onAccepted: (String) -> Unit = {},
        ): MediaAttachment

        suspend fun deleteFile(id: String)
    }
}
