package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.ReactionsComponent.Model
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ReactionsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    reblogs: Boolean,
    section: ProfileSection?,
    private val profiles: ProfileManager,
    private val load: suspend (String?) -> AccountPage,
    private val openAccount: (String) -> Unit,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
) : ReactionsComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(reblogs = reblogs, section = section))
    override val model: Value<Model> = state
    private var next: String? = null
    private val seenCursors = mutableSetOf<String>()
    private var retryChange: (suspend (Model) -> Model)? = null

    private var pending: ReactionsComponent.ReturnRow? = null

    init {
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() {
                val row = pending ?: return
                pending = null
                state.value = state.value.copy(returnRow = row)
            }
        })
        lifecycle.doOnDestroy { scope.cancel() }
        requestPage()
    }

    override fun onBack() = close()

    override fun onAccountClick(id: String, rowOffsetPx: Int?) {
        if (id.isBlank() || lifecycle.state != Lifecycle.State.RESUMED) return
        if (pending != null || state.value.accounts.none { it.id == id }) return
        pending = rowOffsetPx?.let { ReactionsComponent.ReturnRow(id, it) }
        openAccount(id)
    }

    override fun onRowRestored(row: ReactionsComponent.ReturnRow) {
        if (state.value.returnRow === row) state.value = state.value.copy(returnRow = null)
    }

    override fun onRetry() {
        if (lifecycle.state == Lifecycle.State.RESUMED && state.value.failed && !state.value.busy) requestPage()
    }

    override fun onLoadMore() {
        val current = state.value
        if (lifecycle.state == Lifecycle.State.RESUMED && next != null && current.ready) requestPage()
    }

    override fun onAdd(address: String) {
        val acct = address.trim().removePrefix("@")
        if (acct.isBlank()) return
        change { current ->
            val accounts = current.accounts
            val account = profiles.endorse(acct, accounts)
            current.copy(
                accounts = (listOf(account) + accounts).distinctBy { it.id },
                successCount = current.successCount + 1,
            )
        }
    }

    override fun onRemove(id: String) {
        if (state.value.accounts.none { it.id == id }) return
        change { current ->
            profiles.unendorse(id)
            current.copy(accounts = current.accounts.filterNot { it.id == id })
        }
    }

    override fun onRetryChange() {
        retryChange?.let(::change)
    }

    private val Model.ready: Boolean get() = !loading && !busy && !failed

    private fun change(operation: suspend (Model) -> Model) {
        val current = state.value
        if (current.section != ProfileSection.ENDORSEMENTS || !current.canChange) return
        retryChange = null
        state.value = current.copy(busy = true, changeFailed = false)
        scope.launch {
            val result = withContext(dispatchers.io) { runCatching { operation(current) } }
            val updated = result.getOrElse { error ->
                if (error is CancellationException) throw error
                retryChange = operation
                state.value = current.copy(changeFailed = true)
                onError(error)
                return@launch
            }
            state.value = updated.copy(changeFailed = false)
        }
    }

    private fun requestPage() {
        state.value = state.value.copy(loading = true, failed = false)
        scope.launch {
            val result = withContext(dispatchers.io) { runCatching { load(next) } }
            ensureActive()
            val page = result.getOrElse { error ->
                if (error is CancellationException) throw error
                state.value = state.value.copy(loading = false, failed = true)
                onError(error)
                return@launch
            }
            next = page.nextMaxId?.takeIf { it.isNotBlank() && seenCursors.add(it) }
            state.value = state.value.copy(
                accounts = (state.value.accounts + page.items.filter { it.id.isNotBlank() }).distinctBy { it.id },
                loading = false,
                hasMore = next != null,
            )
        }
    }
}
