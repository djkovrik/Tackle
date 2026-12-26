package com.sedsoftware.tackle.editor.details

import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackHandlerOwner
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.model.AttachmentParams

interface EditorAttachmentDetailsComponent : BackHandlerOwner {

    val model: Value<Model>

    fun onAttachmentDescriptionInput(text: String)
    fun onAttachmentFocusInput(x: Float, y: Float)
    fun onUpdateButtonClick()
    fun onRetryClick()
    fun onBackButtonClick()

    data class Model(
        val type: MediaAttachmentType,
        val url: String,
        val params: AttachmentParams,
        val description: String,
        val focus: Pair<Float, Float>,
        val dataChanged: Boolean,
        val loading: Boolean,
        val saving: Boolean = false,
        val loadFailed: Boolean = false,
        val saveFailed: Boolean = false,
    )
}
