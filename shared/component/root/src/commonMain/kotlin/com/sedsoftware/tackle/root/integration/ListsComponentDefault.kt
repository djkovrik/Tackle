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
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.EmptyCoroutineContext

internal class ListsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val api: ListsApi,
    private val instance: suspend () -> Instance?,
    private val accountId: String?,
    accountHandle: String?,
    following: Boolean,
    private val session: PostRequest,
    sessionRevision: StateFlow<Long>? = null,
    private val close: () -> Unit,
    private val open: (MastodonList) -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onChanged: (id: String, affectsHome: Boolean) -> Unit = { _, _ -> },
) : ListsComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(accountHandle = accountHandle, following = following))
    override val model: Value<Model> = state

    private var invalidated = false
    private var read: Job? = null
    private var next: String? = null
    private val cursors = mutableSetOf<String>()
    private val seenMembers = mutableSetOf<String>()

    init {
        val back = BackCallback { onBack() }
        val subscription = state.subscribe { back.isEnabled = it.selected != null || it.busy || it.managing }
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
        if (lifecycle.state == com.arkivanov.essenty.lifecycle.Lifecycle.State.DESTROYED) return
        val current = state.value
        if (current.busy) return
        if (current.selected == null && current.managing) {
            state.value = current.copy(managing = false)
            return
        }
        read?.cancel()
        if (current.selected == null) {
            close()
        } else {
            resetPagination()
            state.value = current.copy(
                selected = null, members = emptyList(), hasMore = false,
                loading = false, failed = false, changeFailed = false,
            )
        }
    }

    override fun onToggleManage() {
        val current = state.value
        if (accountId != null || !canUseSession()) return
        if (current.atRoot && current.lists.isNotEmpty()) {
            state.value = current.copy(managing = !current.managing)
        }
    }

    override fun onRetryRead(failureId: Long) {
        val current = state.value
        if (current.selected == null && current.failureId == failureId) onRetry()
    }

    override fun onRetry() {
        val current = state.value
        if (!current.failed || current.loading || current.busy) return
        if (current.selected == null) loadLists() else loadMembers(current.selected)
    }

    override fun onOpen(id: String) {
        if (canUseSession()) state.value.availableList(id)?.let(open)
    }

    override fun onSave(id: String?, params: ParamsList) {
        val current = state.value
        val capabilities = current.capabilities ?: return
        if (!current.atRoot || params.title.isBlank()) return
        val existing = id?.let { current.availableList(it) ?: return }
        val request = capabilities.forWrite(params.copy(title = params.title.trim()), existing)
        change { model ->
            val updated = if (id == null) api.createList(request) else api.updateList(id, request)
            val lists = if (id == null) model.lists + updated else model.lists.map { if (it.id == id) updated else it }
            val affectsHome = existing != null && existing.exclusive != updated.exclusive
            Change(model.copy(lists = lists.distinctBy { it.id }), updated.id, affectsHome)
        }
    }

    override fun onDelete(id: String) {
        val list = state.value.availableList(id) ?: return
        change { model ->
            api.deleteList(id)
            val updated = model.copy(lists = model.lists.filterNot { it.id == id }, memberships = model.memberships - id)
            Change(updated, list)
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
            Change(updated, list)
        }
    }

    override fun onMembers(id: String) {
        state.value.availableList(id)?.let(::loadMembers)
    }

    override fun onLoadMore() {
        val current = state.value
        if (current.ready && current.hasMore) current.selected?.let(::loadMembers)
    }

    override fun onRemoveMember(accountId: String) {
        val current = state.value
        val list = current.selected ?: return
        if (!current.ready || current.members.none { it.id == accountId }) return
        change { model ->
            api.removeListAccounts(list.id, listOf(accountId))
            val updated = model.copy(
                members = model.members.filterNot { it.id == accountId },
                memberships = if (this.accountId == accountId) model.memberships - list.id else model.memberships,
            )
            Change(updated, list)
        }
    }

    private val Model.ready get() = !loading && !busy && !failed
    private val Model.atRoot get() = ready && selected == null && capabilities?.lists == true

    private fun Model.availableList(id: String): MastodonList? =
        if (atRoot) lists.firstOrNull { it.id == id } else null

    private fun resetPagination() {
        next = null
        cursors.clear()
        seenMembers.clear()
    }

    private fun loadLists() {
        invalidated = false
        read?.cancel()
        resetPagination()
        val current = Model(
            loading = false,
            accountHandle = state.value.accountHandle,
            following = state.value.following,
            revision = state.value.revision,
            failureId = state.value.failureId,
            managing = state.value.managing,
        )
        load(current, request = {
            val capabilities = ListCapabilities.from(checkNotNull(instance()))
            val model = current.copy(capabilities = capabilities)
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
            val result = execute(catalog = current.selected == null, block = request)
            ensureActive()
            if (!canUseSession()) return@launch
            state.value = result.fold(apply) { current.copy(failed = true, failureId = current.failureId + 1) }
            val error = result.exceptionOrNull() ?: return@launch
            val logout = (error as? TackleException)?.action == TackleException.Action.LOGOUT
            if (canUseSession() && (current.selected != null || logout)) onError(error)
        }
    }

    private class Change(val model: Model, val id: String, val affectsHome: Boolean) {
        constructor(model: Model, list: MastodonList) : this(model, list.id, list.exclusive == true)
    }

    private fun change(operation: suspend (Model) -> Change) {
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

    private suspend fun <T> execute(catalog: Boolean = false, block: suspend () -> T): Result<T> {
        val context = if (catalog) session else EmptyCoroutineContext
        return withContext(dispatchers.io + context) {
            runCatching {
                check(session.current())
                block()
            }.onFailure { if (it is CancellationException) throw it }
        }
    }
}
