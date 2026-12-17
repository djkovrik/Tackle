package com.sedsoftware.tackle.search

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.Search

interface SearchComponent {
    val model: Value<Model>

    fun onQueryChanged(query: String)
    fun onSubmit()
    fun onTypeSelected(type: SearchType)
    fun onLoadMore(type: SearchType)
    fun onRetry()
    fun onAccountClicked(id: String)
    fun onStatusClicked(id: String)
    fun onTagClicked(name: String)
    fun onCollectionClicked(id: String)
    fun onCollectionChanged(id: String, collection: AccountCollection?)

    fun invalidateResults()
    fun updateStatus(status: Status)
    fun removeStatus(statusId: String)

    data class Model(
        val query: String = "",
        val type: SearchType = SearchType.ALL,
        val submitted: Boolean = false,
        val results: Search = Search(emptyList(), emptyList(), emptyList()),
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Set<SearchType> = emptySet(),
        val showFullTextHint: Boolean = false,
    )
}
