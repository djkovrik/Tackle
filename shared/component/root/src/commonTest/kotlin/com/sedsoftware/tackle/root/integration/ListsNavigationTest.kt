package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalDecomposeApi::class)
class ListsNavigationTest : ComponentTest<RootComponent>() {
    private val settings = object : com.sedsoftware.tackle.domain.api.TackleSettings by SessionSettings(),
        com.sedsoftware.tackle.domain.api.SessionRevisionSource {
        override val sessionRevision = kotlinx.coroutines.flow.MutableStateFlow(0L)
        override var token = "first"
            set(value) {
                if (field == value) return
                field = value
                sessionRevision.value++
            }
    }
    private val api = mock<AuthorizedApi>()
    private val server = mock<UnauthorizedApi>()
    private val database = mock<TackleDatabase>()
    private val tools = mock<TacklePlatformTools>()
    private val post = ReplyFixtures.status.copy(id = "42")
    private val account = post.account
    private val friends = MastodonList("007", "Friends", ListRepliesPolicy.LIST, false)
    private val work = MastodonList("012", "Work", ListRepliesPolicy.FOLLOWED, true)
    private val offline = IllegalStateException("offline")
    private val active get() = component.childStack.active.instance
    private val lists get() = (active as RootComponent.Child.Lists).component
    private val home: HomeTabComponent
        get() {
            val main = active as RootComponent.Child.Main
            return (main.component.childStack.active.instance as MainComponent.Child.HomeTab).component
        }

    @BeforeTest
    fun signIn() {
        val credentials = CompletableDeferred<Account>()
        val instance = Instance(version = "4.2.0")
        everySuspend { api.verifyCredentials() } calls { credentials.await() }
        everySuspend { server.getServerInfo(any()) } returns instance
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(instance)
        everySuspend { api.getPreferences() } returns UserPreferences()
        everySuspend { api.getMarker(MarkerTimeline.HOME) } returns null
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(listOf(post), null)
        everySuspend { api.getLists() } returns listOf(friends, work)
        every { tools.getCurrentLocale() } returns AppLocale("English", "en")
        setUp()
        credentials.complete(account.copy(id = "own"))
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun emptyCollectionCanCreateOnceThenRenameChangeSettingsAndDeleteAfterFailure() {
        val origin = home
        val creation = CompletableDeferred<MastodonList>()
        val params = ParamsList("Friends", ListRepliesPolicy.LIST, false)
        val edit = ParamsList("Local", ListRepliesPolicy.NONE, true)
        val updated = MastodonList(friends.id, "Local", ListRepliesPolicy.NONE, true)
        everySuspend { api.getLists() } returns emptyList()
        everySuspend { api.createList(params) } calls { creation.await() }
        everySuspend { api.updateList(friends.id, edit) } returns updated
        everySuspend { api.deleteList(friends.id) } throws offline

        home.onListsClick()
        val screen = lists
        assertThat(screen.model.value.lists).isEmpty()
        screen.onSave(null, params.copy(title = "  "))
        verifySuspend(exactly(0)) { api.createList(any()) }
        repeat(2) { screen.onSave(null, params) }
        assertThat(screen.model.value.busy).isEqualTo(true)
        verifySuspend(exactly(1)) { api.createList(params) }
        creation.complete(friends)
        assertThat(screen.model.value.lists).isEqualTo(listOf(friends))
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(emptyList(), null)
        screen.onSave(friends.id, edit)
        assertThat(screen.model.value.lists).isEqualTo(listOf(updated))
        screen.onDelete(friends.id)
        assertThat(screen.model.value.changeFailed).isEqualTo(true)
        assertThat(screen.model.value.lists).isEqualTo(listOf(updated))
        assertThat(origin.homeTimeline.items.value.items).isEmpty()
        everySuspend { api.deleteList(friends.id) } returns Unit
        repeat(2) { screen.onDelete(friends.id) }
        assertThat(screen.model.value.lists).isEmpty()
        assertThat(screen.model.value.changeFailed).isEqualTo(false)
        verifySuspend(exactly(2)) { api.deleteList(friends.id) }
        verifySuspend(exactly(3)) { api.getHomeTimeline(null, null, null, any()) }
    }

    @Test
    fun legacyServerStripsUnavailableFieldsFromBothWrites() {
        val draft = ParamsList("Work", ListRepliesPolicy.NONE, true)
        val legacy = friends.copy(repliesPolicy = null, exclusive = null)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(version = "3.2.9"))
        everySuspend { api.getLists() } returns listOf(legacy)
        everySuspend { api.createList(ParamsList("Work")) } returns work.copy(repliesPolicy = null, exclusive = null)
        everySuspend { api.updateList(friends.id, ParamsList("Local")) } returns legacy.copy(title = "Local")
        home.onListsClick()
        lists.onSave(null, draft)
        lists.onSave(friends.id, draft.copy(title = "Local"))
        verifySuspend(exactly(1)) { api.createList(ParamsList("Work")) }
        verifySuspend(exactly(1)) { api.updateList(friends.id, ParamsList("Local")) }
        assertThat(lists.model.value.lists.single { it.id == friends.id }.title).isEqualTo("Local")
    }

    @Test
    fun unsupportedInstanceDoesNotReadOrCreateLists() {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(version = "2.0.9"))
        home.onListsClick()
        assertThat(lists.model.value.capabilities?.lists).isEqualTo(false)
        lists.onSave(null, ParamsList("Work"))
        verifySuspend(exactly(0)) { api.getLists() }
        verifySuspend(exactly(0)) { api.createList(any()) }
    }

    @Test
    fun failedOverviewRetriesAndAnEmptyListReturnsToTheSameChooser() {
        val origin = home
        everySuspend { api.getLists() } throws offline
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(emptyList(), null)
        origin.onListsClick()
        val chooser = lists
        assertThat(chooser.model.value.failed).isEqualTo(true)
        everySuspend { api.getLists() } returns listOf(work)
        chooser.onRetry()
        assertThat(chooser.model.value.lists).isEqualTo(listOf(work))
        chooser.onOpen(work.id)
        val timeline = active as RootComponent.Child.ViewTimeline
        assertThat(timeline.title).isEqualTo(work.title)
        assertThat(timeline.component.model.value.timeline).isEqualTo(Timeline.List(work.id))
        assertThat(timeline.component.model.value.emptyPlaceholderVisible).isEqualTo(true)
        timeline.component.onBack()
        assertThat(lists).isEqualTo(chooser)
        chooser.onBack()
        assertThat(home).isEqualTo(origin)
    }

    @Test
    fun managingSurvivesMembersAndTimelineUntilDoneOrBackWithoutReloadingCatalog() {
        everySuspend { api.getList(friends.id) } returns friends
        everySuspend { api.getListAccounts(friends.id, null) } returns AccountPage(emptyList(), null)
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(emptyList(), null)
        home.onListsClick()
        val catalog = lists
        catalog.onToggleManage()
        assertThat(catalog.model.value.managing).isEqualTo(true)
        catalog.onMembers(friends.id)
        component.onBack()
        assertThat(lists.model.value.managing).isEqualTo(true)
        catalog.onOpen(work.id)
        component.onBack()
        assertThat(lists.model.value.managing).isEqualTo(true)
        catalog.onToggleManage()
        assertThat(lists.model.value.managing).isEqualTo(false)
        catalog.onToggleManage()
        component.onBack()
        assertThat(lists.model.value.managing).isEqualTo(false)
        verifySuspend(exactly(1)) { api.getLists() }
    }

    @Test
    fun ordinaryCatalogFailureStaysInlineAndUnauthorizedRetryStillExpiresTheSession() = runTest {
        val messages = mutableListOf<TackleException>()
        backgroundScope.launch(testDispatchers.main) {
            component.errorMessages.collect { messages += it }
        }
        everySuspend { api.getLists() } throws offline
        home.onListsClick()
        assertThat(lists.model.value.failed).isEqualTo(true)
        assertThat(messages).isEmpty()
        everySuspend { api.getLists() } throws TackleException.RemoteServerException(null, 401, null)
        lists.onRetryRead(lists.model.value.failureId)
        assertThat(settings.token).isEqualTo("")
        assertThat(active is RootComponent.Child.Auth).isEqualTo(true)
    }

    @Test
    fun inactiveTimelineCannotOpenThreadOrPopTheActiveProfile() {
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(listOf(post), null)
        home.onListsClick()
        lists.onOpen(work.id)
        val timeline = (active as RootComponent.Child.ViewTimeline).component
        stubAuthor(following = true)
        val row = timeline.items[post]
        row.onAuthorClick()
        val profile = active as RootComponent.Child.AccountProfile
        row.onStatusClick()
        timeline.onBack()
        assertThat(active).isEqualTo(profile)
        component.onBack()
        assertThat((active as RootComponent.Child.ViewTimeline).component).isEqualTo(timeline)
    }

    @Test
    fun staleRetryAfterImmediateSecondFailureCannotRepeatCatalogOrTimelineRead() {
        everySuspend { api.getLists() } throws offline
        home.onListsClick()
        val catalog = lists
        val first = catalog.model.value.failureId
        repeat(2) { catalog.onRetryRead(first) }
        verifySuspend(exactly(2)) { api.getLists() }
        everySuspend { api.getLists() } returns listOf(work)
        catalog.onRetryRead(catalog.model.value.failureId)
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } throws offline
        catalog.onOpen(work.id)
        val timeline = (active as RootComponent.Child.ViewTimeline).component
        val failed = checkNotNull(timeline.model.value.readFailureId)
        repeat(2) { timeline.onRetryRead(failed) }
        timeline.onLoadMoreRequest()
        verifySuspend(exactly(2)) { api.getListTimeline(work.id, null, null, null, 25) }
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(listOf(post), null)
        timeline.onRetryRead(checkNotNull(timeline.model.value.readFailureId))
        assertThat(timeline.items.value.items).isEqualTo(listOf(post))
    }

    @Test
    fun profileOpensExactListEvenWithDuplicateTitlesAndNoFollowOrMembershipWrite() {
        val profile = openProfile(following = false)
        val title = "Городские прогулки  и встречи"
        everySuspend { api.getLists() } returns listOf(friends.copy(title = title), work.copy(title = title))
        everySuspend { api.getAccountLists(account.id) } returns listOf(friends)
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(emptyList(), null)
        profile.onListsClick()
        val picker = lists
        picker.onToggleManage()
        assertThat(picker.model.value.managing).isEqualTo(false)
        repeat(2) { picker.onOpen(work.id) }
        val timeline = active as RootComponent.Child.ViewTimeline
        assertThat(timeline.title).isEqualTo(title)
        assertThat(timeline.component.model.value.timeline).isEqualTo(Timeline.List(work.id))
        timeline.component.onBack()
        assertThat(lists).isEqualTo(picker)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(friends.id))
        verifySuspend(exactly(1)) { api.getListTimeline(work.id, null, null, null, 25) }
        verifySuspend(exactly(0)) { api.addListAccounts(any(), any()) }
        verifySuspend(exactly(0)) { api.removeListAccounts(any(), any()) }
    }

    @Test
    fun changedOwnerStopsLateCatalogBeforeTheProfileMembershipRequest() {
        val pending = CompletableDeferred<List<MastodonList>>()
        everySuspend { api.getLists() } calls { pending.await() }
        openProfile(following = true).onListsClick()
        settings.ownId = "replacement"
        pending.complete(listOf(work))
        lists.onOpen(work.id)
        assertThat(lists.model.value.lists).isEmpty()
        assertThat(lists.model.value.accountHandle).isNull()
        verifySuspend(exactly(0)) { api.getAccountLists(any()) }
    }

    @Test
    fun replacedTokenRejectsLateTimelinePageAndPreventsOpeningFromTheRetainedCatalog() {
        val pending = CompletableDeferred<StatusPage>()
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } calls { pending.await() }
        home.onListsClick()
        val catalog = lists
        catalog.onOpen(work.id)
        val timeline = (active as RootComponent.Child.ViewTimeline).component
        settings.token = "replacement"
        pending.complete(StatusPage(listOf(post), null))
        assertThat(timeline.items.value.items).isEmpty()
        timeline.onBack()
        catalog.onOpen(work.id)
        assertThat(lists.model.value.lists).isEmpty()
        verifySuspend(exactly(1)) { api.getListTimeline(work.id, null, null, null, 25) }
    }

    @Test
    fun reusingCredentialsCannotReviveOldSuccess() = roundTripToken(false)

    @Test
    fun reusingCredentialsCannotReviveOldUnauthorized() = roundTripToken(true)

    private fun roundTripToken(unauthorized: Boolean) {
        val pending = CompletableDeferred<StatusPage>()
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } calls { pending.await() }
        home.onListsClick()
        lists.onOpen(work.id)
        val screen = active as RootComponent.Child.ViewTimeline
        val original = settings.token
        settings.token = "temporary"
        settings.token = original
        if (unauthorized) pending.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        else pending.complete(StatusPage(listOf(post), null))
        assertThat(screen.component.items.value.items).isEmpty()
        assertThat(screen.component.model.value.failed).isEqualTo(false)
        assertThat(active).isEqualTo(screen)
        assertThat(settings.token).isEqualTo(original)
    }

    @Test
    fun oldBackCannotCloseReopenedCatalog() {
        home.onListsClick()
        val previous = lists
        previous.onBack()
        home.onListsClick()
        val current = lists
        previous.onBack()
        assertThat(lists).isEqualTo(current)
    }

    @Test
    fun deniedCatalogDoesNotExposeRowsOrLogOut() {
        everySuspend { api.getLists() } throws TackleException.RemoteServerException(null, 403, null)
        home.onListsClick()
        assertThat(lists.model.value.lists).isEmpty()
        assertThat(settings.token).isEqualTo("first")
    }

    @Test
    fun lateUnauthorizedTimelineDoesNotLogOutReplacementSession() {
        val pending = CompletableDeferred<StatusPage>()
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } calls { pending.await() }
        home.onListsClick()
        lists.onOpen(work.id)
        val screen = active as RootComponent.Child.ViewTimeline
        settings.token = "replacement"
        pending.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        assertThat(active).isEqualTo(screen)
        assertThat(screen.component.model.value.failed).isEqualTo(false)
        assertThat(settings.token).isEqualTo("replacement")
    }

    @Test
    fun selectedTimelineRetriesNextCursorWithoutReplacingHomeOrWritingMarkers() {
        val origin = home
        val older = post.copy(id = "40")
        everySuspend { api.getListTimeline(friends.id, null, null, null, 25) } returns StatusPage(listOf(post), "cursor")
        everySuspend { api.getListTimeline(friends.id, "cursor", null, null, 25) } throws offline
        origin.onListsClick()
        lists.onOpen(friends.id)
        val timeline = (active as RootComponent.Child.ViewTimeline).component
        timeline.onLoadMoreRequest()
        assertThat(timeline.model.value.failed).isEqualTo(true)
        assertThat(timeline.items.value.items).isEqualTo(listOf(post))
        everySuspend { api.getListTimeline(friends.id, "cursor", null, null, 25) } returns StatusPage(listOf(older), null)
        timeline.onRetry()
        timeline.onLoadMoreRequest()
        assertThat(timeline.items.value.items).isEqualTo(listOf(post, older))
        timeline.onPositionChanged(post.id)
        timeline.onBack()
        lists.onBack()
        assertThat(origin.homeTimeline.items.value.items).isEqualTo(listOf(post))
        verifySuspend(exactly(2)) { api.getListTimeline(friends.id, "cursor", null, null, 25) }
        verifySuspend(exactly(0)) { api.saveMarker(any(), any()) }
    }

    @Test
    fun membersRetryWithSameCursorDeduplicateAndRemoveOnlyAfterConfirmation() {
        val other = account.copy(id = "999")
        val refreshed = friends.copy(title = "Renamed")
        everySuspend { api.getList(friends.id) } returns refreshed
        everySuspend { api.getListAccounts(friends.id, null) } returns AccountPage(listOf(account), "007x")
        everySuspend { api.getListAccounts(friends.id, "007x") } throws offline
        everySuspend { api.removeListAccounts(friends.id, listOf(other.id)) } throws offline
        home.onListsClick()
        val screen = lists
        screen.onMembers(friends.id)
        assertThat(screen.model.value.selected).isEqualTo(refreshed)
        screen.onLoadMore()
        assertThat(screen.model.value.members).isEqualTo(listOf(account))
        assertThat(screen.model.value.failed).isEqualTo(true)
        everySuspend { api.getListAccounts(friends.id, "007x") } returns AccountPage(listOf(account, other), "007x")
        screen.onRetry()
        screen.onLoadMore()
        assertThat(screen.model.value.members).isEqualTo(listOf(account, other))
        assertThat(screen.model.value.hasMore).isEqualTo(false)
        verifySuspend(exactly(2)) { api.getListAccounts(friends.id, "007x") }
        screen.onRemoveMember(other.id)
        assertThat(screen.model.value.changeFailed).isEqualTo(true)
        assertThat(screen.model.value.members).isEqualTo(listOf(account, other))
        everySuspend { api.removeListAccounts(friends.id, listOf(other.id)) } returns Unit
        repeat(2) { screen.onRemoveMember(other.id) }
        assertThat(screen.model.value.members).isEqualTo(listOf(account))
        verifySuspend(exactly(2)) { api.removeListAccounts(friends.id, listOf(other.id)) }
        screen.onBack()
        assertThat(lists.model.value.lists.single { it.id == friends.id }).isEqualTo(refreshed)
        assertThat(lists.model.value.selected).isNull()
        assertThat(lists.model.value.members).isEmpty()
    }

    @Test
    fun authorProfileShowsExistingMembershipAndAllowsAddingAndRemovingOnce() {
        val profile = openProfile(following = true)
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } throws offline
        everySuspend { api.removeListAccounts(work.id, listOf(account.id)) } returns Unit
        profile.onListsClick()
        val screen = lists
        assertThat(screen.model.value.memberships).isEqualTo(setOf(work.id))
        screen.onSetMembership(friends.id, true)
        assertThat(screen.model.value.changeFailed).isEqualTo(true)
        assertThat(screen.model.value.memberships).isEqualTo(setOf(work.id))
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } returns Unit
        repeat(2) { screen.onSetMembership(friends.id, true) }
        assertThat(screen.model.value.memberships).isEqualTo(setOf(friends.id, work.id))
        repeat(2) { screen.onSetMembership(work.id, false) }
        assertThat(screen.model.value.memberships).isEqualTo(setOf(friends.id))
        verifySuspend(exactly(2)) { api.addListAccounts(friends.id, listOf(account.id)) }
        verifySuspend(exactly(1)) { api.removeListAccounts(work.id, listOf(account.id)) }
        screen.onBack()
        assertThat((active as RootComponent.Child.AccountProfile).component).isEqualTo(profile)
    }

    @Test
    fun profileRetriesMembershipReadAndCannotAddSomeoneWhoIsNotFollowed() {
        val profile = openProfile(following = false)
        everySuspend { api.getAccountLists(account.id) } throws offline
        profile.onListsClick()
        assertThat(lists.model.value.failed).isEqualTo(true)
        everySuspend { api.getAccountLists(account.id) } returns emptyList()
        lists.onRetry()
        assertThat(lists.model.value.failed).isEqualTo(false)
        assertThat(lists.model.value.lists).isEqualTo(listOf(friends, work))
        lists.onSetMembership(friends.id, true)
        verifySuspend(exactly(0)) { api.addListAccounts(any(), any()) }
    }

    @Test
    fun leavingMembersCancelsLatePageAndResetsTheNextSelection() {
        val delayed = CompletableDeferred<AccountPage>()
        everySuspend { api.getList(friends.id) } returns friends
        everySuspend { api.getListAccounts(friends.id, null) } calls { delayed.await() }
        everySuspend { api.getList(work.id) } throws offline
        everySuspend { api.getListAccounts(work.id, null) } returns AccountPage(emptyList(), null)
        home.onListsClick()
        lists.onMembers(friends.id)
        assertThat(lists.model.value.loading).isEqualTo(true)
        component.onBack()
        lists.onMembers(work.id)
        assertThat(lists.model.value.failed).isEqualTo(true)
        everySuspend { api.getList(work.id) } returns work
        lists.onRetry()
        delayed.complete(AccountPage(listOf(account), "late"))
        assertThat(lists.model.value.selected).isEqualTo(work)
        assertThat(lists.model.value.failed).isEqualTo(false)
        assertThat(lists.model.value.members).isEmpty()
        assertThat(lists.model.value.hasMore).isEqualTo(false)
    }

    @Test
    fun nestedProfileMembershipChangeRefreshesRetainedExclusiveTimelineHomeAndChooser() {
        val origin = home
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(listOf(post), null)
        origin.onListsClick()
        val chooser = lists
        chooser.onOpen(work.id)
        val timeline = (active as RootComponent.Child.ViewTimeline).component
        stubAuthor(following = true)
        timeline.items[post].onAuthorClick()
        val profile = (active as RootComponent.Child.AccountProfile).component
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        profile.onListsClick()
        everySuspend { api.removeListAccounts(work.id, listOf(account.id)) } returns Unit
        everySuspend { api.getListTimeline(work.id, null, null, null, 25) } returns StatusPage(emptyList(), null)
        val newer = post.copy(id = "54")
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(listOf(newer), null)
        lists.onSetMembership(work.id, false)
        lists.onBack()
        profile.onBack()
        assertThat(timeline.model.value.emptyPlaceholderVisible).isEqualTo(true)
        everySuspend { api.getLists() } returns listOf(work)
        timeline.onBack()
        assertThat(lists).isEqualTo(chooser)
        assertThat(lists.model.value.lists).isEqualTo(listOf(work))
        lists.onBack()
        assertThat(home.homeTimeline.items.value.items).isEqualTo(listOf(newer))
    }

    @Test
    fun exclusiveListChangeKeepsFailedHomePositionAvailableForRetry() {
        val feed = home.homeTimeline
        everySuspend { api.saveMarker(MarkerTimeline.HOME, post.id) } throws offline
        feed.onPositionChanged(post.id)
        assertThat(feed.model.value.positionFailed).isEqualTo(true)
        everySuspend { api.deleteList(work.id) } returns Unit
        home.onListsClick()
        lists.onDelete(work.id)
        lists.onBack()
        assertThat(feed.model.value.positionFailed).isEqualTo(true)
        everySuspend { api.saveMarker(MarkerTimeline.HOME, post.id) } returns Marker(post.id, 1)
        feed.onRetry()
        assertThat(feed.model.value.positionFailed).isEqualTo(true)
        feed.onRetryPosition()
        assertThat(feed.model.value.positionFailed).isEqualTo(false)
        verifySuspend(exactly(2)) { api.saveMarker(MarkerTimeline.HOME, post.id) }
    }

    @Test
    fun failedRelationshipMustBeRetriedBeforeOpeningMemberships() {
        stubAuthor(following = true)
        everySuspend { api.getRelationships(listOf(account.id)) } throws offline
        home.homeTimeline.items[post].onAuthorClick()
        val profile = (active as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.canOpenLists).isEqualTo(false)
        profile.onListsClick()
        verifySuspend(exactly(0)) { api.getAccountLists(any()) }
        stubAuthor(following = true)
        everySuspend { api.getAccountLists(account.id) } returns emptyList()
        everySuspend { api.addListAccounts(friends.id, listOf(account.id)) } returns Unit
        profile.onRetry()
        profile.onListsClick()
        lists.onSetMembership(friends.id, true)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(friends.id))
    }

    private fun stubAuthor(following: Boolean) {
        everySuspend { api.getAccount(account.id) } returns account
        everySuspend { api.getRelationships(listOf(account.id)) } returns listOf(Relationship(account.id, following = following))
        everySuspend { api.getFamiliarFollowers(account.id) } returns emptyList()
    }

    private fun openProfile(following: Boolean): AccountProfileComponent {
        stubAuthor(following)
        home.homeTimeline.items[post].onAuthorClick()
        return (active as RootComponent.Child.AccountProfile).component
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        storeFactory = DefaultStoreFactory(),
        unauthorizedApi = server,
        authorizedApi = api,
        discoveryApi = mock(),
        collectionsApi = mock(),
        oauthApi = mock(),
        database = database,
        settings = settings,
        platformTools = tools,
        dispatchers = testDispatchers,
    )
}
