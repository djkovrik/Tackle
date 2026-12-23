package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Confirmation
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.domain.RequestsManager
import com.sedsoftware.tackle.notifications.domain.RequestsManager.Page
import com.sedsoftware.tackle.notifications.domain.RequestsManager.Status
import com.sedsoftware.tackle.notifications.store.RequestsStore.Decision
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.RequestsStore.Label
import com.sedsoftware.tackle.notifications.store.RequestsStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class RequestsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: RequestsManager,
    private val dispatchers: TackleDispatchers,
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): RequestsStore =
        object : RequestsStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "RequestsStore",
            initialState = State(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                var pageJob: Job? = null
                var decisionJob: Job? = null
                var visit = 0L
                onIntent<Intent.Expire> {
                    visit++
                    pageJob?.cancel()
                    decisionJob?.cancel()
                    dispatch(Msg.Expired)
                }
                onIntent<Intent.Leave> {
                    visit++
                    pageJob?.cancel()
                    // Keep a pending POST serialized until it settles. A read can be canceled immediately.
                    if (state().model.uncertainId != null) decisionJob?.cancel()
                    dispatch(Msg.Leave)
                }
                onIntent<Intent.AccountBlocked> { intent ->
                    if (state().model.busyId == intent.id) decisionJob?.cancel()
                    dispatch(Msg.Blocked(intent.id))
                }
                onIntent<Intent.Load> { load ->
                    val current = state()
                    val validPage = !load.append || (current.nextMaxId != null && current.model.notifications == load.notifications)
                    if (!current.busy && current.model.uncertainId == null && validPage) forward(Action.Load(load))
                }
                onIntent<Intent.Retry> {
                    val current = state()
                    if (current.busy) return@onIntent
                    val id = current.model.uncertainId
                    if (id != null) forward(Action.Resolve(id)) else current.failedLoad?.let { forward(Action.Load(it)) }
                }
                onAction<Action.Load> { action ->
                    if (!manager.isCurrent()) return@onAction
                    val load = action.load
                    val cursor = if (load.append) state().nextMaxId else null
                    dispatch(Msg.Loading(load))
                    pageJob = launch {
                        val result = withContext(dispatchers.io + manager.request) { manager.load(load.notifications, cursor) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Loaded(it, cursor)) },
                            onError = {
                                dispatch(Msg.Failed(load))
                                publish(Label.Error(it, state().model.revision))
                            },
                        )
                    }
                }
                onIntent<Intent.Respond> { intent ->
                    if (!manager.isCurrent() || state().busy || !state().actionable(intent.id)) return@onIntent
                    if (intent.accept) forward(Action.Resolve(intent.id, true)) else dispatch(Msg.Prompt(Confirmation(intent.id)))
                }
                onIntent<Intent.Cancel> {
                    if (state().model.confirmation === it.prompt) dispatch(Msg.Prompt(null))
                }
                onIntent<Intent.Confirm> {
                    if (state().model.confirmation === it.prompt && state().actionable(it.prompt.id)) {
                        forward(Action.Resolve(it.prompt.id, false))
                    }
                }
                onAction<Action.Resolve> { action ->
                    if (!manager.isCurrent()) return@onAction
                    val (id, accept) = action
                    val origin = visit
                    dispatch(Msg.Responding(id))
                    decisionJob = launch {
                        val result = withContext(dispatchers.io + manager.request) {
                            if (accept == null) manager.reconcile(id) else manager.respond(id, accept)
                        }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        if (origin != visit) {
                            dispatch(Msg.Uncertain(id))
                            return@launch
                        }
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Resolved(id, it)) },
                            onError = {
                                dispatch(Msg.Uncertain(id))
                                publish(Label.Error(it, state().model.revision))
                            },
                        )
                    }
                }
            },
            reducer = { msg ->
                val next = reduce(msg)
                next.copy(model = next.model.copy(revision = model.revision + 1))
            },
        ) {
            override fun isCurrent(): Boolean = manager.isCurrent()
        }

    private sealed interface Action {
        data class Load(val load: Intent.Load) : Action
        data class Resolve(val id: String, val accept: Boolean? = null) : Action
    }

    private sealed interface Msg {
        data object Expired : Msg
        data object Leave : Msg
        data class Prompt(val prompt: Confirmation?) : Msg
        data class Blocked(val id: String) : Msg
        data class Loading(val load: Intent.Load) : Msg
        data class Loaded(val page: Page, val cursor: String?) : Msg
        data class Failed(val load: Intent.Load) : Msg
        data class Responding(val id: String) : Msg
        data class Uncertain(val id: String) : Msg
        data class Resolved(val id: String, val status: Status) : Msg
    }

    private fun State.reduce(msg: Msg): State = when (msg) {
        Msg.Expired -> State()
        Msg.Leave -> copy(
            model = model.copy(loading = false, confirmation = null, busyId = model.busyId?.takeIf { model.uncertainId == null }),
        )
        is Msg.Prompt -> copy(model = model.copy(confirmation = msg.prompt))
        is Msg.Blocked -> copy(
            model = model.copy(
                busyId = model.busyId?.takeUnless { it == msg.id },
                uncertainId = model.uncertainId?.takeUnless { it == msg.id },
                failedId = model.failedId?.takeUnless { it == msg.id },
                confirmation = model.confirmation?.takeUnless { it.id == msg.id },
                inactive = if (model.items.any { it.id == msg.id }) model.inactive + msg.id else model.inactive,
                unverified = model.unverified - msg.id,
            ),
            blockedSinceRefresh = blockedSinceRefresh + msg.id,
        )
        is Msg.Loading -> {
            val sameSource = model.notifications == msg.load.notifications
            val base = if (sameSource) this else State(
                model = Model(notifications = msg.load.notifications),
                handled = handled,
                notified = notified,
            )
            base.copy(
                model = base.model.copy(loading = true, failed = false),
                failedLoad = null,
                blockedSinceRefresh = if (msg.load.append) blockedSinceRefresh else emptySet(),
            )
        }
        is Msg.Loaded -> loaded(msg.page, msg.cursor)
        is Msg.Failed -> copy(model = model.copy(loading = false, failed = true), failedLoad = msg.load)
        is Msg.Responding -> copy(model = model.copy(busyId = msg.id, confirmation = null, failedId = null))
        is Msg.Uncertain -> copy(model = model.copy(busyId = null, uncertainId = msg.id))
        is Msg.Resolved -> resolved(msg.id, msg.status)
    }
}

private fun State.resolved(id: String, status: Status): State {
    val ready = model.copy(busyId = null, uncertainId = null)
    return when (status) {
        Status.PENDING -> copy(model = ready.copy(failedId = id))
        Status.INACTIVE -> copy(model = ready.copy(inactive = model.inactive + id))
        Status.ACCEPTED, Status.REJECTED -> {
            val accepted = status == Status.ACCEPTED
            val account = model.items.first { it.id == id }
            copy(
                model = ready.copy(outcomes = model.outcomes + (id to accepted)),
                settled = settled + id,
                handled = handled + (id to Decision(account, accepted)),
            )
        }
    }
}

// Keep local decisions visible across sources, but let a new request from the same account supersede them.
private fun State.loaded(page: Page, cursor: String?): State {
    val base = if (cursor == null) Model(notifications = model.notifications) else model
    val incoming = page.accounts.items
    val ids = incoming.map { it.id }.toSet()
    // A page already in flight at block time can still include the invalidated request.
    val blocked = ids.intersect(blockedSinceRefresh)
    // An overlapping page must not re-enable a decision already settled in this window.
    val currentWindow = if (cursor == null) emptySet() else settled
    val pending = ids - page.accepted - page.inactive - page.unverified - blocked - currentWindow - base.inactive
    val history = handled - pending
    // Mastodon deletes the corresponding notification after a decision, even if made in the pending list.
    val seen = if (base.notifications) notified + ids else notified
    val visible = history.filterKeys { !base.notifications || it in seen }
    val rows = (base.items + incoming + visible.values.map { it.account }).distinctBy { it.id }
    val outcomes = (base.outcomes - pending) + visible.mapValues { it.value.accepted } + (page.accepted - blocked).associateWith { true }
    val next = page.accounts.nextMaxId?.takeUnless { it.isBlank() || it == cursor }
    return copy(
        model = base.copy(
            items = rows,
            outcomes = outcomes,
            loading = false,
            hasMore = next != null,
            inactive = base.inactive + page.inactive + blocked - outcomes.keys,
            unverified = (base.unverified - ids) + page.unverified - blocked - outcomes.keys,
        ),
        nextMaxId = next,
        settled = currentWindow + page.accepted,
        handled = history,
        notified = seen,
    )
}
