package com.sedsoftware.tackle.scheduled.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Model

class ScheduledDetailsComponentPreview(model: Model) : ScheduledDetailsComponent {

    override val model: Value<Model> = MutableValue(model)

    override fun onRetry() = Unit
    override fun onReschedule(dateMillis: Long, hour: Int, minute: Int) = Unit
    override fun onDelete() = Unit
    override fun onBack() = Unit
}
