package com.sedsoftware.tackle.scheduled.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledApi
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.scheduled.ScheduledComponent.Model
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledStore
import com.sedsoftware.tackle.scheduled.store.ScheduledStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ScheduledComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: ScheduledApi,
    onBack: () -> Unit,
    output: (ComponentOutput) -> Unit,
    dispatchers: TackleDispatchers,
    initialStatus: ScheduledStatus? = null,
) : ScheduledComponent, ComponentContext by componentContext {

    private var destroyed = false
    private val navigateBack = onBack
    private val manager = ScheduledManager(api)

    private val store: ScheduledStore = instanceKeeper.getStore {
        ScheduledStoreProvider(
            storeFactory = storeFactory,
            manager = manager,
            mainContext = dispatchers.main,
            ioContext = dispatchers.io,
            initialStatus = initialStatus,
        ).create(autoInit = false)
    }

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                when (label) {
                    is ScheduledStore.Label.ErrorCaught -> output(ComponentOutput.Common.ErrorCaught(label.exception))
                }
            }
        }
        lifecycle.doOnDestroy {
            destroyed = true
            scope.cancel()
        }
        store.init()
    }

    override val model: Value<Model> = store.asValue().map { state ->
        Model(
            items = state.items,
            loading = state.loading,
            failed = state.failed,
            hasMore = state.nextMaxId != null,
            pageRevision = state.pageRevision,
        )
    }

    private val navigation = SlotNavigation<String>()

    override val details: Value<ChildSlot<*, ScheduledDetailsComponent>> = childSlot(
        source = navigation,
        serializer = null,
        childFactory = { id, context ->
            ScheduledDetailsComponentDefault(
                componentContext = context,
                storeFactory = storeFactory,
                manager = manager,
                id = id,
                dispatchers = dispatchers,
                output = output,
                close = { change -> closeDetails(id, change) },
            )
        },
    )

    private fun closeDetails(id: String, change: ScheduledStore.Intent.Reconcile?) {
        if (details.value.child?.configuration != id) return
        navigation.dismiss()
        if (manager.current()) change?.let(store::accept) else store.accept(ScheduledStore.Intent.Invalidate)
    }

    override fun onOpen(id: String) {
        if (destroyed) return
        if (!manager.current()) {
            store.accept(ScheduledStore.Intent.Invalidate)
        } else if (details.value.child == null && model.value.items.any { it.id == id }) {
            navigation.activate(id)
        }
    }

    override fun onRefresh() {
        if (destroyed) return
        if (!model.value.loading && details.value.child == null) {
            store.accept(ScheduledStore.Intent.Refresh)
        }
    }

    override fun onBack() {
        if (destroyed) return
        val child = details.value.child
        if (child != null) child.instance.onBack() else navigateBack()
    }

    override fun onRetry() {
        if (destroyed) return
        store.accept(ScheduledStore.Intent.Retry)
    }

    override fun onLoadMore() {
        if (destroyed) return
        store.accept(ScheduledStore.Intent.LoadMore)
    }
}
