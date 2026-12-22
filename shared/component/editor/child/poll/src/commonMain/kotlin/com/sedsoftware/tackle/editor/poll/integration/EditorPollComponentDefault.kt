package com.sedsoftware.tackle.editor.poll.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Instance.Config
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.EditorPollComponent.Model
import com.sedsoftware.tackle.editor.poll.domain.EditorPollManager
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import com.sedsoftware.tackle.editor.poll.store.EditorPollStore
import com.sedsoftware.tackle.editor.poll.store.EditorPollStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue

class EditorPollComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val dispatchers: TackleDispatchers,
    private val canEdit: () -> Boolean = { true },
) : EditorPollComponent, ComponentContext by componentContext {

    private val store: EditorPollStore =
        instanceKeeper.getStore {
            EditorPollStoreProvider(
                storeFactory = storeFactory,
                manager = EditorPollManager(),
                mainContext = dispatchers.main,
            ).create()
        }

    override val model: Value<Model> = store.asValue().map(stateToModel)

    override fun onDurationPickerRequest(show: Boolean) {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnDurationPickerRequested(show))
    }

    override fun onDurationSelect(duration: PollDuration) {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnDurationSelected(duration))
    }

    override fun onMultiselectEnable(enabled: Boolean) {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnMultiselectEnabled(enabled))
    }

    override fun onHideTotalsEnable(enabled: Boolean) {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnHideTotalsEnabled(enabled))
    }

    override fun onTextInput(id: String, text: String) {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnTextInput(id, text))
    }

    override fun onAddPollOptionClick() {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnPollOptionAdded)
    }

    override fun onDeletePollOptionClick(id: String) {
        if (canEdit() && store.state.pollVisible) store.accept(EditorPollStore.Intent.OnPollOptionDeleted(id))
    }

    override fun changeComponentAvailability(available: Boolean) {
        store.accept(EditorPollStore.Intent.ChangeComponentAvailability(available))
    }

    override fun toggleComponentVisibility() {
        if (canEdit()) store.accept(EditorPollStore.Intent.ToggleComponentVisibility)
    }

    override fun updateInstanceConfig(config: Config) {
        store.accept(EditorPollStore.Intent.UpdateInstanceConfig(config))
    }
}
