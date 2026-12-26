package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.subscribe
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.main.domain.StatusSession
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Confirmation
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.PolicyAction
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
    owner: StatusSession? = null,
    private val policyVisible: () -> Boolean = { true },
    private val queueVisible: () -> Boolean = { true },
) : AlertRequestsComponent, ComponentContext by componentContext {
    private val store: AlertRequestsStore = instanceKeeper.getStore {
        AlertRequestsStoreProvider(storeFactory, AlertRequestsManager(api, owner, session), dispatchers).create()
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
        lifecycle.subscribe(onPause = ::leave)
        lifecycle.doOnDestroy {
            destroyed = true
            scope.cancel()
        }
    }

    private var destroyed = false

    private fun submit(intent: Intent) {
        if (destroyed || !store.isCurrent()) return
        when (intent) {
            is Intent.Policy -> if (policyVisible()) store.accept(intent)
            // Safety changes can invalidate a preview while the queue is hidden.
            is Intent.Blocked, is Intent.Cancel, Intent.Dismiss -> store.accept(intent)
            else -> if (queueVisible()) store.accept(intent)
        }
    }

    override fun onOpen() {
        if (!store.state.opened) onRefresh()
    }

    internal fun leave() = store.accept(Intent.Leave)

    override fun onRefresh() = submit(Intent.Load())
    override fun onLoadMore() = submit(Intent.Load(append = true))
    override fun onRetry() = submit(Intent.Retry)
    override fun onPolicyOpen() {
        val current = model.value
        if (current.policy == null && !current.policyFailed && !current.policyUnsupported) {
            onPolicy(current.policyVersion, PolicyAction.Refresh)
        }
    }

    override fun onPolicy(version: Long, action: PolicyAction) = submit(Intent.Policy(version, action))
    override fun onAccountClick(id: String) {
        if (destroyed || !store.isCurrent() || !queueVisible()) return
        val current = model.value
        if (current.confirmation == null && current.items.any { it.account.id == id }) {
            output(ComponentOutput.SingleStatus.AuthorRequested(id))
        }
    }

    override fun onDetailsClick(id: String) = submit(Intent.Details(id))
    override fun onDetailsDismiss() = submit(Intent.Dismiss)
    override fun onSelectMode(enabled: Boolean) = submit(Intent.SelectMode(enabled))
    override fun onConfirm(confirmation: Confirmation) = submit(Intent.Confirm(confirmation))
    override fun onCancel(confirmation: Confirmation) = submit(Intent.Cancel(confirmation))
    override fun onToggle(id: String) = submit(Intent.Toggle(id))
    override fun onDecision(id: String, accept: Boolean) = submit(Intent.Respond(id, accept))
    override fun onBatchDecision(accept: Boolean) = submit(Intent.Respond(null, accept))
    override fun onAccountBlocked(id: String) = submit(Intent.Blocked(id))
}
