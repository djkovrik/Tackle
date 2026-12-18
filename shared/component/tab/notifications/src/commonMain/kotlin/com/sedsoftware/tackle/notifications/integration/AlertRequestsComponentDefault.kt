package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.domain.AlertRequestsManager
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertRequestsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AlertRequestsComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: AlertsApi,
    dispatchers: TackleDispatchers,
    session: () -> String,
    refreshFeed: () -> Unit,
    private val output: (ComponentOutput) -> Unit,
) : AlertRequestsComponent, ComponentContext by componentContext {
    private val store: AlertRequestsStore = instanceKeeper.getStore {
        AlertRequestsStoreProvider(storeFactory, AlertRequestsManager(api, session), dispatchers).create()
    }

    override val model: Value<Model> = store.asValue().map { it.model }

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                if (!store.isCurrent()) continue
                when (label) {
                    is Label.Error -> output(ComponentOutput.Common.ErrorCaught(label.cause))
                    Label.RefreshFeed -> refreshFeed()
                }
            }
        }
        lifecycle.doOnDestroy { scope.cancel() }
    }

    override fun onOpen() {
        if (!store.state.opened) onRefresh()
    }

    override fun onRefresh() = store.accept(Intent.Load())
    override fun onLoadMore() = store.accept(Intent.Load(append = true))
    override fun onRetry() = store.accept(Intent.Retry)
    override fun onPolicyOpen() {
        val current = model.value
        if (current.policy == null && !current.policyFailed && !current.policyUnsupported) onPolicyRefresh()
    }

    override fun onPolicyRefresh() = store.accept(Intent.Policy())
    override fun onSavePolicy(policy: AlertPolicy) = store.accept(Intent.Policy(policy))
    override fun onAccountClick(id: String) {
        if (store.isCurrent() && model.value.items.any { it.account.id == id }) output(ComponentOutput.SingleStatus.AuthorRequested(id))
    }

    override fun onDetailsClick(id: String) = store.accept(Intent.Details(id))
    override fun onDetailsDismiss() = store.accept(Intent.Dismiss)
    override fun onToggle(id: String) = store.accept(Intent.Toggle(id))
    override fun onDecision(id: String, accept: Boolean) = store.accept(Intent.Respond(id, accept))
    override fun onBatchDecision(accept: Boolean) = store.accept(Intent.Respond(null, accept))
    override fun onAccountBlocked(id: String) = store.accept(Intent.Blocked(id))
}
