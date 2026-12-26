package com.sedsoftware.tackle.profile.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.profile.ProfileApi
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import com.sedsoftware.tackle.profile.domain.ProfileEditorManager
import com.sedsoftware.tackle.profile.domain.ProfileEditorManager.Change
import com.sedsoftware.tackle.profile.store.ProfileEditorStore.Intent
import com.sedsoftware.tackle.profile.store.ProfileEditorStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ProfileEditorStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: ProfileEditorManager,
    private val dispatchers: TackleDispatchers,
    private val currentSession: () -> Boolean,
) {
    @StoreCreate
    fun create(): ProfileEditorStore =
        object : ProfileEditorStore, Store<Intent, State, Throwable> by storeFactory.create<Intent, Action, Msg, State, Throwable>(
            name = "ProfileEditorStore",
            initialState = State(),
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                var loading: Job? = null
                var attempt = 0L
                onAction<Action.Load> { action ->
                    dispatch(Msg.Loading(action.afterSave, action.checking, ++attempt))
                    loading = launch {
                        val result = withContext(dispatchers.io) { manager.load() }
                        if (!currentSession()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Loaded(it, action.afterSave)) },
                            onError = {
                                dispatch(Msg.Failed(refresh = action.afterSave))
                                publish(it)
                            },
                        )
                    }
                }
                onAction<Action.Write> { action ->
                    dispatch(Msg.Writing(++attempt))
                    launch {
                        val result = withContext(dispatchers.io) { manager.apply(action.change) }
                        if (!currentSession()) return@launch
                        if (result.exceptionOrNull() is ProfileApi.DisclosureRequired) {
                            dispatch(Msg.ReviewCollections)
                            return@launch
                        }
                        unwrap(
                            result = result,
                            onSuccess = { forward(Action.Load(afterSave = true)) },
                            onError = {
                                if (action.change is Change.Save && it.receiptUncertain()) {
                                    forward(Action.Load(afterSave = true, checking = true))
                                } else {
                                    dispatch(Msg.Failed(retry = action.change.takeUnless { change -> change is Change.Save }))
                                    publish(it)
                                }
                            },
                        )
                    }
                }
                onIntent<Intent.Invalidate> {
                    loading?.cancel()
                    dispatch(Msg.Closed)
                }
                onIntent<Intent.Open> { if (!state().model.open) forward(Action.Load()) }
                onIntent<Intent.Edit> { if (state().editable) dispatch(Msg.Edited(it.draft)) }
                onIntent<Intent.Save> {
                    val current = state()
                    val draft = current.model.profile ?: return@onIntent
                    val original = current.original ?: return@onIntent
                    if (current.editable && current.model.canSave) {
                        forward(Action.Write(Change.Save(manager.changes(original, draft), current.model.supportsCollections)))
                    }
                }
                onIntent<Intent.Upload> { if (state().canUpload) forward(Action.Write(it.change)) }
                onIntent<Intent.Delete> {
                    if (state().canDelete(it.image)) forward(Action.Write(Change.Delete(it.image)))
                }
                onIntent<Intent.Retry> {
                    val current = state()
                    if (current.model.failed && !current.model.confirmDiscard) {
                        val model = current.model
                        when {
                            model.refreshFailed || model.checkingReceipt ->
                                forward(Action.Load(afterSave = true, checking = model.checkingReceipt))
                            current.retry != null -> forward(Action.Write(current.retry))
                            model.dirty -> {
                                val update = manager.changes(checkNotNull(current.original), checkNotNull(model.profile))
                                forward(Action.Write(Change.Save(update, model.supportsCollections)))
                            }
                            else -> forward(Action.Load())
                        }
                    }
                }
                onIntent<Intent.Close> {
                    val model = state().model
                    when {
                        model.busy && model.profile != null -> Unit
                        model.dirty -> dispatch(Msg.Confirm(!model.confirmDiscard))
                        else -> {
                            loading?.cancel()
                            dispatch(Msg.Closed)
                        }
                    }
                }
                onIntent<Intent.Discard> { if (state().model.confirmDiscard) dispatch(Msg.Closed) }
                onIntent<Intent.KeepEditing> { dispatch(Msg.Confirm(false)) }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Closed -> State()
                    is Msg.Loading -> if (msg.afterSave) {
                        reading(msg.checking, msg.attempt)
                    } else {
                        State(Model(open = true, busy = true, attempt = msg.attempt))
                    }
                    Msg.ReviewCollections -> copy(
                        model = model.copy(busy = false, saving = false, supportsCollections = true, reviewCollections = true),
                    )
                    is Msg.Writing -> copy(
                        model = model.copy(
                            busy = true, saving = true, failed = false, saved = false, attempt = msg.attempt, reviewCollections = false,
                        ),
                        retry = null,
                    )
                    is Msg.Confirm -> copy(model = model.copy(confirmDiscard = msg.show))
                    is Msg.Edited -> edited(msg.draft)
                    is Msg.Loaded -> if (model.checkingReceipt) reconcile(msg.snapshot) else loaded(msg.snapshot, msg.saved)
                    is Msg.Failed -> copy(
                        model = model.copy(
                            busy = false, saving = false, refreshing = false, failed = true,
                            refreshFailed = msg.refresh && !model.checkingReceipt,
                        ),
                        retry = msg.retry,
                    )
                }
            },
        ) {}

    private sealed interface Action {
        data class Load(val afterSave: Boolean = false, val checking: Boolean = false) : Action
        data class Write(val change: Change) : Action
    }

    private sealed interface Msg {
        data object ReviewCollections : Msg
        data object Closed : Msg
        data class Loading(val afterSave: Boolean, val checking: Boolean, val attempt: Long) : Msg
        data class Writing(val attempt: Long) : Msg
        data class Confirm(val show: Boolean) : Msg
        data class Edited(val draft: EditableProfile) : Msg
        data class Loaded(val snapshot: ProfileApi.Snapshot, val saved: Boolean) : Msg
        data class Failed(val retry: Change? = null, val refresh: Boolean = false) : Msg
    }
}

private fun Throwable.receiptUncertain(): Boolean = when (this) {
    is TackleException.NetworkException, is TackleException.SerializationException, is TackleException.Unknown -> true
    is TackleException.RemoteServerException -> code?.let { it == REQUEST_TIMEOUT || it !in CLIENT_ERRORS } ?: true
    else -> false
}

private const val REQUEST_TIMEOUT = 408
private val CLIENT_ERRORS = 400..499
