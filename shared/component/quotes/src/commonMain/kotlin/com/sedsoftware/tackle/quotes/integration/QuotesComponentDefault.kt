package com.sedsoftware.tackle.quotes.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.doOnStop
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.quotes.QuotesComponent
import com.sedsoftware.tackle.quotes.QuotesComponent.Confirmation
import com.sedsoftware.tackle.quotes.QuotesComponent.Failure
import com.sedsoftware.tackle.quotes.QuotesComponent.Model
import com.sedsoftware.tackle.quotes.QuotesGateway
import com.sedsoftware.tackle.quotes.domain.QuotesManager
import com.sedsoftware.tackle.quotes.domain.QuotesSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuotesComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val statusId: String,
    ownId: String,
    gateway: QuotesGateway,
    private val openThread: (String) -> Unit,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onUpdated: (Status) -> Unit,
    private val session: QuotesSession = QuotesSession(),
    private val foreground: () -> Boolean = { true },
) : QuotesComponent, ComponentContext by componentContext {
    private val manager = QuotesManager(gateway, statusId, session, ownId)
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(originalId = statusId))
    override val model: Value<Model> = state
    private var next: String? = null
    private val seenCursors = mutableSetOf<String>()
    private val operations = session.operations(statusId)
    private var savingPolicy = false

    private fun active() = scope.isActive && session.current()

    private fun interactive() = active() && foreground()

    private fun render(current: Model) {
        val op = operations.value
        val rows = current.statuses.mapNotNull { row ->
            val safe = op.restrictions[row.id]?.applyTo(row) ?: row
            safe.takeUnless { session.blocked(it) || it.id in op.revoked || it.isHiddenIn(FilterContext.THREAD) }
        }
        val own = current.isOwn && !op.lostOwnership
        state.value = current.copy(
            statuses = rows,
            isOwn = own,
            canChangePolicy = own && current.canChangePolicy,
            confirmation = current.confirmation?.takeIf { own && op.busy == null && rows.any { row -> row.id == it.id } },
            revokeFailures = if (own) op.failures else emptyMap(),
            blockedIds = op.blocked,
            busyIds = setOfNotNull(op.busy),
            saving = savingPolicy || op.busy != null,
        )
    }

    init {
        val back = BackCallback { onBack() }
        backHandler.register(back)
        val subscription = operations.subscribe { if (active()) render(state.value) }
        lifecycle.doOnStop {
            state.value.confirmation?.let(::onDismissRevoke)
        }
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            scope.cancel()
        }
        requestPage()
    }

    override fun onBack() {
        if (!scope.isActive || !foreground()) return
        if (session.current() && state.value.saving) return
        val confirmation = state.value.confirmation
        if (confirmation != null) onDismissRevoke(confirmation) else close()
    }

    override fun onStatusClick(id: String) {
        val current = state.value
        if (!interactive() || current.confirmation != null || current.saving) return
        if (current.statuses.any { it.id == id }) openThread(id)
    }

    override fun onRetry() {
        if (state.value.failed) requestPage()
    }

    override fun onLoadMore() {
        if (next != null && !state.value.loading && !state.value.failed) requestPage()
    }

    private var pageVersion = 0L

    override fun refreshAfterSafetyChange() {
        if (!active()) return
        pageVersion++
        operations.value.guard?.cancel()
        seenCursors.clear()
        next = null
        render(Model(originalId = statusId))
        requestPage()
    }

    override fun updateStatus(status: Status) {
        if (!active()) return
        val current = state.value
        if (current.statuses.none { it.id == status.id }) return
        session.observe(statusId, listOf(status))
        val updated = current.statuses.mapNotNull { row ->
            when {
                row.id != status.id -> row
                row.account.id != status.account.id -> null
                else -> status
            }
        }
        render(current.copy(statuses = updated))
    }

    private fun requestPage() {
        if (!active()) return
        val version = pageVersion
        state.value = state.value.copy(loading = true, failed = false)
        scope.launch {
            if (!active() || version != pageVersion) return@launch
            val cursor = next
            val result = withContext(dispatchers.io + session.request(statusId)) { manager.load(cursor) }
            if (!active() || version != pageVersion) return@launch
            val (permissions, page) = result.getOrElse { error ->
                if (error is CancellationException) throw error
                state.value = state.value.copy(loading = false, failed = true)
                onError(error)
                return@launch
            }
            session.observe(statusId, page.items)
            next = page.nextMaxId?.takeIf { it.isNotBlank() && seenCursors.add(it) }
            val current = state.value
            render(
                current.copy(
                    statuses = (current.statuses + page.items).distinctBy { it.id }
                        .filterNot { it.id.isBlank() || it.id == statusId || it.isHiddenIn(FilterContext.THREAD) },
                    loading = false,
                    hasMore = next != null,
                    isOwn = permissions?.isOwn ?: current.isOwn,
                    canChangePolicy = permissions?.canChangePolicy ?: current.canChangePolicy,
                    policy = permissions?.policy ?: current.policy,
                )
            )
        }
    }

    private fun target(id: String): Status? {
        val current = state.value
        if (!interactive() || !current.isOwn || current.saving) return null
        return current.statuses.singleOrNull { it.id == id && current.canRevoke(it) }
    }

    override fun onRevoke(id: String) {
        if (state.value.confirmation != null || operations.value.failures.containsKey(id) || target(id) == null) return
        state.value = state.value.copy(confirmation = Confirmation(id))
    }

    override fun onDismissRevoke(confirmation: Confirmation) {
        if (state.value.confirmation === confirmation) state.value = state.value.copy(confirmation = null)
    }

    override fun onConfirmRevoke(confirmation: Confirmation) {
        if (state.value.confirmation !== confirmation) return
        submit(confirmation.id, null)
    }

    override fun onRetryRevoke(failure: Failure) {
        if (state.value.revokeFailures[failure.id] !== failure || state.value.confirmation != null) return
        submit(failure.id, failure)
    }

    private fun submit(id: String, retry: Failure?) {
        val row = target(id) ?: return
        session.submit(manager, row, retry, dispatchers, { scope.isActive }, onUpdated) {
            if (active()) onError(it)
        }
    }

    override fun onPolicyChange(policy: String) {
        val current = state.value
        if (!interactive() || current.saving) return
        if (!current.canChangePolicy || current.confirmation != null) return
        if (current.policy == policy || policy !in listOf("public", "followers", "nobody")) return
        savingPolicy = true
        render(current)
        scope.launch {
            if (!active()) return@launch
            val result = withContext(dispatchers.io + session.request(statusId)) { manager.changePolicy(policy) }
            if (!active()) return@launch
            savingPolicy = false
            val status = result.getOrElse { error ->
                render(state.value)
                if (error is CancellationException) throw error
                onError(error)
                return@launch
            }
            render(state.value.copy(policy = manager.permissions(status).policy))
            onUpdated(status)
        }
    }
}
