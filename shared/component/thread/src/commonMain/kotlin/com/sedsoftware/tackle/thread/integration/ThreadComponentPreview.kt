package com.sedsoftware.tackle.thread.integration

import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import com.sedsoftware.tackle.thread.ThreadComponent

@OptIn(ExperimentalDecomposeApi::class)
class ThreadComponentPreview(
    statuses: List<Status> = emptyList(),
    focusIndex: Int = 0,
    loading: Boolean = false,
    failed: Boolean = false,
    unavailable: Boolean = false,
    private val back: () -> Unit = {},
) : ThreadComponent {
    private val id = statuses.getOrNull(focusIndex)?.id.orEmpty()
    override val model = MutableValue(ThreadComponent.Model(id, loading, failed, unavailable, focusIndex))
    override val items = StatusListComponentPreview(statuses, extendedStatusId = id).items
    override fun showReply(reply: Status) = false
    override fun refreshAfterSafetyChange() = Unit
    override fun removeStatus(statusId: String) = Unit
    override fun updateStatus(status: Status) = Unit
    override fun onBack() = back()
    override fun onRetry() = Unit
}
