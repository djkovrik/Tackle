package com.sedsoftware.tackle.search.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.search.SearchApi
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.search.domain.SearchManager
import com.sedsoftware.tackle.search.store.SearchStore.Intent
import com.sedsoftware.tackle.search.store.SearchStore.Label
import com.sedsoftware.tackle.search.store.SearchStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class SearchStoreTest : StoreTest<Intent, State, Label>() {
    private var active = true
    private val requests = mutableListOf<SearchRequestBundle>()
    private var response = Search(emptyList(), emptyList(), emptyList())
    private val api = SearchApi { request ->
        requests.add(request)
        if (requests.size == 1) throw RemoteServerException(null, 429, "Slow down", retryAfter = "30")
        response
    }

    @BeforeTest
    fun beforeTest() {
        setUp()
        store.init()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun rateLimitPreservesTheFirstRequestForManualRetry() = runTest {
        store.accept(Intent.Edit("@alex@remote.example"))
        store.accept(Intent.Submit)
        store.accept(Intent.More(SearchType.ACCOUNTS))
        assertThat(store.state.failedType).isEqualTo(SearchType.ALL)
        assertThat((labels.single().error as RemoteServerException).retryAfter).isEqualTo("30")
        assertThat(requests.size).isEqualTo(1)

        store.accept(Intent.Retry)
        store.accept(Intent.Retry)
        val request = SearchRequestBundle("@alex@remote.example", resolve = true, limit = 20)
        assertThat(requests).isEqualTo(listOf(request, request))
        assertThat(store.state.failedType).isEqualTo(null)
        assertThat(store.state.results.showFullTextHint).isFalse()
    }

    @Test
    fun retryCannotRestoreDeletedCollectionAndEditsDoNotTriggerNetworkRequests() = runTest {
        val deleted = AccountCollection("007", "003", "Artists")
        val remaining = deleted.copy(id = "008", name = "Writers")
        response = response.copy(collections = listOf(deleted, remaining))
        store.accept(Intent.Edit("https://remote.example/collections/123"))
        store.accept(Intent.Submit)
        store.accept(Intent.CollectionChanged(deleted.id, null))
        store.accept(Intent.Retry)
        assertThat(store.state.results.items.collections).isEqualTo(listOf(remaining))
        val renamed = remaining.copy(name = "Poets")
        store.accept(Intent.CollectionChanged(renamed.id, renamed))
        assertThat(store.state.results.items.collections).isEqualTo(listOf(renamed))
        assertThat(requests.size).isEqualTo(2)
    }

    @Test
    fun sessionEndDiscardsFailedPageAndPreventsRetry() = runTest {
        store.accept(Intent.Edit("river"))
        store.accept(Intent.Submit)
        active = false
        store.accept(Intent.Retry)
        assertThat(store.state).isEqualTo(State())
        assertThat(requests.size).isEqualTo(1)
        assertThat(labels.size).isEqualTo(1)
    }

    override fun createStore(): SearchStore =
        SearchStoreProvider(DefaultStoreFactory(), SearchManager(api) { true }, Dispatchers.Unconfined, Dispatchers.Unconfined) { active }
            .create(autoInit = false)
}
