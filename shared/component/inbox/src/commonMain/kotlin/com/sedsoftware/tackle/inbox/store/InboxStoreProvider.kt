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
    @StoreCreate
    fun create(autoInit: Boolean = true): InboxStore =
        object : InboxStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "InboxStore",
            initialState = State(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) { dispatch(Action.Load(null)) },
            executorFactory = coroutineExecutorFactory(mainContext) {
                var pageJob: Job? = null
                val consumed = mutableSetOf<String>()
                val removed = mutableSetOf<String>()
                val changed = mutableMapOf<String, Status?>()
                var refreshPending = false

                onIntent<Intent.Refresh> {
                    if (it.clear) dispatch(Msg.Clear)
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
                    pageJob?.cancel()
                    changed.clear()
                    val cursor = action.cursor
                    if (cursor == null) {
                        consumed.clear()
                        removed.clear()
                    }
                    dispatch(Msg.Loading(cursor))
                    pageJob = launch {
                        val result = withContext(ioContext) { manager.load(cursor) }
                        ensureActive()
                        unwrap(
                            result = result,
                            onSuccess = { page ->
                                cursor?.let(consumed::add)
                                val previous = state().conversations.associateBy { it.id }
                                val rows = page.conversations.filterNot { it.id in removed }.map {
                                    it.applyChanges(changed).retainPreviewFilters(previous[it.id]?.lastStatus)
                                }
                                val next = page.nextMaxId?.takeUnless { it.isBlank() || it in consumed }
                                dispatch(Msg.Loaded(ConversationPage(rows, next)))
                            },
                            onError = {
                                dispatch(Msg.Failed)
                                publish(Label(it))
                            },
                        )
                    }
                }

                onIntent<Intent.StatusChanged> {
                    if (!state().idle) changed[it.id] = it.status
                    dispatch(Msg.StatusChanged(it.id, it.status))
                }
                onIntent<Intent.Read> { intent ->
                    if (state().idle && state().conversations.any { it.id == intent.id && it.unread }) {
                        forward(Action.Mutation(intent.id, remove = false))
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
                    changed.clear()
                    dispatch(Msg.Started(action.id))
                    launch {
                        val result = withContext(ioContext) { mutate(action) }
                        ensureActive()
                        unwrap(
                            result = result,
                            onSuccess = { outcome ->
                                when (outcome) {
                                    is Msg.Read -> dispatch(Msg.Read(outcome.row.applyChanges(changed)))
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
                    is Msg.Loading -> copy(loading = true, failed = false, nextMaxId = msg.cursor, removingId = null)
                    is Msg.Loaded -> copy(
                        loading = false,
                        conversations = (if (nextMaxId == null) msg.page.conversations else conversations + msg.page.conversations)
                            .distinctBy { it.id },
                        nextMaxId = msg.page.nextMaxId,
                    )
                    Msg.Failed -> copy(loading = false, failed = true)
                    is Msg.Confirmation -> copy(removingId = msg.id)
                    is Msg.Started -> copy(busyId = msg.id, removingId = null)
                    Msg.Unchanged -> copy(busyId = null)
                    is Msg.Read -> copy(
                        busyId = null,
                        conversations = conversations.map { if (it.id == msg.row.id) msg.row.retainPreviewFilters(it.lastStatus) else it },
                    )
                    is Msg.Removed -> copy(busyId = null, conversations = conversations.filterNot { it.id == msg.id })
                    is Msg.StatusChanged -> copy(
                        conversations = conversations.map {
                            if (it.lastStatus?.id == msg.id) it.copy(lastStatus = msg.status).retainPreviewFilters(it.lastStatus) else it
                        },
                    )
                }
            },
        ) {}

    private suspend fun mutate(action: Action.Mutation): Result<Msg.Outcome> =
        if (action.remove) manager.remove(action.id).map { Msg.Removed(action.id) }
        else manager.read(action.id).map { Msg.Read(it) }

    private fun Conversation.applyChanges(changed: Map<String, Status?>): Conversation {
        val id = lastStatus?.id ?: return this
        return if (id in changed) copy(lastStatus = changed[id]).retainPreviewFilters(lastStatus) else this
    }

    // Read receipts and status actions can omit the filter matches of the same message revision.
    private fun Conversation.retainPreviewFilters(previous: Status?): Conversation {
        val current = lastStatus ?: return this
        if (previous == null || previous.filtered.isEmpty()) return this
        val sameRevision = current.id == previous.id && current.editedAt == previous.editedAt && current.content == previous.content
        return if (sameRevision) {
            copy(lastStatus = current.copy(filtered = (current.filtered + previous.filtered).distinctBy { it.filter.id }))
        } else this
    }

    private sealed interface Action {
        data class Load(val cursor: String?) : Action
        data class Mutation(val id: String, val remove: Boolean) : Action
    }

    private sealed interface Msg {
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
