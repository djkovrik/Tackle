package com.sedsoftware.tackle.search.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.subscribe
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.ComponentOutput.SingleStatus
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.search.SearchApi
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchComponent.Model
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.search.domain.SearchManager
import com.sedsoftware.tackle.search.store.SearchStore
import com.sedsoftware.tackle.search.store.SearchStore.Intent
import com.sedsoftware.tackle.search.store.SearchStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SearchComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: SearchApi,
    supportsCollections: suspend () -> Boolean = { false },
    private val output: (ComponentOutput) -> Unit,
    dispatchers: TackleDispatchers,
    sessionActive: () -> Boolean = { true },
) : SearchComponent, ComponentContext by componentContext {

    private val store: SearchStore = instanceKeeper.getStore {
        val manager = SearchManager(api, supportsCollections)
        SearchStoreProvider(storeFactory, manager, dispatchers.main, dispatchers.io, sessionActive).create(autoInit = false)
    }

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) if (checkSession()) output(ComponentOutput.Common.ErrorCaught(label.error))
        }
        store.init()
        lifecycle.subscribe(onResume = { checkSession() }, onDestroy = { scope.cancel() })
    }

    override val model: Value<Model> = store.asValue().map { state ->
        Model(
            query = state.query,
            type = state.type,
            submitted = state.submitted,
            results = state.results.visibleItems(),
            loading = state.loading,
            failed = state.failedType != null,
            hasMore = state.results.offsets.keys,
            showFullTextHint = state.results.showFullTextHint,
        )
    }

    private fun checkSession(): Boolean {
        if (store.sessionActive()) return true
        store.accept(Intent.EndSession)
        return false
    }

    private fun send(intent: Intent) {
        if (checkSession()) store.accept(intent)
    }

    override fun onQueryChanged(query: String) = send(Intent.Edit(query))
    override fun onSubmit() = send(Intent.Submit)
    override fun onTypeSelected(type: SearchType) = send(Intent.Select(type))
    override fun onLoadMore(type: SearchType) = send(Intent.More(type))
    override fun onRetry() = send(Intent.Retry)

    override fun invalidateResults() = send(Intent.Invalidate)
    override fun updateStatus(status: Status) = send(Intent.Update(status))
    override fun removeStatus(statusId: String) = send(Intent.Remove(statusId))
    override fun onCollectionChanged(id: String, collection: AccountCollection?) = send(Intent.CollectionChanged(id, collection))

    override fun onAccountClicked(id: String) {
        if (checkSession() && model.value.results.accounts.any { it.id == id }) output(SingleStatus.AuthorRequested(id))
    }

    override fun onStatusClicked(id: String) {
        if (!checkSession()) return
        val status = model.value.results.statuses.firstOrNull { it.id == id } ?: return
        output(SingleStatus.ThreadRequested(status.reblog?.id ?: status.id))
    }

    override fun onCollectionClicked(id: String) {
        if (checkSession() && model.value.results.collections.any { it.id == id }) output(SingleStatus.CollectionRequested(id))
    }

    override fun onTagClicked(name: String) {
        if (checkSession() && model.value.results.hashtags.any { it.name == name }) output(SingleStatus.HashTagClicked(name))
    }
}
