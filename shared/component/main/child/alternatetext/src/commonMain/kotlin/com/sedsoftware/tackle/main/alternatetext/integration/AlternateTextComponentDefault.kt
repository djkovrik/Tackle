package com.sedsoftware.tackle.main.alternatetext.integration

import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent.Model

class AlternateTextComponentDefault(
    private val componentContext: ComponentContext,
    alternateText: AlternateText,
    mediaType: MediaAttachmentType? = null,
    private val onDismissed: () -> Unit,
) : AlternateTextComponent, ComponentContext by componentContext {

    private val current = MutableValue(Model(alternateText, mediaType))
    override val model: Value<Model> = current

    init {
        componentContext.lifecycle.doOnDestroy {
            current.value = Model(AlternateText(alternateText.source, emptyList()))
        }
    }

    constructor(componentContext: ComponentContext, text: String, onDismissed: () -> Unit) :
        this(componentContext, AlternateText(text), onDismissed = onDismissed)

    override fun onDismiss() {
        onDismissed()
    }
}
