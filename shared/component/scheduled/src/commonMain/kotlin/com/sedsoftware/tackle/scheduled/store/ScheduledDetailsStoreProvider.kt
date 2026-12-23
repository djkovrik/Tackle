package com.sedsoftware.tackle.scheduled.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Draft
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.State
import com.sedsoftware.tackle.utils.ScheduledTime
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.coroutines.CoroutineContext

internal class ScheduledDetailsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: ScheduledManager,
    private val id: String,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val now: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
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
                    if (!manager.current()) return@onAction dispatch(Msg.Gone)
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
                    if (!manager.current()) return@onAction dispatch(Msg.Gone)
                    dispatch(Msg.Saving(action.change))
                    launch {
                        val result = withContext(ioContext) { save(action.change) }
                        ensureActive()
                        if (!manager.current()) return@launch dispatch(Msg.Gone)
                        if (result == null) return@launch dispatch(Msg.InvalidTime)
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
                onIntent<Intent.Reveal> { intent ->
                    if (!manager.current()) return@onIntent dispatch(Msg.Gone)
                    val current = state()
                    if (current.available && current.status === intent.post) dispatch(Msg.Revealed(intent.reveal))
                }
                onIntent<Intent.Retry> {
                    if (!manager.current()) return@onIntent dispatch(Msg.Gone)
                    val current = state()
                    if (current.failed && current.panel == null) {
                        when {
                            current.status == null -> forward(Action.Load)
                            current.deleting -> dispatch(Msg.Show(Panel.Confirm()))
                            else -> dispatch(Msg.Show(Panel.Picker(zone())))
                        }
                    }
                }
                onIntent<Intent.Menu> {
                    if (!manager.current()) return@onIntent dispatch(Msg.Gone)
                    if (state().available) dispatch(Msg.Show(Panel.Menu()))
                }
                onIntent<Intent.Edit> {
                    if (!manager.current()) return@onIntent dispatch(Msg.Gone)
                    if (state().available) dispatch(Msg.Show(Panel.Picker(zone())))
                }
                onIntent<Intent.CancelPost> {
                    if (!manager.current()) return@onIntent dispatch(Msg.Gone)
                    if (state().panel === it.menu) dispatch(Msg.Show(Panel.Confirm()))
                }
                onIntent<Intent.Dismiss> {
                    if (state().panel === it.panel) dispatch(Msg.Show(null))
                }
                onIntent<Intent.Delete> {
                    if (state().panel === it.confirmation) forward(Action.Save(Change.Delete))
                }
                onIntent<Intent.Reschedule> {
                    if (state().panel === it.picker) {
                        forward(Action.Save(Change.Reschedule(Draft(it.local, it.picker.zone))))
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Loading -> State()
                    is Msg.Loaded -> State(status = msg.status, loading = false)
                    is Msg.Revealed -> copy(revealed = msg.value)
                    is Msg.Show -> copy(panel = msg.panel)
                    is Msg.Saving -> copy(
                        saving = true, invalidTime = false, failed = false, panel = null,
                        draft = (msg.change as? Change.Reschedule)?.draft ?: draft,
                        deleting = msg.change == Change.Delete,
                    )
                    Msg.InvalidTime -> copy(saving = false, invalidTime = true, failed = false)
                    Msg.Failed -> copy(loading = false, saving = false, failed = true)
                    Msg.Gone -> State(loading = false, gone = true)
                }
            },
        ) {}

    // Revalidate after the dispatcher hop. A picker can outlive both the
    // five-minute cutoff and the system zone in which it was opened.
    private suspend fun save(change: Change): Result<Label.Saved>? {
        if (!manager.current()) return null
        return when (change) {
            Change.Delete -> manager.delete(id).map { Label.Saved(null) }
            is Change.Reschedule -> {
                val draft = change.draft
                val time = if (draft.zone == zone()) ScheduledTime.resolve(draft.local, now(), draft.zone) else null
                time?.let { manager.reschedule(id, it.toString()).map { updated -> Label.Saved(updated) } }
            }
        }
    }

    private sealed interface Change {
        data object Delete : Change
        data class Reschedule(val draft: Draft) : Change
    }

    private sealed interface Action {
        data object Load : Action
        data class Save(val change: Change) : Action
        data class Error(val exception: Throwable) : Action
    }

    private sealed interface Msg {
        data object Loading : Msg
        data class Loaded(val status: ScheduledStatus) : Msg
        data class Revealed(val value: Boolean) : Msg
        data class Show(val panel: Panel?) : Msg
        data class Saving(val change: Change) : Msg
        data object Failed : Msg
        data object Gone : Msg
        data object InvalidTime : Msg
    }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
