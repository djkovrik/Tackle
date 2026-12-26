package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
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
import com.sedsoftware.tackle.root.ProfileFocus
import com.sedsoftware.tackle.root.ProfileList
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.root.DetailAction
import com.sedsoftware.tackle.root.DetailNotice
import com.sedsoftware.tackle.root.DetailPage
import com.sedsoftware.tackle.root.FollowSettings
import com.sedsoftware.tackle.root.ProfileDetail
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
    private val blockedReaders: Set<String> = emptySet(),
    sessionRevision: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    private val sessionCurrent: () -> Boolean = { true },
) : AccountProfileComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(address = address))
    override val model: Value<Model> = state

    private val feeds = mutableMapOf<ProfileSection, StatusListComponent>()
    override val retainedFeeds: Collection<StatusListComponent> get() = feeds.values

    private var pendingFocus: ProfileFocus? = null
    private var movedScroll: Int? = null
    private var followIntent: Change? = null
    private var retryChange: (() -> Unit)? = null
    private var blockRevision = 0

    private fun active() = scope.isActive && sessionCurrent() && isCurrentRoute()

    init {
        val back = BackCallback { onBack() }
        val subscription = state.subscribe { back.isEnabled = it.detail != null || it.profileList != null }
        backHandler.register(back)
        var paused = false
        lifecycle.subscribe(
            onPause = { paused = true },
            onResume = {
                if (paused && sessionCurrent()) {
                    state.value = state.value.copy(
                        visit = state.value.visit + 1, movedReturnPx = movedScroll, returnFocus = pendingFocus?.takeUnless {
                            it.list == ProfileList.FAMILIAR && state.value.familiarFollowers.isEmpty()
                        },
                    )
                    pendingFocus = null
                    movedScroll = null
                    loadSocial()
                }
                paused = false
            },
            onDestroy = {
                subscription.cancel()
                backHandler.unregister(back)
                scope.cancel()
            },
        )
        if (sessionRevision != null) scope.launch {
            sessionRevision.collect {
                if (!sessionCurrent()) {
                    pendingFocus = null
                    state.value = state.value.copy(
                        familiarFollowers = emptyList(), featuredTags = emptyList(), profileList = null, returnFocus = null,
                    )
                    if (state.value.relationship == null) return@collect
                    val current = state.value
                    retryChange = null
                    state.value = current.copy(
                        detail = null, notice = null, followSettings = null,
                        relationship = current.relationship?.copy(note = ""),
                        relationshipBusy = false, relationshipFailed = true,
                        relationshipAttempt = current.relationshipAttempt + 1,
                    )
                }
            }
        }
        refresh()
    }

    override fun onBack() {
        if (!scope.isActive || !isCurrentRoute()) return
        if (state.value.profileList != null && sessionCurrent()) {
            onProfileList(null, state.value)
        } else if (state.value.detail != null && sessionCurrent()) {
            onDetail(DetailAction.BACK, state.value)
        } else {
            close()
        }
    }

    override fun onCollectionsClick() {
        if (!active()) return
        val current = state.value
        if (current.canOpenCollections) current.account?.let { openCollections(it.id) }
    }

    private fun acceptsList(source: Model): Boolean {
        val current = state.value
        return isCurrentSection(source) && pendingFocus == null && current.detail == null && current.followSettings == null &&
            current.listRevision == source.listRevision && current.profileList == source.profileList
    }

    override fun onProfileList(list: ProfileList?, source: Model) {
        if (!acceptsList(source)) return
        val current = state.value
        val allowed = when (list) {
            null -> current.profileList != null
            ProfileList.TAGS -> current.profileList == null && current.featuredTags.isNotEmpty()
            ProfileList.FAMILIAR -> current.profileList == null && current.familiarFollowers.size > 1 &&
                source.familiarFollowers == current.familiarFollowers
        }
        if (allowed) state.value = current.copy(
            profileList = list, listRevision = current.listRevision + 1,
            returnFocus = current.profileList?.let { ProfileFocus(it, null) },
        )
    }

    override fun onProfileFocusRestored(source: Model) {
        if (acceptsList(source) && source.returnFocus === state.value.returnFocus) {
            state.value = state.value.copy(returnFocus = null)
        }
    }

    override fun onFeaturedTagClick(tag: String, source: Model, offset: Int) {
        if (!acceptsList(source) || source.profileList == ProfileList.FAMILIAR) return
        val current = state.value
        val id = current.account?.id ?: return
        if (tag in current.featuredTags && tag in source.featuredTags) {
            pendingFocus = ProfileFocus(ProfileList.TAGS, tag, offset)
            openTag(id, tag)
        }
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
        if (!isCurrentSection(source) || source.feed == null) return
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
        val posts = feedHost.create(childContext("Profile feed ${section.name}"), Timeline.Account(id, section)) { event ->
            val shared = event is ComponentOutput.SingleStatus.Updated || event is ComponentOutput.SingleStatus.Deleted ||
                event is ComponentOutput.Common.ErrorCaught
            val visible = state.value.feed != null && state.value.section == section && isCurrentRoute()
            val valid = scope.isActive && sessionCurrent()
            if (valid && (shared || visible)) {
                feedHost.output(event)
            }
        }
        object : StatusListComponent by posts {
            override fun onPullToRefresh() {
                val current = state.value
                if (!active() || current.feed !== this || current.profileList != null) return
                posts.onPullToRefresh()
                // A pending follow can be decided remotely while this profile stays open.
                if (current.detail == null && current.followSettings == null) loadSocial()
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
        return active() && current.profileList == null && current.listRevision == source.listRevision &&
            !current.relationshipBusy && !source.relationshipBusy &&
            source.visit == current.visit && source.relationshipAttempt == current.relationshipAttempt &&
            source.detail === current.detail && source.followSettings === current.followSettings &&
            source.relationship == current.relationship
    }

    override fun onFollow(source: Model) {
        val relation = source.relationship?.takeUnless { it.blocking } ?: return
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
        if (!accepts(source) || source.followSettings != null || source.detail != null) return
        if (source.relationshipFailed || !relation.following) return
        val attempt = source.relationshipAttempt + 1
        retryChange = null
        state.value = state.value.copy(
            followSettings = FollowSettings(relation.options), relationshipAttempt = attempt,
            changeFailed = false, notice = null, followFailed = false,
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

    override fun onEditNote(text: String, source: Model) {
        val form = source.detail ?: return
        if (!accepts(source) || form.page != DetailPage.NOTE) return
        if (form.checking || source.relationshipFailed || text == form.draft) return
        state.value = state.value.copy(detail = form.copy(draft = text, failed = false, deleting = false))
    }

    override fun onDetail(action: DetailAction, source: Model) {
        if (!accepts(source)) return
        val current = state.value
        val saved = current.relationship?.note ?: return
        val form = current.detail
        if (form == null) return openDetail(action, current, saved)
        when (action) {
            DetailAction.BACK -> {
                val next = when {
                    form.page == DetailPage.DELETE || form.page == DetailPage.DISCARD -> form.copy(page = DetailPage.NOTE)
                    form.page == DetailPage.NOTE && form.draft != saved -> form.copy(page = DetailPage.DISCARD)
                    else -> null
                }
                state.value = current.copy(detail = next)
            }
            DetailAction.DELETE_NOTE -> if (form.page == DetailPage.NOTE && saved.isNotEmpty() && !form.checking) {
                state.value = current.copy(detail = form.copy(page = DetailPage.DELETE))
            }
            DetailAction.CONFIRM -> confirmDetail(current, form, saved)
            else -> Unit
        }
    }

    private fun openDetail(action: DetailAction, current: Model, saved: String) {
        if (!current.canOpenDetail) return
        val opened = when {
            action == DetailAction.REMOVE_FOLLOWER && current.canRemoveFollower -> ProfileDetail(DetailPage.REMOVE)
            action == DetailAction.OPEN_NOTE -> ProfileDetail(DetailPage.NOTE, saved)
            action == DetailAction.OPEN_ROW && saved.isNotEmpty() -> ProfileDetail(DetailPage.NOTE, saved, fromRow = true)
            else -> return
        }
        state.value = current.copy(detail = opened, notice = null, relationshipAttempt = current.relationshipAttempt + 1)
    }

    private fun confirmDetail(current: Model, form: ProfileDetail, saved: String) {
        when {
            form.page == DetailPage.DISCARD -> state.value = current.copy(detail = null)
            form.checking || current.relationshipFailed -> onRetryRelationship(current)
            form.page == DetailPage.REMOVE && current.relationship?.followedBy == true ->
                change(Change.REMOVE_FOLLOWER) { relationships.removeFollower(it) }
            form.page == DetailPage.DELETE && saved.isNotEmpty() -> change(Change.DELETE) { relationships.saveNote(it, "") }
            form.page == DetailPage.NOTE && form.canSave(saved) -> {
                if (form.draft.isBlank()) state.value = current.copy(detail = form.copy(page = DetailPage.DELETE))
                else change(Change.NOTE) { relationships.saveNote(it, form.draft) }
            }
        }
    }

    override fun onFamiliarClick(id: String, source: Model, offset: Int) {
        if (!acceptsList(source) || source.profileList == ProfileList.TAGS) return
        val current = state.value
        if (source.familiarFollowers != current.familiarFollowers) return
        current.familiarFollowers.firstOrNull { it.id == id }?.let {
            pendingFocus = ProfileFocus(ProfileList.FAMILIAR, id, offset)
            feedHost.open(id, it.acct)
        }
    }

    override fun onRetryChange(source: Model) {
        if (!accepts(source) || source.detail != null || !source.changeFailed) return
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
                // A public account timeline may contain posts even when the viewer blocks its author.
                feed = loaded.account?.takeUnless { loaded.canModerate }?.let { feed(it.id, ProfileSection.POSTS) },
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

    private fun loadRelationship(id: String, confirmingFollow: Boolean = false) {
        val revision = blockRevision
        state.value = state.value.copy(
            relationshipBusy = true, relationshipWriting = false, relationshipFailed = false,
            relationshipAttempt = state.value.relationshipAttempt + 1,
        )
        scope.launch {
            val snapshot = state.value
            val result = request {
                val response = relationships.load(id)
                response.checkedNote(snapshot)
            }
            if (revision != blockRevision) return@launch
            val current = state.value
            val before = current.relationship
            val relation = result.getOrNull() ?: before
            val account = current.account
            // A retained picker must not allow an add after an unverified withdrawal.
            if (result.isSuccess || current.followFailed) onFollowing(id, result.getOrNull()?.following == true)
            val form = current.followSettings
            val saved = form?.confirmedBy(result.getOrNull()) == true
            val detail = current.detail
            val verified = detail?.checking == true && result.getOrNull()?.let(detail::confirmedBy) == true
            val applied = (confirmingFollow || current.followFailed) && confirmed(result.getOrNull())
            // An accepted request racing withdrawal needs fresh consent to unfollow.
            val superseded = before != null && relation != null && before.statusChanged(relation)
            if (superseded || (before != relation && !current.followFailed)) retryChange = null
            state.value = current.copy(
                account = if (account != null && before != null && relation != null) {
                    relationships.updateCounts(account, before, relation)
                } else account,
                relationship = relation,
                feed = visibleFeed(relation, current.section),
                relationshipBusy = false,
                relationshipFailed = result.isFailure,
                followSettings = if (saved) null else form?.refreshed(result),
                followFailed = current.followFailed && retryChange != null,
                successCount = current.successCount + if (applied || saved || verified) 1 else 0,
                changeFailed = retryChange != null,
                notice = if (verified) detail?.notice() else null,
                detail = detail?.refreshed(result, verified),
            )
            refreshAccess(before, relation)
            result.exceptionOrNull()?.let(onError)
        }
    }

    private fun visibleFeed(relation: Relationship?, section: ProfileSection): StatusListComponent? =
        if (relation != null && !relation.blocking) feed(relation.id, section) else null

    private fun refreshAccess(before: Relationship?, after: Relationship?) {
        if (before == null || after == null) return
        if (before.following == after.following && before.blocking == after.blocking) return
        // Every retained section can contain followers-only posts or obsolete quote permissions.
        retainedFeeds.forEach { it.refreshAfterSafetyChange() }
    }

    override fun onReaderBlocksChanged(accountId: String) {
        if (!scope.isActive || !sessionCurrent()) return
        val current = state.value.withReaders(state.value.familiarFollowers)
        // Apply the confirmed block before returning from Safety, even if the next read fails.
        state.value = if (current.account?.id == accountId) {
            blockRevision++
            retryChange = null
            current.copy(
                feed = null, relationship = (current.relationship ?: Relationship(accountId)).copy(blocking = true),
                relationshipBusy = false, relationshipWriting = false, relationshipAttempt = current.relationshipAttempt + 1,
                followSettings = null, detail = null, changeFailed = false, followFailed = false,
            )
        } else current
    }

    private fun Model.withReaders(response: List<Account>): Model {
        val readers = response.filterNot { it.id in blockedReaders }
        val close = profileList == ProfileList.FAMILIAR && readers.isEmpty()
        return copy(
            familiarFollowers = readers,
            profileList = if (close) null else profileList,
            returnFocus = returnFocus?.takeUnless { it.list == ProfileList.FAMILIAR && readers.isEmpty() },
        )
    }

    private fun loadFamiliar(id: String) {
        state.value = state.value.copy(
            familiarBusy = true, familiarFailed = false, familiarAttempt = state.value.familiarAttempt + 1,
        )
        scope.launch {
            val result = request { relationships.familiar(id) }
            val current = state.value
            state.value = current.withReaders(result.getOrNull() ?: current.familiarFollowers).copy(
                familiarBusy = false,
                familiarFailed = result.isFailure,
            )
            result.exceptionOrNull()?.let(onError)
        }
    }

    private enum class Change { FOLLOW, WITHDRAW, SETTINGS, NOTE, DELETE, REMOVE_FOLLOWER }

    private fun confirmed(relation: Relationship?): Boolean {
        relation ?: return false
        return when (followIntent) {
            Change.FOLLOW -> relation.following || relation.requested
            Change.WITHDRAW -> !relation.following && !relation.requested
            else -> false
        }
    }

    private fun change(kind: Change, operation: suspend (String) -> Relationship) {
        val revision = blockRevision
        val current = state.value
        val account = current.account ?: return
        val before = current.relationship ?: return
        val settings = kind == Change.SETTINGS
        val follow = kind == Change.FOLLOW || kind == Change.WITHDRAW
        val detail = current.detail?.copy(deleting = kind == Change.DELETE, failed = false)
        val conflicting = (follow || settings) && detail != null
        val unavailable = !active() || !current.relationshipAvailable
        if (unavailable || settings != (current.followSettings != null) || conflicting) return
        retryChange = null
        followIntent = kind.takeIf { follow }
        // Revoke Add in every retained picker before the server can accept this operation.
        // The initiating profile can be popped while the response is pending.
        if (kind == Change.WITHDRAW) onFollowing(account.id, false)
        state.value = current.copy(
            relationshipBusy = true, relationshipWriting = true, changeFailed = false, notice = null, followFailed = false,
            relationshipAttempt = current.relationshipAttempt + 1,
            detail = detail,
            followSettings = current.followSettings?.copy(failed = false),
        )
        scope.launch {
            val result = request {
                val receipt = operation(account.id)
                require(receipt.id == account.id)
                receipt.applyTo(before, detail, kind)
            }
            if (revision != blockRevision) return@launch
            val after = result.getOrElse { error ->
                // Never capture a settings payload in the generic retry closure.
                if (follow) retryChange = { change(kind, operation) }
                val verify = !error.definiteRejection()
                state.value = state.value.copy(
                    relationshipBusy = verify, relationshipWriting = false, changeFailed = follow, followFailed = follow,
                    detail = detail?.copy(
                        page = if (detail.deleting) DetailPage.NOTE else detail.page, failed = true, checking = verify,
                    ),
                    followSettings = current.followSettings?.copy(failed = true, checking = verify),
                )
                if (kind == Change.WITHDRAW && !verify) onFollowing(account.id, before.following)
                if (verify) loadRelationship(account.id) else onError(error)
                return@launch
            }
            if (kind == Change.FOLLOW && relationships.needsFollowCheck(account, after)) {
                loadRelationship(account.id, confirmingFollow = true)
                return@launch
            }
            if (detail == null) onFollowing(account.id, after.following)
            state.value = state.value.copy(
                account = relationships.updateCounts(account, before, after),
                relationship = after,
                feed = state.value.feed.takeUnless { after.blocking },
                detail = null, notice = detail?.notice(),
                followSettings = null,
                relationshipBusy = false, relationshipWriting = false,
                successCount = current.successCount + if (!follow || confirmed(after)) 1 else 0,
            )
            refreshAccess(before, after)
        }
    }

    // A private write cannot authorize a change of subscription or settings.
    private fun Relationship.applyTo(before: Relationship, detail: ProfileDetail?, kind: Change): Relationship =
        when {
            detail == null -> if (noteProvided) this else copy(note = before.note)
            !detail.confirmedBy(this) -> error("Unconfirmed profile change")
            kind == Change.REMOVE_FOLLOWER -> before.copy(followedBy = false)
            else -> before.copy(note = note)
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

private fun FollowSettings.confirmedBy(relation: Relationship?): Boolean =
    checking && relation?.following == true && draft.equivalentTo(relation.options)

private fun FollowSettings.refreshed(result: Result<Relationship>): FollowSettings? {
    val relation = result.getOrNull() ?: return copy(checking = true, failed = true)
    return when {
        !relation.following -> null
        !dirty -> FollowSettings(relation.options, locales = locales)
        else -> copy(original = relation.options, checking = false)
    }
}

private fun Relationship.statusChanged(other: Relationship) = following != other.following || requested != other.requested

private fun Relationship.checkedNote(snapshot: AccountProfileComponent.Model): Relationship {
    if (noteProvided) return this
    val previous = snapshot.relationship?.note.orEmpty()
    // Missing data cannot confirm a clear or erase a private note during an unrelated refresh.
    if (snapshot.detail?.page == DetailPage.REMOVE) return copy(note = previous)
    check(snapshot.detail == null && previous.isEmpty())
    return this
}

private fun ProfileDetail.refreshed(result: Result<Relationship>, verified: Boolean): ProfileDetail? = when {
    verified || (page == DetailPage.REMOVE && result.getOrNull()?.followedBy == false) -> null
    checking && result.isSuccess -> copy(checking = false)
    else -> this
}

private fun ProfileDetail.notice() = when {
    page == DetailPage.REMOVE -> DetailNotice.REMOVED
    deleting -> DetailNotice.DELETED
    else -> DetailNotice.SAVED
}
