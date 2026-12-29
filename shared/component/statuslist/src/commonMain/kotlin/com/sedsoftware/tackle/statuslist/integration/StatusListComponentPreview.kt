package com.sedsoftware.tackle.statuslist.integration

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction
import com.sedsoftware.tackle.statuslist.StatusListComponent

@OptIn(ExperimentalDecomposeApi::class)
class StatusListComponentPreview(
    statuses: List<Status> = emptyList(),
    initialProgressVisible: Boolean = false,
    loadMoreProgressVisible: Boolean = false,
    emptyPlaceholderVisible: Boolean = false,
    timeline: Timeline = Timeline.Home,
    extendedStatusId: String? = null,
    failed: Boolean = false,
    positionFailed: Boolean = false,
    refreshFailed: Boolean = false,
    readError: TackleException.RemoteServerException? = null,
    publicFeedRestriction: PublicFeedRestriction? = null,
) : StatusListComponent {

    override val model: Value<StatusListComponent.Model> =
        MutableValue(
            initialValue = StatusListComponent.Model(
                timeline = timeline,
                initialProgressVisible = initialProgressVisible,
                loadMoreProgressVisible = loadMoreProgressVisible,
                emptyPlaceholderVisible = emptyPlaceholderVisible,
                publicFeedRestriction = publicFeedRestriction,
                failed = failed || refreshFailed,
                readFailureId = 1L.takeIf { failed || refreshFailed },
                refreshFailed = refreshFailed,
                readError = readError,
                lastItemId = statuses.lastOrNull()?.id,
                positionFailed = positionFailed,
            )
        )

    override val items: LazyChildItems<Status, StatusComponent> =
        SimpleLazyChildItems(
            items = statuses
                .map { status -> StatusComponentPreview(status = status, extendedInfo = status.id == extendedStatusId) }
                .associateBy { component -> component.status }
        )

    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onRetryPosition() = Unit
    override fun onRetryRead(failureId: Long) = Unit
    override fun onPositionChanged(statusId: String) = Unit
    override fun onRestored() = Unit
    override fun onPullToRefresh() = Unit
    override fun onLoadMoreRequest() = Unit
    override fun refreshAfterSafetyChange() = Unit
    override fun removeStatus(statusId: String) = Unit
    override fun updateStatus(status: Status) = Unit
    override fun showCreatedStatus(status: Status) = Unit
}
