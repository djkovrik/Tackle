package com.sedsoftware.tackle.editor.details.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent.Model
import com.sedsoftware.tackle.editor.details.model.AttachmentParams

class EditorAttachmentDetailsComponentPreview(
    description: String = "",
    focus: Pair<Float, Float> = 0f to 0f,
    updatingAvailable: Boolean = true,
    sending: Boolean = false,
    loadFailed: Boolean = false,
    type: MediaAttachmentType = MediaAttachmentType.IMAGE,
    url: String = "landscape.webp",
) : EditorAttachmentDetailsComponent {

    override val model: Value<Model> =
        MutableValue(
            Model(
                type = type,
                url = url,
                description = description,
                params = AttachmentParams(
                    blurhash = "UJOoqX\$P*|oz}@%gELX9+sIW9vrr?GZhxYVs",
                    width = 588,
                    height = 392,
                    ratio = 588f / 392f,
                ),
                focus = focus,
                dataChanged = updatingAvailable && !sending && !loadFailed,
                loading = sending,
                loadFailed = loadFailed,
            )
        )

    override fun onAttachmentDescriptionInput(text: String) = Unit
    override fun onAttachmentFocusInput(x: Float, y: Float) = Unit
    override fun onUpdateButtonClick() = Unit
    override fun onRetryClick() = Unit
    override fun onBackButtonClick() = Unit
}
