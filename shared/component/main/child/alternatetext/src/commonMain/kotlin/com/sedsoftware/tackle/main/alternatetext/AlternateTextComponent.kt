package com.sedsoftware.tackle.main.alternatetext

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType

interface AlternateTextComponent {
    val model: Value<Model>

    fun onDismiss()

    data class Model(
        val alternateText: AlternateText,
        val mediaType: MediaAttachmentType? = null,
    ) {
        constructor(text: String) : this(AlternateText(text))
    }
}
