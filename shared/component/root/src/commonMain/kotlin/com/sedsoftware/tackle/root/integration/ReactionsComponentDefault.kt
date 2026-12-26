package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.ReactionsComponent.Model
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class ReactionsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    reblogs: Boolean,
    section: ProfileSection?,
    private val profiles: ProfileManager,
    private val load: suspend (String?) -> AccountPage,
    private val openAccount: (String) -> Unit,
    private val close: () -> Unit,
    private val access: ProfileManagement = ProfileManagement(),
    private val onError: (Throwable) -> Unit,
) : ReactionsComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(reblogs = reblogs, section = section, localDomain = access.localDomain))
    override val model: Value<Model> = state
    private var next: String? = null
    private val seenCursors = mutableSetOf<String>()
    private var retryAccount: Account? = null

    private var pending: ReactionsComponent.ReturnRow? = null

    init {
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() {
                val row = pending ?: return
                pending = null
                state.value = state.value.copy(returnRow = row)
            }
        })
        access.bind(this, scope, state, { it.adding || it.removalId != null || it.busy }, ::onBack) {
            retryAccount = null
            pending = null
            state.value = Model(section = section, loading = false, expired = true)
        }
        if (access.current()) requestPage() else state.value = Model(section = section, loading = false, expired = true)
    }

    override fun onBack() {
        val current = state.value
        when {
            lifecycle.state != Lifecycle.State.RESUMED -> Unit
            !access.current() -> close()
            current.busy -> Unit
            current.removalId != null -> onCancelRemove()
            current.adding -> onCancelAdd()
            else -> close()
        }
    }

    override fun onAccountClick(id: String, rowOffsetPx: Int?) {
        if (id.isBlank()) return
        if (!access.active(this) || state.value.busy || state.value.removalId != null) return
        if (pending != null || state.value.accounts.none { it.id == id }) return
        pending = rowOffsetPx?.let { ReactionsComponent.ReturnRow(id, it) }
        openAccount(id)
    }

    override fun onRowRestored(row: ReactionsComponent.ReturnRow) {
        if (state.value.returnRow === row) state.value = state.value.copy(returnRow = null)
    }

    override fun onRetry() {
        if (access.active(this) && state.value.failed && !state.value.busy) requestPage()
    }

    override fun onLoadMore() {
        val current = state.value
        if (access.active(this) && next != null && current.ready) requestPage()
    }

    private val Model.ready: Boolean get() = !loading && !busy && !failed

    private fun editable(source: Model) = source === state.value && source.section == ProfileSection.ENDORSEMENTS &&
        source.canChange && access.active(this)

    override fun onOpenAdd() {
        val current = state.value
        if (editable(current) && current.removalId == null) state.value = current.copy(adding = true, draftToken = Any())
    }

    override fun onCancelAdd(source: Model) {
        if (source.draftToken !== state.value.draftToken) return
        val current = state.value
        if (!access.active(this) || current.busy || current.removalId != null) return
        retryAccount = null
        state.value = current.copy(adding = false, draft = "", changeFailed = false, failedAddition = null, checking = false)
    }

    override fun onEditDraft(text: String, source: Model) {
        if (source.draftToken !== state.value.draftToken) return
        val current = state.value
        if (!access.active(this)) return
        if (!current.adding || current.busy || current.removalId != null) return
        if (current.failedAddition != null) {
            retryAccount = null
            state.value = current.copy(draft = text, changeFailed = false, failedAddition = null, checking = false)
        } else {
            state.value = current.copy(draft = text)
        }
    }

    override fun onAdd(address: String, source: Model) {
        val acct = address.trim().removePrefix("@")
        if (!editable(source) || source.removalId != null || acct.isBlank()) return
        if (acct.any { it.isWhitespace() }) return
        if (acct.startsWith('@') || acct.endsWith('@') || acct.count { it == '@' } > 1) return
        if (source.failedAddition == acct) onRetryChange(source) else change(source, acct, null)
    }

    override fun onRemove(id: String, source: Model) {
        if (!editable(source)) return
        if (source.removalId != null || id.isBlank() || source.accounts.none { it.id == id }) return
        retryAccount = null
        state.value = source.copy(removalId = id, changeFailed = false, failedAddition = null, checking = false)
    }

    override fun onCancelRemove(source: Model) {
        if (source !== state.value) return
        val current = state.value
        if (access.active(this) && !current.busy && current.removalId != null) {
            retryAccount = null
            state.value = current.copy(removalId = null, changeFailed = false, checking = false)
        }
    }

    override fun onConfirmRemove(id: String, source: Model) {
        if (!editable(source) || source.removalId != id || source.changeFailed) return
        change(source, null, source.accounts.single { it.id == id })
    }

    override fun onRetryChange(source: Model) {
        if (editable(source) && source.changeFailed) change(source, source.failedAddition, retryAccount)
    }

    private fun change(source: Model, address: String?, target: Account?) {
        state.value = source.copy(busy = true, changeFailed = false)
        scope.launch {
            val account = target ?: access.run(dispatchers) {
                profiles.resolve(requireNotNull(address), allowLocalSearch = true).also { require(it.id != access.owner) }
            }.getOrElse {
                retryAccount = null
                state.value = source.copy(
                    changeFailed = true, failedAddition = address, checking = false, failureCount = source.failureCount + 1,
                )
                onError(it)
                return@launch
            }
            val add = address != null
            val read = account.id in access.uncertainAccounts
            val result = access.run(dispatchers) {
                when {
                    read -> containsEndorsement(account.id) == add
                    add && source.accounts.any { it.id == account.id } -> true
                    else -> {
                        profiles.setEndorsed(account.id, add)
                        true
                    }
                }
            }
            if (result.isFailure) access.uncertainAccounts.add(account.id) else access.uncertainAccounts.remove(account.id)
            if (result.getOrNull() == true) {
                retryAccount = null
                val others = source.accounts.filterNot { it.id == account.id }
                state.value = source.copy(
                    accounts = if (add) listOf(account) + others else others,
                    failureCount = 0, successCount = source.successCount + 1, draft = if (add) "" else source.draft,
                    adding = source.adding && !add, removalId = null, failedAddition = null, changeFailed = false, checking = false,
                )
            } else {
                // Keep the resolved ID through both the read and any explicitly requested second write.
                retryAccount = account
                state.value = source.copy(
                    // A successful check proving absence supersedes any cached recommendation.
                    accounts = if (add && result.getOrNull() == false) {
                        source.accounts.filterNot { it.id == account.id }
                    } else source.accounts,
                    changeFailed = true, failedAddition = address, checking = result.isFailure, failureCount = source.failureCount + 1,
                )
                result.exceptionOrNull()?.let(onError)
            }
        }
    }

    private suspend fun containsEndorsement(id: String): Boolean {
        val seen = mutableSetOf<String>()
        var cursor: String? = null
        do {
            access.checkCurrent()
            val page = load(cursor)
            require(page.items.all { it.id.isNotBlank() })
            if (page.items.any { it.id == id }) return true
            cursor = page.nextMaxId ?: return false
            require(cursor.isNotBlank() && seen.add(cursor))
        } while (true)
    }

    private fun requestPage() {
        state.value = state.value.copy(loading = true, failed = false)
        scope.launch {
            val result = access.run(dispatchers) { load(next) }
            val page = result.getOrElse { error ->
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
