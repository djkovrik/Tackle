package com.sedsoftware.tackle.statuslist

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent

@OptIn(ExperimentalDecomposeApi::class)
interface StatusListComponent {

    val model: Value<Model>

    val items: LazyChildItems<Status, StatusComponent>

    fun takeThreadOrigin(): Pair<String, Int>? = null

    fun onBack()
    fun onRetry()
    fun onRetryPosition()
    fun onRetryRead(failureId: Long)
    fun onPositionChanged(statusId: String)
    fun onRestored()
    fun onPullToRefresh()
    fun onLoadMoreRequest()
    fun refreshAfterSafetyChange()
    fun removeStatus(statusId: String)
    fun updateStatus(status: Status)
    fun showCreatedStatus(status: Status)

    data class Model(
        val timeline: Timeline,
        val initialProgressVisible: Boolean,
        val loadMoreProgressVisible: Boolean,
        val emptyPlaceholderVisible: Boolean,
        val loadMoreKey: Long? = null,
        val lastItemId: String? = null,
        val failed: Boolean = false,
        val readFailureId: Long? = null,
        val refreshFailed: Boolean = false,
        val restoreId: String? = null,
        val hasMarker: Boolean = false,
        val positionFailed: Boolean = false,
        val lastDeletedId: String? = null,
        val publicFeedRestriction: PublicFeedRestriction? = null,
        val readError: TackleException.RemoteServerException? = null,
    )
}
