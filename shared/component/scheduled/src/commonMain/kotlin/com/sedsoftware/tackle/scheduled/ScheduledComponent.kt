package com.sedsoftware.tackle.scheduled

import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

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
    ) {
        fun days(zone: TimeZone): Map<LocalDate, List<ScheduledStatus>> =
            items.sortedWith(compareBy({ it.scheduledInstant ?: it.scheduledAt.toInstant(zone) }, { it.id }))
                .map { post ->
                    val at = post.scheduledInstant?.toLocalDateTime(zone)
                    if (at == null) post else post.copy(scheduledAt = at)
                }
                .groupBy { it.scheduledAt.date }
    }
}
