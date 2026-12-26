package com.sedsoftware.tackle.instance.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.api.InstanceApi
import com.sedsoftware.tackle.domain.api.PostRequest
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class InstanceComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: InstanceApi,
    initial: suspend () -> Instance?,
    sessionActive: () -> Boolean,
    private val onBack: () -> Unit,
    dispatchers: TackleDispatchers,
    session: PostRequest? = null,
    private val sessionRevision: StateFlow<Long>? = null,
    private val activeRoute: () -> Boolean = { true },
) : InstanceComponent, ComponentContext by componentContext {
    private val store: InstanceStore = instanceKeeper.getStore {
        InstanceStoreProvider(storeFactory, InstanceManager(api, initial, sessionActive, session), dispatchers).create()
    }

    private val openingRevision = sessionRevision?.value
    private var destroyed = false
    private var expired = false
    private val view = MutableValue(Model())
    override val model: Value<Model> = view

    init {
        val scope = CoroutineScope(dispatchers.main)
        val subscription = store.asValue().subscribe { if (valid()) view.value = it.model }
        if (sessionRevision != null) scope.launch {
            sessionRevision.collect { valid() }
        }
        lifecycle.doOnDestroy {
            destroyed = true
            subscription.cancel()
            scope.cancel()
            expire()
        }
    }

    private fun expire() {
        expired = true
        view.value = Model()
    }

    private fun valid(): Boolean {
        if (!expired && !store.isCurrent()) expire()
        return !expired
    }

    override fun ifCurrent(snapshot: Model, action: () -> Unit) {
        if (valid() && activeRoute() && view.value === snapshot) action()
    }

    private fun send(intent: Intent) = ifCurrent(view.value) { store.accept(intent) }

    override fun onBackClick() {
        // A host may clear credentials without scheduling a replacement. Keep Back usable in that visit.
        if (destroyed || !activeRoute()) return
        if (sessionRevision?.value == openingRevision) onBack()
    }

    override fun refresh() = send(Intent.Refresh)
    override fun onRetryClick(section: Section) = send(Intent.Retry(section))
    override fun onReadClick(id: String) = send(Intent.Read(id))
    override fun onReactionClick(id: String, name: String) = send(Intent.React(id, name))
    override fun onRetryWriteClick() = send(Intent.RetryWrite)
}
