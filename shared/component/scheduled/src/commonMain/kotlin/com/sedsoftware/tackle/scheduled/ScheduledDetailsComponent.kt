package com.sedsoftware.tackle.scheduled

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.ScheduledStatus

interface ScheduledDetailsComponent {

    val model: Value<Model>

    fun onRetry()
    fun onReschedule(dateMillis: Long, hour: Int, minute: Int)
    fun onDelete()
    fun onBack()

    data class Model(
        val status: ScheduledStatus? = null,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val gone: Boolean = false,
        val saving: Boolean = false,
        val invalidTime: Boolean = false,
    )
}
