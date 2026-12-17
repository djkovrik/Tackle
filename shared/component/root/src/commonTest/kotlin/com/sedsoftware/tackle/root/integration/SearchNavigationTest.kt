package com.sedsoftware.tackle.root.integration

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
    private val api = mock<AuthorizedApi>()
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
        setUp()
        credentials.complete(post.account.copy(id = "own"))
        main.onTabClick(MainScreenTab.EXPLORE)
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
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
    fun unauthorizedSearchClearsSessionAndReturnsToSignIn() {
        everySuspend { api.search(any()) } throws RemoteServerException(null, 401, null)
        search.onQueryChanged("cats")
        search.onSubmit()
        assertThat(active).hasClass(RootComponent.Child.Auth::class)
        assertThat(settings.token).isEqualTo("")
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        storeFactory = DefaultStoreFactory(),
        unauthorizedApi = server,
        authorizedApi = api,
        oauthApi = mock(),
        database = database,
        settings = settings,
        platformTools = tools,
        dispatchers = testDispatchers,
    )
}
