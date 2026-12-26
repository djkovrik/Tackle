package com.sedsoftware.tackle.editor.details.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labels
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent.Model
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsGateways
import com.sedsoftware.tackle.editor.details.domain.EditorAttachmentDetailsManager
import com.sedsoftware.tackle.editor.details.model.AttachmentParams
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStore.Label
import com.sedsoftware.tackle.editor.details.store.EditorAttachmentDetailsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class EditorAttachmentDetailsComponentDefault(
    attachmentType: MediaAttachmentType,
    attachmentUrl: String,
    attachmentId: String,
    attachmentImageParams: AttachmentParams,
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: EditorAttachmentDetailsGateways.Api,
    private val dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
    private val canEdit: () -> Boolean = { true },
    private val onSaved: (MediaAttachment) -> Unit = {},
    private val onDismiss: () -> Unit,
) : EditorAttachmentDetailsComponent, ComponentContext by componentContext {

    private val store: EditorAttachmentDetailsStore =
        instanceKeeper.getStore {
            EditorAttachmentDetailsStoreProvider(
                storeFactory = storeFactory,
                manager = EditorAttachmentDetailsManager(api),
                mainContext = dispatchers.main,
                ioContext = dispatchers.io,
            ).create(attachmentType, attachmentUrl, attachmentId, attachmentImageParams)
        }

    private var destroyed = false

    init {
        val back = BackCallback { onBackButtonClick() }
        backHandler.register(back)
        val scope = CoroutineScope(dispatchers.main)

        scope.launch {
            store.labels.collect { label ->
                when (label) {
                    is Label.AttachmentDataUpdated -> if (canEdit()) {
                        onSaved(label.media)
                        output(ComponentOutput.StatusEditor.AttachmentDataUpdated)
                    }
                    is Label.ErrorCaught -> output(ComponentOutput.Common.ErrorCaught(label.throwable))
                }
            }
        }

        lifecycle.doOnDestroy {
            destroyed = true
            backHandler.unregister(back)
            scope.cancel()
        }
    }

    override val model: Value<Model> = store.asValue().map(stateToModel)

    override fun onAttachmentDescriptionInput(text: String) {
        if (!destroyed && canEdit()) store.accept(EditorAttachmentDetailsStore.Intent.OnAlternateTextInput(text))
    }

    override fun onAttachmentFocusInput(x: Float, y: Float) {
        if (!destroyed && canEdit()) store.accept(EditorAttachmentDetailsStore.Intent.OnFocusInput(x, y))
    }

    override fun onUpdateButtonClick() {
        if (!destroyed && canEdit()) store.accept(EditorAttachmentDetailsStore.Intent.SendAttachmentUpdate)
    }

    override fun onRetryClick() {
        if (!destroyed && canEdit()) store.accept(EditorAttachmentDetailsStore.Intent.RetryLoad)
    }

    override fun onBackButtonClick() {
        if (!destroyed && !store.state.saving) onDismiss.invoke()
    }
}
