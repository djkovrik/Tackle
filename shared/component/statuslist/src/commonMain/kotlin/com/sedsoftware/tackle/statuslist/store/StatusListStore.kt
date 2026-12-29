package com.sedsoftware.tackle.statuslist.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Intent
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Label
import com.sedsoftware.tackle.statuslist.store.StatusListStore.State

interface StatusListStore : Store<Intent, State, Label> {

    sealed interface Intent {
        data object SafetyChanged : Intent
        data object Retry : Intent
        data object RetryPosition : Intent
        data class RetryRead(val failureId: Long) : Intent
        data object Restored : Intent
        data class PositionChanged(val statusId: String) : Intent
        data object OnPullToRefreshCalled : Intent
        data object OnLoadMoreRequested : Intent
        data class StatusDeleted(val statusId: String, val rowId: String? = null) : Intent
        data class StatusUpdated(val status: Status) : Intent
        data class StatusCreated(val status: Status) : Intent
    }

    enum class Request { REFRESH, APPEND }

    data class State(
        val timeline: Timeline,
        val items: List<Status> = emptyList(),
        val initialProgressVisible: Boolean = true,
        val loadMoreProgressVisible: Boolean = false,
        val emptyPlaceholderVisible: Boolean = false,
        val nextMaxId: String? = null,
        val pageRevision: Long = 0,
        val deletedDuringLoad: Set<String> = emptySet(),
        val editsDuringLoad: Map<String, Status> = emptyMap(),
        val failureId: Long = 0,
        val failedRequest: Request? = null,
        val restoreId: String? = null,
        val hasMarker: Boolean = false,
        val restoreFailed: Boolean = false,
        val newestId: String? = null,
        val failedPosition: String? = null,
        val lastDeletedId: String? = null,
        val publicFeedAccess: PublicFeedAccess? = null,
        val readError: TackleException.RemoteServerException? = null,
    ) {
        val hasMoreItems: Boolean get() = nextMaxId != null
        val isLoading: Boolean get() = initialProgressVisible || loadMoreProgressVisible
    }

    sealed class Label {
        data class ErrorCaught(val exception: Throwable) : Label()
    }
}
