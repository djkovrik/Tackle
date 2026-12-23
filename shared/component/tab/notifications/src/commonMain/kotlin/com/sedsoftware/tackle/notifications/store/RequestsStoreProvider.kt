package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.domain.RequestsManager
import com.sedsoftware.tackle.notifications.domain.RequestsManager.Page
import com.sedsoftware.tackle.notifications.store.RequestsStore.Decision
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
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
        object : RequestsStore, Store<Intent, State, Throwable> by storeFactory.create<Intent, Intent.Load, Msg, State, Throwable>(
            name = "RequestsStore",
            initialState = State(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                var decisionJob: Job? = null
                onIntent<Intent.AccountBlocked> { intent ->
                    if (state().model.busyId == intent.id) decisionJob?.cancel()
                    dispatch(Msg.Blocked(intent.id))
                }
                onIntent<Intent.Load> { load ->
                    val current = state()
                    if (!current.busy && (!load.append || current.nextMaxId != null)) forward(load)
                }
                onIntent<Intent.Retry> {
                    if (!state().busy) state().failedLoad?.let { forward(it) }
                }
                onAction<Intent.Load> { load ->
                    val cursor = if (load.append) state().nextMaxId else null
                    dispatch(Msg.Loading(load))
                    launch {
                        val result = withContext(dispatchers.io + manager.request) { manager.load(load.notifications, cursor) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Loaded(it, cursor)) },
                            onError = {
                                dispatch(Msg.Failed(load))
                                publish(it)
                            },
                        )
                    }
                }
                onIntent<Intent.Respond> { intent ->
                    if (!state().busy && state().actionable(intent.id)) {
                        dispatch(Msg.Responding(intent.id))
                        decisionJob = launch {
                            val result = withContext(dispatchers.io + manager.request) { manager.respond(intent.id, intent.accept) }
                            ensureActive()
                            if (!manager.isCurrent()) return@launch
                            unwrap(
                                result = result,
                                onSuccess = { dispatch(Msg.Handled(intent)) },
                                onError = {
                                    if (it is RemoteServerException && it.code == NOT_FOUND) {
                                        dispatch(Msg.Expired(intent.id))
                                    } else {
                                        dispatch(Msg.Responding(null))
                                    }
                                    publish(it)
                                },
                            )
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.Blocked -> copy(
                        model = model.copy(
                            busyId = model.busyId?.takeUnless { it == msg.id },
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
                    is Msg.Responding -> copy(model = model.copy(busyId = msg.id))
                    is Msg.Expired -> copy(model = model.copy(busyId = null, inactive = model.inactive + msg.id))
                    is Msg.Handled -> {
                        val (id, accepted) = msg.intent
                        val account = model.items.first { it.id == id }
                        copy(
                            model = model.copy(busyId = null, outcomes = model.outcomes + (id to accepted)),
                            handled = handled + (id to Decision(account, accepted)),
                        )
                    }
                }
            },
        ) {}

    private companion object {
        const val NOT_FOUND = 404
    }

    private sealed interface Msg {
        data class Expired(val id: String) : Msg
        data class Blocked(val id: String) : Msg
        data class Loading(val load: Intent.Load) : Msg
        data class Loaded(val page: Page, val cursor: String?) : Msg
        data class Failed(val load: Intent.Load) : Msg
        data class Responding(val id: String?) : Msg
        data class Handled(val intent: Intent.Respond) : Msg
    }
}

// Keep local decisions visible across sources, but let a new request from the same account supersede them.
private fun State.loaded(page: Page, cursor: String?): State {
    val base = if (cursor == null) Model(notifications = model.notifications) else model
    val incoming = page.accounts.items
    val ids = incoming.map { it.id }.toSet()
    // A page already in flight at block time can still include the invalidated request.
    val blocked = ids.intersect(blockedSinceRefresh)
    val pending = ids - page.accepted - page.inactive - page.unverified - blocked
    val history = handled - pending
    // Mastodon deletes the corresponding notification after a decision, even if made in the pending list.
    val seen = if (base.notifications) notified + ids else notified
    val visible = history.filterKeys { !base.notifications || it in seen }
    val rows = (base.items + incoming + visible.values.map { it.account }).distinctBy { it.id }
    val outcomes = (base.outcomes - ids) + visible.mapValues { it.value.accepted } + (page.accepted - blocked).associateWith { true }
    val next = page.accounts.nextMaxId?.takeUnless { it == cursor }
    return copy(
        model = base.copy(
            items = rows,
            outcomes = outcomes,
            loading = false,
            hasMore = next != null,
            inactive = (base.inactive - ids) + page.inactive + blocked - outcomes.keys,
            unverified = (base.unverified - ids) + page.unverified - blocked - outcomes.keys,
        ),
        nextMaxId = next,
        handled = history,
        notified = seen,
    )
}
