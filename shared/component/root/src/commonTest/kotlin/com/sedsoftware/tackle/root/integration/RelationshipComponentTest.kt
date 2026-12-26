package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.DetailAction
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class RelationshipComponentTest : ComponentTest<AccountProfileComponent>() {
    private val api = mock<AuthorizedApi>()
    private val posts = mock<StatusListComponent> {
        every { onPullToRefresh() } returns Unit
        every { refreshAfterSafetyChange() } returns Unit
    }
    private var account = ReplyFixtures.status.account
    private val id = account.id
    private val initial = Relationship(id)
    private var ownId = "me"
    private var collectionsAvailable = false
    private val collectionTargets = mutableListOf<String>()
    private val safetyTargets = mutableListOf<String>()
    private val failure = TackleException.RemoteServerException(null, 503, null)
    private val errors = mutableListOf<Throwable>()
    private val model get() = component.model.value

    override fun createComponent(): AccountProfileComponent = AccountProfileComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        ownId = ownId,
        supportsCollections = { collectionsAvailable },
        openCollections = { collectionTargets.add(it) },
        onSafety = { safetyTargets.add(it.id) },
        relationships = RelationshipManager(api),
        address = account.acct,
        load = { account },
        openSection = { _, _ -> },
        feedHost = ProfileFeedHost({ _, _, _ -> posts }, { _, _ -> }, {}),
        close = {},
        onError = { errors.add(it) },
    )

    @BeforeTest
    fun arrange() {
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        everySuspend { api.getFamiliarFollowers(id) } returns emptyList()
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun collectionsUnavailableWithoutCapability() = runTest {
        setUp()
        component.onCollectionsClick()
        assertThat(model.canOpenCollections).isEqualTo(false)
        assertThat(collectionTargets).isEmpty()
    }

    @Test
    fun collectionsUseTheViewedAccountId() = runTest {
        collectionsAvailable = true
        setUp()
        assertThat(model.canOpenCollections).isEqualTo(true)
        component.onCollectionsClick()
        assertThat(collectionTargets).isEqualTo(listOf(id))
    }

    @Test
    fun collectionsAlsoOpenForOwnProfile() = runTest {
        collectionsAvailable = true
        ownId = id
        setUp()
        assertThat(model.canOpenCollections).isEqualTo(true)
        component.onCollectionsClick()
        assertThat(collectionTargets).isEqualTo(listOf(id))
    }

    @Test
    fun safetyUnavailableOnOwnProfile() = runTest {
        ownId = id
        setUp()
        assertThat(model.canModerate).isEqualTo(false)
        component.onSafetyClick()
        assertThat(safetyTargets).isEmpty()
    }

    @Test
    fun blockedRemoteProfileKeepsSafetyAvailableWithoutExposingFeedsOrFollowing() = runTest {
        account = account.copy(acct = "writer@remote.example")
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(blocking = true))
        setUp()
        assertThat(model.feed).isNull()
        for (section in listOf(ProfileSection.MEDIA, ProfileSection.PINNED, ProfileSection.REPLIES, ProfileSection.POSTS)) {
            component.onSectionClick(section)
            assertThat(model.feed).isNull()
        }
        component.onFollow()
        verifySuspend(exactly(0)) { api.follow(any(), any()) }
        component.onSafetyClick()
        assertThat(safetyTargets).isEqualTo(listOf(id))
    }

    @Test
    fun lateRefreshCannotUndoAConfirmedBlockWhenTheResumeReadFails() = runTest {
        account = account.copy(acct = "writer@remote.example")
        setUp()
        val older = CompletableDeferred<List<Relationship>>()
        everySuspend { api.getRelationships(listOf(id)) } calls { older.await() }
        requireNotNull(model.feed).onPullToRefresh()
        assertThat(model.relationshipBusy).isEqualTo(true)

        lifecycle.pause()
        component.onReaderBlocksChanged(id)
        assertThat(model.feed).isNull()
        assertThat(model.relationship?.blocking).isEqualTo(true)
        everySuspend { api.getRelationships(listOf(id)) } throws failure
        lifecycle.resume()
        assertThat(model.relationshipFailed).isEqualTo(true)
        assertThat(model.feed).isNull()

        older.complete(listOf(initial))
        assertThat(model.relationship?.blocking).isEqualTo(true)
        assertThat(model.relationshipFailed).isEqualTo(true)
        assertThat(model.feed).isNull()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        component.onRetryRelationship()
        assertThat(model.relationshipFailed).isEqualTo(false)
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.feed).isNotNull()
        verifySuspend(exactly(4)) { api.getRelationships(listOf(id)) }
    }

    @Test
    fun returningFromSafetyHidesRetainedFeedUntilAnUnblockIsConfirmed() = runTest {
        account = account.copy(acct = "writer@remote.example")
        setUp()
        val beforeBlock = model
        assertThat(beforeBlock.feed).isNotNull()
        component.onSafetyClick()
        lifecycle.pause()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(blocking = true))
        lifecycle.resume()
        assertThat(model.feed).isNull()
        component.onSectionClick(ProfileSection.MEDIA, beforeBlock)
        component.onFollow(beforeBlock)
        assertThat(model.feed).isNull()
        verifySuspend(exactly(0)) { api.follow(any(), any()) }

        component.onSafetyClick()
        assertThat(safetyTargets).isEqualTo(listOf(id, id))
        lifecycle.pause()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        lifecycle.resume()
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.feed).isNotNull()
        assertThat(errors).isEmpty()
    }

    @Test
    fun returningFromSafetyRefreshesTheRelationshipAfterABlock() = runTest {
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(following = true))
        setUp()
        assertThat(model.canModerate).isEqualTo(true)
        component.onSafetyClick()
        assertThat(safetyTargets).isEqualTo(listOf(id))
        lifecycle.pause()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        lifecycle.resume()
        assertThat(model.relationship).isEqualTo(initial)
        verifySuspend(exactly(2)) { api.getRelationships(listOf(id)) }
        verify(exactly(1)) { posts.refreshAfterSafetyChange() }
    }

    @Test
    fun refreshingPostsShowsDeclinedThenApprovedRequestsOnTheSameProfile() = runTest {
        val requested = initial.copy(requested = true)
        val approved = initial.copy(following = true)
        everySuspend { api.follow(id, null) } returns requested
        setUp()
        val feed = requireNotNull(model.feed)
        component.onFollow()
        assertThat(model.relationship).isEqualTo(requested)
        feed.onPullToRefresh()
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount)

        component.onFollow()
        assertThat(model.relationship).isEqualTo(requested)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(approved)
        feed.onPullToRefresh()
        assertThat(model.relationship).isEqualTo(approved)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount + 1)
        verify(exactly(2)) { posts.onPullToRefresh() }
        verify(exactly(1)) { posts.refreshAfterSafetyChange() }
        verifySuspend(exactly(2)) { api.follow(id, null) }
        verifySuspend(exactly(0)) { api.unfollow(id) }
    }

    @Test
    fun openRemoteFollowWaitsForConfirmationBeforeGrantingAccess() = runTest {
        account = account.copy(acct = "writer@remote.example", locked = false)
        val following = initial.copy(following = true)
        val pending = initial.copy(requested = true)
        val check = CompletableDeferred<List<Relationship>>()
        everySuspend { api.follow(id, null) } returns following
        setUp()
        everySuspend { api.getRelationships(listOf(id)) } calls { check.await() }

        component.onFollow()
        assertThat(model.relationshipBusy).isEqualTo(true)
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.successCount).isEqualTo(0)
        component.onFollow()
        check.complete(listOf(pending))
        assertThat(model.relationship).isEqualTo(pending)
        assertThat(model.successCount).isEqualTo(1)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount)
        verify(exactly(0)) { posts.refreshAfterSafetyChange() }

        everySuspend { api.getRelationships(listOf(id)) } returns listOf(following)
        requireNotNull(model.feed).onPullToRefresh()
        assertThat(model.relationship).isEqualTo(following)
        assertThat(model.successCount).isEqualTo(1)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount + 1)
        verify(exactly(1)) { posts.refreshAfterSafetyChange() }
        verifySuspend(exactly(1)) { api.follow(id, null) }
    }

    @Test
    fun openRemoteFollowUsesTheConfirmedRelationshipWhenAlreadyAccepted() = runTest {
        account = account.copy(acct = "writer@remote.example", locked = false)
        val following = initial.copy(following = true)
        val confirmed = following.copy(followedBy = true)
        everySuspend { api.follow(id, null) } returns following
        setUp()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(confirmed)

        component.onFollow()
        assertThat(model.relationship).isEqualTo(confirmed)
        assertThat(model.relationshipBusy).isEqualTo(false)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount + 1)
        verify(exactly(1)) { posts.refreshAfterSafetyChange() }
        verifySuspend(exactly(2)) { api.getRelationships(listOf(id)) }
        verifySuspend(exactly(1)) { api.follow(id, null) }
    }

    @Test
    fun failedRemoteFollowConfirmationRetriesOnlyTheRelationshipRead() = runTest {
        account = account.copy(acct = "writer@remote.example", locked = false)
        val pending = initial.copy(requested = true)
        everySuspend { api.follow(id, null) } returns initial.copy(following = true)
        setUp()
        everySuspend { api.getRelationships(listOf(id)) } throws failure

        component.onFollow()
        assertThat(model.relationshipFailed).isEqualTo(true)
        assertThat(model.changeFailed).isEqualTo(false)
        assertThat(model.followFailed).isEqualTo(false)
        assertThat(model.relationshipBusy).isEqualTo(false)
        assertThat(model.relationshipWriting).isEqualTo(false)
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(errors).isEqualTo(listOf(failure))
        component.onFollow()
        component.onRetryChange()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(pending)
        component.onRetryRelationship()
        assertThat(model.relationshipFailed).isEqualTo(false)
        assertThat(model.relationship).isEqualTo(pending)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount)
        verify(exactly(0)) { posts.refreshAfterSafetyChange() }
        verifySuspend(exactly(1)) { api.follow(id, null) }
        verifySuspend(exactly(3)) { api.getRelationships(listOf(id)) }
    }

    @Test
    fun changingFollowOptionsUsesTheServerResultAndDoesNotCountAsANewFollower() = runTest {
        val following = initial.copy(following = true)
        val options = FollowOptions(reblogs = false, notify = true, languages = listOf("en", "ru"))
        val saved = following.copy(options = options.copy(languages = listOf("ru", "en")))
        everySuspend { api.follow(id, null) } returns following
        everySuspend { api.follow(id, options) } returns saved
        everySuspend { api.unfollow(id) } returns initial
        setUp()
        component.onOpenOptions(model)
        component.onEditOptions(options, model)
        component.onSaveOptions(model)
        verifySuspend(exactly(0)) { api.follow(any(), any()) }
        component.onFollow()
        assertThat(model.relationship).isEqualTo(following)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount + 1)
        component.onOpenOptions(model)
        component.onEditOptions(options, model)
        component.onSaveOptions(model)
        assertThat(model.relationship).isEqualTo(saved)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount + 1)
        repeat(2) { component.onUnfollow() }
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount)
        verifySuspend(exactly(1)) { api.unfollow(id) }
        verify(exactly(2)) { posts.refreshAfterSafetyChange() }
        assertThat(errors).isEmpty()
    }

    @Test
    fun unverifiedSaveRetriesOnlyTheReadUntilConfirmed() = runTest {
        val original = FollowOptions(reblogs = false, notify = true, languages = listOf("ru", "zz"))
        val following = initial.copy(following = true, options = original)
        val changed = original.copy(notify = false, languages = emptyList())
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(following)
        everySuspend { api.follow(id, changed) } throws failure
        setUp()
        component.onOpenOptions(model)
        val old = model
        component.onEditOptions(changed, model)
        everySuspend { api.getRelationships(listOf(id)) } throws failure
        component.onSaveOptions(model)
        val uncertain = model
        assertThat(model.followSettings?.checking).isEqualTo(true)
        assertThat(model.canOpenLists).isEqualTo(false)
        component.onRetryChange()
        component.onEditOptions(original, model)
        component.onCloseOptions(old)
        assertThat(model.followSettings?.draft).isEqualTo(changed)
        val saved = following.copy(options = changed)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(saved)
        repeat(2) { component.onSaveOptions(uncertain) }
        assertThat(model.followSettings).isNull()
        assertThat(model.relationship).isEqualTo(saved)
        verifySuspend(exactly(1)) { api.follow(any(), any()) }
        verifySuspend(exactly(3)) { api.getRelationships(listOf(id)) }
    }

    @Test
    fun changedDraftInvalidatesRetryEvenAfterRestoringTheSameValues() = runTest {
        val following = initial.copy(following = true)
        val draft = FollowOptions(notify = true, languages = listOf("zz"))
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(following)
        everySuspend { api.follow(id, draft) } throws failure
        setUp()
        component.onOpenOptions(model)
        component.onEditOptions(draft.copy(languages = listOf("bad")), model)
        component.onSaveOptions(model)
        verifySuspend(exactly(0)) { api.follow(any(), any()) }
        component.onEditOptions(draft, model)
        component.onSaveOptions(model)
        val failed = model
        assertThat(failed.followSettings?.failed).isEqualTo(true)
        assertThat(failed.followSettings?.checking).isEqualTo(false)
        component.onEditOptions(draft.copy(reblogs = false), model)
        component.onEditOptions(draft, model)
        component.onSaveOptions(failed)
        component.onRetryChange()
        assertThat(model.followSettings?.failed).isEqualTo(false)
        verifySuspend(exactly(1)) { api.follow(id, draft) }
        everySuspend { api.follow(id, draft) } returns following.copy(options = draft)
        val edited = model
        repeat(2) { component.onSaveOptions(edited) }
        // The preceding verification consumed the first call. Only the fresh submit may write again.
        verifySuspend(exactly(1)) { api.follow(id, draft) }
        assertThat(model.relationship?.options).isEqualTo(draft)
    }

    @Test
    fun lostWithdrawalReceiptAndStaleActionNeverRepeatAfterRead() = runTest {
        val pending = initial.copy(requested = true, followedBy = true)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(pending)
        everySuspend { api.unfollow(id) } throws failure
        setUp()
        val before = model
        component.onOpenOptions(before)
        assertThat(model.followSettings).isNull()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(followedBy = true))
        component.onUnfollow(before)
        component.onRetryChange()
        assertThat(model.relationship?.requested).isEqualTo(false)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount)
        everySuspend { api.follow(id, null) } returns pending
        component.onFollow()
        component.onUnfollow(before)
        assertThat(model.relationship).isEqualTo(pending)
        verifySuspend(exactly(1)) { api.unfollow(id) }
    }

    @Test
    fun acceptedRequestRacingWithdrawalNeedsNewConsentAndDoesNotCountAsSaved() = runTest {
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(requested = true))
        everySuspend { api.unfollow(id) } throws failure
        setUp()
        val pending = model
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(following = true))
        component.onUnfollow(pending)
        component.onRetryChange()
        component.onUnfollow(pending)
        assertThat(model.successCount).isEqualTo(0)
        assertThat(model.followFailed).isEqualTo(false)
        assertThat(model.relationship?.following).isEqualTo(true)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount + 1)
        verifySuspend(exactly(1)) { api.unfollow(id) }
    }

    @Test
    fun lostUnfollowReceiptInvalidatesPostsWhenVerificationConfirmsAccessChanged() = runTest {
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(following = true))
        everySuspend { api.unfollow(id) } throws failure
        setUp()
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        component.onUnfollow()
        assertThat(model.relationship).isEqualTo(initial)
        verify(exactly(1)) { posts.refreshAfterSafetyChange() }
        verifySuspend(exactly(1)) { api.unfollow(id) }
    }

    @Test
    fun cancellationOfPendingRequestDoesNotDecrementFollowerCount() = runTest {
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial.copy(requested = true))
        everySuspend { api.unfollow(id) } returns initial
        setUp()
        component.onFollow()
        component.onUnfollow()
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.account?.followersCount).isEqualTo(account.followersCount)
        verifySuspend(exactly(0)) { api.follow(any(), any()) }
        verify(exactly(0)) { posts.refreshAfterSafetyChange() }
    }

    @Test
    fun removingFollowerKeepsMySubscription() = runTest {
        val mutual = initial.copy(followedBy = true, following = true)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(mutual)
        everySuspend { api.removeFollower(id) } returns mutual.copy(followedBy = false)
        setUp()
        component.onDetail(DetailAction.REMOVE_FOLLOWER, model)
        val confirmation = model
        repeat(2) { component.onDetail(DetailAction.CONFIRM, confirmation) }
        assertThat(model.relationship).isEqualTo(mutual.copy(followedBy = false))
        assertThat(model.account?.followingCount).isEqualTo(account.followingCount - 1)
        verifySuspend(exactly(1)) { api.removeFollower(id) }
        verifySuspend(exactly(0)) { api.unfollow(any()) }
    }

    @Test
    fun failedNoteRetainsOldNoteUntilSuccessfulRetryAndCanBeCleared() = runTest {
        val saved = initial.copy(note = "old")
        val updated = initial.copy(note = "new")
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(saved)
        everySuspend { api.setAccountNote(id, "new") } throws failure
        setUp()
        component.onDetail(DetailAction.OPEN_NOTE, model)
        component.onEditNote("new", model)
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.detail?.failed).isEqualTo(true)
        assertThat(model.relationship).isEqualTo(saved)
        assertThat(model.detail?.draft).isEqualTo("new")
        component.onRetryChange()
        verifySuspend(exactly(1)) { api.setAccountNote(id, "new") }
        everySuspend { api.setAccountNote(id, "new") } returns updated
        val retry = model
        repeat(2) { component.onDetail(DetailAction.CONFIRM, retry) }
        assertThat(model.changeFailed).isEqualTo(false)
        assertThat(model.relationship).isEqualTo(updated)
        verifySuspend(exactly(1)) { api.setAccountNote(id, "new") }
        everySuspend { api.setAccountNote(id, "") } returns initial
        component.onDetail(DetailAction.OPEN_ROW, model)
        component.onEditNote("", model)
        component.onDetail(DetailAction.CONFIRM, model)
        verifySuspend(exactly(0)) { api.setAccountNote(id, "") }
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.relationship).isEqualTo(initial)
    }

    @Test
    fun omittedNoteCannotAcknowledgeDeletionEvenDuringReconciliation() = runTest {
        val saved = initial.copy(note = "private")
        val omitted = initial.copy(noteProvided = false)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(saved)
        everySuspend { api.setAccountNote(id, "") } returns omitted
        setUp()
        component.onDetail(DetailAction.OPEN_ROW, model)
        component.onDetail(DetailAction.DELETE_NOTE, model)
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.relationship).isEqualTo(saved)
        assertThat(model.detail?.failed).isEqualTo(true)
        everySuspend { api.getRelationships(listOf(id)) } throws failure
        component.onDetail(DetailAction.DELETE_NOTE, model)
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.detail?.checking).isEqualTo(true)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(omitted)
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.detail?.checking).isEqualTo(true)
        assertThat(model.relationship).isEqualTo(saved)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.detail).isEqualTo(null)
        assertThat(model.relationship).isEqualTo(initial)
        verifySuspend(exactly(2)) { api.setAccountNote(id, "") }
    }

    @Test
    fun wrongReceiptChecksOnlyTheViewedIdAndPreservesMutualStateUntilConfirmed() = runTest {
        val mutual = initial.copy(following = true, followedBy = true, note = "private")
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(mutual)
        everySuspend { api.removeFollower(id) } returns Relationship("another")
        setUp()
        val before = model
        component.onDetail(DetailAction.REMOVE_FOLLOWER, model)
        component.onDetail(DetailAction.CONFIRM, model)
        assertThat(model.account).isEqualTo(before.account)
        assertThat(model.relationship).isEqualTo(mutual)
        assertThat(model.detail?.failed).isEqualTo(true)
        component.onDetail(DetailAction.BACK, model)
        component.onDetail(DetailAction.REMOVE_FOLLOWER, before)
        assertThat(model.detail).isNull()
        verifySuspend(exactly(2)) { api.getRelationships(listOf(id)) }
        verifySuspend(exactly(1)) { api.removeFollower(id) }
    }

    @Test
    fun pendingWriteBlocksDuplicateAndConflictingActions() = runTest {
        val result = CompletableDeferred<Relationship>()
        everySuspend { api.follow(id, null) } calls { result.await() }
        setUp()
        repeat(2) { component.onFollow() }
        requireNotNull(model.feed).onPullToRefresh()
        verifySuspend(exactly(1)) { api.getRelationships(listOf(id)) }
        component.onDetail(DetailAction.OPEN_NOTE, model)
        component.onEditNote("ignored", model)
        component.onDetail(DetailAction.CONFIRM, model)
        component.onSafetyClick()
        assertThat(safetyTargets).isEmpty()
        assertThat(model.relationshipBusy).isEqualTo(true)
        assertThat(model.relationship).isEqualTo(initial)
        result.complete(initial.copy(requested = true))
        assertThat(model.relationshipBusy).isEqualTo(false)
        assertThat(model.relationship).isEqualTo(initial.copy(requested = true))
        verifySuspend(exactly(1)) { api.follow(id, null) }
        verifySuspend(exactly(0)) { api.setAccountNote(any(), any()) }
    }

    @Test
    fun missingRelationshipCannotExposeAnotherAccountsNoteOrEnableWrites() = runTest {
        val other = Relationship("other", note = "private")
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(other)
        setUp()
        assertThat(model.relationship).isNull()
        assertThat(model.relationshipFailed).isEqualTo(true)
        assertThat(model.account).isEqualTo(account)
        component.onFollow()
        verifySuspend(exactly(0)) { api.follow(any(), any()) }
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(initial)
        component.onRetryRelationship()
        assertThat(model.relationshipFailed).isEqualTo(false)
        assertThat(model.relationship).isEqualTo(initial)
        verifySuspend(exactly(1)) { api.getFamiliarFollowers(id) }
    }

    @Test
    fun retryFamiliarFollowersPreservesSavedNoteAndDoesNotReloadRelationship() = runTest {
        val familiar = account.copy(id = "84")
        val updated = initial.copy(note = "new")
        everySuspend { api.getFamiliarFollowers(id) } throws failure
        everySuspend { api.setAccountNote(id, "new") } returns updated
        setUp()
        assertThat(model.familiarFailed).isEqualTo(true)
        component.onDetail(DetailAction.OPEN_NOTE, model)
        component.onEditNote("new", model)
        component.onDetail(DetailAction.CONFIRM, model)
        everySuspend { api.getFamiliarFollowers(id) } returns listOf(account, familiar, familiar, account.copy(id = ""))
        component.onRetryFamiliar()
        assertThat(model.familiarFailed).isEqualTo(false)
        assertThat(model.familiarFollowers).isEqualTo(listOf(familiar))
        assertThat(model.relationship).isEqualTo(updated)
        verifySuspend(exactly(1)) { api.getRelationships(listOf(id)) }
    }

    @Test
    fun failedRefreshKeepsVisibleDataButBlocksRetryAfterExternalChange() = runTest {
        val familiar = account.copy(id = "84")
        everySuspend { api.getFamiliarFollowers(id) } returns listOf(familiar)
        everySuspend { api.follow(id, null) } throws failure
        setUp()
        component.onFollow()
        assertThat(model.changeFailed).isEqualTo(true)
        lifecycle.pause()
        everySuspend { api.getRelationships(listOf(id)) } throws failure
        everySuspend { api.getFamiliarFollowers(id) } throws failure
        lifecycle.resume()
        assertThat(model.relationshipFailed).isEqualTo(true)
        assertThat(model.relationship).isEqualTo(initial)
        assertThat(model.familiarFollowers).isEqualTo(listOf(familiar))
        component.onRetryChange()
        val following = initial.copy(following = true)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(following)
        everySuspend { api.getFamiliarFollowers(id) } returns emptyList()
        component.onRetryRelationship()
        component.onRetryFamiliar()
        component.onRetryChange()
        assertThat(model.relationship).isEqualTo(following)
        assertThat(model.familiarFollowers).isEmpty()
        assertThat(model.changeFailed).isEqualTo(false)
        verifySuspend(exactly(1)) { api.follow(id, null) }
    }

    @Test
    fun followLanguagesNormalizeCodesAndAllowClearingTheFilter() {
        assertThat(AccountProfileComponent.parseLanguages(" EN,ru, en ")).isEqualTo(listOf("en", "ru"))
        assertThat(AccountProfileComponent.parseLanguages(" ")).isEqualTo(emptyList<String>())
        assertThat(AccountProfileComponent.parseLanguages("en,eng")).isNull()
        assertThat(AccountProfileComponent.parseLanguages("en,12")).isNull()
    }
}
