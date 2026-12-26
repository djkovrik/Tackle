package com.sedsoftware.tackle.inbox.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.inbox.domain.InboxManager
import com.sedsoftware.tackle.inbox.store.InboxStore.Intent
import com.sedsoftware.tackle.inbox.store.InboxStore.Label
import com.sedsoftware.tackle.inbox.store.InboxStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal class InboxStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: InboxManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
) {
    private val previews = InboxPreviews()

    @StoreCreate
    fun create(autoInit: Boolean = true): InboxStore =
        object : InboxStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "InboxStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) { dispatch(Action.Load(null)) },
            executorFactory = coroutineExecutorFactory(mainContext) {
                var pageJob: Job? = null
                var mutationJob: Job? = null
                val deleted = mutableSetOf<String>()
                val consumed = mutableSetOf<String>()
                val removed = mutableSetOf<String>()
                val changed = mutableMapOf<String, Status?>()
                var refreshPending = false

                onIntent<Intent.Expire> {
                    previews.clear()
                    pageJob?.cancel()
                    mutationJob?.cancel()
                    dispatch(Msg.Expired)
                }
                onIntent<Intent.BlocksChanged> { dispatch(Msg.BlocksChanged) }
                onIntent<Intent.Refresh> {
                    if (it.clear) {
                        previews.clear()
                        dispatch(Msg.Clear)
                    }
                    if (state().busyId != null) {
                        refreshPending = true
                    } else {
                        forward(Action.Load(null))
                    }
                }
                onIntent<Intent.LoadMore> {
                    if (state().idle && !state().failed) {
                        state().nextMaxId?.let { forward(Action.Load(it)) }
                    }
                }
                onIntent<Intent.Retry> {
                    if (state().idle && state().failed) forward(Action.Load(state().nextMaxId))
                }
                onAction<Action.Load> { action ->
                    if (!isCurrentState(state())) return@onAction dispatch(Msg.Expired)
                    pageJob?.cancel()
                    changed.clear()
                    val cursor = action.cursor
                    if (cursor == null) {
                        consumed.clear()
                        removed.clear()
                    }
                    dispatch(Msg.Loading(cursor))
                    pageJob = launch {
                        val result = withContext(ioContext + manager.request) { manager.load(cursor) }
                        ensureActive()
                        if (!isCurrentState(state())) {
                            dispatch(Msg.Expired)
                            return@launch
                        }
                        unwrap(
                            result = result,
                            onSuccess = { page ->
                                cursor?.let(consumed::add)
                                val previous = state().conversations.associateBy { it.id }
                                // Overlap replaces the row in place. Preserve safety metadata even
                                // when the same conversation occurs twice inside one response.
                                val rows = linkedMapOf<String, Conversation>()
                                if (cursor != null) rows.putAll(previous)
                                page.conversations.forEach { previews.remember(it.lastStatus) }
                                for (row in page.conversations) {
                                    if (row.id in removed) continue
                                    val prior = rows[row.id] ?: previous[row.id]
                                    val incoming = row.applyChanges(changed, deleted)
                                    val overlap = cursor != null || row.id in rows
                                    rows[row.id] = previews.merge(prior, incoming, overlap)
                                }
                                val next = page.nextMaxId?.takeUnless { it.isBlank() || it in consumed }
                                dispatch(Msg.Loaded(ConversationPage(rows.values.filter(manager::visible), next)))
                            },
                            onError = {
                                dispatch(Msg.Failed)
                                publish(Label(it))
                            },
                        )
                    }
                }

                onIntent<Intent.StatusChanged> {
                    if (it.status == null) deleted.add(it.id)
                    if (it.status != null && it.id in deleted) return@onIntent
                    if (!state().idle) changed[it.id] = it.status
                    dispatch(Msg.StatusChanged(it.id, it.status))
                }
                onIntent<Intent.Read> { intent ->
                    if (state().idle) {
                        val row = state().conversations.firstOrNull { it.id == intent.id && it.unread } ?: return@onIntent
                        forward(Action.Mutation(intent.id, remove = false, postId = row.lastStatus?.id))
                    }
                }
                onIntent<Intent.Remove> { intent ->
                    if (state().idle && state().conversations.any { it.id == intent.id }) {
                        dispatch(Msg.Confirmation(intent.id))
                    }
                }
                onIntent<Intent.Dismiss> { dispatch(Msg.Confirmation(null)) }
                onIntent<Intent.Confirm> {
                    state().removingId?.let { forward(Action.Mutation(it, remove = true)) }
                }
                onAction<Action.Mutation> { action ->
                    if (!isCurrentState(state())) return@onAction dispatch(Msg.Expired)
                    changed.clear()
                    dispatch(Msg.Started(action.id))
                    mutationJob = launch {
                        val result = withContext(ioContext + manager.request) { mutate(action) }
                        ensureActive()
                        if (!isCurrentState(state())) {
                            dispatch(Msg.Expired)
                            return@launch
                        }
                        unwrap(
                            result = result,
                            onSuccess = { outcome ->
                                when (outcome) {
                                    is Msg.Read -> {
                                        previews.remember(outcome.row.lastStatus)
                                        dispatch(Msg.Read(outcome.row.applyChanges(changed, deleted)))
                                    }
                                    is Msg.Removed -> {
                                        removed.add(outcome.id)
                                        dispatch(outcome)
                                    }
                                }
                            },
                            onError = {
                                dispatch(Msg.Unchanged)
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
            reducer = { msg ->
                when (msg) {
                    Msg.Clear -> State(busyId = busyId)
                    Msg.Expired -> State(loading = false, available = false)
                    Msg.BlocksChanged -> copy(conversations = conversations.filter(manager::visible), removingId = null)
                    is Msg.Loading -> copy(loading = true, failed = false, nextMaxId = msg.cursor, removingId = null)
                    is Msg.Loaded -> copy(
                        loading = false,
                        conversations = msg.page.conversations,
                        nextMaxId = msg.page.nextMaxId,
                    )
                    Msg.Failed -> copy(loading = false, failed = true)
                    is Msg.Confirmation -> copy(removingId = msg.id)
                    is Msg.Started -> copy(busyId = msg.id, removingId = null)
                    Msg.Unchanged -> copy(busyId = null)
                    is Msg.Read -> copy(
                        busyId = null,
                        conversations = conversations.map {
                            if (it.id == msg.row.id) previews.merge(it, msg.row, overlap = true) else it
                        }.filter(manager::visible),
                    )
                    is Msg.Removed -> copy(busyId = null, conversations = conversations.filterNot { it.id == msg.id })
                    is Msg.StatusChanged -> copy(
                        conversations = conversations.map {
                            when {
                                it.lastStatus?.id == msg.id -> previews.merge(it, it.copy(lastStatus = msg.status), overlap = true)
                                msg.status == null && it.lastStatus?.reblog?.id == msg.id -> it.copy(lastStatus = null)
                                else -> it
                            }
                        }.filter(manager::visible),
                    )
                }
            },
        ) {
            override fun isCurrent(): Boolean = isCurrentState(state)
        }

    private fun isCurrentState(state: State): Boolean = state.available && manager.isCurrent()

    private suspend fun mutate(action: Action.Mutation): Result<Msg.Outcome> =
        if (action.remove) manager.remove(action.id).map { Msg.Removed(action.id) }
        else manager.read(action.id, action.postId).map { Msg.Read(it) }

    private fun Conversation.applyChanges(changed: Map<String, Status?>, deleted: Set<String>): Conversation {
        val id = lastStatus?.id ?: return this
        if (generateSequence(lastStatus) { it.reblog }.any { it.id in deleted }) return copy(lastStatus = null)
        return if (id in changed) copy(lastStatus = changed[id]) else this
    }

    private sealed interface Action {
        data class Load(val cursor: String?) : Action
        data class Mutation(val id: String, val remove: Boolean, val postId: String? = null) : Action
    }

    private sealed interface Msg {
        data object Expired : Msg
        data object BlocksChanged : Msg
        data object Clear : Msg
        data class Loading(val cursor: String?) : Msg
        data class Loaded(val page: ConversationPage) : Msg
        data object Failed : Msg
        data class Confirmation(val id: String?) : Msg
        data class Started(val id: String) : Msg
        data object Unchanged : Msg
        sealed interface Outcome : Msg
        data class Read(val row: Conversation) : Outcome
        data class Removed(val id: String) : Outcome
        data class StatusChanged(val id: String, val status: Status?) : Msg
    }
}
