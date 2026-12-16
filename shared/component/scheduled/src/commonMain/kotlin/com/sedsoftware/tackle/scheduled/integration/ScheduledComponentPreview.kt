package com.sedsoftware.tackle.scheduled.integration

import com.arkivanov.decompose.Child
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.scheduled.ScheduledComponent.Model
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent

class ScheduledComponentPreview(model: Model, detail: ScheduledDetailsComponent? = null) : ScheduledComponent {

    override val model: Value<Model> = MutableValue(model)

    override val details: Value<ChildSlot<Unit, ScheduledDetailsComponent>> =
        MutableValue(ChildSlot(child = detail?.let { Child.Created(configuration = Unit, instance = it) }))

    override fun onOpen(id: String) = Unit
    override fun onRefresh() = Unit
    override fun onBack() = Unit
    override fun onRetry() = Unit
    override fun onLoadMore() = Unit
}
