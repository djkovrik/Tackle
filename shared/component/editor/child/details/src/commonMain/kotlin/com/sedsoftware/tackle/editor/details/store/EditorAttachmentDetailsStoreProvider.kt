package com.sedsoftware.tackle.editor.details.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.domain.EditorAttachmentDetailsManager
import com.sedsoftware.tackle.editor.details.model.AttachmentParams
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore.Intent
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore.Label
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class EditorAttachmentDetailsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditorAttachmentDetailsManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {
    @StoreCreate
    fun create(
        attachmentType: MediaAttachmentType,
        attachmentUrl: String,
        attachmentId: String,
        attachmentImageParams: AttachmentParams,
        autoInit: Boolean = true,
    ): EditorAttachmentDetailsStore =
        object : EditorAttachmentDetailsStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "EditorAttachmentDetailsStore",
            initialState = State(
                type = attachmentType,
                url = attachmentUrl,
                id = attachmentId,
                params = attachmentImageParams,
            ),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.LoadAttachmentData)
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                onAction<Action.LoadAttachmentData> {
                    dispatch(Msg.Loading)
                    launch {
                        unwrap(
                            result = withContext(ioContext) { manager.getFile(attachmentId) },
                            onSuccess = { attachment: MediaAttachment ->
                                dispatch(Msg.AttachmentLoaded(attachment))
                            },
                            onError = { throwable: Throwable ->
                                dispatch(Msg.LoadFailed)
                                publish(Label.ErrorCaught(throwable))
                            }
                        )
                    }
                }

                onIntent<Intent.RetryLoad> {
                    if (state().loadFailed) forward(Action.LoadAttachmentData)
                }

                onIntent<Intent.SendAttachmentUpdate> {
                    val current = state()
                    if (!current.dataChanged) return@onIntent
                    dispatch(Msg.Saving)
                    launch {
                        unwrap(
                            result = withContext(ioContext) {
                                manager.updateFile(
                                    id = current.id,
                                    description = current.description.takeIf { it != current.initialDescription },
                                    focus = current.focus.takeIf { it != current.initialFocus },
                                )
                            },
                            onSuccess = { attachment: MediaAttachment ->
                                dispatch(Msg.AttachmentLoaded(attachment))
                                publish(Label.AttachmentDataUpdated(attachment))
                            },
                            onError = { throwable: Throwable ->
                                dispatch(Msg.SaveFailed)
                                publish(Label.ErrorCaught(throwable))
                            }
                        )
                    }
                }

                onIntent<Intent.OnAlternateTextInput> {
                    if (state().editable) dispatch(Msg.DescriptionInput(it.text))
                }

                onIntent<Intent.OnFocusInput> {
                    val visual = attachmentType == MediaAttachmentType.IMAGE || attachmentType == MediaAttachmentType.VIDEO
                    val valid = it.x in -1f..1f && it.y in -1f..1f
                    val hasSource = visual && attachmentUrl.isNotBlank()
                    if (hasSource && state().editable && valid) {
                        dispatch(Msg.FocusInput(it.x to it.y))
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.AttachmentLoaded -> copy(
                        loading = false,
                        saving = false,
                        initialDescription = msg.attachment.description,
                        description = msg.attachment.description,
                        initialFocus = msg.attachment.meta?.focus?.let { it.x to it.y } ?: (0f to 0f),
                        focus = msg.attachment.meta?.focus?.let { it.x to it.y } ?: (0f to 0f),
                    )

                    is Msg.DescriptionInput -> copy(description = msg.text, saveFailed = false)
                    is Msg.FocusInput -> copy(focus = msg.focus, saveFailed = false)
                    Msg.Loading -> copy(loading = true, loadFailed = false)
                    Msg.LoadFailed -> copy(loading = false, loadFailed = true)
                    Msg.Saving -> copy(loading = true, saving = true, saveFailed = false)
                    Msg.SaveFailed -> copy(loading = false, saving = false, saveFailed = true)
                }
            },
        ) {}

    private sealed interface Action {
        data object LoadAttachmentData : Action
    }

    private sealed interface Msg {
        data class AttachmentLoaded(val attachment: MediaAttachment) : Msg
        data class DescriptionInput(val text: String) : Msg
        data class FocusInput(val focus: Pair<Float, Float>) : Msg
        data object Saving : Msg
        data object Loading : Msg
        data object LoadFailed : Msg
        data object SaveFailed : Msg
    }
}
