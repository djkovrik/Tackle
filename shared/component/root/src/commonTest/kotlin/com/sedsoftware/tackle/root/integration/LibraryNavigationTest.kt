package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.decompose.router.items.Items
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.StatusContextAction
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalDecomposeApi::class)
class LibraryNavigationTest : ComponentTest<RootComponent>() {
    private val api = mock<AuthorizedApi>()
    private val discovery = mock<DiscoveryApi>()
    private val server = mock<UnauthorizedApi>()
    private val database = mock<TackleDatabase>()
    private val tools = mock<TacklePlatformTools>()
    private val post = ReplyFixtures.status.copy(id = "42", favourited = true, bookmarked = true)
    private val first = ParamsPagination(limit = 25)
    private val next = first.copy(maxId = "cursor")
    private val home: HomeTabComponent
        get() {
            val main = component.childStack.active.instance as RootComponent.Child.Main
            return (main.component.childStack.active.instance as MainComponent.Child.HomeTab).component
        }

    @BeforeTest
    fun signIn() {
        val credentials = CompletableDeferred<Account>()
        everySuspend { api.verifyCredentials() } calls { credentials.await() }
        everySuspend { server.getServerInfo(any()) } returns Instance()
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance())
        everySuspend { api.getPreferences() } returns UserPreferences()
        everySuspend { api.getMarker(MarkerTimeline.HOME) } returns null
        everySuspend { api.getHomeTimeline(null, null, null, any()) } returns StatusPage(listOf(post), null)
        every { tools.getCurrentLocale() } returns AppLocale("English", "en")
        setUp()
        credentials.complete(post.account.copy(id = "own"))
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun favouritesRetrySecondPageAndRemoveFromRetainedHomeCard() {
        val origin = home
        val newer = post.copy(id = "50")
        val removed = post.copy(favourited = false, favouritesCount = 1)
        everySuspend { api.favourites(first) } returns StatusPage(listOf(newer), "cursor")
        everySuspend { api.favourites(next) } throws IllegalStateException("offline")
        everySuspend { api.unfavouriteStatus(post.id) } returns removed
        origin.onFavouritesClick()
        val list = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        assertThat(list.model.value.timeline).isEqualTo(Timeline.Favourites)
        list.onLoadMoreRequest()
        assertThat(list.model.value.failed).isEqualTo(true)
        assertThat(list.items.value.items).isEqualTo(listOf(newer))
        everySuspend { api.favourites(next) } returns StatusPage(listOf(post), null)
        list.onRetry()
        assertThat(list.items.value.items).isEqualTo(listOf(newer, post))
        list.items[post].onStatusAction(StatusAction.FAVOURITE)
        assertThat(list.items.value.items).isEqualTo(listOf(newer))
        list.onBack()
        assertThat(home).isEqualTo(origin)
        assertThat(home.homeTimeline.items.value.items.single()).isEqualTo(removed)
        verifySuspend(exactly(2)) { api.favourites(next) }
    }

    @Test
    fun bookmarkRemovalIsConfirmedBeforeLeavingAnEmptyCollection() {
        val origin = home
        val removed = post.copy(bookmarked = false)
        everySuspend { api.bookmarks(first) } returns StatusPage(listOf(post), null)
        everySuspend { api.unbookmarkStatus(post.id) } throws IllegalStateException("offline")
        origin.onBookmarksClick()
        val list = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        assertThat(list.model.value.timeline).isEqualTo(Timeline.Bookmarks)
        list.items.setActiveItems { mapOf(post to Items.ActiveLifecycleState.RESUMED) }
        list.items[post].onMenuActionClick(StatusContextAction.UNBOOKMARK)
        assertThat(list.items.value.items.single()).isEqualTo(post)
        assertThat(origin.homeTimeline.items.value.items.single()).isEqualTo(post)
        everySuspend { api.unbookmarkStatus(post.id) } returns removed
        list.items.setActiveItems { mapOf(post to Items.ActiveLifecycleState.RESUMED) }
        list.items[post].onMenuActionClick(StatusContextAction.UNBOOKMARK)
        assertThat(list.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(list.model.value.emptyPlaceholderVisible).isEqualTo(true)
        component.onBack()
        assertThat(home.homeTimeline.items.value.items.single()).isEqualTo(removed)
        verifySuspend(exactly(2)) { api.unbookmarkStatus(post.id) }
    }

    @Test
    fun staleBookmarkRemovalDoesNotReopenARevokedQuoteInRetainedHome() {
        val timeline = home.homeTimeline
        val original = post.copy(id = "43")
        val accepted = post.copy(quote = StatusQuote(QuoteState.ACCEPTED, original))
        val restricted = post.copy(quote = StatusQuote(QuoteState.REVOKED))
        timeline.updateStatus(restricted)
        everySuspend { api.bookmarks(first) } returns StatusPage(listOf(accepted), null)
        everySuspend { api.unbookmarkStatus(post.id) } returns accepted.copy(bookmarked = false)
        home.onBookmarksClick()
        val saved = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        saved.items.setActiveItems { mapOf(accepted to Items.ActiveLifecycleState.RESUMED) }
        saved.items[accepted].onMenuActionClick(StatusContextAction.UNBOOKMARK)
        saved.onBack()
        val remaining = timeline.items.value.items.single()
        assertThat(remaining.bookmarked).isEqualTo(false)
        assertThat(remaining.quote).isEqualTo(restricted.quote)
        timeline.items[remaining].onStatusClick(quoted = true)
        assertThat(home.homeTimeline).isEqualTo(timeline)
        verifySuspend(exactly(0)) { api.getStatus(original.id) }
    }

    @Test
    fun deletingQuotedPostInsideThreadLeavesANonOpenableCardInHome() {
        val timeline = home.homeTimeline
        val own = post.copy(id = "43", account = post.account.copy(id = "own"))
        val quoting = post.copy(quote = StatusQuote(QuoteState.ACCEPTED, own))
        timeline.updateStatus(quoting)
        everySuspend { api.getStatus(own.id) } returns own
        everySuspend { api.getStatusContext(own.id) } returns StatusContext(emptyList(), emptyList())
        everySuspend { api.deleteStatus(own.id, true) } returns Unit

        timeline.items[quoting].onStatusClick(quoted = true)
        val thread = (component.childStack.active.instance as RootComponent.Child.Thread).component
        thread.items.setActiveItems { mapOf(own to Items.ActiveLifecycleState.RESUMED) }
        thread.items[own].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        thread.onBack()
        val remaining = timeline.items.value.items.single()
        assertThat(remaining.quote).isEqualTo(StatusQuote(QuoteState.DELETED))
        timeline.items[remaining].onStatusClick(quoted = true)
        assertThat(home.homeTimeline).isEqualTo(timeline)
    }

    @Test
    fun deletingFromHashtagAlsoRemovesTheOriginalAndBoostFromHome() {
        val timeline = home.homeTimeline
        val own = post.copy(account = post.account.copy(id = "own"))
        val boost = post.copy(id = "43", reblog = own)
        timeline.updateStatus(own)
        timeline.showCreatedStatus(boost)
        everySuspend { discovery.getTag("music") } returns
            HashTag("music", "https://example.org/tags/music", emptyList(), false, true, true, false)
        everySuspend { api.getHashTagTimeline("music", null, null, null, null, null, null, any()) } returns StatusPage(listOf(own), null)
        everySuspend { api.deleteStatus(own.id, true) } returns Unit

        timeline.items[own].onHashTagClick("music")
        val tag = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        tag.items.setActiveItems { mapOf(own to Items.ActiveLifecycleState.RESUMED) }
        tag.items[own].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        assertThat(tag.items.value.items.isEmpty()).isEqualTo(true)
        tag.onBack()
        assertThat(home.homeTimeline.items.value.items.isEmpty()).isEqualTo(true)
        verifySuspend(exactly(1)) { api.deleteStatus(own.id, true) }
    }

    @Test
    fun deletingFromBookmarksWhileRefreshingCannotBringThePostBack() {
        val own = post.copy(account = post.account.copy(id = "own"))
        home.homeTimeline.updateStatus(own)
        everySuspend { api.bookmarks(first) } returns StatusPage(listOf(own), null)
        everySuspend { api.deleteStatus(own.id, true) } returns Unit
        home.onBookmarksClick()
        val saved = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        val delayed = CompletableDeferred<StatusPage>()
        everySuspend { api.bookmarks(first) } calls { delayed.await() }
        saved.onPullToRefresh()
        saved.items.setActiveItems { mapOf(own to Items.ActiveLifecycleState.RESUMED) }
        saved.items[own].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        delayed.complete(StatusPage(listOf(own), "older"))
        assertThat(saved.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(saved.model.value.loadMoreKey != null).isEqualTo(true)
        saved.onBack()
        assertThat(home.homeTimeline.items.value.items.isEmpty()).isEqualTo(true)
    }

    @Test
    fun deletingOwnBookmarkedPostRemovesItFromHomeAndSavedRows() {
        val origin = home
        val ownPost = post.copy(account = post.account.copy(id = "own"))
        origin.homeTimeline.updateStatus(ownPost)
        everySuspend { api.bookmarks(first) } returns StatusPage(listOf(ownPost), null)
        everySuspend { api.deleteStatus(ownPost.id, true) } returns Unit
        origin.onBookmarksClick()
        val saved = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        saved.items.setActiveItems { mapOf(ownPost to Items.ActiveLifecycleState.RESUMED) }
        saved.items[ownPost].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        verifySuspend(exactly(1)) { api.deleteStatus(ownPost.id, true) }
        assertThat(saved.model.value.emptyPlaceholderVisible).isEqualTo(true)
        saved.onBack()
        assertThat(home.homeTimeline.items.value.items.isEmpty()).isEqualTo(true)
    }

    @Test
    fun boostingInThreadUpdatesRetainedHomeOnlyAfterSuccess() {
        val timeline = home.homeTimeline
        val boosted = post.copy(reblogged = true, reblogsCount = 8)
        val wrapper = post.copy(id = "43", reblog = boosted)
        everySuspend { api.getStatus(post.id) } returns post
        everySuspend { api.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
        everySuspend { api.boostStatus(post.id) } throws IllegalStateException("offline")
        timeline.items[post].onStatusClick()
        val thread = (component.childStack.active.instance as RootComponent.Child.Thread).component
        thread.items[post].onStatusAction(StatusAction.REBLOG)
        assertThat(timeline.items.value.items.single()).isEqualTo(post)

        everySuspend { api.boostStatus(post.id) } returns wrapper
        thread.items[post].onStatusAction(StatusAction.REBLOG)
        thread.onBack()
        assertThat(home.homeTimeline.items.value.items.single()).isEqualTo(boosted)
        verifySuspend(exactly(2)) { api.boostStatus(post.id) }
    }

    @Test
    fun togglingBookmarkInThreadUpdatesBothRetainedTimelines() {
        val origin = home
        val removed = post.copy(bookmarked = false)
        everySuspend { api.bookmarks(first) } returns StatusPage(listOf(post), null)
        everySuspend { api.getStatus(post.id) } returns post
        everySuspend { api.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
        everySuspend { api.unbookmarkStatus(post.id) } returns removed
        everySuspend { api.bookmarkStatus(post.id) } returns post
        origin.onBookmarksClick()
        val saved = (component.childStack.active.instance as RootComponent.Child.ViewTimeline).component
        saved.items[post].onStatusClick()
        val thread = (component.childStack.active.instance as RootComponent.Child.Thread).component
        thread.items.setActiveItems { mapOf(post to Items.ActiveLifecycleState.RESUMED) }
        thread.items[post].onMenuActionClick(StatusContextAction.UNBOOKMARK)
        assertThat(saved.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(origin.homeTimeline.items.value.items.single()).isEqualTo(removed)
        thread.items.setActiveItems { mapOf(removed to Items.ActiveLifecycleState.RESUMED) }
        thread.items[removed].onMenuActionClick(StatusContextAction.BOOKMARK)
        thread.onBack()
        assertThat(saved.items.value.items).isEqualTo(listOf(post))
        assertThat(saved.model.value.emptyPlaceholderVisible).isEqualTo(false)
        saved.onBack()
        assertThat(home.homeTimeline.items.value.items.single()).isEqualTo(post)
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        storeFactory = DefaultStoreFactory(),
        unauthorizedApi = server,
        authorizedApi = api,
        discoveryApi = discovery,
        collectionsApi = mock(),
        oauthApi = mock(),
        database = database,
        settings = SessionSettings(),
        platformTools = tools,
        dispatchers = testDispatchers,
    )
}
