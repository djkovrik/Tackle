package com.sedsoftware.tackle.editor.warning

import com.arkivanov.decompose.value.Value

interface EditorWarningComponent {

    val model: Value<Model>

    fun onTextInput(text: String)
    fun onClearTextInput()
    fun toggleComponentVisibility()
    fun resolveDisable(request: Long, confirm: Boolean)

    data class Model(
        val text: String,
        val warningContentVisible: Boolean,
        val disableRequest: Long? = null,
    )
}
