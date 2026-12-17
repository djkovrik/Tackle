package com.sedsoftware.tackle.search.domain

import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.search.SearchApi
import com.sedsoftware.tackle.search.SearchType

internal class SearchManager(
    private val api: SearchApi,
    private val supportsCollections: suspend () -> Boolean = { false },
) {

    suspend fun load(query: String, type: SearchType, offset: Int?): Result<SearchPage> = runCatching {
        val url = query.startsWith("https://", true) || query.startsWith("http://", true)
        val address = (type == SearchType.ALL || type == SearchType.ACCOUNTS) && remoteAddress.matches(query)
        val request = SearchRequestBundle(
            query = query,
            type = type.parameter,
            limit = PAGE_SIZE,
            offset = offset,
            resolve = if (url || address) true else null,
        )
        val results = api.search(request)
        val collections = results.collections.takeIf { it.isNotEmpty() && type == SearchType.ALL && supportsCollections() }
        SearchPage(results.copy(collections = collections.orEmpty()), type, url || address)
    }

    private companion object {
        val remoteAddress = Regex("""@?[a-zA-Z0-9_]+(?:[.-]+[a-zA-Z0-9_]+)*@[^@\s/]+""")
    }
}

internal data class SearchPage(val rows: Search, val type: SearchType, val direct: Boolean)

internal data class SearchResults(
    val items: Search = Search(emptyList(), emptyList(), emptyList()),
    val offsets: Map<SearchType, Int> = emptyMap(),
    val showFullTextHint: Boolean = false,
    private val removed: Set<String> = emptySet(),
    private val removedCollections: Set<String> = emptySet(),
) {
    fun update(status: Status): SearchResults =
        copy(items = items.copy(statuses = items.statuses.withUpdatedStatus(status)))

    fun remove(id: String): SearchResults =
        copy(
            items = items.copy(statuses = items.statuses.filterNot { it.id == id || it.reblog?.id == id }),
            removed = removed + id,
        )

    fun changeCollection(id: String, collection: AccountCollection?): SearchResults {
        if (collection != null && collection.id != id) return this
        val updated = items.collections.mapNotNull { if (it.id == id) collection else it }
        return copy(
            items = items.copy(collections = updated),
            removedCollections = if (collection == null) removedCollections + id else removedCollections,
        )
    }

    fun append(response: SearchPage): SearchResults {
        val (page, type, direct) = response
        // Mastodon ignores offset without type and can filter posts after applying limit and offset.
        val next = offsets.toMutableMap()
        fun <T> merge(category: SearchType, current: List<T>, rows: List<T>, key: (T) -> String): List<T> {
            if (type != SearchType.ALL && type != category) return current
            val combined = (current + rows).distinctBy(key)
            val mayContinue = rows.size >= PAGE_SIZE || (category == SearchType.STATUSES && !direct)
            if (mayContinue && combined.size > current.size) {
                next[category] = offsets.getOrElse(category) { 0 } + PAGE_SIZE
            } else {
                next.remove(category)
            }
            return combined
        }

        val posts = page.statuses.filterNot { it.id in removed || it.reblog?.id in removed }
        val collections = page.collections.filterNot { it.id in removedCollections }
        val merged = Search(
            accounts = merge(SearchType.ACCOUNTS, items.accounts, page.accounts) { it.id },
            statuses = merge(SearchType.STATUSES, items.statuses, posts) { it.id },
            hashtags = merge(SearchType.HASHTAGS, items.hashtags, page.hashtags) { it.name.lowercase() },
            collections = (items.collections + collections).distinctBy { it.id },
        )
        val hint = when {
            type in offsets -> showFullTextHint
            direct -> false
            else -> (type == SearchType.ALL || type == SearchType.STATUSES) && page.statuses.isEmpty() && merged.collections.isEmpty()
        }
        return copy(items = merged, offsets = next, showFullTextHint = hint)
    }

    fun visibleItems(): Search = items.copy(statuses = items.statuses.filterNot { it.isHiddenIn(FilterContext.PUBLIC) })
}

private const val PAGE_SIZE = 20
