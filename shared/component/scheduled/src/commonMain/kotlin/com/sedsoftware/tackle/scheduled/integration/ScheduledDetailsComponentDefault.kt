package com.sedsoftware.tackle.scheduled.integration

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
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Model
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

internal class ScheduledDetailsComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    manager: ScheduledManager,
    id: String,
    dispatchers: TackleDispatchers,
    output: (ComponentOutput) -> Unit,
    private val close: () -> Unit,
) : ScheduledDetailsComponent, ComponentContext by componentContext {

    private val store: ScheduledDetailsStore = instanceKeeper.getStore {
        ScheduledDetailsStoreProvider(
            storeFactory = storeFactory,
            manager = manager,
            id = id,
            mainContext = dispatchers.main,
            ioContext = dispatchers.io,
        ).create(autoInit = false)
    }

    init {
        val back = BackCallback { onBack() }
        backHandler.register(back)
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                when (label) {
                    Label.Saved -> close()
                    is Label.ErrorCaught -> output(ComponentOutput.Common.ErrorCaught(label.exception))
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
        Model(
            status = state.status,
            loading = state.loading,
            failed = state.failed,
            gone = state.gone,
            saving = state.saving,
            invalidTime = state.invalidTime,
        )
    }

    override fun onRetry() {
        store.accept(Intent.Retry)
    }

    override fun onReschedule(dateMillis: Long, hour: Int, minute: Int) {
        store.accept(Intent.Reschedule(dateMillis, hour, minute))
    }

    override fun onDelete() {
        store.accept(Intent.Delete)
    }

    override fun onBack() {
        if (!store.state.saving) close()
    }
}
