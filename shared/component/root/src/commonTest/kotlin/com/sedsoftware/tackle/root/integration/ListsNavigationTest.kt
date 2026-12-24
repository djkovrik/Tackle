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
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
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
import com.sedsoftware.tackle.root.WindowClose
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
abstract class ListNavigationFixture : ComponentTest<RootComponent>() {
    protected val settings: TackleSettings = object : TackleSettings by SessionSettings(), SessionRevisionSource {
        override val sessionRevision = kotlinx.coroutines.flow.MutableStateFlow(0L)
        override var token = "first"
            set(value) {
                if (field == value) return
                field = value
                sessionRevision.value++
            }
    }
    protected val api = mock<AuthorizedApi>()
    protected val server = mock<UnauthorizedApi>()
    protected val database = mock<TackleDatabase>()
    protected val tools = mock<TacklePlatformTools>()
    protected val post = ReplyFixtures.status.copy(id = "42")
    protected val account = post.account
    protected val friends = MastodonList("007", "Friends", ListRepliesPolicy.LIST, false)
    protected val work = MastodonList("012", "Work", ListRepliesPolicy.FOLLOWED, true)
    protected val offline = IllegalStateException("offline")
    protected val denied = TackleException.RemoteServerException(null, 403, null)
    protected val editor get() = checkNotNull(lists.model.value.editor)
    protected val active get() = component.childStack.active.instance
    protected val lists get() = (active as RootComponent.Child.Lists).component
    protected val home: HomeTabComponent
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

    protected fun save(id: String?, draft: ParamsList) {
        lists.onEdit(id)
        lists.onDraft(editor, draft)
        lists.onSubmit(editor)
    }

    protected fun delete(id: String) {
        lists.onEdit(id)
        lists.onDeleteRequest(editor)
        lists.onConfirmDelete(editor)
    }

    protected fun stubAuthor(following: Boolean) {
        everySuspend { api.getAccount(account.id) } returns account
        everySuspend { api.accountStatuses(account.id, any(), any()) } returns StatusPage(emptyList(), null)
        everySuspend { api.getRelationships(listOf(account.id)) } returns listOf(Relationship(account.id, following = following))
        everySuspend { api.getFamiliarFollowers(account.id) } returns emptyList()
    }

    protected fun openProfile(following: Boolean): AccountProfileComponent {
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
        dispatchers = testDispatchers.withPausedSessionClock(),
    )
}

@OptIn(ExperimentalDecomposeApi::class)
class ListsNavigationTest : ListNavigationFixture() {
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
        everySuspend { api.deleteList(friends.id) } throws denied

        home.onListsClick()
        val screen = lists
        assertThat(screen.model.value.lists).isEmpty()
        screen.onEdit(null)
        assertThat(editor.initial).isEqualTo(params.copy(title = ""))
        screen.onDraft(editor, params.copy(title = "  "))
        screen.onSubmit(editor)
        verifySuspend(exactly(0)) { api.createList(any()) }
        screen.onDraft(editor, params)
        val submitted = editor
        repeat(2) { screen.onSubmit(submitted) }
        assertThat(screen.model.value.busy).isEqualTo(true)
        verifySuspend(exactly(1)) { api.createList(params) }
        creation.complete(friends)
        assertThat(screen.model.value.lists).isEqualTo(listOf(friends))
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(emptyList(), null)
        save(friends.id, edit)
        assertThat(screen.model.value.lists).isEqualTo(listOf(updated))
        delete(friends.id)
        assertThat(screen.model.value.changeFailed).isEqualTo(true)
        assertThat(screen.model.value.lists).isEqualTo(listOf(updated))
        assertThat(origin.homeTimeline.items.value.items).isEmpty()
        everySuspend { api.deleteList(friends.id) } returns Unit
        val retry = screen.model.value.failureId
        repeat(2) { screen.onRetryChange(retry) }
        assertThat(editor.deleting).isEqualTo(true)
        screen.onConfirmDelete(editor)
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
        save(null, draft)
        save(friends.id, draft.copy(title = "Local"))
        verifySuspend(exactly(1)) { api.createList(ParamsList("Work")) }
        verifySuspend(exactly(1)) { api.updateList(friends.id, ParamsList("Local")) }
        assertThat(lists.model.value.lists.single { it.id == friends.id }.title).isEqualTo("Local")
    }

    @Test
    fun unsupportedInstanceDoesNotReadOrCreateLists() {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(version = "2.0.9"))
        home.onListsClick()
        assertThat(lists.model.value.capabilities?.lists).isEqualTo(false)
        lists.onEdit(null)
        assertThat(lists.model.value.editor).isNull()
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
        everySuspend { api.removeListAccounts(friends.id, listOf(other.id)) } throws denied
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
        screen.onRequestRemoval(friends.id, other.id)
        screen.onConfirmRemoval(checkNotNull(screen.model.value.removal))
        assertThat(screen.model.value.changeFailed).isEqualTo(true)
        assertThat(screen.model.value.members).isEqualTo(listOf(account, other))
        everySuspend { api.removeListAccounts(friends.id, listOf(other.id)) } returns Unit
        val retry = screen.model.value.failureId
        repeat(2) { screen.onRetryChange(retry) }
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
        val failure = screen.model.value
        repeat(2) { screen.onRetryMembership(friends.id, failure) }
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
        delete(work.id)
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
        profile.onRetryRelationship()
        profile.onListsClick()
        lists.onSetMembership(friends.id, true)
        assertThat(lists.model.value.memberships).isEqualTo(setOf(friends.id))
    }
}

@OptIn(ExperimentalDecomposeApi::class)
class ListChangesTest : ListNavigationFixture() {
    @Test
    fun exclusiveEditCommitsOnceEvenWhenHomeRefreshRequiresRetry() {
        val feed = home.homeTimeline
        val params = ParamsList("Club", ListRepliesPolicy.LIST, true)
        val updated = friends.copy(title = "Club", exclusive = true)
        everySuspend { api.updateList(friends.id, params) } returns updated
        everySuspend { api.getHomeTimeline(null, null, null, any()) } throws offline
        home.onListsClick()
        save(friends.id, params)
        assertThat(lists.model.value.lists.first()).isEqualTo(updated)
        assertThat(feed.model.value.failed).isEqualTo(true)
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(emptyList(), null)
        feed.onRetry()
        assertThat(feed.model.value.failed).isEqualTo(false)
        assertThat(lists.model.value.lists.first()).isEqualTo(updated)
        verifySuspend(exactly(1)) { api.updateList(friends.id, params) }
    }

    @Test
    fun editHidesEachUnknownFieldAndRetainsRejectedInputUntilExplicitRetry() {
        val unknown = friends.copy(repliesPolicy = null)
        val repliesOnly = work.copy(exclusive = null)
        everySuspend { api.getLists() } returns listOf(unknown, repliesOnly)
        val raw = ParamsList("  Лето 🌻  ", ListRepliesPolicy.NONE, true)
        val sent = ParamsList("Лето 🌻", null, true)
        var attempts = 0
        everySuspend { api.updateList(friends.id, sent) } calls {
            attempts++
            if (attempts == 1) throw denied
            unknown.copy(title = sent.title, exclusive = true)
        }
        home.onListsClick()
        lists.onEdit(friends.id)
        assertThat(editor.initial).isEqualTo(ParamsList("Friends", null, false))
        lists.onDraft(editor, raw)
        val rejected = editor
        repeat(2) { lists.onSubmit(rejected) }
        assertThat(editor.draft).isEqualTo(raw.copy(repliesPolicy = null))
        assertThat(lists.model.value.uncertain).isEqualTo(false)
        assertThat(attempts).isEqualTo(1)
        val retry = lists.model.value.failureId
        repeat(2) { lists.onRetryChange(retry) }
        assertThat(attempts).isEqualTo(2)
        assertThat(lists.model.value.editor).isNull()
        verifySuspend(exactly(2)) { api.updateList(friends.id, sent) }
        lists.onEdit(work.id)
        assertThat(editor.initial).isEqualTo(ParamsList("Work", ListRepliesPolicy.FOLLOWED))
        lists.onDraft(editor, raw)
        assertThat(editor.draft).isEqualTo(raw.copy(exclusive = null))
        lists.onSubmit(rejected)
        verifySuspend(exactly(0)) { api.updateList(work.id, any()) }
    }

    @Test
    fun invalidDraftAndDiscardConsentCannotEscapeTheirEditor() {
        home.onListsClick()
        lists.onEdit(null)
        val initial = editor.initial
        lists.onDraft(editor, initial.copy(title = "   "))
        component.onBack()
        val old = editor
        assertThat(old.discard).isEqualTo(true)
        component.windowClose.request { error("Dirty form") }
        val prompt = component.windowClose.prompt.value as WindowClose.Prompt.Confirm
        assertThat(prompt.forms).isEqualTo(setOf(WindowClose.Form.ListChanges))
        assertThat(editor.discard).isEqualTo(false)
        prompt.stay()
        lists.onDiscard(old)
        assertThat(editor.draft.title).isEqualTo("   ")
        lists.onDraft(editor, initial)
        assertThat(editor.dirty).isEqualTo(false)
        component.onBack()
        assertThat(lists.model.value.editor).isNull()
        lists.onEdit(null)
        lists.onDraft(old, initial.copy(title = "stale"))
        assertThat(editor.draft).isEqualTo(initial)
        verifySuspend(exactly(0)) { api.createList(any()) }
    }

    @Test
    fun delayedCreateIsNeverRepeatedAfterAnOlderReadOrAnUnverifiableMatch() {
        home.onListsClick()
        val draft = ParamsList("Lakes", ListRepliesPolicy.LIST, false)
        everySuspend { api.createList(draft) } throws offline
        everySuspend { api.getLists() } returns listOf(work)
        save(null, draft)
        assertThat(lists.model.value.uncertain).isEqualTo(true)
        lists.onSubmit(editor)
        val late = friends.copy(title = draft.title)
        everySuspend { api.getLists() } returns listOf(work, late)
        repeat(2) { lists.onRetryChange(lists.model.value.failureId) }
        assertThat(lists.model.value.lists).isEqualTo(listOf(work, late))
        assertThat(lists.model.value.uncertain).isEqualTo(true)
        assertThat(editor.draft).isEqualTo(draft)
        assertThat(lists.model.value.revision).isEqualTo(0)
        verifySuspend(exactly(1)) { api.createList(draft) }
    }

    @Test
    fun canceledDeleteCannotBeRevivedByAnOlderRetryOrSave() {
        home.onListsClick()
        everySuspend { api.deleteList(friends.id) } throws denied
        delete(friends.id)
        val old = lists.model.value.failureId
        lists.onRetryChange(old)
        val consent = editor
        assertThat(consent.deleting).isEqualTo(true)
        lists.onSubmit(consent)
        lists.onEditorCancel(consent)
        lists.onRetryChange(old)
        lists.onConfirmDelete(consent)
        assertThat(editor.deleting).isEqualTo(false)
        assertThat(lists.model.value.changeFailed).isEqualTo(false)
        verifySuspend(exactly(1)) { api.deleteList(friends.id) }
        verifySuspend(exactly(0)) { api.updateList(any(), any()) }
    }

    @Test
    fun lateMemberRemovalAfterSessionRoundTripCannotUpdateTheReplacement() {
        val pending = CompletableDeferred<Unit>()
        everySuspend { api.getList(friends.id) } returns friends
        everySuspend { api.getListAccounts(friends.id, null) } returns AccountPage(listOf(account), null)
        everySuspend { api.removeListAccounts(friends.id, listOf(account.id)) } calls {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { pending.await() }
        }
        home.onListsClick()
        lists.onMembers(friends.id)
        lists.onRequestRemoval(friends.id, account.id)
        lists.onConfirmRemoval(checkNotNull(lists.model.value.removal))
        assertThat(lists.model.value.busy).isEqualTo(true)
        settings.token = "other"
        settings.token = "first"
        pending.complete(Unit)
        assertThat(lists.model.value.members).isEmpty()
        assertThat(lists.model.value.revision).isEqualTo(0)
        assertThat(settings.token).isEqualTo("first")
        verifySuspend(exactly(1)) { api.removeListAccounts(friends.id, listOf(account.id)) }
        verifySuspend(exactly(0)) { api.unfollow(any()) }
    }

    @Test
    fun unknownCreateNeverClaimsAnIdenticallyNamedListOrRepostsOnCheck() {
        home.onListsClick()
        val draft = ParamsList("Friends", ListRepliesPolicy.LIST, false)
        everySuspend { api.createList(draft) } throws offline
        everySuspend { api.getLists() } throws offline
        save(null, draft)
        assertThat(lists.model.value.uncertain).isEqualTo(true)
        everySuspend { api.getLists() } returns listOf(friends, friends.copy(id = "new"))
        val retry = lists.model.value.failureId
        repeat(2) { lists.onRetryChange(retry) }
        lists.onSubmit(editor)
        assertThat(lists.model.value.uncertain).isEqualTo(true)
        assertThat(editor.draft).isEqualTo(draft)
        assertThat(lists.model.value.revision).isEqualTo(0)
        verifySuspend(exactly(1)) { api.createList(draft) }
        verifySuspend(exactly(3)) { api.getLists() }
    }

    @Test
    fun updateAndDeletionWithLostReceiptsReadTheirExactTarget() {
        home.onListsClick()
        val draft = ParamsList("Friends", ListRepliesPolicy.FOLLOWED, false)
        everySuspend { api.updateList(friends.id, draft) } throws offline
        val updated = friends.copy(repliesPolicy = ListRepliesPolicy.FOLLOWED)
        everySuspend { api.getList(friends.id) } returns updated
        save(friends.id, draft)
        assertThat(lists.model.value.lists).isEqualTo(listOf(updated, work))
        assertThat(lists.model.value.editor).isNull()
        lists.onEdit(friends.id)
        lists.onDeleteRequest(editor)
        val canceled = editor
        component.onBack()
        lists.onConfirmDelete(canceled)
        verifySuspend(exactly(0)) { api.deleteList(any()) }
        everySuspend { api.deleteList(friends.id) } throws offline
        everySuspend { api.getLists() } returns listOf(work)
        lists.onDeleteRequest(editor)
        lists.onConfirmDelete(editor)
        assertThat(lists.model.value.lists).isEqualTo(listOf(work))
        verifySuspend(exactly(1)) { api.deleteList(friends.id) }
    }

    @Test
    fun missingRemovalReceiptOnlyChecksMembershipEvenAfterCancelAndReopen() {
        everySuspend { api.getList(friends.id) } returns friends
        everySuspend { api.getListAccounts(friends.id, null) } returns AccountPage(listOf(account), null)
        everySuspend { api.removeListAccounts(friends.id, listOf(account.id)) } throws offline
        everySuspend { api.getAccountLists(account.id) } throws offline
        home.onListsClick()
        lists.onMembers(friends.id)
        lists.onRequestRemoval(work.id, account.id)
        assertThat(lists.model.value.removal).isNull()
        lists.onRequestRemoval(friends.id, account.id)
        val canceled = checkNotNull(lists.model.value.removal)
        component.onBack()
        lists.onRequestRemoval(friends.id, account.id)
        lists.onConfirmRemoval(canceled)
        verifySuspend(exactly(0)) { api.removeListAccounts(any(), any()) }
        val consent = checkNotNull(lists.model.value.removal)
        repeat(2) { lists.onConfirmRemoval(consent) }
        assertThat(lists.model.value.uncertain).isEqualTo(true)
        assertThat(lists.model.value.members).isEqualTo(listOf(account))
        lists.onCancelRemoval(consent)
        lists.onRequestRemoval(friends.id, account.id)
        everySuspend { api.getAccountLists(account.id) } returns listOf(work)
        lists.onRetryChange(lists.model.value.failureId)
        assertThat(lists.model.value.members).isEmpty()
        verifySuspend(exactly(1)) { api.removeListAccounts(friends.id, listOf(account.id)) }
        verifySuspend(exactly(0)) { api.unfollow(any()) }
    }

    @Test
    fun profileCannotOpenManagementAndDestroyedCatalogCannotSubmit() {
        home.onListsClick()
        val removed = lists
        lists.onEdit(work.id)
        val stale = editor
        component.onBack()
        component.onBack()
        openProfile(following = false).also {
            everySuspend { api.getAccountLists(account.id) } returns emptyList()
            it.onListsClick()
        }
        removed.onSubmit(stale)
        lists.onEdit(null)
        lists.onEdit(work.id)
        lists.onMembers(work.id)
        assertThat(lists.model.value.editor).isNull()
        assertThat(lists.model.value.selected).isNull()
        verifySuspend(exactly(0)) { api.getList(any()) }
        verifySuspend(exactly(0)) { api.updateList(any(), any()) }
    }

    @Test
    fun replacedSessionCancelsPendingSaveAndLateUnauthorizedRead() {
        val check = CompletableDeferred<MastodonList>()
        everySuspend { api.updateList(work.id, any()) } throws offline
        everySuspend { api.getList(work.id) } calls { check.await() }
        home.onListsClick()
        save(work.id, ParamsList("Local", ListRepliesPolicy.LIST, true))
        component.windowClose.request { error("Read-back is pending") }
        assertThat(component.windowClose.prompt.value).isEqualTo(WindowClose.Prompt.Saving)
        settings.token = "other"
        settings.token = "first"
        check.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        assertThat(component.windowClose.prompt.value).isEqualTo(WindowClose.Prompt.Idle)
        assertThat(settings.token).isEqualTo("first")
        assertThat(lists.model.value.editor).isNull()
        assertThat(lists.model.value.lists).isEmpty()
    }
}
