package com.sedsoftware.tackle.editor.store

import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.TackleException
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.domain.EditManager
import com.sedsoftware.tackle.editor.domain.EditManager.Draft
import com.sedsoftware.tackle.editor.store.EditStore.Intent
import com.sedsoftware.tackle.editor.store.EditStore.Label
import com.sedsoftware.tackle.editor.store.EditStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class EditStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditManager,
    private val id: String,
    private val dispatchers: TackleDispatchers,
) {
    private var latestSource: Status? = null

    @StoreCreate
    fun create(autoInit: Boolean = true): EditStore =
        object : EditStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "EditStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(dispatchers.main) { dispatch(Action.Load) },
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                onAction<Action.Load> {
                    dispatch(Msg.Loading)
                    launch {
                        unwrap(
                            result = withContext(dispatchers.io) { manager.load(id) },
                            onSuccess = {
                                val source = latestSource
                                when {
                                    !manager.current -> dispatch(Msg.Unavailable)
                                    source != null && !it.matches(source) -> {
                                        manager.invalidate()
                                        dispatch(Msg.Unavailable)
                                    }
                                    else -> dispatch(Msg.Loaded(it, manager.pollLocked(it) || source?.poll?.expired == true))
                                }
                            },
                            onError = { forward(Action.Error(it)) },
                        )
                    }
                }
                onAction<Action.Error> {
                    when {
                        state().unavailable -> dispatch(Msg.Unavailable)
                        manager.current && (it.error as? TackleException.RemoteServerException)?.code == UNAUTHORIZED -> {
                            dispatch(Msg.Failed)
                            publish(Label.ErrorCaught(it.error))
                        }
                        state().pollLocked -> Unit
                        state().draft != null && manager.unavailable(it.error) -> dispatch(Msg.Unavailable)
                        it.error is EditManager.PollClosed || state().draft?.let(manager::pollLocked) == true -> dispatch(Msg.PollLocked)
                        else -> {
                            dispatch(Msg.Failed)
                            if (manager.current) publish(Label.ErrorCaught(it.error))
                        }
                    }
                }
                onIntent<Intent.Retry> {
                    if (!state().unavailable && state().failed && state().draft == null) forward(Action.Load)
                }
                onIntent<Intent.SourceChanged> { event ->
                    val status = event.status
                    latestSource = status
                    val draft = state().draft
                    if (status == null || (draft != null && !draft.matches(status))) {
                        manager.invalidate()
                        if (!state().saving) dispatch(Msg.Unavailable)
                    } else if (draft != null && status.poll?.expired == true) {
                        // Reject a pending preflight, but let an already submitted PUT settle.
                        manager.closePoll()
                        if (!state().saving) dispatch(Msg.PollLocked)
                    }
                }
                onIntent<Intent.ConfirmExit> {
                    if (state().dirty && !state().saving) dispatch(Msg.Confirm(Any()))
                }
                onIntent<Intent.Stay> { dispatch(Msg.Confirm(null)) }
                onIntent<Intent.Text> { input -> dispatch(Msg.Change { copy(text = input.value) }) }
                onIntent<Intent.Spoiler> { input -> dispatch(Msg.Change { copy(spoilerText = input.value) }) }
                onIntent<Intent.Sensitive> { input -> dispatch(Msg.Change { copy(sensitive = input.value) }) }
                onIntent<Intent.ConsumeSaved> {
                    if (state().pendingSaved != null) {
                        dispatch(if (manager.current) Msg.Consumed else Msg.Unavailable)
                    }
                }
                onIntent<Intent.Save> {
                    val current = state()
                    val draft = current.draft
                    if (current.canSave && draft != null) {
                        if (manager.pollLocked(draft)) {
                            dispatch(Msg.PollLocked)
                            return@onIntent
                        }
                        dispatch(Msg.Saving)
                        launch {
                            unwrap(
                                result = withContext(dispatchers.io) { manager.save(draft) },
                                onSuccess = {
                                    if (state().saving) {
                                        if (manager.current) {
                                            dispatch(Msg.Completed(it))
                                            publish(Label.Saved(it))
                                        } else dispatch(Msg.Unavailable)
                                    }
                                },
                                onError = { forward(Action.Error(it)) },
                            )
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Loading -> State()
                    is Msg.Loaded -> if (unavailable) this else State(
                        msg.draft, msg.draft.update, loading = false, pollLocked = msg.pollLocked,
                    )
                    Msg.PollLocked -> copy(pollLocked = true, failed = false, saving = false)
                    is Msg.Completed -> copy(pendingSaved = msg.status)
                    Msg.Consumed -> copy(pendingSaved = null, saving = false, original = draft?.update)
                    Msg.Unavailable -> copy(
                        pendingSaved = null, unavailable = true, loading = false, saving = false, failed = draft == null,
                    )
                    is Msg.Confirm -> copy(discardRequest = msg.request)
                    Msg.Saving -> copy(saving = true, failed = false)
                    Msg.Failed -> copy(loading = false, saving = false, failed = true)
                    is Msg.Change -> if (draft == null || !editable) this else {
                        copy(draft = draft.copy(update = msg.applyTo(draft.update)), failed = false)
                    }
                }
            },
        ) {}

    private companion object {
        const val UNAUTHORIZED = 401
    }

    private sealed interface Action {
        data object Load : Action
        data class Error(val error: Throwable) : Action
    }

    private sealed interface Msg {
        data object Loading : Msg
        data class Loaded(val draft: Draft, val pollLocked: Boolean) : Msg
        data class Confirm(val request: Any?) : Msg
        data object Unavailable : Msg
        data object PollLocked : Msg
        data class Change(val applyTo: StatusUpdate.() -> StatusUpdate) : Msg
        data class Completed(val status: Status) : Msg
        data object Consumed : Msg
        data object Saving : Msg
        data object Failed : Msg
    }
}
