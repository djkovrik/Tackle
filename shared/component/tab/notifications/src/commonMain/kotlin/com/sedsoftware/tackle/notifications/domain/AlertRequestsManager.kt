package com.sedsoftware.tackle.notifications.domain

import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.domain.StatusSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal class AlertRequestsManager(
    private val api: AlertsApi,
    private val boundary: StatusSession? = null,
    private val session: () -> String,
) {
    val request = boundary?.requestContext("alert_requests") ?: kotlin.coroutines.EmptyCoroutineContext
    private val owner by lazy(session)

    fun isCurrent(): Boolean = boundary?.isCurrent() != false && owner == session()

    data class Preview(val request: AlertRequest, val suppressed: Boolean)
    data class Page(val items: List<Preview>, val nextMaxId: String?, val consumed: Set<String>)

    // Re-read the loaded window atomically so a selection on later pages survives a refresh.
    suspend fun load(cursor: String?, depth: Int, required: Set<String> = emptySet()): Result<Page> = runCatching {
        val items = mutableListOf<Preview>()
        val consumed = mutableSetOf<String>()
        var next = cursor
        val missing = required.toMutableSet()
        do {
            check(isCurrent())
            next?.let { consumed.add(it) }
            val page = api.alertRequests(next)
            items.addAll(page.items.map { it.safePreview() })
            page.items.forEach { missing.remove(it.id) }
            next = page.nextMaxId?.takeUnless { it.isBlank() || it in consumed }
            // A broken cursor cannot prove that a selected or unacknowledged request vanished.
            check(next != null || page.nextMaxId == null || missing.isEmpty())
        } while (next != null && (consumed.size + 1 < depth || missing.isNotEmpty()))
        Page(items, next, consumed)
    }

    suspend fun details(id: String): Result<Preview> = runCatching {
        check(isCurrent())
        api.alertRequest(id).also { check(it.id == id) }.safePreview()
    }

    suspend fun policy(change: AlertPolicy?): Result<AlertPolicy> = runCatching {
        check(isCurrent())
        if (change == null) api.alertPolicy() else api.updateAlertPolicy(change)
    }

    suspend fun respond(ids: List<String>, batch: Boolean, accept: Boolean): Result<Unit> = runCatching {
        check(isCurrent())
        if (batch) api.respondToAlertRequests(ids, accept) else api.respondToAlertRequest(ids.single(), accept)
    }

    // The decision has already succeeded. A timeout or failed probe only postpones the feed refresh.
    suspend fun awaitMerge(): Boolean = withTimeoutOrNull(MERGE_TIMEOUT_MS) {
        repeat(MERGE_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(MERGE_INTERVAL_MS)
            if (!isCurrent()) return@withTimeoutOrNull false
            val ready = runCatching { api.alertRequestsMerged() }.getOrNull() ?: return@withTimeoutOrNull false
            if (ready) return@withTimeoutOrNull true
        }
        false
    } == true

    private fun AlertRequest.safePreview(): Preview {
        val suppressed = !lastStatus?.activeFilters(FilterContext.NOTIFICATIONS).isNullOrEmpty()
        return Preview(if (suppressed) copy(lastStatus = null) else this, suppressed)
    }

    private companion object {
        const val MERGE_ATTEMPTS = 10
        const val MERGE_INTERVAL_MS = 500L
        const val MERGE_TIMEOUT_MS = 6_000L
    }
}
