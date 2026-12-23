package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.Items
import com.arkivanov.decompose.router.items.ItemsNavigation
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.router.items.childItems
import com.arkivanov.decompose.router.items.setItems
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.arkivanov.mvikotlin.extensions.coroutines.states
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.integration.StatusComponentDefault
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import com.sedsoftware.tackle.notifications.AlertsComponent.Row
import com.sedsoftware.tackle.notifications.domain.AlertsManager
import com.sedsoftware.tackle.notifications.store.AlertsStore
import com.sedsoftware.tackle.notifications.store.AlertsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalDecomposeApi::class)
class AlertsComponentDefault(
    componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    api: AlertsApi,
    private val statusApi: StatusComponentGateways.Api,
    private val settings: StatusComponentGateways.Settings,
    private val tools: StatusComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
    private val openFollowRequests: () -> Unit,
) : AlertsComponent, ComponentContext by componentContext {
    private val manager = AlertsManager(api, statusApi)
    private var destroyed = false
    private val store: AlertsStore = instanceKeeper.getStore {
        AlertsStoreProvider(storeFactory, manager, dispatchers.main, dispatchers.io).create(autoInit = false)
    }

    private val navigation = ItemsNavigation<Alert>()
    override val items: LazyChildItems<Alert, Row> = childItems(
        source = navigation,
        serializer = null,
        initialItems = { Items(items = store.state.items) },
        childFactory = ::createRow,
    )

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) if (manager.isCurrent()) output(ComponentOutput.Common.ErrorCaught(label.exception))
        }
        scope.launch {
            store.states.map { it.items }.distinctUntilChanged().collect { rows ->
                navigation.setItems { rows }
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
            type = state.type,
            unread = state.unread,
            loading = state.loading,
            failed = state.failed,
            hasMore = state.nextMaxId != null,
            detailsKey = state.detailsKey,
            participants = state.participants,
            hasMoreAccounts = state.participantPage != null,
            participantPage = state.participantPage,
            restoreKey = state.restoreKey,
            canMarkRead = state.markTarget != null,
            positionFailed = state.restoreFailed || (state.type == null && state.failedPosition != null),
        )
    }

    private fun createRow(alert: Alert, context: ComponentContext): Row = Row(
        alert.status?.let { status ->
            StatusComponentDefault(
                componentContext = context,
                storeFactory = storeFactory,
                api = statusApi,
                tools = tools,
                dispatchers = dispatchers,
                output = { event ->
                    // A filter refresh can remove a row between pointer down and the click callback.
                    if (active() && alert in store.state.items) output(event)
                },
                status = status,
                extendedInfo = false,
                ownId = settings.ownUserId,
                settings = settings,
                mediaSource = { removed ->
                    val observation = items.subscribe { if (alert !in it.items) removed() }
                    observation::cancel
                },
                isCurrentSource = { active() && alert in store.state.items },
                filterContext = FilterContext.NOTIFICATIONS,
            )
        }
    )

    private fun active() = !destroyed && manager.isCurrent()
    override fun isCurrent(alert: Alert): Boolean = active() && alert in store.state.items

    override fun onAccountClick(id: String) {
        val state = store.state
        val known = state.participants.any { it.id == id } || state.items.any { row -> row.accounts.any { it.id == id } }
        if (active() && known && id.isNotBlank()) output(ComponentOutput.SingleStatus.AuthorRequested(id))
    }

    override fun onFollowRequestClick(key: String) {
        if (active() && store.state.items.any { it.key == key && it.type == "follow_request" }) openFollowRequests()
    }

    private fun submit(intent: Intent) {
        if (active()) store.accept(intent)
    }

    override fun refresh() = submit(Intent.Refresh())
    override fun refreshAfterSafetyChange() = submit(Intent.Refresh(clear = true))
    override fun updateStatus(status: Status) = submit(Intent.StatusChanged(status.id, status))
    override fun removeStatus(id: String) = submit(Intent.StatusChanged(id, null))
    override fun onRetry() = submit(Intent.Retry)
    override fun onLoadMore() = submit(Intent.LoadMore)
    override fun onTypeClick(type: String?) = submit(Intent.Filter(type))
    override fun onDetailsClick(key: String) = submit(Intent.Details(key))
    override fun onMoreAccounts() = submit(Intent.MoreAccounts)
    override fun onDismiss(key: String) = submit(Intent.Dismiss(key))
    override fun onClear() = submit(Intent.Clear)
    override fun onRestored() = submit(Intent.Restored)
    override fun onPositionChanged(key: String) = submit(Intent.PositionChanged(key))
    override fun onMarkRead() = submit(Intent.MarkRead)
}
