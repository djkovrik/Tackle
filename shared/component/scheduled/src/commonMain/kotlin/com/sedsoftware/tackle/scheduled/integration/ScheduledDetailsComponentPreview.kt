package com.sedsoftware.tackle.scheduled.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Model
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import kotlinx.datetime.LocalDateTime

class ScheduledDetailsComponentPreview(model: Model) : ScheduledDetailsComponent {

    override val model: Value<Model> = MutableValue(model)

    override fun current(): Boolean = true
    override fun onReveal(post: ScheduledStatus, reveal: Boolean) = Unit
    override fun onRetry() = Unit
    override fun onEdit() = Unit
    override fun onMenu() = Unit
    override fun onCancelPost(menu: Panel.Menu) = Unit
    override fun onDismiss(panel: Panel) = Unit
    override fun onReschedule(picker: Panel.Picker, local: LocalDateTime) = Unit
    override fun onDelete(confirmation: Panel.Confirm) = Unit

    override fun onBack() = Unit
}
