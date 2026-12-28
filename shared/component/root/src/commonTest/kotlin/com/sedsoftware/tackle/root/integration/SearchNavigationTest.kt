package com.sedsoftware.tackle.root.integration

import com.arkivanov.essenty.backhandler.BackDispatcher
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.HashTagPage
import com.sedsoftware.tackle.domain.model.AccountCollection
import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.search.SearchType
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalDecomposeApi::class)
class SearchNavigationTest : ComponentTest<RootComponent>() {
    private val systemBack = BackDispatcher()
    private val api = mock<AuthorizedApi>()
    private val discovery = mock<DiscoveryApi>()
    private val collections = mock<CollectionsApi>()
    private val server = mock<UnauthorizedApi>()
    private val database = mock<TackleDatabase>()
    private val tools = mock<TacklePlatformTools>()
    private val settings = SessionSettings()
    private val post = ReplyFixtures.status.copy(id = "42", url = "https://remote.example/@alex/782?a=1&b=2")
    private val active get() = component.childStack.active.instance
    private val main get() = (active as RootComponent.Child.Main).component
    private val search get() = (main.childStack.active.instance as MainComponent.Child.ExploreTab).component.search

    @BeforeTest
    fun signInAndOpenExplore() {
        val credentials = CompletableDeferred<Account>()
        everySuspend { api.verifyCredentials() } calls { credentials.await() }
        everySuspend { server.getServerInfo(any()) } returns Instance()
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance())
        everySuspend { api.getPreferences() } returns UserPreferences()
        everySuspend { api.getMarker(MarkerTimeline.HOME) } returns null
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(emptyList(), null)
        every { tools.getCurrentLocale() } returns AppLocale("English", "en")
        everySuspend { discovery.getTrendingTags(any(), any()) } returns emptyList()
        setUp()
        credentials.complete(post.account.copy(id = "own"))
        main.onTabClick(MainScreenTab.EXPLORE)
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    private fun publications(access: PublicFeedAccess): PublicationsTabComponent {
        everySuspend { api.getPublicTimeline(any(), any(), null, null, null, null, any()) } returns StatusPage(emptyList(), null)
        everySuspend { api.publicFeedAccess() } returns access
        everySuspend { discovery.getTrendingStatuses(0, any()) } returns listOf(post)
        main.onTabClick(MainScreenTab.PUBLICATIONS)
        return (main.childStack.active.instance as MainComponent.Child.PublicationsTab).component
    }

    @Test
    fun trendingOpensPostsWithAnIndependentSearchAndBackReturnsToTheSelectedFeed() {
        everySuspend { api.search(any()) } returns Search(emptyList(), listOf(post), emptyList())
        search.onTypeSelected(SearchType.STATUSES)
        search.onQueryChanged("saved query")
        search.onSubmit()
        val original = search
        val retained = original.model.value
        assertThat(retained.results.statuses).isEqualTo(listOf(post))

        val tab = publications(PublicFeedAccess(local = false, remote = false))
        tab.onRemoteTabClick()
        val remote = tab.childStack.active.instance
        tab.onTrendingPostsClick()
        val trends = main.childStack.active.instance as MainComponent.Child.ExploreTab
        original.onStatusClicked(post.id)
        verifySuspend(exactly(0)) { api.getStatus(any()) }
        assertThat(trends.component.discovery.model.value.section).isEqualTo(Section.Posts)
        assertThat(trends.component.discovery.model.value.statuses).isEqualTo(listOf(post))
        assertThat(search.model.value.query).isEqualTo("")
        tab.onTrendingPostsClick()
        tab.onLocalTabClick()
        main.onTabClick(MainScreenTab.EXPLORE)
        assertThat(main.childStack.active.instance).isEqualTo(trends)
        assertThat(systemBack.back()).isEqualTo(true)
        assertThat((main.childStack.active.instance as MainComponent.Child.PublicationsTab).component).isEqualTo(tab)
        assertThat(tab.childStack.active.instance).isEqualTo(remote)
        main.onTabClick(MainScreenTab.EXPLORE)
        assertThat(search.model.value).isEqualTo(retained)
        verifySuspend(exactly(1)) { discovery.getTrendingStatuses(0, any()) }
        verifySuspend(exactly(1)) { discovery.getTrendingTags(0, any()) }
        verifySuspend(exactly(1)) { api.search(any()) }
    }

    @Test
    fun leavingTrendingByTabDisposesTheShortcutAndRejectsHiddenAndReplacedSessionActions() {
        val tab = publications(PublicFeedAccess(local = false, remote = false))
        val stackSize = main.childStack.value.items.size
        tab.onTrendingPostsClick()
        val trends = (main.childStack.active.instance as MainComponent.Child.ExploreTab).component.discovery
        main.onTabClick(MainScreenTab.HOME)
        trends.onStatusClick(post.id)
        tab.onTrendingPostsClick()
        assertThat(main.childStack.active.instance).hasClass(MainComponent.Child.HomeTab::class)
        main.onTabClick(MainScreenTab.EXPLORE)
        assertThat(main.childStack.value.items.size).isEqualTo(stackSize)
        assertThat((main.childStack.active.instance as MainComponent.Child.ExploreTab).component.discovery.model.value.section)
            .isEqualTo(Section.Tags)
        main.onTabClick(MainScreenTab.PUBLICATIONS)
        settings.token = "replacement"
        tab.onTrendingPostsClick()
        assertThat(main.childStack.active.instance).hasClass(MainComponent.Child.PublicationsTab::class)
        verifySuspend(exactly(1)) { discovery.getTrendingStatuses(0, any()) }
        verifySuspend(exactly(0)) { api.getStatus(any()) }
    }

    @Test
    fun partialRestrictionCannotOpenTrendingAndSwitchingToTheAvailableFeedDoesNotLeavePublications() {
        val tab = publications(PublicFeedAccess(local = false, remote = true))
        tab.onLocalTabClick()
        tab.onTrendingPostsClick()
        tab.onRemoteTabClick()
        assertThat(tab.childStack.active.instance.component.model.value.timeline).isEqualTo(Timeline.Public(local = false, remote = true))
        tab.onTrendingPostsClick()
        assertThat(main.childStack.active.instance).hasClass(MainComponent.Child.PublicationsTab::class)
        verifySuspend(exactly(0)) { discovery.getTrendingStatuses(any(), any()) }
    }

    @Test
    fun accountSearchOpensSelectedLocalIdAndPreservesFilterAcrossBackAndTabChanges() {
        val account = post.account.copy(id = "83", acct = "alex@remote.example")
        val query = "@${account.acct}"
        val request = SearchRequestBundle(query, "accounts", resolve = true, limit = 20)
        val accounts = listOf(account.copy(id = "84", acct = "alex@other.example"), account)
        everySuspend { api.search(request) } returns Search(accounts, emptyList(), emptyList())
        everySuspend { api.getAccount(account.id) } returns account
        everySuspend { api.getRelationships(listOf(account.id)) } returns listOf(Relationship(account.id))
        everySuspend { api.getFamiliarFollowers(account.id) } returns emptyList()

        search.onTypeSelected(SearchType.ACCOUNTS)
        search.onQueryChanged(query)
        search.onSubmit()
        search.onAccountClicked(account.id)
        val profile = (active as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.account).isEqualTo(account)
        profile.onBack()
        assertThat(search.model.value.type).isEqualTo(SearchType.ACCOUNTS)
        main.onTabClick(MainScreenTab.HOME)
        main.onTabClick(MainScreenTab.EXPLORE)
        assertThat(search.model.value.query).isEqualTo(query)
        assertThat(search.model.value.results.accounts).isEqualTo(accounts)
        verifySuspend(exactly(1)) { api.search(request) }
        verifySuspend(exactly(0)) { api.lookupAccount(any()) }
    }

    @Test
    fun urlRetryOpensResolvedPostByLocalIdAndBackKeepsResults() {
        val request = SearchRequestBundle(post.url, resolve = true, limit = 20)
        everySuspend { api.search(request) } throws RemoteServerException(null, 503, null)
        search.onQueryChanged(post.url)
        search.onSubmit()
        assertThat(search.model.value.failed).isEqualTo(true)
        everySuspend { api.search(request) } returns Search(emptyList(), listOf(post), emptyList())
        everySuspend { api.getStatus(post.id) } returns post
        everySuspend { api.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
        search.onRetry()
        search.onStatusClicked(post.id)
        val thread = (active as RootComponent.Child.Thread).component
        assertThat(thread.items.value.items).isEqualTo(listOf(post))
        thread.onBack()
        assertThat(search.model.value.query).isEqualTo(post.url)
        assertThat(search.model.value.results.statuses).isEqualTo(listOf(post))
        assertThat(search.model.value.failed).isEqualTo(false)
        verifySuspend(exactly(2)) { api.search(request) }
    }

    @Test
    fun tagFromSecondPageOpensTimelineAndBackKeepsOtherCategoriesAndFullTextHint() {
        val request = SearchRequestBundle("cat", limit = 20)
        val next = request.copy(type = "hashtags", offset = 20)
        val tag = HashTag("cats", "https://example.org/tags/cats", emptyList(), false, true, true, false)
        val tags = List(20) { tag.copy(name = "cat$it") }
        val results = Search(listOf(post.account), emptyList(), tags)
        everySuspend { api.search(request) } returns results
        everySuspend { api.search(next) } returns Search(emptyList(), emptyList(), listOf(tag))
        everySuspend { api.getHashTagTimeline(tag.name, null, null, null, null, null, null, any()) } returns StatusPage(listOf(post), null)

        everySuspend { discovery.getTag(tag.name) } returns tag
        search.onQueryChanged(request.query)
        search.onSubmit()
        search.onLoadMore(SearchType.HASHTAGS)
        search.onTagClicked(tag.name)
        val timeline = (active as RootComponent.Child.ViewTimeline).component
        assertThat(timeline.model.value.timeline).isEqualTo(Timeline.HashTag(tag.name))
        assertThat(timeline.items.value.items).isEqualTo(listOf(post))
        timeline.onBack()
        assertThat(search.model.value.results).isEqualTo(results.copy(hashtags = tags + tag))
        assertThat(search.model.value.showFullTextHint).isEqualTo(true)
        verifySuspend(exactly(1)) { api.search(request) }
        verifySuspend(exactly(1)) { api.search(next) }
    }

    @Test
    fun followedTagUnfollowUpdatesTheListWhenReturningFromTheTimeline() {
        val tag = HashTag("cats", "https://example.org/tags/cats", emptyList(), true, true, true, false)
        everySuspend { api.getProfileLocked(null) } returns false
        everySuspend { discovery.getFollowedTags(null, any()) } returns HashTagPage(listOf(tag), null)
        everySuspend { discovery.getTag(tag.name) } returns tag
        everySuspend { discovery.unfollowTag(tag.name) } returns tag.copy(following = false)
        everySuspend { api.getHashTagTimeline(tag.name, null, null, null, null, null, null, any()) } returns StatusPage(emptyList(), null)
        main.onTabClick(MainScreenTab.PROFILE)
        (main.childStack.active.instance as MainComponent.Child.ProfileTab).component.onFollowedTagsClick()
        val tags = (active as RootComponent.Child.FollowedTags).component
        tags.onTagClick(tag.name)
        val screen = active as RootComponent.Child.ViewTimeline
        checkNotNull(screen.tag).onSetFollowing(false)
        screen.component.onBack()
        assertThat((active as RootComponent.Child.FollowedTags).component.model.value.tags).isEqualTo(emptyList())
        verifySuspend(exactly(1)) { discovery.unfollowTag(tag.name) }
    }

    @Test
    fun collectionUrlUsesLocalIdAndRechecksCapabilityWhenOpeningResult() {
        val url = "https://remote.example/@alex/collections/909"
        val card = AccountCollection("7", "2", "Trail guides", url = url)
        val request = SearchRequestBundle(url, resolve = true, limit = 20)
        val supported = Instance(config = Instance.Config(mastodonApiVersion = 10))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(supported)
        everySuspend { api.search(request) } returns Search(emptyList(), emptyList(), emptyList(), listOf(card))
        everySuspend { collections.getCollection(card.id) } returns card.copy(description = "Local details")
        search.onQueryChanged(url)
        search.onSubmit()
        assertThat(search.model.value.results.collections).isEqualTo(listOf(card))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance())
        search.onCollectionClicked(card.id)
        assertThat((active as RootComponent.Child.Collections).component.model.value.available).isEqualTo(false)
        verifySuspend(exactly(0)) { collections.getCollection(any()) }
        component.onBack()
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(supported)
        search.onCollectionClicked(card.id)
        assertThat((active as RootComponent.Child.Collections).component.model.value.selected?.description).isEqualTo("Local details")
        component.onBack()
        assertThat(search.model.value.query).isEqualTo(url)
        verifySuspend(exactly(1)) { collections.getCollection("7") }
        verifySuspend(exactly(1)) { api.search(request) }
    }

    @Test
    fun pushTapPreservesCollectionDraftAndRechecksInstallationOnReturn() {
        val url = "https://example.org/@me/collections/7"
        val card = AccountCollection("7", settings.ownId, "Trail guides", url = url)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(config = Instance.Config(mastodonApiVersion = 10)))
        everySuspend { api.search(any()) } returns Search(emptyList(), emptyList(), emptyList(), listOf(card))
        everySuspend { collections.getCollection(card.id) } returns card
        search.onQueryChanged(url)
        search.onSubmit()
        search.onCollectionClicked(card.id)
        val screen = active as RootComponent.Child.Collections
        val draft = CollectionDraft("New title")
        screen.component.onEdit(draft)
        var current = true
        component.openPushNotifications { current }
        assertThat(active).isEqualTo(screen)
        assertThat(screen.component.model.value.draft).isEqualTo(draft)
        current = false
        component.onBack()
        assertThat(screen.component.model.value.dirty).isEqualTo(true)
        screen.component.onDiscard()
        component.onBack()
        assertThat(main.childStack.active.instance).hasClass(MainComponent.Child.ExploreTab::class)
    }

    @Test
    fun editingAndDeletingACollectionUpdatesTheOriginalSearch() {
        val url = "https://example.org/@me/collections/7"
        val card = AccountCollection("7", settings.ownId, "Trail guides", url = url)
        val draft = CollectionDraft("New title")
        val renamed = card.copy(name = draft.name)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(config = Instance.Config(mastodonApiVersion = 10)))
        everySuspend { api.search(any()) } returns Search(emptyList(), emptyList(), emptyList(), listOf(card))
        everySuspend { collections.getCollection(card.id) } returns card
        everySuspend { collections.updateCollection(card.id, draft) } returns renamed
        everySuspend { collections.deleteCollection(card.id) } returns Unit
        search.onQueryChanged(url)
        search.onSubmit()
        search.onCollectionClicked(card.id)
        with((active as RootComponent.Child.Collections).component) {
            onEdit(draft)
            onUpdate(draft)
        }
        component.onBack()
        assertThat(search.model.value.results.collections).isEqualTo(listOf(renamed))
        search.onCollectionClicked(card.id)
        (active as RootComponent.Child.Collections).component.onDelete()
        assertThat(search.model.value.results.collections).isEqualTo(emptyList())
    }

    @Test
    fun unauthorizedSearchClearsSessionAndReturnsToSignIn() {
        everySuspend { api.search(any()) } throws RemoteServerException(null, 401, null)
        search.onQueryChanged("cats")
        search.onSubmit()
        assertThat(active).hasClass(RootComponent.Child.Auth::class)
        assertThat(settings.token).isEqualTo("")
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle, backHandler = systemBack),
        storeFactory = DefaultStoreFactory(),
        unauthorizedApi = server,
        authorizedApi = api,
        discoveryApi = discovery,
        collectionsApi = collections,
        oauthApi = mock(),
        database = database,
        settings = settings,
        platformTools = tools,
        dispatchers = testDispatchers,
    )
}
