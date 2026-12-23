package com.sedsoftware.tackle.discover.collections.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.discover.collections.domain.CollectionsManager
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.CollectionDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class CollectionsComponentDefault(
    componentContext: ComponentContext,
    api: CollectionsApi,
    viewerId: String,
    private val mastodonApiVersion: suspend () -> Int?,
    lookupAccount: suspend (String) -> Account,
    dispatcher: CoroutineDispatcher,
    private val onError: (Throwable) -> Unit,
    private val onDismiss: () -> Unit,
    private val profileId: String = viewerId,
    private val initialCollectionId: String? = null,
    private val onChanged: (String, AccountCollection?) -> Unit = { _, _ -> },
    private val sessionActive: () -> Boolean = { true },
    private val sessionRevision: StateFlow<Long>? = null,
) : CollectionsComponent, ComponentContext by componentContext {
    private val manager = CollectionsManager(api, profileId, lookupAccount)
    private val scope = CoroutineScope(dispatcher)
    private val blocked = mutableSetOf<String>()
    private var reading: Job? = null
    private val initialRevision = sessionRevision?.value
    private var expired = false
    private val state = MutableValue(
        Model(
            available = false,
            viewerId = viewerId,
            ownProfile = viewerId == profileId && initialCollectionId == null,
            detailId = initialCollectionId,
        )
    )
    override val model: Value<Model> = state

    init {
        val back = BackCallback { onClose() }
        val subscription = model.subscribe {
            val fromCatalog = it.detailId != null && initialCollectionId == null
            back.isEnabled = it.managing || it.draft != null || fromCatalog || it.busy
        }
        backHandler.register(back)
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() {
                canUseSession()
            }
        })
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            scope.cancel()
        }
        if (sessionRevision != null) scope.launch {
            sessionRevision.collect { canUseSession() }
        }
        load()
    }

    private fun canUseSession(): Boolean {
        if (!scope.isActive) return false
        if (!expired && initialRevision == sessionRevision?.value && sessionActive()) return true
        expired = true
        scope.coroutineContext.cancelChildren()
        state.value = Model(available = false, viewerId = "", ownProfile = false)
        return false
    }

    override fun onAccountBlocked(accountId: String) {
        blocked += accountId
        state.value = state.value.withoutBlocked()
    }

    // Reapply after asynchronous results so that returning from a profile cannot restore a blocked account.
    private fun Model.withoutBlocked(): Model {
        if (blocked.isEmpty()) return this
        val hideDetail = selected?.accountId in blocked || collections.any { it.id == detailId && it.accountId in blocked }
        val hideCandidate = candidate?.id in blocked
        val visible = collections.filterNot { it.accountId in blocked }.map { it.withoutBlockedAccounts() }
        return copy(
            collections = visible,
            nextOffset = if (profileId in blocked) null else nextOffset,
            selected = if (hideDetail) null else selected?.withoutBlockedAccounts(),
            detailId = if (hideDetail) null else detailId,
            draft = if (hideDetail) null else draft,
            discardRequest = if (hideDetail) null else discardRequest,
            managing = managing && !hideDetail,
            revealed = revealed && !hideDetail,
            candidate = candidate?.takeUnless { hideCandidate },
            address = if (hideCandidate) "" else address,
        )
    }

    private fun AccountCollection.withoutBlockedAccounts(): AccountCollection = copy(
        accounts = accounts.filterNot { it.id in blocked },
        items = items.filterNot { it.accountId in blocked },
    )

    override fun onSection(section: Section) {
        val current = state.value
        if (current.draft != null || !current.ownProfile) return
        if (current.detailId != null || current.section == section) return
        load(current.copy(section = section, collections = emptyList(), nextOffset = null))
    }

    override fun onLoadMore() {
        if (state.value.draft == null && state.value.hasMore) load()
    }

    override fun onOpen(id: String) {
        val current = state.value
        if (current.draft != null || current.detailId != null) return
        if (current.collections.any { it.id == id }) load(current.copy(detailId = id))
    }

    override fun onToggleManage() {
        val current = state.value
        if (!canUseSession() || !current.available) return
        if (current.busy || current.draft != null) return
        if (current.ownCollection) state.value = current.copy(managing = !current.managing)
    }

    override fun onReveal() {
        val current = state.value
        if (!canUseSession() || !current.available) return
        if (current.busy || current.draft != null) return
        if (current.selected?.sensitive == true) state.value = current.copy(revealed = true)
    }

    override fun onClose() {
        if (!scope.isActive) return
        canUseSession()
        val current = state.value
        if (current.discardRequest != null) return onKeepEditing()
        if (current.busy && (reading == null || current.draft != null)) return
        reading?.cancel()
        if (current.draft != null) {
            state.value = if (current.dirty) current.copy(discardRequest = Any()) else current.closeEditor()
        } else if (current.managing) {
            state.value = current.copy(managing = false, busy = false)
        } else if (current.detailId == null || initialCollectionId != null) {
            scope.cancel()
            onDismiss()
        } else {
            state.value = current.copy(
                detailId = null, selected = null, candidate = null, address = "", feedback = null, busy = false, revealed = false,
            )
        }
    }

    private fun Model.closeEditor() = copy(
        draft = null, discardRequest = null, feedback = null, editorInstance = null,
        unconfirmed = null, possibleDuplicate = false,
    )

    override fun onKeepEditing() {
        if (canUseSession() && state.value.discardRequest != null) state.value = state.value.copy(discardRequest = null)
    }

    override fun onDiscard() {
        if (canUseSession() && state.value.discardRequest != null) state.value = state.value.closeEditor()
    }

    override fun onRetry() {
        val current = state.value
        if (current.inputPaused) {
            // Recheck availability without repeating the write or fetching another page.
            request(Feedback.LOAD_FAILED) {
                if (it.draft != null) it.copy(feedback = Feedback.RESUMED) else it
            }
        } else if (current.unconfirmed != null && current.draft != null) {
            request(Feedback.LOAD_FAILED, editorWrite = true) { manager.reconcileCreation(it, current.unconfirmed) }
        } else if (current.feedback == Feedback.LOAD_FAILED) {
            load()
        }
    }

    private fun load(start: Model = state.value) {
        request(Feedback.LOAD_FAILED, start) { current ->
            val id = current.detailId
            if (id == null) manager.load(current) else current.withDetail(manager.detail(id))
        }
    }

    override fun onEdit(draft: CollectionDraft) {
        val current = state.value
        if (canUseSession() && current.canEdit) {
            state.value = current.copy(
                draft = draft, feedback = null, editorRevision = current.editorRevision + 1,
                editorInstance = if (current.draft == null) Any() else current.editorInstance,
            )
        }
    }

    override fun onAddressChange(address: String) {
        val current = state.value
        if (!canUseSession() || current.draft != null) return
        if (current.available && current.ownCollection && !current.busy) {
            state.value = current.copy(address = address, candidate = null, feedback = null)
        }
    }

    private fun acceptDraft(draft: CollectionDraft): Boolean {
        val current = state.value
        if (!canUseSession() || !current.canEdit || current.draft != draft) return false
        val valid = current.validDraft
        if (!valid) state.value = current.copy(feedback = Feedback.INVALID_DRAFT)
        return valid
    }

    override fun onCreate(draft: CollectionDraft) {
        val model = state.value
        if (model.detailId != null || !acceptDraft(draft)) return
        request(notifyChange = true, editorWrite = true) { current ->
            val created = manager.create(draft)
            current.copy(
                collections = listOf(created) + current.collections,
                nextOffset = current.nextOffset?.plus(1),
                detailId = created.id,
                selected = created,
                draft = null,
                feedback = Feedback.SAVED,
            )
        }
    }

    override fun onUpdate(draft: CollectionDraft) {
        if (!acceptDraft(draft)) return
        val selected = state.value.owned() ?: return
        request(notifyChange = true, editorWrite = true) { current ->
            current.withDetail(manager.update(selected, draft)).copy(draft = null, managing = false, feedback = Feedback.SAVED)
        }
    }

    override fun onDelete() {
        val selected = state.value.owned() ?: return
        request(notifyChange = true) { current ->
            manager.delete(selected.id)
            current.dropDetail()
        }
    }

    override fun onLookup(handle: String) {
        if (state.value.owned() == null) return
        val address = handle.trim().removePrefix("@")
        request(Feedback.LOOKUP_FAILED, state.value.copy(candidate = null, address = handle)) { current ->
            if (address.isBlank()) return@request current
            val found = manager.lookup(address)
            if (found.id in blocked) current.copy(feedback = Feedback.LOOKUP_FAILED) else current.copy(candidate = found)
        }
    }

    override fun onAdd() {
        val current = state.value
        if (!current.canAdd) return
        request {
            val updated = manager.add(checkNotNull(current.selected), checkNotNull(current.candidate))
            it.withDetail(updated).copy(candidate = null, address = "", feedback = Feedback.SAVED)
        }
    }

    override fun onRemove(itemId: String) {
        val current = state.value
        val selected = current.owned() ?: return
        if (!current.managing || current.draft != null) return
        if (selected.sensitive && !current.revealed) return
        if (itemId.isNotBlank() && selected.items.singleOrNull { it.id == itemId } != null) {
            remove(selected, itemId, revoke = false)
        }
    }

    override fun onRevoke() {
        if (!state.value.canRevoke) return
        val selected = state.value.selected ?: return
        val membership = state.value.membership ?: return
        remove(selected, membership.id, revoke = true)
    }

    private fun remove(selected: AccountCollection, itemId: String, revoke: Boolean) {
        request { current ->
            val updated = manager.remove(selected, itemId, revoke)
            if (current.section == Section.FEATURED && current.membership?.id == itemId) {
                current.dropDetail()
            } else {
                current.withDetail(updated).copy(feedback = Feedback.SAVED)
            }
        }
    }

    private fun Model.owned(): AccountCollection? = selected?.takeIf { ownCollection }

    private fun Model.withDetail(updated: AccountCollection): Model = copy(
        selected = updated,
        revealed = revealed && selected?.id == updated.id && updated.sensitive,
        collections = collections.map { if (it.id == updated.id) updated else it },
    )

    private fun Model.dropDetail(): Model = copy(
        collections = collections.filterNot { it.id == detailId },
        nextOffset = if (section == Section.FEATURED) nextOffset else nextOffset?.minus(1),
        detailId = null,
        selected = null,
        managing = false,
        revealed = false,
        candidate = null,
        address = "",
        feedback = Feedback.SAVED,
    )

    private fun request(
        failure: Feedback = Feedback.SAVE_FAILED,
        start: Model = state.value,
        notifyChange: Boolean = false,
        editorWrite: Boolean = false,
        operation: suspend (Model) -> Model,
    ) {
        if (!canUseSession() || start.busy || start.discardRequest != null) return
        if (start.draft != null && !editorWrite && !start.inputPaused) return
        if (!start.available && failure != Feedback.LOAD_FAILED) return
        // Invalidate callbacks from the previous attempt even if a synchronous retry fails identically.
        val revision = if (editorWrite) start.editorRevision + 1 else start.editorRevision
        val current = start.copy(feedback = null, editorRevision = revision)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            if (!canUseSession()) return@launch
            var confirmed = current
            var attemptedCreate = false
            val result = runCatching {
                val supported = CollectionsComponent.supported(mastodonApiVersion())
                ensureActive()
                if (!canUseSession()) return@launch
                if (supported) {
                    confirmed = current.copy(available = true)
                    attemptedCreate = editorWrite && notifyChange && confirmed.detailId == null
                    operation(confirmed)
                } else if (current.draft != null || current.address.isNotBlank()) {
                    current.copy(available = false, candidate = null)
                } else {
                    Model(false, current.viewerId, current.ownProfile, detailId = initialCollectionId)
                }
            }
            ensureActive()
            if (!canUseSession()) return@launch
            val updated = result.getOrElse {
                if (it is CancellationException) throw it
                state.value = failedRequest(confirmed, failure, it, attemptedCreate).withoutBlocked()
                if (canUseSession()) onError(it)
                return@launch
            }
            val visible = updated.withoutBlocked()
            state.value = visible
            if (!canUseSession()) return@launch
            if (notifyChange && visible.feedback == Feedback.SAVED) notifySaved(current, visible)
        }
        // A synchronous observer can close a read as soon as it sees the busy state.
        reading = job.takeIf { failure == Feedback.LOAD_FAILED }
        state.value = current.copy(busy = true)
        job.start()
    }

    private fun failedRequest(model: Model, feedback: Feedback, error: Throwable, create: Boolean): Model =
        if (create && error !is TackleException.RemoteServerException) {
            model.copy(unconfirmed = model.draft)
        } else {
            model.copy(feedback = feedback)
        }

    private fun notifySaved(current: Model, visible: Model) {
        val id = visible.selected?.id ?: checkNotNull(current.detailId)
        onChanged(id, visible.selected)
        if (initialCollectionId != null && visible.detailId == null && canUseSession()) {
            scope.cancel()
            onDismiss()
        }
    }
}
