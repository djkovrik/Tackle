package com.sedsoftware.tackle.search.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchComponent.Model
import com.sedsoftware.tackle.search.SearchType

class SearchComponentPreview(model: Model) : SearchComponent {
    override val model: Value<Model> = MutableValue(model)
    override fun onQueryChanged(query: String) = Unit
    override fun onSubmit() = Unit
    override fun onTypeSelected(type: SearchType) = Unit
    override fun onLoadMore(type: SearchType) = Unit
    override fun onRetry() = Unit
    override fun onAccountClicked(id: String) = Unit
    override fun onStatusClicked(id: String) = Unit
    override fun onTagClicked(name: String) = Unit
    override fun onCollectionClicked(id: String) = Unit
    override fun onCollectionChanged(id: String, collection: AccountCollection?) = Unit
    override fun invalidateResults() = Unit
    override fun updateStatus(status: Status) = Unit
    override fun removeStatus(statusId: String) = Unit
}
