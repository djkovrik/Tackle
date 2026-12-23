package com.sedsoftware.tackle.scheduled.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.State
import com.sedsoftware.tackle.utils.ScheduledTime
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class ScheduledDetailsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: ScheduledManager,
    private val id: String,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {

    @StoreCreate
    fun create(autoInit: Boolean = true): ScheduledDetailsStore =
        object : ScheduledDetailsStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "ScheduledDetailsStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) { dispatch(Action.Load) },
            executorFactory = coroutineExecutorFactory(mainContext) {
                onAction<Action.Load> {
                    dispatch(Msg.Loading)
                    launch {
                        val result = withContext(ioContext) { manager.load(id) }
                        ensureActive()
                        if (!manager.current()) return@launch dispatch(Msg.Gone)
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Loaded(it)) },
                            onError = { forward(Action.Error(it)) },
                        )
                    }
                }
                onAction<Action.Save> { action ->
                    dispatch(Msg.Saving)
                    launch {
                        val result = withContext(ioContext) {
                            when (val change = action.change) {
                                Change.Delete -> manager.delete(id).map { Label.Saved(null) }
                                is Change.Reschedule -> manager.reschedule(id, change.time).map { Label.Saved(it) }
                            }
                        }
                        ensureActive()
                        if (!manager.current()) return@launch dispatch(Msg.Gone)
                        unwrap(
                            result = result,
                            onSuccess = { publish(it) },
                            onError = { forward(Action.Error(it)) },
                        )
                    }
                }
                onAction<Action.Error> { action ->
                    val error = action.exception
                    if (error is TackleException.RemoteServerException && error.code == HTTP_NOT_FOUND) {
                        dispatch(Msg.Gone)
                    } else {
                        dispatch(Msg.Failed)
                        publish(Label.ErrorCaught(error))
                    }
                }
                onIntent<Intent.Retry> {
                    if (state().failed && state().status == null) forward(Action.Load)
                }
                onIntent<Intent.Delete> {
                    if (state().status != null && !state().saving) forward(Action.Save(Change.Delete))
                }
                onIntent<Intent.Reschedule> { intent ->
                    if (state().status != null && !state().saving) {
                        val time = ScheduledTime.resolve(intent.dateMillis, intent.hour, intent.minute)
                        if (time == null) dispatch(Msg.InvalidTime) else forward(Action.Save(Change.Reschedule(time)))
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Loading -> State()
                    is Msg.Loaded -> State(status = msg.status, loading = false)
                    Msg.Saving -> copy(saving = true, invalidTime = false, failed = false)
                    Msg.InvalidTime -> copy(invalidTime = true, failed = false)
                    Msg.Failed -> copy(loading = false, saving = false, failed = true)
                    Msg.Gone -> State(loading = false, gone = true)
                }
            },
        ) {}

    private sealed interface Action {
        data object Load : Action
        data class Save(val change: Change) : Action
        data class Error(val exception: Throwable) : Action
    }

    private sealed interface Change {
        data object Delete : Change
        data class Reschedule(val time: String) : Change
    }

    private sealed interface Msg {
        data object Loading : Msg
        data class Loaded(val status: ScheduledStatus) : Msg
        data object Saving : Msg
        data object Failed : Msg
        data object Gone : Msg
        data object InvalidTime : Msg
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
