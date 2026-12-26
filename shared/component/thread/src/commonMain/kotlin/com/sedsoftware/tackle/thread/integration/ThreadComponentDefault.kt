package com.sedsoftware.tackle.thread.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.Items
import com.arkivanov.decompose.router.items.ItemsNavigation
import com.arkivanov.decompose.router.items.LazyChildItems
import com.arkivanov.decompose.router.items.childItems
import com.arkivanov.decompose.router.items.setItems
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.integration.StatusComponentDefault
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.main.model.withoutDeletedStatuses
import com.sedsoftware.tackle.thread.ThreadComponent
import com.sedsoftware.tackle.thread.ThreadComponent.Model
import com.sedsoftware.tackle.thread.ThreadGateway
import com.sedsoftware.tackle.thread.domain.ThreadManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalDecomposeApi::class)
class ThreadComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: StatusComponentGateways.Api,
    private val settings: StatusComponentGateways.Settings,
    private val tools: StatusComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
    private val onBackClicked: () -> Unit,
    private val statusId: String,
    gateway: ThreadGateway,
) : ThreadComponent, ComponentContext by componentContext {

    private val manager = ThreadManager(gateway)
    private val scope = CoroutineScope(dispatchers.main)
    private var loadJob: Job? = null
    private val navigation = ItemsNavigation<Status>()
    private val deletedDuringLoad = mutableSetOf<String>()
    private val editsDuringLoad = mutableMapOf<String, Status>()
    private val state = MutableValue(Model(statusId, loading = true))
    override val model: Value<Model> = state
    override val items: LazyChildItems<Status, StatusComponent> =
        childItems(
            source = navigation,
            serializer = null,
            initialItems = { Items(items = emptyList()) },
            childFactory = ::createChild,
        )

    init {
        lifecycle.doOnDestroy { scope.cancel() }
        load()
    }

    override fun onBack() = onBackClicked()

    override fun onRetry() {
        if (state.value.failed) load()
    }

    override fun refreshAfterSafetyChange() {
        loadJob?.cancel()
        deletedDuringLoad.clear()
        editsDuringLoad.clear()
        navigation.setItems { emptyList() }
        load()
    }

    private fun load() {
        state.value = Model(statusId, loading = true)
        loadJob = scope.launch {
            val result = withContext(dispatchers.io) { manager.load(statusId) }
            ensureActive()
            val deleted = deletedDuringLoad.toSet()
            deletedDuringLoad.clear()
            val edits = editsDuringLoad.values.toList()
            editsDuringLoad.clear()
            val rows = result.getOrElse { error ->
                if (error is CancellationException) throw error
                val remote = error as? TackleException.RemoteServerException
                val gone = remote?.code == NOT_FOUND || remote?.code == GONE
                state.value = Model(statusId, failed = !gone, unavailable = gone)
                if (remote?.action == TackleException.Action.LOGOUT) output(ComponentOutput.Common.ErrorCaught(error))
                return@launch
            }
            val updated = edits.fold(rows) { current, edit -> current.withUpdatedStatus(edit) }
            showRows(updated.withoutDeletedStatuses(deleted))
        }
    }

    private fun createChild(status: Status, ctx: ComponentContext): StatusComponent {
        val ownId: String = settings.ownUserId
        return StatusComponentDefault(
            componentContext = ctx,
            storeFactory = storeFactory,
            api = api,
            tools = tools,
            dispatchers = dispatchers,
            output = { onStatusComponentOutput(it, status.id) },
            settings = settings,
            mediaSource = { removed ->
                val observation = items.subscribe { if (status !in it.items) removed() }
                observation::cancel
            },
            isCurrentSource = { status in items.value.items },
            status = status,
            extendedInfo = status.id == statusId,
            ownId = ownId,
            filterContext = FilterContext.THREAD,
        )
    }

    private fun onStatusComponentOutput(event: ComponentOutput, rowId: String) {
        if (event is ComponentOutput.SingleStatus.Deleted) {
            val remaining = items.value.items.withoutDeletedStatuses(setOf(event.statusId))
            showRows(remaining, rowId)
        }
        output(event)
    }

    override fun showReply(reply: Status): Boolean {
        val rows = items.value.items
        val parent = rows.indexOfFirst { it.id == reply.inReplyToId }
        // A reply to an ancestor starts a sibling branch outside this focused discussion.
        if (parent < model.value.focusIndex || model.value.unavailable || reply.isHiddenIn(FilterContext.THREAD)) return false
        if (rows.none { it.id == reply.id }) {
            navigation.setItems { rows.toMutableList().apply { add(parent + 1, reply) } }
        }
        return true
    }

    override fun updateStatus(status: Status) {
        if (state.value.loading) {
            editsDuringLoad[status.id] = status
        } else if (!state.value.failed && !state.value.unavailable) {
            showRows(items.value.items.withUpdatedStatus(status))
        }
    }

    override fun removeStatus(statusId: String) {
        if (state.value.loading) {
            deletedDuringLoad.add(statusId)
            return
        }
        val rows = items.value.items
        val remaining = rows.withoutDeletedStatuses(setOf(statusId))
        if (remaining == rows) return
        val deletedIndex = rows.indexOfFirst { (it.reblog ?: it).id == statusId }
        // A removal propagated from another screen must not pull the reader back to an
        // ancestor. Deletions initiated here still restore focus via onStatusComponentOutput.
        val ancestor = deletedIndex in 0 until state.value.focusIndex && remaining.any { it.id == this.statusId }
        showRows(remaining, if (ancestor) null else rows.getOrNull(deletedIndex)?.id)
    }

    private fun showRows(rows: List<Status>, deletedRow: String? = null) {
        val visible = rows.filterNot { it.isHiddenIn(FilterContext.THREAD) }
        val index = visible.indexOfFirst { it.id == statusId }
        val localRemoval = deletedRow != null || (state.value.lastDeletedId != null && items.value.items.none { it.id == statusId })
        state.value = Model(
            statusId, unavailable = visible.isEmpty() || (index < 0 && !localRemoval),
            focusIndex = index.coerceAtLeast(0), lastDeletedId = deletedRow ?: state.value.lastDeletedId,
        )
        navigation.setItems { visible }
    }

    private companion object {
        const val NOT_FOUND = 404
        const val GONE = 410
    }
}
