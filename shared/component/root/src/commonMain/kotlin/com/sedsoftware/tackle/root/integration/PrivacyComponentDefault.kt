package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.root.PrivacyComponent
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

internal class PrivacyComponentDefault(
    context: ComponentContext,
    provider: PrivacyStoreProvider,
    dispatchers: TackleDispatchers,
    override val preferences: PreferencesComponent?,
    private val current: () -> Boolean,
    private val begin: () -> Unit,
    finished: () -> Unit,
) : PrivacyComponent, ComponentContext by context {
    private val store = instanceKeeper.getStore { provider.create(autoInit = false) }
    override val model = store.asValue()
    private var destroyed = false

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            labels.receive()
            finished()
        }
        store.init()
        val subscription = preferences?.model?.subscribe {
            if (!it.clearing) store.accept(PrivacyIntent.Measure)
        }
        if (preferences == null) scope.launch {
            yield()
            store.accept(PrivacyIntent.Resume)
        }
        lifecycle.doOnDestroy {
            destroyed = true
            subscription?.cancel()
            scope.cancel()
        }
    }

    override fun onAction(action: Action) {
        if (destroyed || !current()) return
        if (action == Action.CONFIRM && model.value.stage == Stage.CONFIRM_DEVICE) {
            if (preferences?.model?.value?.clearing == false) begin()
        } else {
            store.accept(PrivacyIntent.Choose(action))
        }
    }
}
