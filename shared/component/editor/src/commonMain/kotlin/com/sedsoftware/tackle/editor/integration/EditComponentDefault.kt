package com.sedsoftware.tackle.editor.integration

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
    api: EditGateway,
    id: String,
    dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
) : EditComponent, ComponentContext by componentContext {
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
                when (label) {
                    is Label.Saved -> output(ComponentOutput.StatusEditor.StatusUpdated(label.status))
                    is Label.ErrorCaught -> output(ComponentOutput.Common.ErrorCaught(label.error))
                }
            }
        }
        lifecycle.doOnDestroy {
            backHandler.unregister(back)
            scope.cancel()
        }
        store.init()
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
        )
    }

    override fun onTextChanged(text: String) = store.accept(Intent.Text(text))
    override fun onSpoilerChanged(text: String) = store.accept(Intent.Spoiler(text))
    override fun onSensitiveChanged(sensitive: Boolean) = store.accept(Intent.Sensitive(sensitive))
    override fun onSave() = store.accept(Intent.Save)
    override fun onRetry() = store.accept(Intent.Retry)
    override fun onBack() {
        if (!store.state.saving) output(ComponentOutput.StatusEditor.BackButtonClicked)
    }
}
