package com.sedsoftware.tackle.scheduled.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class ScheduledStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: ScheduledManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val initialStatus: ScheduledStatus? = null,
) {

    @StoreCreate
    fun create(autoInit: Boolean = true): ScheduledStore =
        object : ScheduledStore, Store<Intent, State, Label> by storeFactory.create<Intent, LoadPage, Msg, State, Label>(
            name = "ScheduledStore",
            initialState = State(items = listOfNotNull(initialStatus?.takeIf { it.id.isNotBlank() })),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) { dispatch(LoadPage) },
            executorFactory = coroutineExecutorFactory(mainContext) {
                val consumed = mutableSetOf<String>()
                var pageJob: Job? = null
                var replacing = false
                var seed = initialStatus?.takeIf { it.id.isNotBlank() }
                val removed = mutableSetOf<String>()
                val confirmed = mutableMapOf<String, ScheduledStatus>()
                onIntent<Intent.Invalidate> {
                    pageJob?.cancel()
                    consumed.clear()
                    confirmed.clear()
                    removed.clear()
                    seed = null
                    dispatch(Msg.Invalidated)
                }
                onIntent<Intent.Refresh> {
                    pageJob?.cancel()
                    consumed.clear()
                    seed = null
                    replacing = true
                    dispatch(Msg.Refreshing(null))
                    forward(LoadPage)
                }
                onIntent<Intent.Reconcile> { change ->
                    pageJob?.cancel()
                    consumed.clear()
                    replacing = true
                    if (seed?.id == change.id) seed = null
                    if (change.updated == null) {
                        removed.add(change.id)
                        confirmed.remove(change.id)
                    } else {
                        confirmed[change.id] = change.updated
                    }
                    dispatch(Msg.Refreshing(change))
                    forward(LoadPage)
                }
                onAction<LoadPage> {
                    val cursor = state().nextMaxId
                    dispatch(Msg.Loading)
                    pageJob = launch {
                        if (!manager.current()) return@launch dispatch(Msg.Invalidated)
                        val result = withContext(ioContext) { manager.loadPage(cursor) }
                        ensureActive()
                        if (!manager.current()) return@launch dispatch(Msg.Invalidated)
                        unwrap(
                            result = result,
                            onSuccess = { page ->
                                cursor?.let(consumed::add)
                                // A first page can lag a successful create or PUT. Retire each
                                // override only when that record is observed at the expected time.
                                for (row in page.items) {
                                    if (row.id == seed?.id) seed = null
                                    if (confirmed[row.id]?.sameTime(row) == true) confirmed.remove(row.id)
                                }
                                val rows = (confirmed.values + listOfNotNull(seed) + page.items)
                                    .filterNot { it.id.isBlank() || it.id in removed }
                                val next = page.nextMaxId?.takeIf { it.isNotBlank() && it !in consumed }
                                val loaded = Msg.Loaded(ScheduledStatusPage(rows, next), replacing)
                                replacing = false
                                dispatch(loaded)
                            },
                            onError = {
                                dispatch(Msg.Failed)
                                publish(Label.ErrorCaught(it))
                            },
                        )
                    }
                }

                onIntent<Intent.LoadMore> {
                    if (!state().loading && !state().failed && state().nextMaxId != null) {
                        forward(LoadPage)
                    }
                }

                onIntent<Intent.Retry> {
                    if (state().failed) {
                        forward(LoadPage)
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Invalidated -> State(loading = false)
                    is Msg.Refreshing -> copy(
                        items = items.filterNot { it.id == msg.change?.id } + listOfNotNull(msg.change?.updated),
                        loading = true,
                        failed = false,
                        nextMaxId = null,
                    )
                    Msg.Loading -> copy(loading = true, failed = false)
                    Msg.Failed -> copy(loading = false, failed = true)
                    is Msg.Loaded -> copy(
                        items = (if (msg.replace) msg.page.items else items + msg.page.items).distinctBy { it.id },
                        loading = false,
                        nextMaxId = msg.page.nextMaxId,
                        pageRevision = pageRevision + 1,
                    )
                }
            },
        ) {}

    private data object LoadPage

    private sealed interface Msg {
        data object Invalidated : Msg
        data class Refreshing(val change: Intent.Reconcile?) : Msg
        data object Loading : Msg
        data object Failed : Msg
        data class Loaded(val page: ScheduledStatusPage, val replace: Boolean) : Msg
    }
}

private fun ScheduledStatus.sameTime(other: ScheduledStatus): Boolean =
    if (scheduledInstant != null || other.scheduledInstant != null) scheduledInstant == other.scheduledInstant
    else scheduledAt == other.scheduledAt
