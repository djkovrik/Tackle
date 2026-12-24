package com.sedsoftware.tackle.discover.discovery

import kotlinx.coroutines.flow.StateFlow
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.Status

interface DiscoveryUpdates {
    fun invalidateResults()
    fun updateStatus(status: Status)
    fun removeStatus(statusId: String)
    fun onTagChanged(tag: HashTag)
}

interface DiscoveryArticles {
    fun onSelectArticle(url: String)
    fun onDismissArticle(article: DiscoveryComponent.Article)
    fun onWebsite(article: DiscoveryComponent.Article): String?
    fun onOpenLink(url: String)
    fun onCloseLink()
}

interface DiscoveryComponent : DiscoveryUpdates, DiscoveryArticles {
    sealed interface Section {
        data object Tags : Section
        data object Posts : Section
        data object Links : Section
        data class Directory(val local: Boolean = false, val active: Boolean = true) : Section
        data object Suggestions : Section
        data object FollowedTags : Section
        data class Tag(val name: String) : Section
        data class Link(val url: String) : Section
    }

    enum class Feedback { LOAD_FAILED, SAVE_FAILED, LINK_UNAVAILABLE, LINK_UNSUPPORTED, PEOPLE_UNAVAILABLE }

    class Article(val card: PreviewCard)

    data class Model(
        val section: Section = Section.Tags,
        val tags: List<HashTag> = emptyList(),
        val accounts: List<Account> = emptyList(),
        val links: List<PreviewCard> = emptyList(),
        val statuses: List<Status> = emptyList(),
        val tag: HashTag? = null,
        val article: Article? = null,
        val canOpenLink: Boolean = false,
        val busy: Boolean = false,
        val writing: Boolean = false,
        val hasMore: Boolean = false,
        val feedback: Feedback? = null,
        val failureNumber: Long = 0,
        val initialDirectory: Section.Directory = Section.Directory(),
        val directory: Section.Directory = section as? Section.Directory ?: initialDirectory,
        val people: Section = if (section is Section.Directory) section else Section.Suggestions,
    ) {
        val linkClosed: Boolean
            get() = feedback == Feedback.LINK_UNAVAILABLE || feedback == Feedback.LINK_UNSUPPORTED

        val filterCount: Int
            get() = listOf(directory.local != initialDirectory.local, directory.active != initialDirectory.active).count { it }
    }

    val editor: StateFlow<DirectoryEditor?>
    fun onOpenFilters()
    val model: Value<Model>
    fun onSection(section: Section)
    fun onRefresh()
    fun onLoadMore()
    fun onRetry()
    fun onTagClick(name: String)
    fun onAccountClick(id: String)
    fun onStatusClick(id: String)
    fun onDismissSuggestion(id: String)
    fun onSetFollowing(following: Boolean)
}
