package com.sedsoftware.tackle.discover.discovery.integration

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.HashTag
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.discover.discovery.DirectoryEditor
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section

class DiscoveryComponentPreview(initial: Model = Model()) : DiscoveryComponent {
    override val editor: StateFlow<DirectoryEditor?> = MutableStateFlow(null)
    override fun onOpenFilters() = Unit
    override val model: Value<Model> = MutableValue(initial)
    override fun onSection(section: Section) = Unit
    override fun invalidateResults() = Unit
    override fun updateStatus(status: Status) = Unit
    override fun removeStatus(statusId: String) = Unit
    override fun onTagChanged(tag: HashTag) = Unit
    override fun onRefresh() = Unit
    override fun onLoadMore() = Unit
    override fun onRetry() = Unit
    override fun onTagClick(name: String) = Unit
    override fun onAccountClick(id: String) = Unit
    override fun onStatusClick(id: String) = Unit
    override fun onSelectArticle(url: String) = Unit
    override fun onDismissArticle(article: DiscoveryComponent.Article) = Unit
    override fun onWebsite(article: DiscoveryComponent.Article): String? = null
    override fun onOpenLink(url: String) = Unit
    override fun onCloseLink() = Unit
    override fun onDismissSuggestion(id: String) = Unit
    override fun onSetFollowing(following: Boolean) = Unit
}
