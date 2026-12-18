package com.sedsoftware.tackle.instance.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section

class InstanceComponentPreview(initial: Model = Model()) : InstanceComponent {
    override val model: Value<Model> = MutableValue(initial)

    override fun onBackClick() = Unit
    override fun refresh() = Unit
    override fun onRetryClick(section: Section) = Unit
    override fun onReadClick(id: String) = Unit
    override fun onReactionClick(id: String, name: String) = Unit
    override fun onRetryWriteClick() = Unit
}
