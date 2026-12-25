package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.notifications.domain.AlertsManager
import com.sedsoftware.tackle.notifications.domain.applyChange
import com.sedsoftware.tackle.notifications.domain.hidden
import com.sedsoftware.tackle.notifications.domain.newerThan
import com.sedsoftware.tackle.notifications.store.AlertsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertsStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import com.sedsoftware.tackle.notifications.AlertsComponent.ParticipantPage
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class AlertsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: AlertsManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {
    private val requestContext = ioContext + manager.request

    @StoreCreate
    fun create(autoInit: Boolean = true): AlertsStore =
        object : AlertsStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "AlertsStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) { dispatch(Action.Load(null)) },
            executorFactory = coroutineExecutorFactory(mainContext) {
                var readJob: Job? = null
                var unreadJob: Job? = null
                val saving = mutableSetOf<String>()
                var mutating = false
                var refreshPending = false
                val visited = mutableSetOf<String>()
                val removed = mutableSetOf<String>()
                val accountsVisited = mutableSetOf<String>()
                val edits = mutableListOf<Intent.StatusChanged>()

                onIntent<Intent.Refresh> {
                    if (it.clear) dispatch(Msg.Reset(state().type))
                    if (mutating) refreshPending = true else forward(Action.Load(null))
                }
                onIntent<Intent.Filter> {
                    if (!mutating && state().type != it.type) {
                        dispatch(Msg.Reset(it.type))
                        forward(Action.Load(null))
                    }
                }
                onIntent<Intent.LoadMore> {
                    if (!state().loading && !state().failed) state().nextMaxId?.let { forward(Action.Load(it)) }
                }
                onIntent<Intent.Retry> {
                    val current = state()
                    if (!current.loading && current.type == null) current.failedPosition?.let { forward(Action.Save(it)) }
                    if (!current.loading && (current.failed || current.restoreFailed)) {
                        forward(Action.Load(if (current.restoreFailed) null else current.nextMaxId))
                    }
                }
                onIntent<Intent.StatusChanged> {
                    if (state().loading) edits.add(it)
                    dispatch(Msg.Change(it))
                }
                onAction<Action.Load> { action ->
                    readJob?.cancel()
                    edits.clear()
                    val cursor = action.cursor
                    if (cursor == null) {
                        visited.clear()
                        removed.clear()
                    }
                    val current = state()
                    dispatch(Msg.Loading(cursor))
                    readJob = launch {
                        val result = withContext(requestContext) { manager.load(current.type, cursor, current.grouped) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result,
                            onSuccess = { page ->
                                visited.addAll(page.consumed)
                                cursor?.let(visited::add)
                                val rows = page.alerts.items.filterNot { it.key in removed }.mapNotNull { it.changed(edits) }
                                val next = page.alerts.nextMaxId?.takeUnless { it.isBlank() || it in visited }
                                dispatch(Msg.Loaded(page, rows, next))
                                page.restoreError?.let { publish(Label(it)) }
                                if (cursor == null) forward(Action.Unread)
                            },
                            onError = {
                                dispatch(Msg.Failed)
                                publish(Label(it))
                            },
                        )
                    }
                }
                onAction<Action.Unread> {
                    unreadJob?.cancel()
                    val grouped = state().grouped
                    unreadJob = launch {
                        val result = withContext(requestContext) { manager.unread(grouped) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        dispatch(Msg.Unread(result.getOrNull()))
                        result.exceptionOrNull()?.let { publish(Label(it)) }
                    }
                }

                onIntent<Intent.Restored> { dispatch(Msg.Restored) }
                onIntent<Intent.PositionChanged> { intent ->
                    if (state().canSave) state().items.firstOrNull { it.key == intent.key }?.let { forward(Action.Save(it.notificationId)) }
                }
                onIntent<Intent.MarkRead> {
                    state().markTarget?.let { forward(Action.Save(it)) }
                }
                onAction<Action.Save> { action ->
                    if (!action.id.isMarkerId() || !saving.add(action.id)) return@onAction
                    launch {
                        val result = withContext(requestContext) { manager.savePosition(action.id) }
                        saving.remove(action.id)
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result,
                            onSuccess = { changed ->
                                dispatch(Msg.Saved(action.id))
                                if (changed) forward(Action.Unread)
                            },
                            onError = {
                                dispatch(Msg.SaveFailed(action.id))
                                publish(Label(it))
                            },
                        )
                    }
                }

                onIntent<Intent.Details> { intent ->
                    val row = state().items.firstOrNull { it.key == intent.key }
                    if (!state().loading && row != null) {
                        if (state().detailsKey == row.key) dispatch(Msg.Collapse) else forward(Action.Details(row))
                    }
                }
                onAction<Action.Details> { action ->
                    edits.clear()
                    accountsVisited.clear()
                    dispatch(Msg.Busy)
                    readJob = launch {
                        val result = withContext(requestContext) { manager.details(action.row) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result,
                            onSuccess = { detail ->
                                val row = detail.changed(edits)?.takeUnless { it.hidden }
                                dispatch(Msg.Details(action.row.key, row))
                                if (row?.grouped == true && !row.hasSingleParticipant()) forward(Action.Accounts(row.key, null))
                            },
                            onError = {
                                dispatch(Msg.Idle)
                                publish(Label(it))
                            },
                        )
                    }
                }
                onIntent<Intent.MoreAccounts> {
                    val key = state().detailsKey
                    val cursor = state().participantPage?.cursor
                    if (!state().loading && key != null && cursor != null) forward(Action.Accounts(key, cursor))
                }
                onAction<Action.Accounts> { action ->
                    dispatch(Msg.Busy)
                    readJob = launch {
                        val result = withContext(requestContext) { manager.accounts(action.key, action.cursor) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result,
                            onSuccess = { page ->
                                action.cursor?.let(accountsVisited::add)
                                val next = page.nextMaxId?.takeUnless { it.isBlank() || it in accountsVisited }
                                dispatch(Msg.Accounts(page.copy(nextMaxId = next), action.cursor != null))
                            },
                            onError = {
                                dispatch(Msg.Idle)
                                publish(Label(it))
                            },
                        )
                    }
                }

                onIntent<Intent.Dismiss> { intent ->
                    if (!state().loading) state().items.firstOrNull { it.key == intent.key }?.let { forward(Action.Remove(it)) }
                }
                onIntent<Intent.Clear> {
                    if (!state().loading && !state().failed && state().items.isNotEmpty()) forward(Action.Remove(null))
                }
                onAction<Action.Remove> { action ->
                    mutating = true
                    dispatch(Msg.Busy)
                    launch {
                        val result = withContext(requestContext) { manager.dismiss(action.row) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        mutating = false
                        unwrap(
                            result,
                            onSuccess = {
                                action.row?.key?.let(removed::add)
                                dispatch(Msg.Removed(action.row?.key))
                                forward(Action.Unread)
                            },
                            onError = {
                                // A lost clear response may already have removed every type.
                                // Refresh before offering another confirmation, never replay the POST.
                                if (action.row == null) refreshPending = true else dispatch(Msg.Idle)
                                publish(Label(it))
                            },
                        )
                        if (refreshPending) {
                            refreshPending = false
                            forward(Action.Load(null))
                        }
                    }
                }
            },
            reducer = { msg -> reduce(msg) },
        ) {}

    // The accounts endpoint can return an empty page for a single event whose actor is already in the details.
    private fun Alert.hasSingleParticipant(): Boolean = count == 1 && !accounts.singleOrNull()?.id.isNullOrBlank()

    private fun Alert.changed(edits: List<Intent.StatusChanged>): Alert? {
        var row: Alert? = this
        for (edit in edits) row = row?.applyChange(edit.id, edit.status)
        return row
    }

    private fun State.loaded(msg: Msg.Loaded): State {
        val appending = nextMaxId != null
        val rows = (if (appending) items + msg.rows else msg.rows).distinctBy { it.key }
        val base = if (appending) this else collapse()
        return base.copy(
            loading = false,
            grouped = msg.page.alerts.grouped,
            nextMaxId = msg.next,
            restoreKey = if (appending) restoreKey else msg.page.restoreKey,
            restoreFailed = if (appending) restoreFailed else msg.page.restoreError != null,
        ).withRows(rows)
    }

    private fun State.reduce(msg: Msg): State = when (msg) {
        is Msg.Reset -> State(type = msg.type, grouped = grouped, unread = unread, failedPosition = failedPosition, loading = true)
        is Msg.Loading -> copy(loading = true, failed = false, nextMaxId = msg.cursor)
        is Msg.Loaded -> loaded(msg)
        Msg.Failed -> copy(loading = false, failed = true)
        Msg.Busy -> copy(loading = true)
        Msg.Idle -> copy(loading = false)
        is Msg.Unread -> copy(unread = msg.count)
        Msg.Restored -> copy(restoreKey = null)
        is Msg.Saved -> copy(failedPosition = failedPosition?.takeIf { it.newerThan(msg.id) })
        is Msg.SaveFailed -> if (msg.id.newerThan(failedPosition)) copy(failedPosition = msg.id) else this
        is Msg.Change -> withRows(items.mapNotNull { it.applyChange(msg.edit.id, msg.edit.status) })
        is Msg.Removed -> if (msg.key == null) State(type = type, grouped = grouped)
        else copy(loading = false).withRows(items.filterNot { it.key == msg.key })
        Msg.Collapse -> collapse()
        is Msg.Details -> copy(
            loading = false,
            detailsKey = msg.row?.key,
            participants = msg.row?.accounts.orEmpty(),
            participantPage = null,
        ).withRows(items.mapNotNull { if (it.key == msg.key) msg.row else it })
        is Msg.Accounts -> if (detailsKey == null) copy(loading = false) else copy(
            loading = false,
            participants = (if (msg.append) participants + msg.page.items else msg.page.items).distinctBy { it.id },
            participantPage = msg.page.nextMaxId?.let(::ParticipantPage),
        )
    }

    private fun State.collapse() = copy(detailsKey = null, participants = emptyList(), participantPage = null)

    private fun State.withRows(rows: List<Alert>): State {
        val base = if (detailsKey != null && rows.none { it.key == detailsKey }) collapse() else this
        return base.copy(items = rows, restoreKey = restoreKey?.takeIf { key -> rows.any { it.key == key } })
    }

    private sealed interface Action {
        data class Load(val cursor: String?) : Action
        data object Unread : Action
        data class Save(val id: String) : Action
        data class Details(val row: Alert) : Action
        data class Accounts(val key: String, val cursor: String?) : Action
        data class Remove(val row: Alert?) : Action
    }

    private sealed interface Msg {
        data class Reset(val type: String?) : Msg
        data class Loading(val cursor: String?) : Msg
        data class Loaded(val page: AlertsManager.Page, val rows: List<Alert>, val next: String?) : Msg
        data object Failed : Msg
        data object Busy : Msg
        data object Idle : Msg
        data class Unread(val count: Int?) : Msg
        data object Restored : Msg
        data class Saved(val id: String) : Msg
        data class SaveFailed(val id: String) : Msg
        data class Change(val edit: Intent.StatusChanged) : Msg
        data object Collapse : Msg
        data class Details(val key: String, val row: Alert?) : Msg
        data class Accounts(val page: AccountPage, val append: Boolean) : Msg
        data class Removed(val key: String?) : Msg
    }
}
