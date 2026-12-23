package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test

@OptIn(ExperimentalDecomposeApi::class)
class ListMembershipTest : ListNavigationFixture() {
    @Test
    fun destroyedProfileCannotOpenPickerOnUnfollowedReplacement() {
        val stale = openProfile(true)
        stale.onBack()
        val replacement = openProfile(false)
        stale.onListsClick()
        assertThat((active as RootComponent.Child.AccountProfile).component).isEqualTo(replacement)
        verifySuspend(exactly(0)) { api.getLists() }
    }

    @Test
    fun lostPostReceiptConfirmsExactIdOnceAndStaleToggleCannotRepeatAfterRemoval() {
        val saved = mutableListOf(work.copy(title = friends.title))
        everySuspend { api.getAccountLists(account.id) } calls { saved.toList() }
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } calls {
            saved += friends
            throw offline
        }
        everySuspend { api.removeListAccounts(friends.id, listOf(account.id)) } returns Unit
        openProfile(true).onListsClick()
        val source = lists.model.value
        lists.onSetMembership(friends.id, true, source)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(work.id, friends.id))
        assertThat(lists.model.value.changeFailed).isEqualTo(false)
        lists.onSetMembership(friends.id, false)
        lists.onSetMembership(friends.id, true, source)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(work.id))
        verifySuspend(exactly(1)) { api.addListAccounts(friends.id, listOf(account.id)) }
        verifySuspend(exactly(2)) { api.getAccountLists(account.id) }
    }

    @Test
    fun rejectedAndUnconfirmedWritesKeepSeparateExplicitRetriesAcrossTimeline() {
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } throws TackleException.RemoteServerException(null, 422, null)
        everySuspend { api.removeListAccounts(work.id, listOf(account.id)) } throws offline
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(emptyList(), null)
        openProfile(true).onListsClick()
        val picker = lists
        picker.onSetMembership(friends.id, true)
        picker.onSetMembership(friends.id, true)
        verifySuspend(exactly(1)) { api.getAccountLists(account.id) }
        val first = picker.model.value
        assertThat(first.memberships).isEqualTo(setOf(work.id))
        picker.onSetMembership(work.id, false)
        val second = picker.model.value
        assertThat(second.membershipFailures.keys).isEqualTo(setOf(work.id, friends.id))
        assertThat(second.memberships).isEqualTo(setOf(work.id))
        picker.onOpen(work.id)
        picker.onRetryMembership(work.id, second)
        picker.onSetMembership(work.id, false)
        component.onBack()
        picker.onRetryMembership(work.id, second)
        picker.onRetryMembership(friends.id, first)
        verifySuspend(exactly(1)) { api.addListAccounts(any(), any()) }
        verifySuspend(exactly(1)) { api.removeListAccounts(any(), any()) }
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } returns Unit
        everySuspend { api.removeListAccounts(work.id, listOf(account.id)) } returns Unit
        val retry = picker.model.value
        repeat(2) { picker.onRetryMembership(friends.id, retry) }
        assertThat(picker.model.value.membershipFailures.keys).isEqualTo(setOf(work.id))
        picker.onRetryMembership(work.id, picker.model.value)
        assertThat(picker.model.value.memberships).isEqualTo(setOf(friends.id))
        // Mokkery consumed the initial calls above. Only the explicitly retried calls remain.
        verifySuspend(exactly(1)) { api.addListAccounts(friends.id, listOf(account.id)) }
        verifySuspend(exactly(1)) { api.removeListAccounts(work.id, listOf(account.id)) }
    }

    @Test
    fun checkingUncertainAddThatWasNotAppliedRequiresAnotherExplicitRetryToWrite() {
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        openProfile(true).onListsClick()
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } throws offline
        everySuspend { api.getAccountLists(account.id) } throws offline
        lists.onSetMembership(friends.id, true)
        val uncertain = lists.model.value
        assertThat(uncertain.membershipFailures[friends.id]?.uncertain).isEqualTo(true)
        everySuspend { api.getAccountLists(account.id) } returns listOf(work.copy(title = friends.title))
        repeat(2) { lists.onRetryMembership(friends.id, uncertain) }
        lists.onSetMembership(friends.id, true)
        verifySuspend(exactly(1)) { api.addListAccounts(any(), any()) }
        val rejected = lists.model.value
        assertThat(rejected.membershipFailures[friends.id]?.uncertain).isEqualTo(false)
        assertThat(rejected.memberships).isEqualTo(setOf(work.id))
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } returns Unit
        repeat(2) { lists.onRetryMembership(friends.id, rejected) }
        assertThat(lists.model.value.memberships).isEqualTo(setOf(friends.id, work.id))
        verifySuspend(exactly(1)) { api.addListAccounts(friends.id, listOf(account.id)) }
    }

    @Test
    fun uncertainDeleteRetriesOnlyTheReadEvenAfterChangingAnotherRow() {
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        openProfile(true).onListsClick()
        everySuspend { api.removeListAccounts(work.id, listOf(account.id)) } throws offline
        everySuspend { api.getAccountLists(account.id) } throws offline
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } returns Unit
        lists.onSetMembership(work.id, false)
        assertThat(lists.model.value.membershipFailures[work.id]?.uncertain).isEqualTo(true)
        lists.onSetMembership(friends.id, true)
        lists.onSetMembership(work.id, false)
        everySuspend { api.getAccountLists(account.id) } returns listOf(friends)
        lists.onRetryMembership(work.id, lists.model.value)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(friends.id))
        assertThat(lists.model.value.membershipFailures.isEmpty()).isEqualTo(true)
        verifySuspend(exactly(1)) { api.removeListAccounts(work.id, listOf(account.id)) }
        verifySuspend(exactly(3)) { api.getAccountLists(account.id) }
    }

    @Test
    fun pendingPrivateRequestAllowsRemovalOnlyAndConfirmedFollowingUnlocksNextEntry() = pendingRequest(locked = true)

    @Test
    fun pendingRemoteRequestRequiresConfirmedFollowingToo() = pendingRequest(locked = false)

    private fun pendingRequest(locked: Boolean) {
        stubAuthor(false)
        everySuspend { api.getAccount(account.id) } returns account.copy(locked = locked)
        everySuspend { api.getRelationships(listOf(account.id)) } returns listOf(Relationship(account.id, requested = true))
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        everySuspend { api.removeListAccounts(work.id, listOf(account.id)) } returns Unit
        home.homeTimeline.items[post].onAuthorClick()
        val profile = (active as RootComponent.Child.AccountProfile).component
        profile.onListsClick()
        val old = lists
        old.onSetMembership(friends.id, true)
        repeat(2) { old.onSetMembership(work.id, false) }
        old.onSetMembership(work.id, true)
        assertThat(old.model.value.memberships).isEmpty()
        verifySuspend(exactly(0)) { api.addListAccounts(any(), any()) }
        everySuspend { api.getRelationships(listOf(account.id)) } returns listOf(Relationship(account.id, following = true))
        everySuspend { api.getAccountLists(account.id) } returns emptyList()
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } returns Unit
        old.onBack()
        profile.onListsClick()
        old.onSetMembership(friends.id, true)
        lists.onSetMembership(friends.id, true)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(friends.id))
        verifySuspend(exactly(1)) { api.addListAccounts(friends.id, listOf(account.id)) }
        verifySuspend(exactly(1)) { api.removeListAccounts(work.id, listOf(account.id)) }
        verifySuspend(exactly(0)) { api.unfollow(any()) }
        verifySuspend(exactly(0)) { api.follow(any(), any()) }
    }

    @Test
    fun tokenRoundTripInvalidatesPendingCheckAndLateUnauthorizedResult() {
        everySuspend { api.getAccountLists(account.id) } returns emptyList()
        openProfile(true).onListsClick()
        val read = CompletableDeferred<List<MastodonList>>()
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } throws offline
        everySuspend { api.getAccountLists(account.id) } calls { read.await() }
        val before = lists.model.value
        lists.onSetMembership(friends.id, true)
        lists.onSetMembership(work.id, true)
        lists.onOpen(work.id)
        component.onBack()
        assertThat(lists.model.value.busy).isEqualTo(true)
        component.windowClose.request { error("Membership verification is pending") }
        assertThat(component.windowClose.prompt.value).isEqualTo(WindowClose.Prompt.Saving)
        settings.token = "second"
        settings.token = "first"
        read.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        lists.onSetMembership(friends.id, true, before)
        assertThat(settings.token).isEqualTo("first")
        assertThat(lists.model.value.lists).isEmpty()
        verifySuspend(exactly(1)) { api.addListAccounts(any(), any()) }
    }
}
