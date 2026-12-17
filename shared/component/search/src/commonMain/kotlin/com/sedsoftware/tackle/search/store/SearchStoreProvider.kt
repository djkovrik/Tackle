package com.sedsoftware.tackle.search.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.search.domain.SearchManager
import com.sedsoftware.tackle.search.domain.SearchPage
import com.sedsoftware.tackle.search.domain.SearchResults
import com.sedsoftware.tackle.search.store.SearchStore.Intent
import com.sedsoftware.tackle.search.store.SearchStore.Label
import com.sedsoftware.tackle.search.store.SearchStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class SearchStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: SearchManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): SearchStore =
        object : SearchStore, Store<Intent, State, Label> by storeFactory.create<Intent, Load, Msg, State, Label>(
            name = "SearchStore",
            initialState = State(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(mainContext) {
                var job: Job? = null
                onIntent<Intent.Edit> {
                    if (it.query != state().query) {
                        job?.cancel()
                        dispatch(Msg.Reset(it.query, state().type))
                    }
                }
                onIntent<Intent.Select> {
                    val current = state()
                    if (it.type != current.type) {
                        job?.cancel()
                        dispatch(Msg.Reset(current.query, it.type))
                        if (current.submitted) forward(Load(it.type))
                    }
                }
                onIntent<Intent.Submit> {
                    val current = state()
                    if (!current.loading && current.query.isNotBlank()) {
                        dispatch(Msg.Reset(current.query, current.type))
                        forward(Load(current.type))
                    }
                }
                onIntent<Intent.More> {
                    val current = state()
                    if (!current.loading && current.failedType == null && it.type in current.results.offsets) {
                        forward(Load(it.type))
                    }
                }
                onIntent<Intent.Retry> {
                    state().failedType?.let { forward(Load(it)) }
                }
                onIntent<Intent.Invalidate> {
                    job?.cancel()
                    dispatch(Msg.Reset(state().query, state().type))
                }
                onIntent<Intent.Update> { dispatch(Msg.Changed(state().results.update(it.status))) }
                onIntent<Intent.Remove> { dispatch(Msg.Changed(state().results.remove(it.id))) }
                onIntent<Intent.CollectionChanged> {
                    dispatch(Msg.Changed(state().results.changeCollection(it.id, it.collection)))
                }
                onAction<Load> { action ->
                    val current = state()
                    dispatch(Msg.Loading)
                    job = launch {
                        val result = withContext(ioContext) {
                            manager.load(current.query.trim(), action.type, current.results.offsets[action.type])
                        }
                        ensureActive()
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Loaded(it)) },
                            onError = {
                                dispatch(Msg.Failed(action.type))
                                publish(Label(it))
                            },
                        )
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.Reset -> State(query = msg.query, type = msg.type)
                    Msg.Loading -> copy(submitted = true, loading = true, failedType = null)
                    is Msg.Loaded -> copy(results = results.append(msg.page), loading = false)
                    is Msg.Changed -> copy(results = msg.results)
                    is Msg.Failed -> copy(loading = false, failedType = msg.type)
                }
            },
        ) {}

    private data class Load(val type: SearchType)

    private sealed interface Msg {
        data class Reset(val query: String, val type: SearchType) : Msg
        data object Loading : Msg
        data class Failed(val type: SearchType) : Msg
        data class Loaded(val page: SearchPage) : Msg
        data class Changed(val results: SearchResults) : Msg
    }
}
