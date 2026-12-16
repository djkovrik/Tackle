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
            initialState = State(items = listOfNotNull(initialStatus)),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) { dispatch(LoadPage) },
            executorFactory = coroutineExecutorFactory(mainContext) {
                val consumed = mutableSetOf<String>()
                var pageJob: Job? = null
                onIntent<Intent.Refresh> {
                    pageJob?.cancel()
                    consumed.clear()
                    dispatch(Msg.Reset)
                    forward(LoadPage)
                }
                onAction<LoadPage> {
                    val cursor = state().nextMaxId
                    dispatch(Msg.Loading)
                    pageJob = launch {
                        unwrap(
                            result = withContext(ioContext) { manager.loadPage(cursor) },
                            onSuccess = { page ->
                                cursor?.let(consumed::add)
                                dispatch(Msg.Loaded(page.copy(nextMaxId = page.nextMaxId?.takeUnless(consumed::contains))))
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
                    Msg.Reset -> State(pageRevision = pageRevision)
                    Msg.Loading -> copy(loading = true, failed = false)
                    Msg.Failed -> copy(loading = false, failed = true)
                    is Msg.Loaded -> copy(
                        items = (items + msg.page.items).distinctBy { it.id },
                        loading = false,
                        nextMaxId = msg.page.nextMaxId,
                        pageRevision = pageRevision + 1,
                    )
                }
            },
        ) {}

    private data object LoadPage

    private sealed interface Msg {
        data object Reset : Msg
        data object Loading : Msg
        data object Failed : Msg
        data class Loaded(val page: ScheduledStatusPage) : Msg
    }
}
