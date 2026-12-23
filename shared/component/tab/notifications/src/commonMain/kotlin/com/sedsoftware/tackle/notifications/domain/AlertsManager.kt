package com.sedsoftware.tackle.notifications.domain

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.domain.StatusSessionOwner
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.main.model.withoutDeletedStatuses
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.EmptyCoroutineContext

internal class AlertsManager(
    private val api: AlertsApi,
    private val statusApi: StatusComponentGateways.Api,
) {
    private val session = (statusApi as? StatusSessionOwner)?.statusSession
    val request = session?.requestContext("notifications") ?: EmptyCoroutineContext

    fun isCurrent(): Boolean = session?.isCurrent() != false

    private val markerLock = Mutex()
    private var confirmed: String? = null

    data class Page(
        val alerts: AlertPage,
        val restoreKey: String? = null,
        val restoreError: Throwable? = null,
        val consumed: Set<String> = emptySet(),
    )

    suspend fun load(type: String?, cursor: String?, grouped: Boolean): Result<Page> = runCatching {
        val first = api.alerts(type, cursor, grouped).visible()
        if (type != null || cursor != null) Page(first)
        else runCatching { restore(first) }.getOrElse { Page(first, restoreError = it) }
    }

    private suspend fun restore(first: AlertPage): Page {
        val id = markerLock.withLock { readMarker() } ?: return Page(first)
        if (id == "0") return Page(first)
        // Adjacent pages may repeat a group with an older ID. Only its first occurrence is rendered.
        val keys = mutableSetOf<String>()
        val rows = first.items.filterTo(mutableListOf()) { keys.add(it.key) }
        val visited = mutableSetOf<String>()
        var cursor = first.nextMaxId
        fun reached(item: Alert): Boolean = !item.notificationId.newerThan(id)
        while (cursor != null && rows.none(::reached) && visited.size < MAX_PAGES) {
            if (!visited.add(cursor)) break
            currentCoroutineContext().ensureActive()
            check(isCurrent())
            val older = api.alerts(null, cursor, first.grouped).visible()
            older.items.filterTo(rows) { keys.add(it.key) }
            cursor = older.nextMaxId
        }
        val target = rows.firstOrNull(::reached) ?: rows.lastOrNull()
        return Page(AlertPage(rows, cursor, first.grouped), target?.key, consumed = visited)
    }

    private suspend fun readMarker(): String? {
        check(isCurrent())
        val latest = statusApi.getMarker(MarkerTimeline.NOTIFICATIONS)?.lastReadId
        if (latest != null && latest.newerThan(confirmed)) confirmed = latest
        return confirmed
    }

    suspend fun savePosition(id: String): Result<Boolean> = runCatching {
        markerLock.withLock {
            if (!id.newerThan(confirmed)) return@withLock false
            repeat(SAVE_ATTEMPTS) { attempt ->
                currentCoroutineContext().ensureActive()
                if (!id.newerThan(readMarker())) return@withLock true
                try {
                    currentCoroutineContext().ensureActive()
                    check(isCurrent())
                    confirmed = statusApi.saveMarker(MarkerTimeline.NOTIFICATIONS, id).lastReadId
                    return@withLock true
                } catch (error: TackleException.RemoteServerException) {
                    if (error.code != CONFLICT || attempt == SAVE_ATTEMPTS - 1) throw error
                }
            }
            false
        }
    }

    suspend fun unread(grouped: Boolean): Result<Int?> = runCatching { api.unreadAlerts(grouped) }

    suspend fun details(row: Alert): Result<Alert> = runCatching {
        val detail = api.alert(row.key, row.grouped)
        val original = row.status
        val updated = detail.status
        if (original == null || updated == null || original.id != updated.id) detail
        else detail.copy(status = original.reconcile(updated))
    }

    suspend fun accounts(key: String, cursor: String?): Result<AccountPage> =
        runCatching { api.alertAccounts(key, cursor) }

    suspend fun dismiss(row: Alert?): Result<Unit> = runCatching {
        if (row == null) api.clearAlerts() else api.dismissAlert(row.key, row.grouped)
    }

    private fun AlertPage.visible(): AlertPage = copy(items = items.filterNot { it.hidden })

    private companion object {
        const val CONFLICT = 409
        const val SAVE_ATTEMPTS = 2
        const val MAX_PAGES = 20
    }
}

internal val Alert.hidden: Boolean
    get() = status?.isHiddenIn(FilterContext.NOTIFICATIONS) == true

internal fun Alert.applyChange(id: String, updated: Status?): Alert? {
    val previous = status ?: return this
    val changed = when {
        previous.id == id || previous.reblog?.id == id -> updated?.let { previous.reconcile(it) }
        (previous.reblog ?: previous).quote == null -> return this
        updated == null -> listOf(previous).withoutDeletedStatuses(setOf(id)).singleOrNull()
        else -> listOf(previous).withUpdatedStatus(updated).single()
    }
    return changed?.let { copy(status = it) }?.takeUnless { it.hidden }
}

// Details and status actions can omit filter matches on either the boost or its original.
private fun Status.reconcile(updated: Status): Status {
    val result = listOf(this).withUpdatedStatus(updated).single()
    val previous = reblog
    val nested = result.reblog
    return if (previous != null && nested != null && previous.id == nested.id) {
        result.copy(reblog = previous.reconcile(nested))
    } else result
}

// Notification IDs can exceed both Long and the exact integer range of a Double.
internal fun String.newerThan(other: String?): Boolean {
    val left = trimStart('0')
    val right = other?.trimStart('0').orEmpty()
    return left.length > right.length || (left.length == right.length && left > right)
}
