package com.sedsoftware.tackle.editor.attachments.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.editor.attachments.domain.EditorAttachmentsManager
import com.sedsoftware.tackle.editor.attachments.extension.delete
import com.sedsoftware.tackle.editor.attachments.extension.getById
import com.sedsoftware.tackle.editor.attachments.extension.type
import com.sedsoftware.tackle.editor.attachments.extension.updateProgress
import com.sedsoftware.tackle.editor.attachments.extension.updateServerCopy
import com.sedsoftware.tackle.editor.attachments.extension.updateStatus
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.attachments.model.AttachedFileType
import com.sedsoftware.tackle.editor.attachments.model.UploadProgress
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.Intent
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.Label
import com.sedsoftware.tackle.editor.attachments.store.EditorAttachmentsStore.State
import com.sedsoftware.tackle.utils.extension.isImage
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class EditorAttachmentsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditorAttachmentsManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {

    @StoreCreate
    fun create(autoInit: Boolean = true): EditorAttachmentsStore =
        object : EditorAttachmentsStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "EditorAttachmentsStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.ObserveUploadProgress)
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                val uploadJobs = mutableMapOf<String, Job>()
                var submissionActive = false

                onIntent<Intent.SetSubmissionActive> {
                    submissionActive = it.active
                }

                onAction<Action.ObserveUploadProgress> {
                    launch {
                        manager.observeUploadProgress()
                            .flowOn(ioContext)
                            .catch { publish(Label.ErrorCaught(it)) }
                            .collect { dispatch(Msg.UploadProgressAvailable(it)) }
                    }
                }

                onAction<Action.UploadAttachment> {
                    val target = state().selectedFiles.getById(it.id) ?: return@onAction
                    if (target.status != AttachedFile.Status.PENDING && target.status != AttachedFile.Status.ERROR) return@onAction
                    val config = state().config
                    val executor = this
                    val job = launch(start = CoroutineStart.LAZY) {
                        var serverId: String? = null
                        try {
                            val result = withContext(ioContext) {
                                manager.upload(target, onAccepted = { id -> serverId = id })
                            }
                            ensureActive()
                            val media = result.getOrElse { throwable ->
                                uploadJobs.remove(target.id)
                                dispatch(Msg.AttachmentStatusChanged(target.id, AttachedFile.Status.ERROR))
                                publish(Label.ErrorCaught(throwable))
                                return@launch
                            }
                            serverId = media.id
                            dispatch(Msg.AttachmentLoaded(target.id, media))
                            publish(Label.LoadedAttachmentsCountUpdated(state().loadedCount))
                            // The draft owns this upload until publication, removal or store disposal.
                            awaitCancellation()
                        } finally {
                            val id = serverId
                            if (id != null && !submissionActive) {
                                val deleted = withContext(ioContext + NonCancellable) { manager.deleteUnused(id, config) }
                                deleted.onFailure { error -> executor.launch { publish(Label.ErrorCaught(error)) } }
                            }
                        }
                    }
                    uploadJobs[target.id] = job
                    dispatch(Msg.AttachmentStatusChanged(target.id, AttachedFile.Status.LOADING))
                    job.start()
                }

                onIntent<Intent.OnFilesSelected> {
                    if (submissionActive) return@onIntent
                    val currentSelectionSize = state().selectedFiles.size
                    var limit = state().config.statuses.maxMediaAttachments
                    var newSelectionSize = it.files.size
                    val total = currentSelectionSize + newSelectionSize
                    val imagesCount = it.files.count { file -> file.type == AttachedFileType.IMAGE }
                    val nonImagesCount = it.files.count { file -> file.type != AttachedFileType.IMAGE }

                    when {
                        // No attachments + selected multiple different files
                        currentSelectionSize == 0 && it.files.size > 1 && imagesCount > 0 && nonImagesCount > 0 -> {
                            publish(Label.ErrorCaught(TackleException.AttachmentDifferentType))
                            return@onIntent
                        }

                        // No attachments + selected multiple non-images
                        currentSelectionSize == 0 && imagesCount == 0 && nonImagesCount > 1 -> {
                            dispatch(Msg.AttachmentsAtLimit)
                            limit = 1
                        }

                        // Something already attached and different file type selected
                        currentSelectionSize != 0 -> {
                            val firstFileType = state().selectedFiles.first().file.type
                            if (it.files.count { file -> file.type != firstFileType } > 0) {
                                publish(Label.ErrorCaught(TackleException.AttachmentDifferentType))
                                dispatch(Msg.AttachmentsAtLimit)
                                return@onIntent
                            }
                        }
                    }

                    if (total > limit) {
                        publish(Label.ErrorCaught(TackleException.AttachmentsLimitExceeded(limit)))
                        newSelectionSize = limit - currentSelectionSize
                    }

                    val config = state().config
                    val prepared = it.files.take(newSelectionSize).mapNotNull { file ->
                        manager.prepare(file, config)
                            .onFailure { error -> publish(Label.ErrorCaught(error)) }
                            .getOrNull()
                    }
                    prepared.forEach { file -> dispatch(Msg.AttachmentPrepared(file)) }
                    publish(Label.PendingAttachmentsCountUpdated(state().selectedFiles.size))
                    prepared.forEach { file -> forward(Action.UploadAttachment(file.id)) }
                }

                onIntent<Intent.OnFileDeleted> {
                    if (submissionActive) return@onIntent
                    if (state().selectedFiles.getById(it.id) == null) return@onIntent
                    uploadJobs.remove(it.id)?.cancel()
                    dispatch(Msg.FileDeleted(it.id))
                    publish(Label.PendingAttachmentsCountUpdated(state().selectedFiles.size))
                    publish(Label.LoadedAttachmentsCountUpdated(state().loadedCount))
                }

                onIntent<Intent.OnFileRetryClicked> {
                    if (submissionActive) return@onIntent
                    val target = state().selectedFiles.getById(it.id) ?: return@onIntent
                    if (target.status == AttachedFile.Status.ERROR) {
                        forward(Action.UploadAttachment(target.id))
                    }
                }

                onIntent<Intent.ChangeComponentAvailability> { dispatch(Msg.ComponentAvailabilityChanged(it.available)) }

                onIntent<Intent.UpdateInstanceConfig> { dispatch(Msg.InstanceConfigAvailable(it.config)) }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.InstanceConfigAvailable -> copy(
                        config = msg.config,
                        configLoaded = true,
                    )

                    is Msg.ComponentAvailabilityChanged -> copy(
                        attachmentsAvailable = msg.available,
                    )

                    is Msg.UploadProgressAvailable -> copy(
                        selectedFiles = selectedFiles.updateProgress(msg.progress)
                    )

                    is Msg.AttachmentPrepared -> copy(
                        selectedFiles = selectedFiles + listOf(msg.attachment),
                        attachmentsAtLimit = !msg.attachment.file.isImage || selectedFiles.size + 1 >= config.statuses.maxMediaAttachments,
                    )

                    is Msg.FileDeleted -> copy(
                        selectedFiles = selectedFiles.delete(msg.id),
                        attachmentsAtLimit = false,
                    )

                    is Msg.AttachmentStatusChanged -> copy(
                        selectedFiles = selectedFiles.updateStatus(msg.id, msg.status)
                    )

                    is Msg.AttachmentLoaded -> copy(
                        selectedFiles = selectedFiles.updateServerCopy(msg.id, msg.serverAttachment)
                            .updateStatus(msg.id, AttachedFile.Status.LOADED)
                    )

                    is Msg.AttachmentsAtLimit -> copy(
                        attachmentsAtLimit = true,
                    )
                }
            }
        ) {}

    private val State.loadedCount: Int
        get() = selectedFiles.count { it.status == AttachedFile.Status.LOADED }

    private sealed interface Action {
        data object ObserveUploadProgress : Action
        data class UploadAttachment(val id: String) : Action
    }

    private sealed interface Msg {
        data class InstanceConfigAvailable(val config: Instance.Config) : Msg
        data class ComponentAvailabilityChanged(val available: Boolean) : Msg
        data class UploadProgressAvailable(val progress: UploadProgress) : Msg
        data class AttachmentPrepared(val attachment: AttachedFile) : Msg
        data class FileDeleted(val id: String) : Msg
        data class AttachmentStatusChanged(val id: String, val status: AttachedFile.Status) : Msg
        data class AttachmentLoaded(val id: String, val serverAttachment: MediaAttachment) : Msg
        data object AttachmentsAtLimit : Msg
    }
}
