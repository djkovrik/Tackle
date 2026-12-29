package com.sedsoftware.tackle.statuslist.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.Items
import com.arkivanov.decompose.router.items.ItemsNavigation
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.router.items.childItems
import com.arkivanov.decompose.router.items.setItems
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.arkivanov.mvikotlin.extensions.coroutines.states
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.filterContext
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.integration.StatusComponentDefault
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.StatusListComponent.Model
import com.sedsoftware.tackle.statuslist.domain.StatusListManager
import com.sedsoftware.tackle.statuslist.store.StatusListStore
import com.sedsoftware.tackle.statuslist.store.StatusListStore.Label
import com.sedsoftware.tackle.statuslist.store.StatusListStoreProvider
import com.sedsoftware.tackle.statuslist.restriction
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalDecomposeApi::class)
class StatusListComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: StatusComponentGateways.Api,
    private val settings: StatusComponentGateways.Settings,
    private val tools: StatusComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
    private val onBackClicked: () -> Unit,
    private val timeline: Timeline,
) : StatusListComponent, ComponentContext by componentContext {

    private val publicServer = if (timeline is Timeline.Public) {
        (settings as? StatusComponentGateways.InstanceSettings)?.domain.orEmpty()
            .substringAfter("://").substringBefore('/').substringAfterLast('@')
    } else ""

    private val store: StatusListStore =
        instanceKeeper.getStore {
            StatusListStoreProvider(
                storeFactory = storeFactory,
                manager = StatusListManager(timeline, api),
                mainContext = dispatchers.main,
                ioContext = dispatchers.io,
                timeline = timeline,
                ownId = if (timeline is Timeline.Account) settings.ownUserId else null,
            ).create(autoInit = timeline !is Timeline.Account && timeline !is Timeline.Public)
        }

    private val navigation: ItemsNavigation<Status> = ItemsNavigation<Status>()

    override val items: LazyChildItems<Status, StatusComponent> =
        childItems(
            source = navigation,
            serializer = null,
            initialItems = { Items(items = store.state.items) },
            childFactory = ::createChild,
        )

    init {
        val scope = CoroutineScope(dispatchers.main)

        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                when (label) {
                    is Label.ErrorCaught -> {
                        // Feed and marker errors have local recovery. Root still owns session expiry.
                        if ((label.exception as? TackleException)?.action == TackleException.Action.LOGOUT) {
                            output(ComponentOutput.Common.ErrorCaught(label.exception))
                        }
                    }
                }
            }
        }

        scope.launch {
            store.states
                .map { it.items }
                .distinctUntilChanged()
                .catch { output(ComponentOutput.Common.ErrorCaught(it)) }
                .collect { newItems ->
                    navigation.setItems { newItems }
                }
        }

        // Subscribe before bootstrap so an immediate account-page 401 reaches Root too.
        if (timeline is Timeline.Account || timeline is Timeline.Public) store.init()

        lifecycle.doOnDestroy {
            scope.cancel()
        }
    }

    override val model: Value<Model> = store.asValue().map(::stateToModel)

    private var threadOrigin: Pair<String, Int>? = null

    override fun takeThreadOrigin(): Pair<String, Int>? = threadOrigin.also { threadOrigin = null }

    override fun onBack() {
        onBackClicked()
    }

    override fun onRetry() {
        store.accept(StatusListStore.Intent.Retry)
    }

    override fun onRetryPosition() {
        store.accept(StatusListStore.Intent.RetryPosition)
    }

    override fun onRetryRead(failureId: Long) {
        store.accept(StatusListStore.Intent.RetryRead(failureId))
    }

    override fun onPositionChanged(statusId: String) {
        store.accept(StatusListStore.Intent.PositionChanged(statusId))
    }

    override fun onRestored() {
        store.accept(StatusListStore.Intent.Restored)
    }

    override fun onPullToRefresh() {
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
    }

    override fun onLoadMoreRequest() {
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
    }

    override fun updateStatus(status: Status) {
        store.accept(StatusListStore.Intent.StatusUpdated(status))
    }

    override fun refreshAfterSafetyChange() {
        store.accept(StatusListStore.Intent.SafetyChanged)
    }

    override fun removeStatus(statusId: String) {
        val deleted = store.state.items.firstOrNull { (it.reblog ?: it).id == statusId }
        store.accept(StatusListStore.Intent.StatusDeleted(statusId, deleted?.id))
    }

    override fun showCreatedStatus(status: Status) {
        store.accept(StatusListStore.Intent.StatusCreated(status))
    }

    private fun stateToModel(from: StatusListStore.State): Model =
        Model(
            timeline = from.timeline,
            lastDeletedId = from.lastDeletedId,
            initialProgressVisible = from.initialProgressVisible,
            loadMoreProgressVisible = from.loadMoreProgressVisible,
            emptyPlaceholderVisible = from.emptyPlaceholderVisible && !from.isLoading &&
                from.failedRequest == null && !from.hasMoreItems,
            readFailureId = from.failureId.takeIf { from.failedRequest != null },
            publicFeedRestriction = from.publicFeedAccess?.takeIf {
                from.items.isEmpty() && !from.isLoading && from.failedRequest == null && !from.hasMoreItems
            }?.restriction(from.timeline, publicServer),
            readError = from.readError,
            refreshFailed = from.failedRequest == StatusListStore.Request.REFRESH && from.items.isNotEmpty(),
            loadMoreKey = from.pageRevision.takeIf { from.hasMoreItems },
            lastItemId = from.items.lastOrNull()?.id,
            failed = from.failedRequest != null || from.failedPosition != null || from.restoreFailed,
            restoreId = from.restoreId,
            hasMarker = from.hasMarker,
            positionFailed = from.failedPosition != null || from.restoreFailed,
        )

    internal fun createChild(status: Status, ctx: ComponentContext): StatusComponent {
        val ownId: String = settings.ownUserId
        return StatusComponentDefault(
            componentContext = ctx,
            storeFactory = storeFactory,
            api = api,
            tools = tools,
            dispatchers = dispatchers,
            output = { event ->
                if (timeline !is Timeline.Account || ctx.lifecycle.state != Lifecycle.State.DESTROYED) {
                    onStatusComponentOutput(event, status.id)
                }
            },
            settings = settings,
            mediaSource = { removed ->
                val observation = items.subscribe { if (status !in it.items) removed() }
                observation::cancel
            },
            isCurrentSource = { lifecycle.state >= Lifecycle.State.STARTED && status in store.state.items },
            status = status,
            extendedInfo = false,
            ownId = ownId,
            filterContext = timeline.filterContext,
        )
    }

    internal fun onStatusComponentOutput(statusOutput: ComponentOutput, rowId: String? = null) {
        if (statusOutput is ComponentOutput.SingleStatus.Deleted) {
            store.accept(StatusListStore.Intent.StatusDeleted(statusOutput.statusId, rowId))
        }
        if (timeline is Timeline.Account && rowId != null && statusOutput is ComponentOutput.SingleStatus.ThreadRequested) {
            threadOrigin = rowId to store.state.items.indexOfFirst { it.id == rowId }
        }
        output(statusOutput)
    }
}
