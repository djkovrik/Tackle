package com.sedsoftware.tackle.search.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.ComponentOutput.SingleStatus
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.search.SearchApi
import com.sedsoftware.tackle.search.SearchComponent
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.search.integration.SearchFixtures.account
import com.sedsoftware.tackle.search.integration.SearchFixtures.post
import com.sedsoftware.tackle.search.integration.SearchFixtures.tag
import com.sedsoftware.tackle.utils.test.ComponentTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class SearchComponentTest : ComponentTest<SearchComponent>() {
    private val requests = mutableListOf<SearchRequestBundle>()
    private val responses = ArrayDeque<CompletableDeferred<Search>>()
    private val empty = Search(emptyList(), emptyList(), emptyList())
    private var collectionsEnabled = false
    private val model get() = component.model.value

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun submitSearchesAllCategoriesAndOnlyCurrentRowsCanNavigate() = runTest {
        component.onQueryChanged("   ")
        component.onSubmit()
        component.onQueryChanged(" hello  ")
        assertThat(requests.isEmpty()).isTrue()
        val results = Search(listOf(account), listOf(post), listOf(tag("Hello")))
        respond(results)
        component.onSubmit()
        assertThat(requests.single()).isEqualTo(SearchRequestBundle("hello", limit = 20))
        assertThat(model.results).isEqualTo(results)
        assertThat(model.showFullTextHint).isFalse()
        component.onAccountClicked(account.id)
        component.onStatusClicked(post.id)
        component.onTagClicked("Hello")
        component.onQueryChanged("")
        assertThat(model.results).isEqualTo(empty)
        component.onAccountClicked(account.id)
        component.onStatusClicked(post.id)
        component.onTagClicked("Hello")
        assertThat(componentOutput).isEqualTo(
            listOf(SingleStatus.AuthorRequested(account.id), SingleStatus.ThreadRequested(post.id), SingleStatus.HashTagClicked("Hello"))
        )
    }

    @Test
    fun selectingATypeReissuesTheSubmittedTextAndLimitsTheHintToSearchesIncludingPosts() = runTest {
        val matches = empty.copy(accounts = listOf(account))
        respond(matches)
        respond(matches)
        respond(empty)
        respond(empty)
        submit("travel")
        assertThat(model.showFullTextHint).isTrue()
        component.onTypeSelected(SearchType.ACCOUNTS)
        assertThat(model.showFullTextHint).isFalse()
        component.onTypeSelected(SearchType.STATUSES)
        assertThat(model.results).isEqualTo(empty)
        assertThat(model.showFullTextHint).isTrue()
        component.onTypeSelected(SearchType.HASHTAGS)
        assertThat(model.type).isEqualTo(SearchType.HASHTAGS)
        assertThat(model.showFullTextHint).isFalse()
        assertThat(requests.map { it.type }).isEqualTo(listOf(null, "accounts", "statuses", "hashtags"))
        assertThat(requests.all { it.query == "travel" && it.offset == null }).isTrue()
    }

    @Test
    fun remoteAddressAndUrlAreResolvedOnExplicitSubmit() = runTest {
        respond(empty.copy(accounts = listOf(account)))
        respond(empty.copy(statuses = listOf(post)))
        submit(account.acct)
        assertThat(model.results.accounts.single()).isEqualTo(account)
        val url = post.url + "?a=1&b=2"
        submit(url)
        assertThat(model.results.statuses.single()).isEqualTo(post)
        assertThat(requests).isEqualTo(listOf(account.acct, url).map { SearchRequestBundle(it, resolve = true, limit = 20) })
    }

    @Test
    fun resolvingCollectionUrlOnRetryOpensOnlyTheCurrentServerResult() = runTest {
        collectionsEnabled = true
        val url = "https://remote.example/collections/123"
        val collection = AccountCollection("007", "003", "Artists")
        responses.add(CompletableDeferred<Search>().apply { completeExceptionally(IllegalStateException("offline")) })
        respond(empty.copy(collections = listOf(collection, collection)))
        submit(url)
        assertThat(model.failed).isTrue()
        component.onRetry()
        val expected = SearchRequestBundle(url, resolve = true, limit = 20)
        assertThat(requests).isEqualTo(listOf(expected, expected))
        assertThat(model.results.collections).isEqualTo(listOf(collection))
        assertThat(model.hasMore.isEmpty()).isTrue()
        assertThat(model.showFullTextHint).isFalse()
        component.onCollectionClicked("123")
        component.onCollectionClicked(collection.id)
        component.onQueryChanged("")
        component.onCollectionClicked(collection.id)
        assertThat(componentOutput.drop(1)).isEqualTo(listOf(SingleStatus.CollectionRequested("007")))
    }

    @Test
    fun unsupportedAndTypedSearchesKeepOtherResultsWithoutExposingCollections() = runTest {
        val collection = AccountCollection("007", "003", "Artists")
        val matches = empty.copy(accounts = listOf(account))
        repeat(2) { respond(matches.copy(collections = listOf(collection))) }
        submit("https://remote.example/collections/123")
        assertThat(model.results).isEqualTo(matches)
        component.onCollectionClicked(collection.id)
        collectionsEnabled = true
        component.onTypeSelected(SearchType.ACCOUNTS)
        assertThat(model.results).isEqualTo(matches)
        component.onCollectionClicked(collection.id)
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun changesOnlyAVisibleCollectionAndKeepsDeletionAcrossLatePages() = runTest {
        collectionsEnabled = true
        val original = AccountCollection("007", "003", "Artists")
        val updated = original.copy(name = "Photographers", sensitive = true)
        val unrelated = original.copy(id = "009")
        val delayed = CompletableDeferred<Search>()
        respond(empty.copy(statuses = listOf(post), collections = listOf(original)))
        responses.add(delayed)
        submit("artists")
        component.onCollectionChanged(unrelated.id, unrelated)
        component.onCollectionChanged(original.id, unrelated)
        assertThat(model.results.collections).isEqualTo(listOf(original))
        component.onCollectionChanged(original.id, updated)
        assertThat(model.results.collections).isEqualTo(listOf(updated))
        component.onLoadMore(SearchType.STATUSES)
        assertThat(model.loading).isTrue()
        component.onCollectionChanged(original.id, null)
        val next = post.copy(id = "next")
        delayed.complete(empty.copy(statuses = listOf(next), collections = listOf(original)))
        assertThat(model.results).isEqualTo(empty.copy(statuses = listOf(post, next)))
        component.onCollectionClicked(original.id)
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun deletionDuringUrlResolutionSuppressesTheStaleResponseUntilResubmission() = runTest {
        collectionsEnabled = true
        val collection = AccountCollection("007", "003", "Artists")
        val results = empty.copy(collections = listOf(collection))
        val delayed = CompletableDeferred<Search>()
        responses.add(delayed)
        submit("https://remote.example/collections/123")
        component.onCollectionChanged(collection.id, null)
        delayed.complete(results)
        assertThat(model.results).isEqualTo(empty)
        respond(results)
        component.onSubmit()
        assertThat(model.results).isEqualTo(results)
    }

    @Test
    fun remoteUsernamesWithDotsAndHyphensCanBeResolved() = runTest {
        val dotted = "@first.last@remote.example"
        val hyphenated = "first-last@remote.example"
        repeat(4) { respond(empty) }
        submit(dotted)
        submit(hyphenated)
        component.onTypeSelected(SearchType.ACCOUNTS)
        submit(dotted)
        assertThat(requests.map { it.query }).isEqualTo(listOf(dotted, hyphenated, hyphenated, dotted))
        assertThat(requests.all { it.resolve == true }).isTrue()
    }

    @Test
    fun searchOperatorIsNotARemoteAddress() = runTest {
        respond(empty)
        respond(empty)
        submit("from:@alice")
        assertThat(model.showFullTextHint).isTrue()
        component.onTypeSelected(SearchType.STATUSES)
        assertThat(model.showFullTextHint).isTrue()
        assertThat(requests.all { it.resolve == null }).isTrue()
    }

    @Test
    fun aShortPageOfPostsCanHaveAnotherWindowAfterServerFiltering() = runTest {
        val first = List(19) { post.copy(id = "post$it") }
        respond(empty.copy(statuses = first))
        respond(empty.copy(statuses = listOf(post)))
        respond(empty.copy(statuses = listOf(post)))
        submit("hello")
        repeat(3) { component.onLoadMore(SearchType.STATUSES) }
        assertThat(requests.map { it.offset }).isEqualTo(listOf(null, 20, 40))
        assertThat(model.results.statuses).isEqualTo(first + post)
        assertThat(model.hasMore.isEmpty()).isTrue()
    }

    @Test
    fun typedPagingErrorsStayInlineButExpiredCredentialsReachRoot() = runTest {
        component.onTypeSelected(SearchType.ACCOUNTS)
        val page = empty.copy(accounts = List(20) { account.copy(id = "a$it") })
        respond(page)
        val expired = RemoteServerException(null, 401, null)
        for (failure in listOf(RemoteServerException(null, 503, null), expired)) {
            responses.add(CompletableDeferred<Search>().apply { completeExceptionally(failure) })
        }
        submit("river")
        component.onLoadMore(SearchType.ACCOUNTS)
        assertThat(model.failed).isTrue()
        assertThat(model.results).isEqualTo(page)
        assertThat(componentOutput.isEmpty()).isTrue()
        component.onRetry()
        assertThat((componentOutput.single() as ComponentOutput.Common.ErrorCaught).throwable).isEqualTo(expired)
    }

    @Test
    fun failedAppendRetriesOnlyItsCategoryAndRepeatedPagesStop() = runTest {
        val accounts = List(20) { account.copy(id = "a$it") }
        val tags = List(20) { tag("tag$it") }
        val results = Search(accounts, emptyList(), tags)
        val failure = IllegalStateException("offline")
        respond(results)
        responses.add(CompletableDeferred<Search>().apply { completeExceptionally(failure) })
        respond(empty.copy(hashtags = listOf(tags.last(), tag("last"))))
        respond(empty.copy(accounts = accounts))
        submit("test")
        assertThat(model.hasMore).isEqualTo(setOf(SearchType.ACCOUNTS, SearchType.HASHTAGS))
        component.onLoadMore(SearchType.HASHTAGS)
        assertThat(model.failed).isTrue()
        assertThat(model.loading).isFalse()
        assertThat(model.results).isEqualTo(results)
        assertThat((componentOutput.single() as ComponentOutput.Common.ErrorCaught).throwable.message).isEqualTo("offline")
        component.onRetry()
        assertThat(model.failed).isFalse()
        assertThat(model.hasMore).isEqualTo(setOf(SearchType.ACCOUNTS))
        component.onLoadMore(SearchType.ACCOUNTS)
        component.onLoadMore(SearchType.ACCOUNTS)
        assertThat(model.results).isEqualTo(results.copy(hashtags = tags + tag("last")))
        assertThat(model.hasMore.isEmpty()).isTrue()
        val first = SearchRequestBundle("test", limit = 20)
        val moreTags = first.copy(type = "hashtags", offset = 20)
        assertThat(requests).isEqualTo(listOf(first, moreTags, moreTags, first.copy(type = "accounts", offset = 20)))
    }

    @Test
    fun overlappingPagesAdvanceByTheServerCountAndIgnoreConcurrentLoads() = runTest {
        val filter = Filter("1", "Muted", listOf(FilterContext.PUBLIC), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = post.copy(id = "hidden", filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val first = List(19) { post.copy(id = "s${it + 1}") }
        val second = List(20) { post.copy(id = "s${it + 19}") }
        val pending = CompletableDeferred<Search>()
        respond(empty.copy(statuses = first + hidden))
        responses.add(pending)
        respond(empty)
        component.onTypeSelected(SearchType.STATUSES)
        submit("hello")
        assertThat(model.results.statuses).isEqualTo(first)
        component.onStatusClicked(hidden.id)
        assertThat(componentOutput.isEmpty()).isTrue()
        component.onLoadMore(SearchType.STATUSES)
        component.onLoadMore(SearchType.STATUSES)
        assertThat(model.loading).isTrue()
        pending.complete(empty.copy(statuses = second))
        component.onLoadMore(SearchType.STATUSES)
        assertThat(requests.map { it.offset }).isEqualTo(listOf(null, 20, 40))
        assertThat(requests.all { it.type == "statuses" }).isTrue()
        assertThat(model.results.statuses).isEqualTo(first + second.drop(1))
        assertThat(model.hasMore.isEmpty()).isTrue()
    }

    @Test
    fun editsDuringTheFirstSearchApplyOnlyToMatchingResultsOfThatRequest() = runTest {
        collectionsEnabled = true
        val original = AccountCollection("007", "003", "Artists")
        val updated = original.copy(name = "Photographers", sensitive = true)
        val boost = post.copy(id = "boost", reblog = post)
        val edited = post.copy(content = "edited", contentAsPlainText = "edited")
        val page = empty.copy(statuses = listOf(boost), collections = listOf(original))
        val delayed = CompletableDeferred<Search>()
        responses.add(delayed)
        submit("artists")
        component.updateStatus(edited)
        component.updateStatus(post.copy(id = "other"))
        component.onCollectionChanged(original.id, updated)
        delayed.complete(page)
        assertThat(model.results.statuses.single().reblog).isEqualTo(edited)
        assertThat(model.results.collections).isEqualTo(listOf(updated))

        respond(page)
        component.onSubmit()
        assertThat(model.results).isEqualTo(page)
    }

    @Test
    fun editsSurviveAnOverlappingPageAndDeletingTheOriginalRemovesItsBoost() = runTest {
        val boost = post.copy(id = "boost", reblog = post)
        respond(empty.copy(statuses = listOf(boost)))
        val delayed = CompletableDeferred<Search>()
        responses.add(delayed)
        submit("hello")
        component.onStatusClicked(boost.id)
        assertThat(componentOutput.single()).isEqualTo(SingleStatus.ThreadRequested(post.id))
        component.onLoadMore(SearchType.STATUSES)
        val edited = post.copy(content = "edited")
        component.updateStatus(edited)
        delayed.complete(empty.copy(statuses = listOf(boost)))
        assertThat(model.results.statuses.single().reblog).isEqualTo(edited)
        component.removeStatus(post.id)
        assertThat(model.results).isEqualTo(empty)
    }

    @Test
    fun latePageCannotRestoreDeletedPostsOrBoosts() = runTest {
        val delayed = CompletableDeferred<Search>()
        respond(empty.copy(statuses = listOf(post)))
        responses.add(delayed)
        submit("hello")
        component.onLoadMore(SearchType.STATUSES)
        component.removeStatus(post.id)
        val next = post.copy(id = "next")
        delayed.complete(empty.copy(statuses = listOf(post, post.copy(id = "boost", reblog = post), next)))
        assertThat(model.results.statuses).isEqualTo(listOf(next))
    }

    @Test
    fun safetyChangesClearResultsAndCancelPagingWithoutResubmitting() = runTest {
        val page = empty.copy(statuses = listOf(post))
        respond(page)
        val delayed = CompletableDeferred<Search>()
        responses.add(delayed)
        submit("hello")
        component.onLoadMore(SearchType.STATUSES)
        component.invalidateResults()
        delayed.complete(page)
        assertThat(model).isEqualTo(SearchComponent.Model(query = "hello"))
        assertThat(requests.size).isEqualTo(2)
    }

    @Test
    fun editingTheQueryCancelsAnOutstandingRequestWithoutShowingAnError() = runTest {
        val delayed = CompletableDeferred<Search>()
        responses.add(delayed)
        submit("old")
        component.updateStatus(post.copy(content = "old edit"))
        assertThat(model.loading).isTrue()
        component.onQueryChanged("new")
        assertThat(model.loading).isFalse()
        val fresh = empty.copy(accounts = listOf(account), statuses = listOf(post))
        respond(fresh)
        component.onSubmit()
        delayed.complete(empty.copy(statuses = listOf(post)))
        assertThat(model.results).isEqualTo(fresh)
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    private fun respond(results: Search) {
        responses.add(CompletableDeferred(results))
    }

    private fun submit(query: String) {
        component.onQueryChanged(query)
        component.onSubmit()
    }

    override fun createComponent(): SearchComponent =
        SearchComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = SearchApi { request ->
                requests.add(request)
                responses.removeFirst().await()
            },
            supportsCollections = { collectionsEnabled },
            output = componentOutput::add,
            dispatchers = testDispatchers,
        )
}
