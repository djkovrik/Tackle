package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.subscribe
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.ListsApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Editor
import com.sedsoftware.tackle.root.ListsComponent.Model
import com.sedsoftware.tackle.root.ListsComponent.Removal
import com.sedsoftware.tackle.root.domain.ListChanges
import com.sedsoftware.tackle.root.domain.ListChanges.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ListOrigin(val accountId: String?, val handle: String?, val following: Boolean)

internal class ListsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val api: ListsApi,
    private val instance: suspend () -> Instance?,
    origin: ListOrigin,
    private val session: PostRequest,
    sessionRevision: StateFlow<Long>? = null,
    private val isCurrentRoute: () -> Boolean,
    private val close: () -> Unit,
    private val open: (MastodonList) -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onChanged: (id: String, affectsHome: Boolean) -> Unit = { _, _ -> },
) : ListsComponent, ComponentContext by componentContext {
    private val accountId = origin.accountId
    private val changes = ListChanges(api, session)
    private fun active() = canUseSession() && isCurrentRoute()

    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(accountHandle = origin.handle, following = origin.following))
    override val model: Value<Model> = state

    private var invalidated = false
    private var read: Job? = null
    private var next: String? = null
    private val cursors = mutableSetOf<String>()
    private val pendingChecks = mutableSetOf<String>()
    private val seenMembers = mutableSetOf<String>()

    init {
        val back = BackCallback { onBack() }
        val subscription = state.subscribe { back.isEnabled = it.editor != null || it.selected != null || it.busy || it.managing }
        backHandler.register(back)
        lifecycle.subscribe(
            onResume = {
                if (canUseSession() && invalidated) loadLists()
            },
            onDestroy = {
                subscription.cancel()
                backHandler.unregister(back)
                scope.cancel()
            },
        )
        if (sessionRevision != null) scope.launch {
            sessionRevision.collect { canUseSession() }
        }
        loadLists()
    }

    private fun canUseSession(): Boolean {
        if (!scope.isActive) return false
        if (session.current()) return true
        scope.cancel()
        state.value = Model(loading = false)
        return false
    }

    override fun onInvalidate() {
        invalidated = true
    }

    override fun onBack() {
        val current = state.value
        if (!scope.isActive || !isCurrentRoute() || current.busy) return
        current.editor?.let { return onEditorClose(it) }
        current.removal?.let { return onCancelRemoval(it) }
        if (current.selected == null && current.managing) {
            state.value = current.copy(managing = false)
        } else {
            leave(current)
        }
    }

    private fun leave(current: Model) {
        read?.cancel()
        if (current.selected == null) {
            close()
        } else {
            resetPagination()
            state.value = current.clearChange().copy(
                selected = null, members = emptyList(), hasMore = false,
                loading = false, failed = false, changeFailed = false,
            )
        }
    }

    override fun onToggleManage() {
        val current = state.value
        if (accountId != null || !active()) return
        if (current.atRoot && current.lists.isNotEmpty()) {
            state.value = current.copy(managing = !current.managing)
        }
    }

    override fun onRetryRead(failureId: Long) {
        val current = state.value
        if (active() && current.failureId == failureId) onRetry()
    }

    override fun onRetry() {
        val current = state.value
        if (!current.failed || current.loading || current.busy) return
        if (current.selected == null) loadLists() else loadMembers(current.selected)
    }

    override fun onOpen(id: String) {
        if (active()) state.value.availableList(id)?.let(open)
    }

    override fun onEdit(id: String?) {
        val current = state.value
        if (!active() || accountId != null || !current.atRoot) return
        val original = id?.let { current.availableList(it) ?: return }
        val params = if (original == null) ParamsList("", ListRepliesPolicy.LIST, false)
        else ParamsList(original.title, original.repliesPolicy, original.exclusive)
        val initial = checkNotNull(current.capabilities).forWrite(params, original)
        state.value = current.copy(editor = Editor(original, initial))
    }

    private fun accepts(editor: Editor): Boolean = active() && !state.value.busy && state.value.editor === editor

    override fun onDraft(editor: Editor, params: ParamsList) {
        val current = state.value
        if (!accepts(editor) || current.uncertain) return
        if (editor.discard || editor.deleting) return
        val draft = checkNotNull(current.capabilities).forWrite(params, editor.original)
        state.value = current.copy(editor = editor.copy(draft = draft), changeFailed = false, deletionFailed = false)
    }

    override fun onEditorClose(editor: Editor) {
        if (!accepts(editor)) return
        when {
            editor.discard || editor.deleting -> onEditorCancel(editor)
            editor.dirty || state.value.uncertain -> state.value = state.value.copy(editor = editor.copy(discard = true))
            else -> state.value = state.value.clearChange()
        }
    }

    override fun onEditorCancel(editor: Editor) {
        if (accepts(editor)) state.value = state.value.copy(editor = editor.copy(discard = false, deleting = false))
    }

    override fun onDiscard(editor: Editor) {
        if (accepts(editor) && editor.discard) state.value = state.value.clearChange()
    }

    override fun onDeleteRequest(editor: Editor) {
        if (!accepts(editor) || state.value.uncertain) return
        if (editor.original != null && !editor.discard && !editor.deleting) {
            val current = state.value
            state.value = current.copy(
                editor = editor.copy(deleting = true), changeFailed = false, deletionFailed = false,
                failureId = current.failureId + 1,
            )
        }
    }

    override fun onConfirmDelete(editor: Editor) {
        if (accepts(editor) && editor.deleting && editor.original != null) submit(true)
    }

    override fun onSubmit(editor: Editor) {
        if (!accepts(editor) || editor.discard || state.value.uncertain) return
        if (editor.deleting || editor.draft.title.isBlank()) return
        submit(false)
    }

    override fun onRetryChange(failureId: Long) {
        val current = state.value
        if (!active() || current.busy) return
        if (!current.changeFailed || failureId != current.failureId) return
        if (current.editor?.discard == true || current.editor?.deleting == true) return
        if (current.deletionFailed && !current.uncertain) {
            current.editor?.let(::onDeleteRequest)
        } else if (current.editor != null || current.removal != null) {
            submit(current.deletionFailed)
        }
    }

    override fun onSetMembership(id: String, member: Boolean) {
        val target = accountId ?: return
        val current = state.value
        val list = current.availableList(id) ?: return
        if (member == (id in current.memberships) || (member && !current.following)) return
        change { model ->
            val updated = if (member) {
                api.addListAccounts(id, listOf(target))
                model.copy(memberships = model.memberships + id)
            } else {
                api.removeListAccounts(id, listOf(target))
                model.copy(memberships = model.memberships - id)
            }
            Outcome.Applied(updated, list)
        }
    }

    override fun onMembers(id: String) {
        if (active() && accountId == null) state.value.availableList(id)?.let(::loadMembers)
    }

    override fun onLoadMore() {
        val current = state.value
        if (!active()) return
        if (current.ready && current.removal == null && current.hasMore) {
            current.selected?.let(::loadMembers)
        }
    }

    override fun onRequestRemoval(listId: String, accountId: String) {
        val current = state.value
        if (!active() || this.accountId != null) return
        if (!current.ready || current.selected?.id != listId) return
        if (current.removal != null) return
        if (accountId.isNotBlank() && current.members.any { it.id == accountId }) {
            val pending = accountId in pendingChecks
            state.value = current.copy(
                removal = Removal(listId, accountId), changeFailed = pending,
                uncertain = pending, failureId = if (pending) current.failureId + 1 else current.failureId,
            )
        }
    }

    override fun onCancelRemoval(removal: Removal) {
        val current = state.value
        if (active() && current.removal === removal && !current.busy) state.value = current.clearChange()
    }

    override fun onConfirmRemoval(removal: Removal) {
        val current = state.value
        if (!active() || !current.ready) return
        if (current.changeFailed || current.removal !== removal) return
        if (current.selected?.id == removal.listId && current.members.any { it.id == removal.accountId }) submit(false)
    }

    private fun Model.clearChange() = copy(
        editor = null, removal = null, changeFailed = false, deletionFailed = false, uncertain = false,
        managing = managing && lists.isNotEmpty(),
    )

    private fun submit(delete: Boolean) {
        val current = state.value
        state.value = current.copy(busy = true, changeFailed = false, editor = current.editor?.copy(deleting = delete))
        scope.launch {
            val result = execute { changes.submit(current, delete) }
            ensureActive()
            if (!active()) return@launch
            val outcome = result.getOrElse { error ->
                if ((error as? TackleException)?.action == TackleException.Action.LOGOUT) {
                    onError(error)
                    return@launch
                }
                Outcome.Failed(current, true)
            }
            current.removal?.let {
                if (outcome is Outcome.Failed && outcome.uncertain) pendingChecks += it.accountId
                else pendingChecks -= it.accountId
            }
            when (outcome) {
                is Outcome.Applied -> {
                    state.value = outcome.model.clearChange().copy(revision = current.revision + 1)
                    onChanged(outcome.id, outcome.affectsHome)
                }
                is Outcome.Failed -> state.value = outcome.model.copy(
                    editor = current.editor?.copy(deleting = false), changeFailed = true,
                    deletionFailed = delete, uncertain = outcome.uncertain, failureId = current.failureId + 1,
                )
            }
        }
    }

    private val Model.ready get() = !loading && !busy && !failed
    private val Model.atRoot get() = ready && editor == null && selected == null && capabilities?.lists == true

    private fun Model.availableList(id: String): MastodonList? =
        if (atRoot) lists.firstOrNull { it.id == id } else null

    private fun resetPagination() {
        next = null
        cursors.clear()
        seenMembers.clear()
        pendingChecks.clear()
    }

    private fun loadLists() {
        invalidated = false
        read?.cancel()
        resetPagination()
        val current = Model(
            loading = false,
            accountHandle = state.value.accountHandle,
            localDomain = session.host.substringAfter("://").substringBefore('/'),
            following = state.value.following,
            revision = state.value.revision,
            failureId = state.value.failureId,
            managing = state.value.managing,
        )
        load(current, request = {
            val server = checkNotNull(instance())
            val capabilities = ListCapabilities.from(server)
            val model = current.copy(capabilities = capabilities, localDomain = server.domain.ifBlank { current.localDomain })
            if (capabilities.lists) {
                check(session.current())
                val lists = api.getLists().distinctBy { it.id }
                val memberships = accountId?.let {
                    check(session.current())
                    api.getAccountLists(it)
                }.orEmpty().map { it.id }.toSet()
                model.copy(lists = lists, memberships = memberships, managing = current.managing && lists.isNotEmpty())
            } else {
                model.copy(managing = false)
            }
        }) { it }
    }

    private fun loadMembers(list: MastodonList) {
        val current = state.value.copy(selected = list, loading = false, failed = false, changeFailed = false)
        val cursor = next
        load(current, request = {
            val metadata = if (cursor == null) api.getList(list.id) else list
            check(metadata.id == list.id)
            check(session.current())
            metadata to api.getListAccounts(list.id, cursor)
        }) { (metadata, page) ->
            next = page.nextMaxId?.takeIf { it.isNotBlank() && cursors.add(it) }
            // Keep removed IDs in the seen set so an overlapping page cannot restore them.
            current.copy(
                selected = metadata,
                lists = current.lists.map { if (it.id == metadata.id) metadata else it },
                members = current.members + page.items.filter { seenMembers.add(it.id) },
                hasMore = next != null,
            )
        }
    }

    private fun <T> load(current: Model, request: suspend () -> T, apply: (T) -> Model) {
        if (!canUseSession()) return
        state.value = current.copy(loading = true)
        read = scope.launch {
            val result = execute(block = request)
            ensureActive()
            if (!canUseSession()) return@launch
            state.value = result.fold(apply) { current.copy(failed = true, failureId = current.failureId + 1) }
            val error = result.exceptionOrNull() ?: return@launch
            val logout = (error as? TackleException)?.action == TackleException.Action.LOGOUT
            if (canUseSession() && logout) onError(error)
        }
    }

    private fun change(operation: suspend (Model) -> Outcome.Applied) {
        if (!canUseSession()) return
        val current = state.value
        state.value = current.copy(busy = true, changeFailed = false)
        scope.launch {
            val result = execute { operation(current) }
            ensureActive()
            if (!canUseSession()) return@launch
            val change = result.getOrElse {
                state.value = current.copy(changeFailed = true)
                onError(it)
                return@launch
            }
            state.value = change.model.copy(
                revision = current.revision + 1,
                changeFailed = false,
                managing = current.managing && change.model.lists.isNotEmpty(),
            )
            onChanged(change.id, change.affectsHome)
        }
    }

    private suspend fun <T> execute(block: suspend () -> T): Result<T> {
        return withContext(dispatchers.io + session) {
            runCatching {
                check(session.current())
                block()
            }.onFailure { if (it is CancellationException) ensureActive() }
        }
    }
}
