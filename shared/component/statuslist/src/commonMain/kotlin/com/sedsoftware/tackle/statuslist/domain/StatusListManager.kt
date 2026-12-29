package com.sedsoftware.tackle.statuslist.domain

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.filterContext
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.params.ParamsContent
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.domain.StatusSessionOwner
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class StatusListManager(
    private val timeline: Timeline,
    private val api: StatusComponentGateways.Api,
) {

    private val resourceId = when (timeline) {
        is Timeline.Public -> "public"
        is Timeline.HashTag -> timeline.hashtag
        is Timeline.List -> timeline.listId
        is Timeline.Account -> timeline.id
        else -> null
    }
    private val session = (api as? StatusSessionOwner)?.statusSession.takeIf { resourceId != null }

    fun pageContext() = resourceId?.let { session?.requestContext(it) } ?: kotlin.coroutines.EmptyCoroutineContext

    fun isCurrent(): Boolean = session?.isCurrent() != false

    private val markerLock = Mutex()
    private var confirmedId: String? = null

    suspend fun loadStatusList(pageSize: Int, maxId: String? = null): Result<StatusPage> =
        runCatching { page(ParamsPagination(limit = pageSize, maxId = maxId)) }

    private suspend fun page(pagination: ParamsPagination): StatusPage =
        when (timeline) {
            Timeline.Home -> api.homeTimeline(pagination)
            Timeline.Favourites -> api.favourites(pagination)
            Timeline.Bookmarks -> api.bookmarks(pagination)
            is Timeline.Account -> api.accountStatuses(timeline.id, timeline.section, pagination, timeline.tagged)
            is Timeline.Public -> api.publicTimeline(
                pagination = pagination,
                content = ParamsContent(
                    local = true.takeIf { timeline.local },
                    remote = true.takeIf { timeline.remote },
                ),
            )
            is Timeline.HashTag -> api.hashTagTimeline(timeline.hashtag, pagination, null)
            is Timeline.List -> api.listTimeline(timeline.listId, pagination)
        }

    // min_id returns the nearest newer slice, in descending order. Each previous link leads further forward.
    suspend fun newer(pageSize: Int, anchor: String): Result<StatusPage> = runCatching {
        val visited = mutableSetOf<String>()
        val pages = mutableListOf<List<Status>>()
        var cursor: String? = anchor
        while (cursor != null && visited.add(cursor) && pages.size < MAX_PAGES) {
            currentCoroutineContext().ensureActive()
            val result = page(ParamsPagination(limit = pageSize, minId = cursor))
            pages.add(result.items)
            cursor = result.prevMinId
        }
        StatusPage(pages.asReversed().flatten(), null)
    }

    // min_id fills the gap but cannot report edits or removals at and below the anchor.
    // Re-read the head, keeping older pages only if we can join them without a gap.
    suspend fun refreshChronological(pageSize: Int, anchor: String, previous: StatusPage): Result<StatusPage> = runCatching {
        val newer = newer(pageSize, anchor).getOrThrow()
        val head = page(ParamsPagination(limit = pageSize))
        if (head.nextMaxId == null) return@runCatching head

        val headIds = head.items.mapTo(mutableSetOf()) { it.id }
        val join = newer.items.indexOfLast { it.id in headIds }
        val refreshed = if (join < 0) head.items else head.items + newer.items.drop(join + 1)
        // Overlap with just the gap is insufficient to trust the cached page.
        val refreshedIds = refreshed.mapTo(headIds) { it.id }
        val overlap = previous.items.indexOfLast { it.id in refreshedIds }
        if (overlap < 0 || overlap == previous.items.lastIndex) return@runCatching head
        val windowSize = (refreshed + previous.items.drop(overlap + 1)).countVisible()
        verifyTail(head, pageSize, previous.items.last().id, windowSize)
    }

    // Match the store's first-occurrence deduplication before applying the timeline filter.
    private fun List<Status>.countVisible(seen: MutableSet<String> = mutableSetOf()): Int =
        count { seen.add(it.id) && !it.isHiddenIn(timeline.filterContext) }

    // A full page says nothing about edits or deletions below it. Follow fresh links through
    // the loaded window, bounding the scan even if its last status was deleted.
    private suspend fun verifyTail(head: StatusPage, pageSize: Int, oldestId: String, windowSize: Int): StatusPage {
        val rows = head.items.toMutableList()
        val seen = mutableSetOf<String>()
        var visible = rows.countVisible(seen)
        val visited = mutableSetOf<String>()
        var cursor = head.nextMaxId
        while (cursor != null && visible < windowSize && visited.size < MAX_PAGES) {
            currentCoroutineContext().ensureActive()
            visited.add(cursor)
            val older = page(ParamsPagination(limit = pageSize, maxId = cursor))
            rows.addAll(older.items)
            visible += older.items.countVisible(seen)
            cursor = older.nextMaxId?.takeUnless { it in visited }
            if (older.items.isEmpty() || older.items.any { it.id == oldestId }) break
        }
        return StatusPage(rows, cursor)
    }

    data class RestoredHome(val page: StatusPage, val target: String? = null, val hasMarker: Boolean = false)

    // A missing or deleted marker must not keep paging the entire archive indefinitely.
    suspend fun restoreHome(first: StatusPage, pageSize: Int): Result<RestoredHome> = runCatching {
        val id = markerLock.withLock {
            api.getMarker(MarkerTimeline.HOME)?.lastReadId.also { confirmedId = it }
        } ?: return@runCatching RestoredHome(first)
        if (id == "0") return@runCatching RestoredHome(first)
        val rows = first.items.toMutableList()
        val visited = mutableSetOf<String>()
        var cursor = first.nextMaxId
        fun reached(row: Status): Boolean = !row.id.newerThan(id) && !row.isHiddenIn(timeline.filterContext)
        while (rows.none(::reached) && cursor != null && visited.size < MAX_PAGES) {
            if (!visited.add(cursor)) break
            currentCoroutineContext().ensureActive()
            val older = page(ParamsPagination(limit = pageSize, maxId = cursor))
            rows.addAll(older.items)
            cursor = older.nextMaxId
        }
        val target = rows.firstOrNull(::reached) ?: rows.lastOrNull { !it.isHiddenIn(timeline.filterContext) }
        RestoredHome(StatusPage(rows, cursor), target?.id, hasMarker = true)
    }

    // Markers represent read progress, not a history of scroll events. A second device may have advanced
    // since bootstrap. Mastodon's POST accepts no version, so re-read before writing and again on conflict.
    suspend fun savePosition(id: String): Result<Unit> = runCatching {
        markerLock.withLock {
            if (!id.newerThan(confirmedId)) return@withLock
            repeat(SAVE_ATTEMPTS) { attempt ->
                currentCoroutineContext().ensureActive()
                confirmedId = api.getMarker(MarkerTimeline.HOME)?.lastReadId
                if (!id.newerThan(confirmedId)) return@withLock
                try {
                    currentCoroutineContext().ensureActive()
                    confirmedId = api.saveMarker(MarkerTimeline.HOME, id).lastReadId
                    return@withLock
                } catch (error: TackleException.RemoteServerException) {
                    if (error.code != CONFLICT || attempt == SAVE_ATTEMPTS - 1) throw error
                }
            }
        }
    }

    private companion object {
        const val CONFLICT = 409
        const val SAVE_ATTEMPTS = 2
        const val MAX_PAGES = 20
    }
}

// Mastodon IDs are decimal strings that may exceed the host integer width.
internal fun String.newerThan(other: String?): Boolean =
    other == null || length > other.length || (length == other.length && this > other)
