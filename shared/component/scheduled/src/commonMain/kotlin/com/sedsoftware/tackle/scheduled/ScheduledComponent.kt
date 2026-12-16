package com.sedsoftware.tackle.scheduled

import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.ScheduledStatus

interface ScheduledComponent {

    val model: Value<Model>

    val details: Value<ChildSlot<*, ScheduledDetailsComponent>>

    fun onOpen(id: String)
    fun onRefresh()
    fun onBack()
    fun onRetry()
    fun onLoadMore()

    data class Model(
        val items: List<ScheduledStatus> = emptyList(),
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val pageRevision: Int = 0,
    )
}
