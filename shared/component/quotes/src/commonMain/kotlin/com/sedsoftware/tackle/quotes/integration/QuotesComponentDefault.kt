package com.sedsoftware.tackle.quotes.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.quotes.QuotesComponent
import com.sedsoftware.tackle.quotes.QuotesComponent.Model
import com.sedsoftware.tackle.quotes.QuotesGateway
import com.sedsoftware.tackle.quotes.domain.QuotesManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class QuotesComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    statusId: String,
    ownId: String,
    gateway: QuotesGateway,
    private val openThread: (String) -> Unit,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onUpdated: (Status) -> Unit,
) : QuotesComponent, ComponentContext by componentContext {
    private val manager = QuotesManager(gateway, statusId, ownId)
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model())
    override val model: Value<Model> = state
    private var next: String? = null
    private val seenCursors = mutableSetOf<String>()
    private val revoked = mutableSetOf<String>()

    init {
        val back = BackCallback { onBack() }
        backHandler.register(back)
        lifecycle.doOnDestroy {
            backHandler.unregister(back)
            scope.cancel()
        }
        requestPage()
    }

    override fun onBack() {
        if (state.value.saving) return
        if (state.value.revokingId != null) onDismissRevoke() else close()
    }

    override fun onStatusClick(id: String) {
        if (state.value.statuses.any { it.id == id } && !state.value.saving) openThread(id)
    }

    override fun onRetry() {
        if (state.value.failed) requestPage()
    }

    override fun onLoadMore() {
        if (next != null && !state.value.loading && !state.value.failed) requestPage()
    }

    private fun requestPage() {
        state.value = state.value.copy(loading = true, failed = false)
        scope.launch {
            val result = withContext(dispatchers.io) { manager.load(next) }
            val (permissions, page) = result.getOrElse { error ->
                if (error is CancellationException) throw error
                state.value = state.value.copy(loading = false, failed = true)
                onError(error)
                return@launch
            }
            next = page.nextMaxId?.takeIf { it.isNotBlank() && seenCursors.add(it) }
            val current = state.value
            state.value = current.copy(
                statuses = (current.statuses + page.items).distinctBy { it.id }
                    .filterNot { it.id in revoked || it.isHiddenIn(FilterContext.THREAD) },
                loading = false,
                hasMore = next != null,
                isOwn = permissions?.isOwn ?: current.isOwn,
                canChangePolicy = permissions?.canChangePolicy ?: current.canChangePolicy,
                policy = permissions?.policy ?: current.policy,
            )
        }
    }

    override fun onRevoke(id: String) {
        val current = state.value
        if (!current.isOwn || current.saving || current.revokingId != null) return
        if (current.statuses.any { it.id == id }) {
            state.value = current.copy(revokingId = id)
        }
    }

    override fun onDismissRevoke() {
        if (!state.value.saving) state.value = state.value.copy(revokingId = null)
    }

    override fun onConfirmRevoke() {
        val id = state.value.revokingId ?: return
        save({ manager.revoke(id) }) {
            revoked.add(id)
            state.value.copy(statuses = state.value.statuses.filterNot { it.id == id }, revokingId = null)
        }
    }

    override fun onPolicyChange(policy: String) {
        val current = state.value
        if (!current.canChangePolicy || current.revokingId != null || current.policy == policy) return
        if (policy !in listOf("public", "followers", "nobody")) return
        save({ manager.changePolicy(policy) }) { status ->
            state.value.copy(policy = manager.permissions(status).policy)
        }
    }

    private fun save(request: suspend () -> Result<Status>, update: (Status) -> Model) {
        if (state.value.saving) return
        state.value = state.value.copy(saving = true)
        scope.launch {
            val result = withContext(dispatchers.io) { request() }
            val status = result.getOrElse { error ->
                if (error is CancellationException) throw error
                state.value = state.value.copy(saving = false)
                onError(error)
                return@launch
            }
            state.value = update(status).copy(saving = false)
            onUpdated(status)
        }
    }
}
