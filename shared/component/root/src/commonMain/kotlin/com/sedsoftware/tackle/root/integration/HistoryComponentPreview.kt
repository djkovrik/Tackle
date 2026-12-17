package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.HistoryComponent.Model

class HistoryComponentPreview(model: Model) : HistoryComponent {
    override val model: Value<Model> = MutableValue(model)
    override fun onRetry() = Unit
    override fun onDismiss() = Unit
}
