package com.sedsoftware.tackle.instance.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.api.InstanceApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import com.sedsoftware.tackle.instance.domain.InstanceManager
import com.sedsoftware.tackle.instance.store.InstanceStore
import com.sedsoftware.tackle.instance.store.InstanceStore.Intent
import com.sedsoftware.tackle.instance.store.InstanceStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue

class InstanceComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: InstanceApi,
    initial: suspend () -> Instance?,
    sessionActive: () -> Boolean,
    private val onBack: () -> Unit,
    dispatchers: TackleDispatchers,
) : InstanceComponent, ComponentContext by componentContext {
    private val store: InstanceStore = instanceKeeper.getStore {
        InstanceStoreProvider(storeFactory, InstanceManager(api, initial, sessionActive), dispatchers).create()
    }

    override val model: Value<Model> = store.asValue().map { it.model }

    override fun onBackClick() = onBack()
    override fun refresh() = store.accept(Intent.Refresh)
    override fun onRetryClick(section: Section) = store.accept(Intent.Retry(section))
    override fun onReadClick(id: String) = store.accept(Intent.Read(id))
    override fun onReactionClick(id: String, name: String) = store.accept(Intent.React(id, name))
    override fun onRetryWriteClick() = store.accept(Intent.RetryWrite)
}
