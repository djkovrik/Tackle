package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.domain.StatusSessionOwner
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.notifications.domain.RequestsManager
import com.sedsoftware.tackle.notifications.store.RequestsStore
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.RequestsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NotificationsTabComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: NotificationsApi,
    dispatchers: TackleDispatchers,
    alertsApi: AlertsApi,
    statusApi: StatusComponentGateways.Api,
    settings: StatusComponentGateways.Settings,
    tools: StatusComponentGateways.Tools,
    session: () -> String,
    private val output: (ComponentOutput) -> Unit,
) : NotificationsTabComponent, ComponentContext by componentContext {
    private val owner = (statusApi as? StatusSessionOwner)?.statusSession
    private val store: RequestsStore = instanceKeeper.getStore {
        RequestsStoreProvider(storeFactory, RequestsManager(api, owner), dispatchers).create()
    }

    override val model: Value<Model> = store.asValue().map { it.model }

    private var destroyed = false
    private val currentSection = MutableValue(Section.ALERTS)
    override val section: Value<Section> = currentSection
    override val alerts: AlertsComponent = AlertsComponentDefault(
        childContext("Alerts"), storeFactory, alertsApi, statusApi, settings, tools, dispatchers, output,
        openFollowRequests = { onSectionClick(Section.FOLLOW) },
    )
    override val alertRequests: AlertRequestsComponent = AlertRequestsComponentDefault(
        childContext("Notification requests"), storeFactory, alertsApi, dispatchers, session, alerts::refresh, output, owner,
        policyVisible = { currentSection.value == Section.POLICY && lifecycle.state == Lifecycle.State.RESUMED },
        queueVisible = { currentSection.value == Section.REQUESTS && lifecycle.state == Lifecycle.State.RESUMED },
    )

    private val back = BackCallback(isEnabled = false) {
        val prompt = alertRequests.model.value.confirmation
        if (prompt != null) alertRequests.onCancel(prompt) else onSectionClick(Section.ALERTS)
    }

    override fun onSectionClick(section: Section) {
        if (!active() || section == currentSection.value) return
        if (currentSection.value == Section.POLICY) {
            val current = alertRequests.model.value
            alertRequests.onPolicy(current.policyVersion, PolicyAction.Back)
            if (current.policyPicker != null || current.policyDiscard != null || current.policyDraft != null) return
        }
        alertRequests.model.value.confirmation?.let(alertRequests::onCancel)
        back.isEnabled = section != Section.ALERTS
        currentSection.value = section
        when (section) {
            Section.ALERTS -> Unit // Keep pages and position when returning from another section.
            Section.FOLLOW -> onRefresh()
            Section.REQUESTS -> alertRequests.onOpen()
            Section.POLICY -> alertRequests.onPolicyOpen()
        }
    }

    private var returningFromProfile = false

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (error in labels) if (active()) output(ComponentOutput.Common.ErrorCaught(error))
        }
        backHandler.register(back)
        lifecycle.doOnDestroy {
            destroyed = true
            backHandler.unregister(back)
            scope.cancel()
        }
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() {
                // Keep later pages and scroll position when returning from a requester's profile.
                if (section.value == Section.FOLLOW && !returningFromProfile) onRefresh()
                returningFromProfile = false
            }
        })
    }

    private fun active() = !destroyed && owner?.isCurrent() != false

    private fun submit(intent: Intent) {
        if (active()) store.accept(intent)
    }

    override fun onSourceClick(notifications: Boolean) {
        if (notifications != model.value.notifications) submit(Intent.Load(notifications))
    }

    override fun onAccountClick(id: String) {
        if (active() && model.value.items.any { it.id == id }) {
            returningFromProfile = true
            output(ComponentOutput.SingleStatus.AuthorRequested(id))
        }
    }

    override fun onDecision(id: String, accept: Boolean) = submit(Intent.Respond(id, accept))

    override fun onAccountBlocked(accountId: String) {
        submit(Intent.AccountBlocked(accountId))
        alertRequests.onAccountBlocked(accountId)
    }

    override fun onRefresh() = submit(Intent.Load(model.value.notifications))
    override fun onLoadMore() = submit(Intent.Load(model.value.notifications, append = true))
    override fun onRetry() = submit(Intent.Retry)
}
