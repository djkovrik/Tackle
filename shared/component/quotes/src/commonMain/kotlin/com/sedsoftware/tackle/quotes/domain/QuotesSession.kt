package com.sedsoftware.tackle.quotes.domain

import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.quotes.QuotesComponent.Failure
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// One coordinator per login. All state transitions run on Main, including the synchronous claim.
class QuotesSession(
    private val host: String? = null,
    private val token: String? = null,
    private val matches: () -> Boolean = { true },
) {
    private val generation = SupervisorJob()
    private val originals = mutableMapOf<String, MutableValue<Operations>>()

    internal data class Operations(
        val safetyVersion: Long = 0,
        val busy: String? = null,
        val revoked: Set<String> = emptySet(),
        val failures: Map<String, Failure> = emptyMap(),
        val lostOwnership: Boolean = false,
        val blocked: Set<String> = emptySet(),
        val restrictions: Map<String, Restriction> = emptyMap(),
        val guard: Job? = null,
    )

    // Repeated IDs must not undo a warning learned from another page or a verification read.
    internal class Restriction(val filters: List<FilterResult>, val spoiler: String) {
        fun applyTo(row: Status) = row.copy(
            filtered = (row.filtered + filters).distinct(),
            spoilerText = spoiler.ifBlank { row.spoilerText },
        )
    }

    internal fun observe(original: String, rows: List<Status>) {
        val state = operations(original)
        val restrictions = state.value.restrictions.toMutableMap()
        for (row in rows) {
            val filters = row.activeFilters(FilterContext.THREAD)
            if (filters.isEmpty() && row.spoilerText.isBlank()) continue
            val previous = restrictions[row.id]
            restrictions[row.id] = Restriction(
                (filters + previous?.filters.orEmpty()).distinct(),
                row.spoilerText.ifBlank { previous?.spoiler.orEmpty() },
            )
            if (row.id == state.value.busy && row.isHiddenIn(FilterContext.THREAD)) state.value.guard?.cancel()
        }
        state.value = state.value.copy(restrictions = restrictions)
    }

    private val blockedAccounts = mutableSetOf<String>()

    internal fun blocked(row: Status) = row.account.id in blockedAccounts || row.reblog?.account?.id in blockedAccounts

    fun unblock(accountId: String) {
        blockedAccounts -= accountId
    }

    fun block(accountId: String) {
        blockedAccounts += accountId
        originals.values.toList().forEach { state ->
            state.value.guard?.cancel()
            state.value = state.value.copy(safetyVersion = state.value.safetyVersion + 1)
        }
    }

    fun removed(id: String) {
        originals.toMap().forEach { (original, state) ->
            val op = state.value
            if (original == id || op.busy == id) op.guard?.cancel()
            state.value = op.copy(
                lostOwnership = op.lostOwnership || original == id,
                revoked = op.revoked + id,
                failures = op.failures - id,
            )
        }
    }

    fun close() = generation.cancel()
    fun current(): Boolean {
        if (generation.isActive && !matches()) close()
        return generation.isActive
    }

    internal fun operations(id: String) = originals.getOrPut(id) { MutableValue(Operations()) }

    internal fun request(id: String): CoroutineContext {
        check(current())
        return if (host != null && token != null) PostRequest(id, host, token, ::current) else EmptyCoroutineContext
    }

    internal fun submit(
        manager: QuotesManager,
        row: Status,
        retry: Failure?,
        dispatchers: TackleDispatchers,
        active: () -> Boolean,
        updated: (Status) -> Unit,
        error: (Throwable) -> Unit,
    ) {
        val state = operations(manager.statusId)
        val before = state.value
        val id = row.id
        if (!current() || before.lostOwnership || before.busy != null) return
        if (id in before.revoked || before.failures[id] !== retry) return
        if (blocked(row)) return
        val guard = Job()
        state.value = before.copy(busy = id, failures = before.failures - id, guard = guard)
        CoroutineScope(dispatchers.main + generation).launch(start = CoroutineStart.UNDISPATCHED) {
            val outcome = withContext(dispatchers.io.minusKey(Job)) {
                manager.revoke(row, retry?.uncertain == true, { active() && guard.isActive }) { latest ->
                    withContext(dispatchers.main) { observe(manager.statusId, listOf(latest)) }
                }
            }
            if (!current()) return@launch
            val result = outcome.post
            val latest = state.value
            val failure = outcome.failure?.takeUnless { id in latest.revoked || latest.lostOwnership }
            state.value = latest.copy(
                busy = null,
                guard = null,
                blocked = if (outcome.invalidTarget) before.blocked + id else before.blocked,
                lostOwnership = latest.lostOwnership || outcome.lostOwnership,
                revoked = if (result == null) latest.revoked else latest.revoked + id,
                failures = if (failure == null) latest.failures else latest.failures + (id to failure),
            )
            if (result != null) {
                updated(result)
                outcome.original?.let(updated)
            }
            outcome.error?.let(error)
        }
    }
}
