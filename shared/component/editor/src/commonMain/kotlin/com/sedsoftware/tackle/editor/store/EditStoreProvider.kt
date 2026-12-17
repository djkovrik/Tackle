package com.sedsoftware.tackle.editor.store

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
                            onSuccess = { dispatch(Msg.Loaded(it, manager.pollLocked(it))) },
                            onError = { forward(Action.Error(it)) },
                        )
                    }
                }
                onAction<Action.Error> {
                    dispatch(Msg.Failed)
                    publish(Label.ErrorCaught(it.error))
                }
                onIntent<Intent.Retry> {
                    if (state().failed && state().draft == null) forward(Action.Load)
                }
                onIntent<Intent.Text> { input -> dispatch(Msg.Change { copy(text = input.value) }) }
                onIntent<Intent.Spoiler> { input -> dispatch(Msg.Change { copy(spoilerText = input.value) }) }
                onIntent<Intent.Sensitive> { input -> dispatch(Msg.Change { copy(sensitive = input.value) }) }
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
                                onSuccess = { publish(Label.Saved(it)) },
                                onError = { forward(Action.Error(it)) },
                            )
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Loading -> State()
                    is Msg.Loaded -> State(msg.draft, msg.draft.update, loading = false, pollLocked = msg.pollLocked)
                    Msg.PollLocked -> copy(pollLocked = true, failed = false)
                    Msg.Saving -> copy(saving = true, failed = false)
                    Msg.Failed -> copy(loading = false, saving = false, failed = true)
                    is Msg.Change -> if (draft == null || saving || pollLocked) this else {
                        copy(draft = draft.copy(update = msg.applyTo(draft.update)), failed = false)
                    }
                }
            },
        ) {}

    private sealed interface Action {
        data object Load : Action
        data class Error(val error: Throwable) : Action
    }

    private sealed interface Msg {
        data object Loading : Msg
        data class Loaded(val draft: Draft, val pollLocked: Boolean) : Msg
        data object PollLocked : Msg
        data class Change(val applyTo: StatusUpdate.() -> StatusUpdate) : Msg
        data object Saving : Msg
        data object Failed : Msg
    }
}
