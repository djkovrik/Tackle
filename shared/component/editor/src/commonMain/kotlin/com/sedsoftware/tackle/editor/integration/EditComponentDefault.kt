package com.sedsoftware.tackle.editor.integration

import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.editor.EditComponent
import com.sedsoftware.tackle.editor.EditComponent.Model
import com.sedsoftware.tackle.editor.EditGateway
import com.sedsoftware.tackle.editor.domain.EditManager
import com.sedsoftware.tackle.editor.store.EditStore.Intent
import com.sedsoftware.tackle.editor.store.EditStore.Label
import com.sedsoftware.tackle.editor.store.EditStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class EditComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    private val api: EditGateway,
    id: String,
    dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
) : EditComponent, ComponentContext by componentContext {
    private var closed = false
    private val store = instanceKeeper.getStore {
        EditStoreProvider(storeFactory, EditManager(api), id, dispatchers).create(autoInit = false)
    }

    init {
        val back = BackCallback { onBack() }
        backHandler.register(back)
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                if (closed || store.state.unavailable) continue
                when (label) {
                    is Label.Saved -> deliverSaved()
                    is Label.ErrorCaught -> if (api.sessionValid) output(ComponentOutput.Common.ErrorCaught(label.error))
                }
            }
        }
        lifecycle.doOnDestroy {
            closed = true
            backHandler.unregister(back)
            scope.cancel()
        }
        store.init()
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() = deliverSaved()
        })
    }

    // The retained store can finish a PUT between destruction and recreation of the screen.
    private fun deliverSaved() {
        if (closed || lifecycle.state != Lifecycle.State.RESUMED) return
        val saved = store.state.pendingSaved ?: return
        store.accept(Intent.ConsumeSaved)
        if (!store.state.unavailable && api.sessionValid) {
            output(ComponentOutput.StatusEditor.StatusUpdated(saved))
        }
    }

    override val model: Value<Model> = store.asValue().map { state ->
        val draft = state.draft
        Model(
            text = draft?.update?.text.orEmpty(),
            spoilerText = draft?.update?.spoilerText.orEmpty(),
            sensitive = draft?.update?.sensitive == true,
            media = draft?.status?.mediaAttachments.orEmpty(),
            pollOptions = draft?.update?.poll?.options.orEmpty().map { it.title },
            loading = state.loading,
            loadFailed = state.failed && draft == null,
            saving = state.saving,
            saveFailed = state.failed && draft != null,
            canSave = state.canSave,
            pollLocked = state.pollLocked,
            dirty = state.dirty,
            discardRequest = state.discardRequest,
            unavailable = state.unavailable,
            remaining = draft?.remaining,
            limit = draft?.limit ?: -1,
        )
    }

    private fun accept(intent: Intent) {
        if (!closed) store.accept(intent)
    }

    override fun onTextChanged(text: String) = accept(Intent.Text(text))
    override fun onSpoilerChanged(text: String) = accept(Intent.Spoiler(text))
    override fun onSensitiveChanged(sensitive: Boolean) = accept(Intent.Sensitive(sensitive))
    override fun onSave() = accept(Intent.Save)
    override fun onRetry() = accept(Intent.Retry)
    override fun onSourceChanged(status: Status?) = accept(Intent.SourceChanged(status))
    override fun onKeepEditing() = accept(Intent.Stay)

    override fun onBack() {
        if (closed || store.state.saving) return
        when {
            store.state.discardRequest != null -> onKeepEditing()
            store.state.dirty -> accept(Intent.ConfirmExit)
            else -> leave()
        }
    }

    override fun onDiscard() {
        if (!closed && store.state.discardRequest != null && !store.state.saving) leave()
    }

    private fun leave() {
        closed = true
        output(ComponentOutput.StatusEditor.BackButtonClicked)
    }
}
