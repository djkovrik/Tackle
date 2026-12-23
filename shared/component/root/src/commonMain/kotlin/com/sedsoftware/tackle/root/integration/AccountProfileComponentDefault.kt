package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.subscribe
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.FollowSettings
import com.sedsoftware.tackle.root.equivalentTo
import com.sedsoftware.tackle.statuslist.StatusListComponent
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
    private val openSection: (String, ProfileSection) -> Unit,
    private val feedHost: ProfileFeedHost,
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
    private val isCurrentRoute: () -> Boolean = { true },
    private val locales: () -> List<AppLocale> = { emptyList() },
    private val sessionCurrent: () -> Boolean = { true },
) : AccountProfileComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(address = address))
    override val model: Value<Model> = state

    private val feeds = mutableMapOf<ProfileSection, StatusListComponent>()
    override val retainedFeeds: Collection<StatusListComponent> get() = feeds.values

    private var movedScroll: Int? = null
    private var followIntent: Change? = null
    private var retryChange: (() -> Unit)? = null

    private fun active() = scope.isActive && sessionCurrent() && isCurrentRoute()

    init {
        var paused = false
        lifecycle.subscribe(
            onPause = { paused = true },
            onResume = {
                if (paused && sessionCurrent()) {
                    state.value = state.value.copy(visit = state.value.visit + 1, movedReturnPx = movedScroll)
                    movedScroll = null
                    loadSocial()
                }
                paused = false
            },
            onDestroy = { scope.cancel() },
        )
        refresh()
    }

    override fun onBack() {
        if (scope.isActive && isCurrentRoute()) close()
    }

    override fun onCollectionsClick() {
        if (!active()) return
        val current = state.value
        if (current.canOpenCollections) current.account?.let { openCollections(it.id) }
    }

    override fun onFeaturedTagClick(tag: String) {
        if (!active()) return
        val current = state.value
        if (tag in current.featuredTags) current.account?.let { openTag(it.id, tag) }
    }

    override fun onListsClick() {
        if (!active()) return
        val current = state.value
        if (current.canOpenLists) current.account?.let { onLists(it, current.relationship?.following == true) }
    }

    override fun onSafetyClick() {
        if (!active()) return
        val current = state.value
        if (current.canModerate && !current.relationshipBusy) current.account?.let(onSafety)
    }

    override fun onMovedClick(scrollPx: Int, visit: Int) {
        val target = state.value.destination ?: return
        if (!active() || movedScroll != null || visit != state.value.visit) return
        movedScroll = scrollPx
        feedHost.open(target.id, target.acct)
    }

    override fun onMovedRestored() {
        if (active()) state.value = state.value.copy(movedReturnPx = null)
    }

    override fun isCurrentSection(source: Model): Boolean {
        val current = state.value
        return active() && source.visit == current.visit && source.selection == current.selection && source.feed === current.feed
    }

    @OptIn(ExperimentalDecomposeApi::class)
    override fun onSectionClick(section: ProfileSection, source: Model) {
        if (!isCurrentSection(source)) return
        val current = state.value
        val id = current.account?.id ?: return
        when (section) {
            ProfileSection.FOLLOWERS, ProfileSection.FOLLOWING -> openSection(id, section)
            ProfileSection.ENDORSEMENTS -> Unit
            else -> {
                // Stop off-screen row actions and media, but keep the page store and its in-flight read.
                if (section != current.section) current.feed?.items?.setActiveItems { emptyMap() }
                val posts = section == ProfileSection.POSTS || section == ProfileSection.REPLIES
                state.value = current.copy(
                    section = section, postsMode = if (posts) section else current.postsMode,
                    selection = current.selection + 1, feed = feed(id, section),
                )
            }
        }
    }

    private fun feed(id: String, section: ProfileSection): StatusListComponent = feeds.getOrPut(section) {
        feedHost.create(childContext("Profile feed ${section.name}"), Timeline.Account(id, section)) { event ->
            val shared = event is ComponentOutput.SingleStatus.Updated || event is ComponentOutput.SingleStatus.Deleted ||
                event is ComponentOutput.Common.ErrorCaught
            val visible = state.value.section == section && isCurrentRoute()
            val valid = scope.isActive && sessionCurrent()
            if (valid && (shared || visible)) {
                feedHost.output(event)
            }
        }
    }

    override fun onRetry(source: Model) {
        val current = state.value
        if (source.visit != current.visit || source.fullAttempt != current.fullAttempt) return
        if (active() && current.failed && current.account == null) refresh()
    }

    override fun onCoverFailed(url: String) {
        val current = state.value
        if (scope.isActive && sessionCurrent() && current.account?.headerStatic == url) {
            state.value = current.copy(coverFailed = true)
        }
    }

    override fun onRetryRelationship(source: Model) {
        val current = state.value
        if (source.visit != current.visit || source.relationshipAttempt != current.relationshipAttempt) return
        if (active() && current.relationshipFailed && !current.relationshipBusy) current.account?.let { loadRelationship(it.id) }
    }

    override fun onRetryFamiliar(source: Model) {
        val current = state.value
        if (source.visit != current.visit || source.familiarAttempt != current.familiarAttempt) return
        if (active() && current.familiarFailed && !current.familiarBusy) current.account?.let { loadFamiliar(it.id) }
    }

    private fun accepts(source: Model): Boolean {
        val current = state.value
        return active() && !current.relationshipBusy && !source.relationshipBusy &&
            source.visit == current.visit && source.relationshipAttempt == current.relationshipAttempt &&
            source.followSettings === current.followSettings && source.relationship == current.relationship
    }

    override fun onFollow(source: Model) {
        val relation = source.relationship ?: return
        val account = source.account ?: return
        if (!accepts(source) || account.moved != null || account.suspended) return
        if (!relation.following && !relation.requested) change(Change.FOLLOW) { relationships.follow(it) }
    }

    override fun onUnfollow(source: Model) {
        val relation = source.relationship ?: return
        if (accepts(source) && (relation.following || relation.requested)) change(Change.WITHDRAW) { relationships.unfollow(it) }
    }

    override fun onOpenOptions(source: Model) {
        val relation = source.relationship ?: return
        if (!accepts(source) || source.followSettings != null) return
        if (source.relationshipFailed || !relation.following) return
        val attempt = source.relationshipAttempt + 1
        retryChange = null
        state.value = state.value.copy(
            followSettings = FollowSettings(relation.options), relationshipAttempt = attempt,
            changeFailed = false, editFailed = false, followFailed = false,
        )
        scope.launch {
            val languages = request {
                locales().filter { AccountProfileComponent.validCode(it.languageCode) }
                    .distinctBy { it.languageCode.lowercase() }.sortedBy { it.languageName.lowercase() }
            }.getOrDefault(emptyList())
            val current = state.value
            val form = current.followSettings ?: return@launch
            if (current.relationshipAttempt == attempt && languages != form.locales) {
                state.value = current.copy(followSettings = form.copy(locales = languages))
            }
        }
    }

    override fun onEditOptions(options: FollowOptions, source: Model) {
        val form = source.followSettings ?: return
        if (!accepts(source) || form.checking || source.relationshipFailed) return
        val edited = form.copy(draft = options, failed = false)
        if (edited.valid && edited != form) state.value = state.value.copy(followSettings = edited)
    }

    override fun onSaveOptions(source: Model) {
        val form = source.followSettings ?: return
        if (!accepts(source) || source.relationship?.following != true) return
        when {
            source.relationshipFailed -> onRetryRelationship(source)
            form.dirty && form.valid -> change(Change.SETTINGS) { relationships.follow(it, form.draft) }
        }
    }

    override fun onCloseOptions(source: Model) {
        if (!accepts(source) || source.followSettings == null) return
        state.value = state.value.copy(followSettings = null, relationshipAttempt = source.relationshipAttempt + 1)
    }

    override fun onRemoveFollower() {
        if (state.value.relationship?.followedBy == true) change(Change.REMOVE_FOLLOWER) { relationships.removeFollower(it) }
    }

    override fun onSaveNote(note: String) {
        if (state.value.relationship?.note != note) change(Change.NOTE) { relationships.saveNote(it, note) }
    }

    override fun onFamiliarClick(id: String) {
        if (!active()) return
        state.value.familiarFollowers.firstOrNull { it.id == id }?.let { feedHost.open(id, it.acct) }
    }

    override fun onRetryChange(source: Model) {
        if (!accepts(source) || !source.changeFailed) return
        retryChange?.invoke()
    }

    private fun refresh() {
        state.value = Model(address = address, visit = state.value.visit, fullAttempt = state.value.fullAttempt + 1)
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
            val loaded = result.getOrElse { error ->
                onError(error)
                Model(loading = false, failed = true, address = address)
            }
            state.value = loaded.copy(
                visit = state.value.visit,
                fullAttempt = state.value.fullAttempt,
                feed = loaded.account?.let { feed(it.id, ProfileSection.POSTS) },
            )
            loadSocial()
            val id = state.value.account?.takeIf { it.showFeatured }?.id
            if (!id.isNullOrBlank() && ownId.isNotBlank() && id != ownId) {
                scope.launch {
                    val tags = request { featuredTags(id) }.onFailure(onError).getOrDefault(emptyList())
                    state.value = state.value.copy(featuredTags = tags)
                }
            }
            if (!state.value.account?.id.isNullOrBlank()) {
                val available = request { supportsCollections() }.onFailure(onError).getOrDefault(false)
                state.value = state.value.copy(canOpenCollections = available)
            }
        }
    }

    private fun loadSocial() {
        val current = state.value
        val id = current.account?.id ?: return
        if (id.isBlank() || id == ownId || ownId.isBlank()) return
        if (!current.relationshipBusy) loadRelationship(id)
        if (!current.familiarBusy) loadFamiliar(id)
    }

    private fun loadRelationship(id: String) {
        state.value = state.value.copy(
            relationshipBusy = true, relationshipFailed = false, relationshipAttempt = state.value.relationshipAttempt + 1,
        )
        scope.launch {
            val result = request { relationships.load(id) }
            val current = state.value
            val before = current.relationship
            val relation = result.getOrNull() ?: before
            val account = current.account
            // A retained picker must not allow an add after an unverified withdrawal.
            if (result.isSuccess || current.followFailed) onFollowing(id, result.getOrNull()?.following == true)
            val form = current.followSettings
            val saved = form?.checking == true && result.getOrNull()?.let {
                it.following && form.draft.equivalentTo(it.options)
            } == true
            val applied = current.followFailed && confirmed(result.getOrNull())
            // An accepted request racing withdrawal needs fresh consent to unfollow.
            val superseded = before != null && relation != null && before.statusChanged(relation)
            if (superseded || (before != relation && !current.followFailed)) retryChange = null
            state.value = current.copy(
                account = if (account != null && before != null && relation != null) {
                    relationships.updateCounts(account, before, relation)
                } else account,
                relationship = relation,
                relationshipBusy = false,
                relationshipFailed = result.isFailure,
                followSettings = if (saved) null else form?.refreshed(result),
                followFailed = current.followFailed && retryChange != null,
                successCount = current.successCount + if (applied || saved) 1 else 0,
                changeFailed = retryChange != null,
                editFailed = current.editFailed && retryChange != null,
            )
            result.exceptionOrNull()?.let(onError)
        }
    }

    private fun loadFamiliar(id: String) {
        state.value = state.value.copy(
            familiarBusy = true, familiarFailed = false, familiarAttempt = state.value.familiarAttempt + 1,
        )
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

    private enum class Change { FOLLOW, WITHDRAW, SETTINGS, NOTE, REMOVE_FOLLOWER }

    private fun confirmed(relation: Relationship?): Boolean {
        relation ?: return false
        return when (followIntent) {
            Change.FOLLOW -> relation.following || relation.requested
            Change.WITHDRAW -> !relation.following && !relation.requested
            else -> false
        }
    }

    private fun change(kind: Change, operation: suspend (String) -> Relationship) {
        val current = state.value
        val account = current.account ?: return
        val before = current.relationship ?: return
        val settings = kind == Change.SETTINGS
        val follow = kind == Change.FOLLOW || kind == Change.WITHDRAW
        if (!active() || !current.relationshipAvailable || settings != (current.followSettings != null)) return
        retryChange = null
        followIntent = kind.takeIf { follow }
        // Revoke Add in every retained picker before the server can accept this operation.
        // The initiating profile can be popped while the response is pending.
        if (kind == Change.WITHDRAW) onFollowing(account.id, false)
        state.value = current.copy(
            relationshipBusy = true, changeFailed = false, editFailed = false, followFailed = false,
            relationshipAttempt = current.relationshipAttempt + 1,
            followSettings = current.followSettings?.copy(failed = false),
        )
        scope.launch {
            val result = request { operation(account.id).also { require(it.id == account.id) } }
            val after = result.getOrElse { error ->
                // Never capture a settings payload in the generic retry closure.
                if (!settings) retryChange = { change(kind, operation) }
                val verify = (follow || settings) && !error.definiteRejection()
                state.value = state.value.copy(
                    relationshipBusy = verify, changeFailed = !settings, editFailed = kind == Change.NOTE, followFailed = follow,
                    followSettings = current.followSettings?.copy(failed = true, checking = verify),
                )
                if (kind == Change.WITHDRAW && !verify) onFollowing(account.id, before.following)
                if (verify) loadRelationship(account.id) else onError(error)
                return@launch
            }
            onFollowing(account.id, after.following)
            state.value = state.value.copy(
                account = relationships.updateCounts(account, before, after),
                relationship = after,
                followSettings = null,
                relationshipBusy = false,
                successCount = current.successCount + if (!follow || confirmed(after)) 1 else 0,
            )
        }
    }

    // Check again on the main dispatcher even when the request failed. An old 401
    // must not end a newer session that happens to have the same credentials.
    private suspend fun <T> request(block: suspend () -> T): Result<T> {
        val result = withContext(dispatchers.io + relationships.requestContext) {
            ensureSession()
            runCatching { block() }.onFailure { if (it is CancellationException) throw it }
        }
        ensureSession()
        return result
    }

    private fun ensureSession() {
        if (!scope.isActive || !sessionCurrent()) throw CancellationException("Profile session ended")
    }
}

internal class ProfileFeedHost(
    val create: (ComponentContext, Timeline.Account, (ComponentOutput) -> Unit) -> StatusListComponent,
    val open: (String, String) -> Unit,
    private val dispatch: (ComponentOutput) -> Unit,
) {
    fun output(event: ComponentOutput) {
        when (event) {
            is ComponentOutput.SingleStatus.AuthorRequested -> open(event.accountId, "")
            is ComponentOutput.SingleStatus.MentionClicked -> open("", event.mention.removePrefix("@"))
            else -> dispatch(event)
        }
    }
}

private val rejectedWrites = setOf(400, 401, 403, 404, 409, 422, 429)

private fun Throwable.definiteRejection() = this is RemoteServerException && code in rejectedWrites

private fun FollowSettings.refreshed(result: Result<Relationship>): FollowSettings? {
    val relation = result.getOrNull() ?: return copy(checking = true, failed = true)
    return when {
        !relation.following -> null
        !dirty -> FollowSettings(relation.options, locales = locales)
        else -> copy(original = relation.options, checking = false)
    }
}

private fun Relationship.statusChanged(other: Relationship) = following != other.following || requested != other.requested
