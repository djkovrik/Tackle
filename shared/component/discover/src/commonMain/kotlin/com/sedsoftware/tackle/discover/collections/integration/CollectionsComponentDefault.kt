package com.sedsoftware.tackle.discover.collections.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Section
import com.sedsoftware.tackle.discover.collections.domain.CollectionsManager
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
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
) : CollectionsComponent, ComponentContext by componentContext {
    private val manager = CollectionsManager(api, profileId, lookupAccount)
    private val scope = CoroutineScope(dispatcher)
    private val blocked = mutableSetOf<String>()
    private var reading: Job? = null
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
            back.isEnabled = it.draft != null || (it.detailId != null && initialCollectionId == null) || it.busy
        }
        backHandler.register(back)
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            scope.cancel()
        }
        load()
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
        if (!current.ownProfile || current.detailId != null || current.section == section) return
        load(current.copy(section = section, collections = emptyList(), nextOffset = null))
    }

    override fun onLoadMore() {
        if (state.value.hasMore) load()
    }

    override fun onOpen(id: String) {
        val current = state.value
        if (current.detailId == null && current.collections.any { it.id == id }) load(current.copy(detailId = id))
    }

    override fun onClose() {
        val current = state.value
        if (current.busy && reading?.isActive != true) return
        reading?.cancel()
        if (current.draft != null) {
            state.value = current.copy(draft = null, feedback = null, busy = false)
        } else if (current.detailId == null || initialCollectionId != null) {
            onDismiss()
        } else {
            state.value = current.copy(detailId = null, selected = null, candidate = null, address = "", feedback = null, busy = false)
        }
    }

    override fun onRetry() {
        val current = state.value
        if (current.inputPaused) {
            // Recheck availability without repeating the write or fetching another page.
            request(Feedback.LOAD_FAILED) { it }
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
        if (!current.available || current.busy) return
        val creating = current.ownProfile && current.detailId == null && current.section == Section.PROFILE
        if (creating || current.ownCollection) {
            state.value = current.copy(draft = draft, feedback = null)
        }
    }

    override fun onAddressChange(address: String) {
        val current = state.value
        if (current.available && current.ownCollection && !current.busy) {
            state.value = current.copy(address = address, candidate = null, feedback = null)
        }
    }

    override fun onCreate(draft: CollectionDraft) {
        val model = state.value
        if (!model.ownProfile || model.detailId != null || model.section != Section.PROFILE) return
        request(notifyChange = true, start = state.value.copy(draft = draft)) { current ->
            if (!manager.valid(draft)) return@request current.copy(feedback = Feedback.INVALID_DRAFT)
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
        val selected = state.value.owned() ?: return
        request(notifyChange = true, start = state.value.copy(draft = draft)) { current ->
            if (!manager.valid(draft)) return@request current.copy(feedback = Feedback.INVALID_DRAFT)
            current.withDetail(manager.update(selected, draft)).copy(draft = null, feedback = Feedback.SAVED)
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
        val selected = state.value.owned() ?: return
        if (selected.items.any { it.id == itemId }) remove(selected, itemId, revoke = false)
    }

    override fun onRevoke() {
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
        collections = collections.map { if (it.id == updated.id) updated else it },
    )

    private fun Model.dropDetail(): Model = copy(
        collections = collections.filterNot { it.id == detailId },
        nextOffset = if (section == Section.FEATURED) nextOffset else nextOffset?.minus(1),
        detailId = null,
        selected = null,
        candidate = null,
        address = "",
        feedback = Feedback.SAVED,
    )

    private fun request(
        failure: Feedback = Feedback.SAVE_FAILED,
        start: Model = state.value,
        notifyChange: Boolean = false,
        operation: suspend (Model) -> Model,
    ) {
        if (start.busy || (!start.available && failure != Feedback.LOAD_FAILED)) return
        val current = start.copy(feedback = null)
        state.value = current.copy(busy = true)
        val job = scope.launch {
            var confirmed = current
            val result = runCatching {
                val supported = CollectionsComponent.supported(mastodonApiVersion())
                ensureActive()
                if (supported) {
                    confirmed = current.copy(available = true)
                    operation(confirmed)
                } else if (current.draft != null || current.address.isNotBlank()) {
                    current.copy(available = false, candidate = null)
                } else {
                    Model(false, current.viewerId, current.ownProfile, detailId = initialCollectionId)
                }
            }
            ensureActive()
            val updated = result.getOrElse {
                if (it is CancellationException) throw it
                state.value = confirmed.copy(feedback = failure).withoutBlocked()
                onError(it)
                return@launch
            }
            val visible = updated.withoutBlocked()
            state.value = visible
            if (notifyChange && visible.feedback == Feedback.SAVED) {
                val id = visible.selected?.id ?: checkNotNull(current.detailId)
                onChanged(id, visible.selected)
            }
            if (initialCollectionId != null && updated.detailId == null && updated.feedback == Feedback.SAVED) onDismiss()
        }
        reading = job.takeIf { failure == Feedback.LOAD_FAILED }
    }
}
