package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.subscribe
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.utils.StringUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AccountProfileComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val address: String,
    private val ownId: String,
    private val relationships: RelationshipManager,
    private val openAccount: (String) -> Unit,
    private val openSection: (String, ProfileSection) -> Unit,
    private val featuredTags: suspend (String) -> List<String> = { emptyList() },
    private val openTag: (String, String) -> Unit = { _, _ -> },
    private val supportsCollections: suspend () -> Boolean = { false },
    private val openCollections: (String) -> Unit = {},
    private val onFollowing: (String, Boolean) -> Unit = { _, _ -> },
    private val onLists: (Account, Boolean) -> Unit = { _, _ -> },
    private val onSafety: (Account) -> Unit,
    private val load: suspend () -> Account,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
    private val sessionCurrent: () -> Boolean = { true },
) : AccountProfileComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(address = address))
    override val model: Value<Model> = state

    private var retryChange: (() -> Unit)? = null

    init {
        var paused = false
        lifecycle.subscribe(
            onPause = { paused = true },
            onResume = {
                if (paused) loadSocial()
                paused = false
            },
            onDestroy = { scope.cancel() },
        )
        refresh()
    }

    override fun onBack() = close()

    override fun onCollectionsClick() {
        val current = state.value
        if (current.canOpenCollections) current.account?.let { openCollections(it.id) }
    }

    override fun onFeaturedTagClick(tag: String) {
        val current = state.value
        if (tag in current.featuredTags) current.account?.let { openTag(it.id, tag) }
    }

    override fun onListsClick() {
        val current = state.value
        if (scope.isActive && current.canOpenLists) current.account?.let { onLists(it, current.relationship?.following == true) }
    }

    override fun onSafetyClick() {
        val current = state.value
        if (current.canModerate && !current.relationshipBusy) current.account?.let(onSafety)
    }

    override fun onMovedClick() {
        val account = state.value.account ?: return
        account.moved?.id?.takeIf { it.isNotBlank() && it != account.id }?.let(openAccount)
    }

    override fun onSectionClick(section: ProfileSection) {
        state.value.account?.let { openSection(it.id, section) }
    }

    override fun onRetry() {
        if (state.value.failed) refresh() else loadSocial(onlyFailed = true)
    }

    override fun onFollow() {
        val relation = state.value.relationship ?: return
        if (!relation.following && !relation.requested) change { relationships.follow(it) }
    }

    override fun onUnfollow() {
        val relation = state.value.relationship ?: return
        if (relation.following || relation.requested) change { relationships.unfollow(it) }
    }

    override fun onFollowOptions(options: FollowOptions) {
        val relation = state.value.relationship ?: return
        if (relation.following && relation.options != options) change(edit = true) { relationships.follow(it, options) }
    }

    override fun onRemoveFollower() {
        if (state.value.relationship?.followedBy == true) change { relationships.removeFollower(it) }
    }

    override fun onSaveNote(note: String) {
        if (state.value.relationship?.note != note) change(edit = true) { relationships.saveNote(it, note) }
    }

    override fun onFamiliarClick(id: String) {
        if (state.value.familiarFollowers.any { it.id == id }) openAccount(id)
    }

    override fun onRetryChange() {
        retryChange?.invoke()
    }

    private fun refresh() {
        state.value = Model(address = address)
        scope.launch {
            val result = request {
                val account = load()
                Model(
                    address = address,
                    account = account,
                    bio = StringUtils.decodeHtml(account.note),
                    loading = false,
                    canModerate = ownId.isNotBlank() && account.id.isNotBlank() && account.id != ownId,
                )
            }
            if (!sessionCurrent()) return@launch
            state.value = result.getOrElse { error ->
                onError(error)
                Model(loading = false, failed = true, address = address)
            }
            loadSocial()
            val id = state.value.account?.takeIf { it.showFeatured }?.id
            if (!id.isNullOrBlank() && ownId.isNotBlank() && id != ownId) {
                scope.launch {
                    val tags = request { featuredTags(id) }.getOrDefault(emptyList())
                    state.value = state.value.copy(featuredTags = tags)
                }
            }
            if (!state.value.account?.id.isNullOrBlank()) {
                val available = request { supportsCollections() }.getOrDefault(false)
                state.value = state.value.copy(canOpenCollections = available)
            }
        }
    }

    private fun loadSocial(onlyFailed: Boolean = false) {
        val current = state.value
        val id = current.account?.id ?: return
        if (id.isBlank() || id == ownId || ownId.isBlank()) return
        if (!current.relationshipBusy && (!onlyFailed || current.relationshipFailed)) loadRelationship(id)
        if (!current.familiarBusy && (!onlyFailed || current.familiarFailed)) loadFamiliar(id)
    }

    private fun loadRelationship(id: String) {
        state.value = state.value.copy(relationshipBusy = true, relationshipFailed = false)
        scope.launch {
            val result = request { relationships.load(id) }
            val current = state.value
            val before = current.relationship
            val relation = result.getOrNull() ?: before
            val account = current.account
            result.getOrNull()?.let { onFollowing(id, it.following) }
            if (before != relation) retryChange = null
            state.value = current.copy(
                account = if (account != null && before != null && relation != null) {
                    relationships.updateCounts(account, before, relation)
                } else account,
                relationship = relation,
                relationshipBusy = false,
                relationshipFailed = result.isFailure,
                changeFailed = retryChange != null,
                editFailed = current.editFailed && retryChange != null,
            )
            result.exceptionOrNull()?.let(onError)
        }
    }

    private fun loadFamiliar(id: String) {
        state.value = state.value.copy(familiarBusy = true, familiarFailed = false)
        scope.launch {
            val result = request { relationships.familiar(id) }
            state.value = state.value.copy(
                familiarFollowers = result.getOrNull() ?: state.value.familiarFollowers,
                familiarBusy = false,
                familiarFailed = result.isFailure,
            )
            result.exceptionOrNull()?.let(onError)
        }
    }

    private fun change(edit: Boolean = false, operation: suspend (String) -> Relationship) {
        val current = state.value
        val account = current.account ?: return
        val before = current.relationship ?: return
        if (current.relationshipBusy || current.relationshipFailed) return
        retryChange = null
        state.value = current.copy(relationshipBusy = true, changeFailed = false, editFailed = false)
        scope.launch {
            val result = request { operation(account.id).also { require(it.id == account.id) } }
            val after = result.getOrElse {
                retryChange = { change(edit, operation) }
                state.value = state.value.copy(relationshipBusy = false, changeFailed = true, editFailed = edit)
                onError(it)
                return@launch
            }
            onFollowing(account.id, after.following)
            state.value = state.value.copy(
                account = relationships.updateCounts(account, before, after),
                relationship = after,
                relationshipBusy = false,
                successCount = current.successCount + 1,
            )
        }
    }

    private suspend fun <T> request(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        runCatching {
            if (!sessionCurrent()) throw CancellationException("Profile session ended")
            block().also { if (!sessionCurrent()) throw CancellationException("Profile session ended") }
        }.onFailure { if (it is CancellationException) throw it }
    }
}
