package com.sedsoftware.tackle.editor.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.editor.EditComponent
import com.sedsoftware.tackle.editor.EditComponent.Model

class EditComponentPreview(model: Model) : EditComponent {
    override val model: Value<Model> = MutableValue(model)
    override fun onTextChanged(text: String) = Unit
    override fun onSpoilerChanged(text: String) = Unit
    override fun onSensitiveChanged(sensitive: Boolean) = Unit
    override fun onSave() = Unit
    override fun onRetry() = Unit
    override fun onDiscard() = Unit
    override fun onKeepEditing() = Unit
    override fun onBack() = Unit
}
