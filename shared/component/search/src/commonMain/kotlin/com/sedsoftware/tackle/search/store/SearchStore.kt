package com.sedsoftware.tackle.search.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.search.domain.SearchResults
import com.sedsoftware.tackle.search.store.SearchStore.Intent
import com.sedsoftware.tackle.search.store.SearchStore.Label
import com.sedsoftware.tackle.search.store.SearchStore.State

internal interface SearchStore : Store<Intent, State, Label> {

    fun sessionActive(): Boolean

    sealed interface Intent {
        data object EndSession : Intent
        data class Edit(val query: String) : Intent
        data class Select(val type: SearchType) : Intent
        data object Submit : Intent
        data class More(val type: SearchType) : Intent
        data object Retry : Intent
        data object Invalidate : Intent
        data class Update(val status: Status) : Intent
        data class Remove(val id: String) : Intent
        data class CollectionChanged(val id: String, val collection: AccountCollection?) : Intent
    }

    data class State(
        val query: String = "",
        val type: SearchType = SearchType.ALL,
        val submitted: Boolean = false,
        val results: SearchResults = SearchResults(),
        val loading: Boolean = false,
        val failedType: SearchType? = null,
    )

    data class Label(val error: Throwable)
}
