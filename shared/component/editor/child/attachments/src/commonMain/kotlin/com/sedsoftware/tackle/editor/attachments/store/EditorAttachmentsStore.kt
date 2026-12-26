package com.sedsoftware.tackle.editor.attachments.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.utils.extension.isImage
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.Intent
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.Label
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.State

internal interface EditorAttachmentsStore : Store<Intent, State, Label> {

    sealed interface Intent {
        data class SetSubmissionActive(val active: Boolean) : Intent
        data class OnFilesSelected(val files: List<PlatformFileWrapper>) : Intent
        data class MetadataSaved(val localId: String, val media: MediaAttachment) : Intent
        data class OnFileDeleted(val id: String) : Intent
        data class OnFileRetryClicked(val id: String) : Intent
        data class ChangeComponentAvailability(val available: Boolean) : Intent
        data class UpdateInstanceConfig(val config: Instance.Config) : Intent
    }

    data class State(
        val config: Instance.Config = Instance.Config(),
        val configLoaded: Boolean = false,
        val selectedFiles: List<AttachedFile> = emptyList(),
        val attachmentsAvailable: Boolean = true,
        val attachmentsVisible: Boolean = false,
        val hasUploadInProgress: Boolean = false,
    ) {
        val attachmentsAtLimit: Boolean
            get() = selectedFiles.size >= config.statuses.maxMediaAttachments || selectedFiles.any { !it.file.isImage }
    }

    sealed class Label {
        data class PendingAttachmentsCountUpdated(val count: Int) : Label()
        data class LoadedAttachmentsCountUpdated(val count: Int) : Label()
        data class ErrorCaught(val throwable: Throwable) : Label()
    }
}
