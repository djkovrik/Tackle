package com.sedsoftware.tackle.instance.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.instance.InstanceComponent.Failure
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import com.sedsoftware.tackle.instance.InstanceComponent.Section.ANNOUNCEMENTS
import com.sedsoftware.tackle.instance.InstanceComponent.Section.INFO
import com.sedsoftware.tackle.instance.domain.InstanceManager
import com.sedsoftware.tackle.instance.domain.InstanceManager.Change
import com.sedsoftware.tackle.instance.store.InstanceStore.Intent
import com.sedsoftware.tackle.instance.store.InstanceStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class InstanceStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: InstanceManager,
    private val dispatchers: TackleDispatchers,
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): InstanceStore =
        object : InstanceStore, Store<Intent, State, Nothing> by storeFactory.create<Intent, Action, Msg, State, Nothing>(
            name = "InstanceStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(dispatchers.main) {
                dispatch(Action.Cache)
                Section.entries.forEach { dispatch(Action.Load(it)) }
            },
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                onAction<Action.Cache> {
                    launch {
                        val cached = withContext(dispatchers.io) { manager.cached() }
                        ensureActive()
                        if (cached != null && manager.isCurrent()) dispatch(Msg.Cached(cached))
                    }
                }
                onIntent<Intent.Refresh> {
                    val model = state().model
                    if (model.loading.isEmpty() && model.busyId == null) {
                        Section.entries.forEach { forward(Action.Load(it)) }
                    }
                }
                onIntent<Intent.Retry> {
                    if (it.section in state().model.errors) forward(Action.Load(it.section))
                }
                onAction<Action.Load> { action ->
                    if (!manager.isCurrent()) {
                        dispatch(Msg.Expired)
                        return@onAction
                    }
                    val section = action.section
                    if (action.afterWrite == null && !state().idle(section)) return@onAction
                    if (action.afterWrite != null && state().model.busyId != action.afterWrite) return@onAction
                    if (action.afterWrite == null) dispatch(Msg.Loading(section))
                    launch {
                        val result = withContext(dispatchers.io) { load(section) }
                        ensureActive()
                        if (!manager.isCurrent()) {
                            dispatch(Msg.Expired)
                            return@launch
                        }
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(it) },
                            onError = { dispatch(Msg.Failed(section, it.failure())) },
                        )
                    }
                }
                onIntent<Intent.Read> { intent ->
                    if (state().row(intent.id)?.read == false) forward(Action.Write(Change.Read(intent.id)))
                }
                onIntent<Intent.React> { intent ->
                    val row = state().row(intent.id) ?: return@onIntent
                    manager.reaction(row, intent.name)?.let { forward(Action.Write(it)) }
                }
                onIntent<Intent.RetryWrite> {
                    // Never replay an ambiguous request. A fresh row permits a new explicit action.
                    if (state().model.failedId != null) forward(Action.Load(ANNOUNCEMENTS))
                }
                onAction<Action.Write> { action ->
                    if (!manager.isCurrent()) {
                        dispatch(Msg.Expired)
                        return@onAction
                    }
                    val change = action.change
                    dispatch(Msg.Writing(change))
                    launch {
                        val result = withContext(dispatchers.io) { manager.write(change) }
                        ensureActive()
                        if (!manager.isCurrent()) {
                            dispatch(Msg.Expired)
                            return@launch
                        }
                        unwrap(
                            result = result,
                            onSuccess = {
                                // An acknowledged write is complete. Retrying a failed reload must only issue GET.
                                dispatch(Msg.Acknowledged(change))
                                forward(Action.Load(ANNOUNCEMENTS, change.id))
                            },
                            onError = { dispatch(Msg.Failed(ANNOUNCEMENTS, it.failure(), change.id)) },
                        )
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.Cached -> if (freshInfo) this else copy(model = model.copy(info = msg.info))
                    is Msg.Loading -> start(msg.section)
                    is Msg.Info -> copy(model = model.finished(INFO).copy(info = msg.info), freshInfo = true)
                    is Msg.Document -> {
                        val key = requireNotNull(msg.section.document)
                        val documents = if (msg.content == null) model.documents - key else model.documents + (key to msg.content)
                        copy(model = model.finished(msg.section).copy(documents = documents))
                    }
                    is Msg.Rows -> copy(model = model.finished(ANNOUNCEMENTS)).reconcile(msg.items)
                    is Msg.Writing -> writing(msg.change).start(ANNOUNCEMENTS, msg.change.id)
                    is Msg.Acknowledged -> acknowledged(msg.change)
                    is Msg.Failed -> copy(
                        model = model.finished(msg.section).copy(
                            errors = model.errors + (msg.section to msg.failure),
                            failedId = if (msg.section == ANNOUNCEMENTS) msg.failedId else model.failedId,
                        ),
                    )
                    Msg.Expired -> State()
                }
            },
        ) {
            override fun isCurrent(): Boolean = manager.isCurrent()
        }

    private fun State.start(section: Section, id: String? = null): State = copy(
        model = model.copy(
            revision = model.revision + 1,
            loading = if (id == null) model.loading + section else model.loading,
            errors = model.errors - section,
            busyId = if (section == ANNOUNCEMENTS) id else model.busyId,
            failedId = if (section == ANNOUNCEMENTS) null else model.failedId,
        ),
    )

    private fun Model.finished(section: Section): Model =
        copy(loading = loading - section, busyId = if (section == ANNOUNCEMENTS) null else busyId)

    private suspend fun load(section: Section): Result<Msg> = when (section) {
        INFO -> manager.info().map { Msg.Info(it) }
        ANNOUNCEMENTS -> manager.announcements().map { Msg.Rows(it) }
        else -> manager.document(requireNotNull(section.document)).map { Msg.Document(section, it) }
    }

    private fun Throwable.failure(): Failure = when ((this as? RemoteServerException)?.code) {
        UNAUTHORIZED -> Failure.UNAUTHORIZED
        RATE_LIMITED -> Failure.RATE_LIMITED
        else -> Failure.TEMPORARY
    }

    private sealed interface Action {
        data object Cache : Action
        data class Load(val section: Section, val afterWrite: String? = null) : Action
        data class Write(val change: Change) : Action
    }

    private sealed interface Msg {
        data class Cached(val info: Instance) : Msg
        data class Loading(val section: Section) : Msg
        data class Info(val info: Instance) : Msg
        data class Document(val section: Section, val content: String?) : Msg
        data class Rows(val items: List<Announcement>) : Msg
        data class Writing(val change: Change) : Msg
        data class Acknowledged(val change: Change) : Msg
        data class Failed(val section: Section, val failure: Failure, val failedId: String? = null) : Msg
        data object Expired : Msg
    }

    private companion object {
        const val UNAUTHORIZED = 401
        const val RATE_LIMITED = 429
    }
}
