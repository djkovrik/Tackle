package com.sedsoftware.tackle.discover.discovery.domain

import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import kotlinx.coroutines.CancellationException

internal class DiscoveryManager(
    private val api: DiscoveryApi,
    private val mastodonApiVersion: suspend () -> Int?,
) {
    data class Cursor(val offset: Int = 0, val maxId: String? = null)
    data class Page(val model: Model, val next: Cursor? = null)

    suspend fun load(current: Model, cursor: Cursor): Page = when (val section = current.section) {
        Section.Tags -> api.getTrendingTags(cursor.offset, LIMIT).let {
            Page(current.withTags(it), cursor.after(it.size))
        }
        Section.Posts -> api.getTrendingStatuses(cursor.offset, LIMIT).let {
            Page(current.withPosts(it), cursor.after(it.size))
        }
        Section.Links -> {
            val supported = supportsLinks()
            val links = api.getTrendingLinks(cursor.offset, LIMIT)
            val rows = (current.links + links).distinctBy { it.url }
            Page(current.copy(links = rows, canOpenLink = supported), cursor.after(links.size))
        }
        is Section.Directory -> api.getDirectory(cursor.offset, LIMIT, section.local, section.active).let { accounts ->
            Page(current.copy(accounts = (current.accounts + accounts).distinctBy { it.id }), cursor.after(accounts.size))
        }
        Section.Suggestions -> Page(current.copy(accounts = api.getSuggestions(LIMIT).distinctBy { it.id }))
        Section.FollowedTags -> api.getFollowedTags(cursor.maxId, FOLLOWED_TAG_LIMIT).let {
            Page(current.withTags(it.items), it.nextMaxId.asCursor())
        }
        is Section.Tag -> {
            val name = section.name.removePrefix("#")
            Page(current.copy(tag = api.getTag(name).verified(name)))
        }
        is Section.Link -> timeline(current, section.url, cursor)
    }

    suspend fun dismiss(id: String) = api.dismissSuggestion(id)

    suspend fun setFollowing(tag: HashTag, following: Boolean): HashTag {
        val updated = if (following) api.followTag(tag.name) else api.unfollowTag(tag.name)
        check(updated.following == following)
        return updated.verified(tag.name)
    }

    private fun HashTag.verified(expected: String): HashTag = apply {
        check(name.equals(expected, ignoreCase = true))
    }

    private suspend fun timeline(current: Model, url: String, cursor: Cursor): Page {
        val unavailable = Page(current.copy(feedback = Feedback.LINK_UNAVAILABLE))
        if (!supportsLinks()) return unavailable
        return try {
            val page = api.getLinkTimeline(url, cursor.maxId, LIMIT)
            Page(current.withPosts(page.items), page.nextMaxId.asCursor())
        } catch (error: TackleException.RemoteServerException) {
            // A link can stop trending between visiting the list and opening the feed.
            if (error.code == NOT_FOUND || error.code == FORBIDDEN) unavailable else throw error
        }
    }

    // Mastodon 4.3 introduced both link timelines and api_versions.
    private suspend fun supportsLinks(): Boolean =
        runCatching { (mastodonApiVersion() ?: 0) > 0 }.getOrElse {
            if (it is CancellationException || (it is TackleException && it.action == TackleException.Action.LOGOUT)) throw it
            false
        }

    private fun Model.withTags(items: List<HashTag>) =
        copy(tags = (tags + items).distinctBy { it.name.lowercase() })

    private fun Model.withPosts(items: List<Status>) =
        copy(statuses = (statuses + items).distinctBy { it.id }.filterNot { it.isHiddenIn(FilterContext.PUBLIC) })

    // Advance by the server count before removing duplicate and filtered rows.
    private fun Cursor.after(count: Int): Cursor? = if (count < LIMIT) null else Cursor(offset = offset + count)
    private fun String?.asCursor(): Cursor? = this?.takeIf { it.isNotBlank() }?.let { Cursor(maxId = it) }

    private companion object {
        const val LIMIT = 20
        // Mastodon 4.0 does not send pagination headers for followed tags.
        const val FOLLOWED_TAG_LIMIT = 200
        const val NOT_FOUND = 404
        const val FORBIDDEN = 403
    }
}
