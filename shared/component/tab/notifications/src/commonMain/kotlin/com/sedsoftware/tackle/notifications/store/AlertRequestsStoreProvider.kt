package com.sedsoftware.tackle.notifications.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Confirmation
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.notifications.domain.AlertRequestsManager
import com.sedsoftware.tackle.notifications.domain.AlertRequestsManager.Page
import com.sedsoftware.tackle.notifications.domain.AlertRequestsManager.Preview
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.State
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AlertRequestsStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: AlertRequestsManager,
    private val dispatchers: TackleDispatchers,
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): AlertRequestsStore =
        object : AlertRequestsStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "AlertRequestsStore",
            initialState = State(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                var mergeJob: Job? = null
                var detailsJob: Job? = null
                onIntent<Intent.Leave> { dispatch(Msg.Leave) }
                onIntent<Intent.Load> { intent ->
                    val current = state()
                    val skip = intent.append && (!current.model.hasMore || current.model.failed || current.model.reconcile)
                    if (!current.model.loading && !skip) forward(Action.Page(if (intent.append) current.nextMaxId else null))
                }
                onIntent<Intent.Retry> {
                    val current = state()
                    if (!current.model.loading && (current.model.failed || current.model.reconcile)) {
                        forward(Action.Page(if (current.model.reconcile) null else current.nextMaxId))
                    }
                }
                onAction<Action.Page> { page ->
                    if (!manager.isCurrent()) return@onAction
                    val depth = if (page.cursor == null) state().consumed.size + 1 else 1
                    val uncertain = state().uncertain
                    val required = if (page.cursor == null) state().model.selected + uncertain?.ids.orEmpty() else emptySet()
                    val revision = state().model.revision
                    dispatch(Msg.Loading(page.cursor, checkingBatch = page.batch != null))
                    launch {
                        val result = withContext(dispatchers.io + manager.request) {
                            manager.load(page.cursor, depth, required)
                        }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { response ->
                                val merge = uncertain?.accept == true && uncertain.ids.any { id ->
                                    response.items.none { it.request.id == id }
                                }
                                val stillOpen = state().model.revision == revision
                                dispatch(Msg.Loaded(response, merge))
                                if (merge) forward(Action.Merge)
                                // Bulk endpoints silently skip missing IDs. Never approve a smaller batch implicitly.
                                val batch = page.batch
                                if (batch != null && stillOpen && state().model.selected == batch.ids.toSet()) {
                                    forward(Action.Write(batch))
                                }
                            },
                            onError = {
                                val unsupported = page.cursor == null && state().model.items.isEmpty() && it.unsupported()
                                dispatch(Msg.Failed(unsupported))
                                if (!unsupported) publish(Label.Error(it))
                            },
                        )
                    }
                }
                onIntent<Intent.Policy> { intent ->
                    val model = state().model
                    if (model.policyVersion != intent.version || !manager.isCurrent()) return@onIntent
                    val next = model.transition(intent.action) ?: return@onIntent
                    dispatch(Msg.Policy(next.advancePolicy()))
                    if (!next.policyLoading) return@onIntent
                    val change = next.policyDraft.takeIf { intent.action == PolicyAction.Save }
                    launch {
                        val result = withContext(dispatchers.io + manager.request) { manager.policy(change) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = {
                                dispatch(Msg.Policy(state().model.confirmPolicy(it, change != null)))
                            },
                            onError = {
                                val unsupported = model.policy == null && it.unsupported()
                                dispatch(Msg.Policy(state().model.failPolicy(it, change != null, unsupported)))
                                // The form owns recoverable errors. A second snackbar obscures its retry button.
                                if (it is TackleException && it.action == TackleException.Action.LOGOUT) publish(Label.Error(it))
                            },
                        )
                    }
                }
                onIntent<Intent.SelectMode> {
                    if (state().interactive && state().model.items.isNotEmpty()) dispatch(Msg.SelectMode(it.enabled))
                }
                onIntent<Intent.Toggle> {
                    if (state().actionable(it.id)) dispatch(Msg.Toggle(it.id))
                }
                onIntent<Intent.Blocked> { dispatch(Msg.Blocked(it.accountId)) }
                onIntent<Intent.Dismiss> {
                    if (detailsJob?.isActive == true) {
                        detailsJob?.cancel()
                        dispatch(Msg.Unchanged)
                    }
                    dispatch(Msg.Dismiss)
                }
                onIntent<Intent.Details> { intent ->
                    if (!state().actionable(intent.id) || !manager.isCurrent()) return@onIntent
                    dispatch(Msg.Busy(responding = false))
                    detailsJob = launch {
                        val result = withContext(dispatchers.io + manager.request) { manager.details(intent.id) }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Details(it)) },
                            onError = {
                                dispatch(Msg.Unchanged)
                                publish(Label.Error(it))
                            },
                        )
                    }
                }
                onIntent<Intent.Respond> { intent ->
                    if (!manager.isCurrent()) return@onIntent
                    val prompt = state().decision(intent) ?: return@onIntent
                    if (prompt.batch || !prompt.accept) dispatch(Msg.Prompt(prompt)) else forward(Action.Write(prompt))
                }
                onIntent<Intent.Cancel> {
                    if (state().model.confirmation === it.prompt) dispatch(Msg.Prompt(null))
                }
                onIntent<Intent.Confirm> {
                    if (state().model.confirmation !== it.prompt) return@onIntent
                    if (it.prompt.batch) forward(Action.Page(null, it.prompt)) else forward(Action.Write(it.prompt))
                }
                onAction<Action.Write> { action ->
                    val prompt = action.prompt
                    if (!manager.isCurrent()) return@onAction
                    dispatch(Msg.Busy(responding = true))
                    launch {
                        val result = withContext(dispatchers.io + manager.request) {
                            manager.respond(prompt.ids, prompt.batch, prompt.accept)
                        }
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = {
                                dispatch(Msg.Handled(prompt.ids.toSet(), prompt.accept))
                                if (prompt.accept) forward(Action.Merge) else publish(Label.RefreshFeed)
                            },
                            onError = {
                                // A failed receipt may follow a partial or completed server write.
                                dispatch(Msg.Uncertain(prompt))
                                publish(Label.Error(it))
                            },
                        )
                    }
                }
                onAction<Action.Merge> {
                    // The endpoint covers all accepted requests for the session, even across overlapping decisions.
                    mergeJob?.cancel()
                    mergeJob = launch {
                        val merged = withContext(dispatchers.io + manager.request) { manager.awaitMerge() }
                        ensureActive()
                        if (manager.isCurrent()) {
                            dispatch(Msg.MergeFinished(merged))
                            if (merged) publish(Label.RefreshFeed)
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.Loading -> copy(
                        opened = true,
                        model = model.copy(
                            loading = true, failed = false, pageFailed = false, unsupported = false, confirmation = null,
                            accepted = if (msg.checkingBatch) null else model.accepted,
                            decisionCount = if (msg.checkingBatch) 0 else model.decisionCount,
                        ),
                        nextMaxId = msg.cursor,
                        blocked = if (msg.cursor == null && !msg.checkingBatch) emptySet() else blocked,
                    )
                    Msg.Leave -> copy(model = model.advancePolicy().copy(confirmation = null, revision = model.revision + 1))
                    is Msg.Loaded -> loaded(msg.page, msg.merge)
                    is Msg.Failed -> if (msg.unsupported) {
                        copy(model = model.copy(
                            loading = false, unsupported = true, items = emptyList(), selected = emptySet(), hasMore = false,
                            selecting = false, reconcile = false, detail = null,
                        ))
                    } else {
                        copy(model = model.copy(loading = false, failed = true, pageFailed = nextMaxId != null))
                    }
                    is Msg.Policy -> copy(model = msg.model)
                    is Msg.SelectMode -> copy(model = model.copy(
                        selecting = msg.enabled,
                        revision = model.revision + 1,
                        selected = if (msg.enabled) model.selected else emptySet(),
                    ))
                    is Msg.Prompt -> copy(model = model.copy(confirmation = msg.prompt))
                    is Msg.Toggle -> {
                        val selected = if (msg.id in model.selected) model.selected - msg.id else model.selected + msg.id
                        copy(model = model.copy(selected = selected, selecting = true))
                    }
                    is Msg.Blocked -> {
                        val ids = model.items.filter { it.account.id == msg.accountId }.map { it.id }.toSet()
                        copy(
                            blocked = blocked + msg.accountId,
                            model = model.copy(
                                items = model.items.filterNot { it.id in ids },
                                selected = model.selected - ids,
                                selecting = model.selecting && ids.size < model.items.size,
                                confirmation = model.confirmation?.takeUnless { it.ids.any(ids::contains) },
                                detail = model.detail?.takeUnless { it.id in ids },
                            ),
                        )
                    }
                    is Msg.Busy -> copy(model = model.copy(loading = true, responding = msg.responding, confirmation = null))
                    is Msg.Uncertain -> copy(uncertain = msg.prompt, model = model.copy(
                        loading = false, responding = false, reconcile = true, accepted = null,
                        decisionCount = 0, failed = false, pageFailed = false,
                    ))
                    Msg.Unchanged -> copy(model = model.copy(loading = false))
                    is Msg.Details -> details(msg.preview)
                    Msg.Dismiss -> copy(model = model.copy(detail = null))
                    is Msg.Handled -> copy(
                        handled = handled + msg.ids,
                        model = model.copy(
                            loading = false, responding = false,
                            detail = model.detail?.takeUnless { it.id in msg.ids },
                            items = model.items.filterNot { it.id in msg.ids },
                            selected = model.selected - msg.ids,
                            accepted = msg.accept,
                            decisionCount = msg.ids.size,
                            selecting = false,
                            merging = msg.accept || model.merging,
                            mergePending = !msg.accept && model.mergePending,
                        ),
                    )
                    is Msg.MergeFinished -> copy(model = model.copy(merging = false, mergePending = !msg.ready))
                }
            },
        ) {
            override fun isCurrent(): Boolean = manager.isCurrent()
        }

    // Details and overlapping pages may omit filtered. Keep restrictions until a new first page replaces the list.
    private fun State.details(preview: Preview): State {
        val restricted = if (preview.suppressed) suppressed + preview.request.id else suppressed
        return copy(
            suppressed = restricted,
            model = model.copy(
                loading = false,
                items = model.items.map { it.redact(restricted) },
                detail = preview.request.takeUnless { it.account.id in blocked }?.redact(restricted),
            ),
        )
    }

    private fun AlertRequest.redact(restricted: Set<String>): AlertRequest =
        if (id in restricted) copy(lastStatus = null) else this

    private fun State.loaded(page: Page, merge: Boolean): State {
        val cursors = if (nextMaxId == null) page.consumed else consumed + page.consumed
        val next = page.nextMaxId?.takeUnless { it.isBlank() || it in cursors }
        val previous = if (nextMaxId == null) emptyList() else model.items
        val restricted = (if (nextMaxId == null) emptySet() else suppressed) + page.items.filter { it.suppressed }.map { it.request.id }
        val incoming = page.items.map { it.request }.filterNot { it.id in handled || it.account.id in blocked }
        val rows = (previous + incoming).distinctBy { it.id }.map { it.redact(restricted) }
        return copy(
            suppressed = restricted,
            uncertain = null,
            model = model.copy(
                merging = merge || model.merging,
                items = rows,
                detail = model.detail?.takeIf { nextMaxId != null }?.redact(restricted),
                revision = model.revision + 1,
                reconcile = false,
                selecting = model.selecting && rows.isNotEmpty(),
                selected = model.selected.intersect(rows.map { it.id }.toSet()),
                loading = false,
                hasMore = next != null,
            ),
            nextMaxId = next,
            consumed = cursors,
        )
    }

    private fun Throwable.unsupported(): Boolean = this is RemoteServerException && (code == NOT_FOUND || code == METHOD_NOT_ALLOWED)

    private sealed interface Action {
        data class Page(val cursor: String?, val batch: Confirmation? = null) : Action
        data class Write(val prompt: Confirmation) : Action
        data object Merge : Action
    }

    private sealed interface Msg {
        data class Loading(val cursor: String?, val checkingBatch: Boolean) : Msg
        data object Leave : Msg
        data class Loaded(val page: Page, val merge: Boolean) : Msg
        data class Failed(val unsupported: Boolean) : Msg
        data class Policy(val model: Model) : Msg
        data class Toggle(val id: String) : Msg
        data class SelectMode(val enabled: Boolean) : Msg
        data class Prompt(val prompt: Confirmation?) : Msg
        data class Uncertain(val prompt: Confirmation) : Msg
        data class Blocked(val accountId: String) : Msg
        data class Busy(val responding: Boolean) : Msg
        data object Unchanged : Msg
        data class Details(val preview: Preview) : Msg
        data object Dismiss : Msg
        data class Handled(val ids: Set<String>, val accept: Boolean) : Msg
        data class MergeFinished(val ready: Boolean) : Msg
    }

    private companion object {
        const val NOT_FOUND = 404
        const val METHOD_NOT_ALLOWED = 405
    }
}
