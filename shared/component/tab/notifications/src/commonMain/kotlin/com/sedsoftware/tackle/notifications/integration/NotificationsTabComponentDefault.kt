package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.domain.StatusSessionOwner
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.FollowAction
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import com.sedsoftware.tackle.notifications.PolicyAction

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
    output: (ComponentOutput) -> Unit,
    queueContext: ComponentContext = componentContext,
    revisions: kotlinx.coroutines.flow.StateFlow<Long>? = null,
) : NotificationsTabComponent, ComponentContext by componentContext {
    private val owner = (statusApi as? StatusSessionOwner)?.statusSession
    private val currentSection = MutableValue(Section.ALERTS)
    private val follow = FollowRequestsComponentDefault(
        childContext("Follow requests"), queueContext, storeFactory, api, owner, session, dispatchers, output,
        onClose = { currentSection.value = Section.ALERTS },
        revisions = revisions,
    )
    override val model: Value<Model> = follow.model

    private var destroyed = false
    override val section: Value<Section> = currentSection
    override val alerts: AlertsComponent = AlertsComponentDefault(
        childContext("Alerts"), storeFactory, alertsApi, statusApi, settings, tools, dispatchers, output,
        openFollowRequests = { onSectionClick(Section.FOLLOW) },
    )
    private val requests = AlertRequestsComponentDefault(
        childContext("Notification requests"), storeFactory, alertsApi, dispatchers, session, alerts::refresh, output, owner,
        policyVisible = { currentSection.value == Section.POLICY && lifecycle.state == Lifecycle.State.RESUMED },
        queueVisible = { currentSection.value == Section.REQUESTS && lifecycle.state == Lifecycle.State.RESUMED },
    )
    override val alertRequests: AlertRequestsComponent = requests

    private val back = BackCallback(isEnabled = false) {
        val prompt = alertRequests.model.value.confirmation
        if (prompt != null) alertRequests.onCancel(prompt) else onSectionClick(Section.ALERTS)
    }

    override fun onSectionClick(section: Section) {
        if (!active() || section == currentSection.value) return
        if (section == Section.FOLLOW && lifecycle.state != Lifecycle.State.RESUMED) return
        if (currentSection.value == Section.POLICY) {
            val current = alertRequests.model.value
            alertRequests.onPolicy(current.policyVersion, PolicyAction.Back)
            if (current.policyPicker != null || current.policyDiscard != null || current.policyDraft != null) return
        }
        if (currentSection.value == Section.REQUESTS) requests.leave()
        if (currentSection.value == Section.FOLLOW) follow.leave()
        back.isEnabled = section != Section.ALERTS && section != Section.FOLLOW
        currentSection.value = section
        when (section) {
            Section.ALERTS -> Unit // Keep pages and position when returning from another section.
            Section.FOLLOW -> follow.onOpen()
            Section.REQUESTS -> alertRequests.onOpen()
            Section.POLICY -> alertRequests.onPolicyOpen()
        }
    }

    init {
        backHandler.register(back)
        lifecycle.doOnDestroy {
            destroyed = true
            backHandler.unregister(back)
        }
    }

    private fun active() = !destroyed && owner?.isCurrent() != false

    override fun onFollow(revision: Long, action: FollowAction) = follow.onFollow(revision, action)

    override fun onSourceClick(notifications: Boolean) = onFollow(model.value.revision, FollowAction.Source(notifications))
    override fun onAccountClick(id: String) = onFollow(model.value.revision, FollowAction.Profile(id))
    override fun onDecision(id: String, accept: Boolean) = onFollow(model.value.revision, FollowAction.Decide(id, accept))

    override fun onAccountBlocked(accountId: String) {
        if (!active()) return
        follow.onAccountBlocked(accountId)
        alertRequests.onAccountBlocked(accountId)
    }

    override fun onRefresh() = onFollow(model.value.revision, FollowAction.Refresh)
    override fun onLoadMore() = onFollow(model.value.revision, FollowAction.More)
    override fun onRetry() = onFollow(model.value.revision, FollowAction.Retry)
}
