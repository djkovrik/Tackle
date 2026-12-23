package com.sedsoftware.tackle.profile.preferences.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import com.sedsoftware.tackle.profile.preferences.PreferencesGateway
import com.sedsoftware.tackle.profile.preferences.domain.PreferencesManager
import com.sedsoftware.tackle.profile.preferences.store.PreferencesStore
import com.sedsoftware.tackle.profile.preferences.store.PreferencesStore.Intent
import com.sedsoftware.tackle.profile.preferences.store.PreferencesStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class PreferencesComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    dispatchers: TackleDispatchers,
    gateway: PreferencesGateway,
    onError: (TackleException) -> Unit,
) : PreferencesComponent, ComponentContext by componentContext {
    private val store: PreferencesStore = instanceKeeper.getStore {
        PreferencesStoreProvider(storeFactory, PreferencesManager(gateway), dispatchers).create(autoInit = false)
    }

    private var destroyed = false

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (error in labels) if (gateway.isCurrent()) onError(error)
        }
        lifecycle.doOnDestroy {
            destroyed = true
            scope.cancel()
        }
        store.init()
        gateway.sessionRevision?.let { revisions ->
            scope.launch {
                revisions.collect { if (!gateway.isCurrent()) accept(Intent.Expire) }
            }
        }
    }

    override val model: Value<Model> = store.asValue()
    override fun onRefresh() = accept(Intent.Refresh)
    override fun onUseServerPreferencesChange(enabled: Boolean) = accept(Intent.SetEnabled(enabled))
    override fun onClearCache() = accept(Intent.RequestClear)
    override fun onCancelClear(confirmation: PreferencesComponent.Confirmation) = accept(Intent.Cancel(confirmation))
    override fun onConfirmClear(confirmation: PreferencesComponent.Confirmation) = accept(Intent.Confirm(confirmation))

    private fun accept(intent: Intent) {
        if (!destroyed) store.accept(intent)
    }
}
