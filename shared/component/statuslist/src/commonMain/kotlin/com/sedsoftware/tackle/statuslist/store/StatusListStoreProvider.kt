package com.sedsoftware.tackle.statuslist.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.filterContext
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.main.model.withoutDeletedStatuses
import com.sedsoftware.tackle.statuslist.domain.StatusListManager
import com.sedsoftware.tackle.statuslist.domain.newerThan
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Intent
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Label
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Request
import com.sedsoftware.tackle.statuslist.store.StatusListStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class StatusListStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: StatusListManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val timeline: Timeline,
    ownId: String? = null,
) {

    @StoreCreate
    fun create(autoInit: Boolean = true): StatusListStore =
        object : StatusListStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "StatusListStore_$timeline",
            initialState = State(timeline),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.LoadNextTimelinePage(forceRefresh = true))
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                var pageJob: Job? = null
                val pendingCreations = mutableSetOf<String>()
                onIntent<Intent.SafetyChanged> {
                    pageJob?.cancel()
                    pendingCreations.clear()
                    dispatch(Msg.Reset)
                    forward(Action.LoadNextTimelinePage(forceRefresh = true))
                }

                onAction<Action.LoadNextTimelinePage> { action ->
                    val before = state()
                    dispatch(Msg.TimelinePageLoadingStarted(action.forceRefresh))
                    pageJob = launch {
                        val result = withContext(ioContext + manager.pageContext()) {
                            if (!manager.isCurrent()) return@withContext null
                            loadPage(before, action.forceRefresh)
                        } ?: return@launch
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { loaded ->
                                if (loaded.forcedRefresh && pendingCreations.isNotEmpty()) {
                                    val created = pendingCreations.toSet()
                                    pendingCreations.clear()
                                    dispatch(loaded.copy(createdIds = created))
                                } else {
                                    dispatch(loaded)
                                }
                                loaded.restoreError?.let { publish(Label.ErrorCaught(it)) }
                            },
                            onError = { throwable: Throwable ->
                                val request = if (action.forceRefresh) Request.REFRESH else Request.APPEND
                                dispatch(Msg.TimelinePageLoadingFailed(request, throwable as? TackleException.RemoteServerException))
                                publish(Label.ErrorCaught(throwable))
                            },
                        )
                    }
                }

                onIntent<Intent.Restored> { dispatch(Msg.Restored) }

                onIntent<Intent.PositionChanged> {
                    if (state().canSave(it.statusId)) forward(Action.SavePosition(it.statusId))
                }

                onAction<Action.SavePosition> { action ->
                    launch {
                        val result = withContext(ioContext) { manager.savePosition(action.id) }
                        ensureActive()
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.PositionSaved(action.id)) },
                            onError = {
                                dispatch(Msg.PositionFailure(action.id))
                                publish(Label.ErrorCaught(it))
                            },
                        )
                    }
                }

                onIntent<Intent.RetryRead> { retry ->
                    val current = state()
                    val request = current.failedRequest
                    if (request != null && !current.isLoading && current.failureId == retry.failureId) {
                        forward(Action.LoadNextTimelinePage(forceRefresh = request == Request.REFRESH))
                    }
                }

                onIntent<Intent.Retry> {
                    val current = state()
                    if (current.failedRequest != null && !current.isLoading) {
                        forward(Action.LoadNextTimelinePage(forceRefresh = current.failedRequest == Request.REFRESH))
                    }
                }

                onIntent<Intent.RetryPosition> {
                    val current = state()
                    val position = current.failedPosition
                    when {
                        position != null -> {
                            dispatch(Msg.PositionFailure(null))
                            forward(Action.SavePosition(position))
                        }
                        current.restoreFailed && !current.isLoading -> forward(Action.LoadNextTimelinePage(forceRefresh = true))
                    }
                }

                onIntent<Intent.OnPullToRefreshCalled> {
                    if (!state().isLoading) {
                        forward(Action.LoadNextTimelinePage(forceRefresh = true))
                    }
                }

                onIntent<Intent.OnLoadMoreRequested> {
                    if (state().hasMoreItems && !state().isLoading && state().failedRequest == null) {
                        forward(Action.LoadNextTimelinePage(forceRefresh = false))
                    }
                }

                onIntent<Intent.StatusUpdated> {
                    dispatch(Msg.StatusUpdated(it.status))
                }

                onIntent<Intent.StatusDeleted> {
                    pendingCreations.remove(it.statusId)
                    dispatch(Msg.StatusDeleted(it.statusId, it.rowId))
                }

                onIntent<Intent.StatusCreated> {
                    if (chronological) pendingCreations.add(it.status.id)
                    dispatch(Msg.NewStatusCreated(it.status))
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Reset -> State(
                        timeline = timeline,
                        pageRevision = pageRevision,
                        failureId = failureId,
                        failedPosition = failedPosition,
                    )

                    is Msg.TimelinePageLoadingStarted -> copy(
                        failedRequest = null,
                        readError = null,
                        initialProgressVisible = items.isEmpty() || msg.forcedRefresh,
                        loadMoreProgressVisible = items.isNotEmpty() && !msg.forcedRefresh,
                    )

                    is Msg.TimelinePageLoaded -> applyPage(msg)
                    Msg.Restored -> copy(restoreId = null)
                    is Msg.PositionSaved -> copy(
                        hasMarker = true,
                        failedPosition = failedPosition?.takeIf { it.newerThan(msg.id) },
                    )
                    is Msg.PositionFailure -> {
                        if (msg.id == null || msg.id.newerThan(failedPosition)) copy(failedPosition = msg.id) else this
                    }

                    is Msg.TimelinePageLoadingFailed -> copy(
                        failureId = failureId + 1,
                        failedRequest = msg.request,
                        readError = msg.error,
                        deletedDuringLoad = emptySet(),
                        editsDuringLoad = emptyMap(),
                        initialProgressVisible = false,
                        loadMoreProgressVisible = false,
                    )

                    is Msg.StatusUpdated -> if (msg.status.id in deletedDuringLoad) this else {
                        val visible = items.withMembership(msg.status).filter(::belongs)
                        copy(
                            items = visible,
                            restoreId = restoreId?.takeIf { id -> visible.any { it.id == id } },
                            emptyPlaceholderVisible = visible.isEmpty() && (items.isNotEmpty() || emptyPlaceholderVisible),
                            editsDuringLoad = if (isLoading) editsDuringLoad + (msg.status.id to msg.status) else emptyMap(),
                        )
                    }

                    is Msg.StatusDeleted -> {
                        val remaining = items.withoutDeletedStatuses(setOf(msg.statusId))
                        copy(
                            items = remaining,
                            lastDeletedId = msg.rowId ?: lastDeletedId,
                            deletedDuringLoad = if (isLoading) deletedDuringLoad + msg.statusId else emptySet(),
                            restoreId = restoreId?.takeIf { id -> remaining.any { it.id == id } },
                            emptyPlaceholderVisible = remaining.isEmpty() && (items.isNotEmpty() || emptyPlaceholderVisible),
                        )
                    }

                    is Msg.NewStatusCreated -> {
                        if (msg.status.isHiddenIn(timeline.filterContext)) this
                        else copy(items = (listOf(msg.status) + items).distinctBy { it.id }, emptyPlaceholderVisible = false)
                    }
                }
            }
        ) {}

    private fun State.canSave(id: String): Boolean {
        val ready = restoreId == null && !restoreFailed
        return timeline == Timeline.Home && ready && items.any { it.id == id }
    }

    // Other accounts may omit the pinned flag. Only our own profile can change membership locally.
    private val pinnedProfile = (timeline as? Timeline.Account)?.takeIf {
        it.id == ownId && it.section == com.sedsoftware.tackle.domain.model.type.ProfileSection.PINNED
    }

    private fun List<Status>.withMembership(status: Status): List<Status> {
        val collection = pinnedProfile != null || timeline == Timeline.Favourites || timeline == Timeline.Bookmarks
        val updated = withUpdatedStatus(status)
        if (!collection || !belongs(status)) return updated
        return if (none { it.id == status.id || it.reblog?.id == status.id }) {
            listOf(status) + updated
        } else {
            updated
        }
    }

    private fun belongs(row: Status): Boolean {
        val status = row.reblog ?: row
        val saved = when (timeline) {
            Timeline.Favourites -> status.favourited
            Timeline.Bookmarks -> status.bookmarked
            else -> pinnedProfile?.let { row.account.id == it.id && row.pinned } ?: true
        }
        return saved && !row.isHiddenIn(timeline.filterContext)
    }

    private val chronological = timeline == Timeline.Home || timeline is Timeline.Public

    private suspend fun loadPage(before: State, refresh: Boolean): Result<Msg.TimelinePageLoaded> {
        val anchor = before.newestId.takeUnless { before.restoreFailed }
        if (refresh && chronological && anchor != null) {
            val previous = StatusPage(before.items, before.nextMaxId)
            return manager.refreshChronological(DEFAULT_PAGE_SIZE, anchor, previous).map { page ->
                Msg.TimelinePageLoaded(page, refresh, revalidated = true)
            }
        }
        val maxId = if (refresh) null else before.nextMaxId
        return manager.loadStatusList(DEFAULT_PAGE_SIZE, maxId).map { page ->
            if (refresh && timeline == Timeline.Home) {
                manager.restoreHome(page, DEFAULT_PAGE_SIZE).fold(
                    onSuccess = { home ->
                        Msg.TimelinePageLoaded(home.page, refresh, restoreId = home.target, hasMarker = home.hasMarker)
                    },
                    onFailure = { Msg.TimelinePageLoaded(page, refresh, restoreError = it) },
                )
            } else {
                Msg.TimelinePageLoaded(page, refresh)
            }
        }
    }

    private fun State.applyPage(msg: Msg.TimelinePageLoaded): State {
        val incoming = editsDuringLoad.values.fold(msg.page.items) { rows, edit ->
            if (msg.forcedRefresh) rows.withMembership(edit) else rows.withUpdatedStatus(edit)
        }
        val combined = combineRows(msg, incoming)
        val updated = combined.withoutDeletedStatuses(deletedDuringLoad).distinctBy { it.id }.filter(::belongs)
        val restore = if (msg.forcedRefresh && !msg.revalidated) msg.restoreId else restoreId
        return copy(
            deletedDuringLoad = emptySet(),
            editsDuringLoad = emptyMap(),
            initialProgressVisible = false,
            loadMoreProgressVisible = false,
            emptyPlaceholderVisible = updated.isEmpty(),
            publicFeedAccess = msg.page.publicFeedAccess.takeIf { msg.forcedRefresh && updated.isEmpty() },
            items = updated,
            nextMaxId = msg.page.nextMaxId?.takeUnless { !msg.forcedRefresh && it == nextMaxId },
            newestId = if (msg.forcedRefresh) incoming.firstOrNull()?.id else newestId,
            pageRevision = pageRevision + 1,
            restoreId = restore?.takeIf { id -> updated.any { it.id == id } },
            hasMarker = msg.hasMarker || hasMarker,
            restoreFailed = if (msg.forcedRefresh) msg.restoreError != null else restoreFailed,
        )
    }

    private fun State.combineRows(msg: Msg.TimelinePageLoaded, incoming: List<Status>): List<Status> = when {
        // Allow one successful refresh for the timeline to catch up with a local publication.
        msg.createdIds.isNotEmpty() -> {
            val head = incoming.firstOrNull()?.id
            val missing = msg.createdIds - incoming.map { it.id }.toSet()
            items.filter { it.id in missing && it.id.newerThan(head) } + incoming
        }
        msg.forcedRefresh -> incoming
        else -> items + incoming
    }

    private sealed interface Action {
        data class SavePosition(val id: String) : Action
        data class LoadNextTimelinePage(val forceRefresh: Boolean) : Action
    }

    private sealed interface Msg {
        data object Reset : Msg
        data class TimelinePageLoadingStarted(val forcedRefresh: Boolean) : Msg
        data object Restored : Msg
        data class PositionSaved(val id: String) : Msg
        data class PositionFailure(val id: String?) : Msg
        data class TimelinePageLoaded(
            val page: StatusPage,
            val forcedRefresh: Boolean,
            val revalidated: Boolean = false,
            val createdIds: Set<String> = emptySet(),
            val restoreId: String? = null,
            val restoreError: Throwable? = null,
            val hasMarker: Boolean = false,
        ) : Msg
        data class TimelinePageLoadingFailed(val request: Request, val error: TackleException.RemoteServerException?) : Msg
        data class StatusUpdated(val status: Status) : Msg
        data class StatusDeleted(val statusId: String, val rowId: String?) : Msg
        data class NewStatusCreated(val status: Status) : Msg
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 25
    }
}
