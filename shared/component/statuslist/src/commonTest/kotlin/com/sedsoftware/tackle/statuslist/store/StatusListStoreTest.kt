package com.sedsoftware.tackle.statuslist.store

import assertk.assertThat
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.statuslist.Responses
import com.sedsoftware.tackle.statuslist.domain.StatusListManager
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StatusListStoreTest : StoreTest<StatusListStore.Intent, StatusListStore.State, StatusListStore.Label>() {

    private val timeline: Timeline = Timeline.Home

    private val firstPage = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
    private val nextPage = firstPage.copy(maxId = "server-next")
    private val newerPage = firstPage.copy(minId = "0")
    private val items = List(StatusListStoreProvider.DEFAULT_PAGE_SIZE) { Responses.status.copy(id = "$it") }

    private val api: StatusComponentGateways.Api = mock {
        everySuspend { getMarker(any()) } returns null
        everySuspend { homeTimeline(firstPage) } returns StatusPage(items, nextPage.maxId)
    }

    private var pending: CompletableDeferred<StatusPage>? = null
    private val manager: StatusListManager = StatusListManager(
        timeline = timeline,
        api = object : StatusComponentGateways.Api by api {
            override suspend fun homeTimeline(pagination: ParamsPagination): StatusPage =
                pending?.await() ?: api.homeTimeline(pagination)
        },
    )

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun hiddenBoostsKeepPaginationAndEditsCannotReintroduceHiddenRows() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.HIDE, emptyList(), emptyList())
        val post = items.first()
        val hidden = post.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val boost = items.last().copy(reblog = hidden)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(hidden, boost), nextPage.maxId)
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(listOf(post), null)
        store.init()
        assertThat(store.state.items.isEmpty()).isTrue()
        assertThat(store.state.hasMoreItems).isTrue()
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(listOf(post))
        store.accept(StatusListStore.Intent.StatusUpdated(hidden))
        store.accept(StatusListStore.Intent.StatusCreated(boost))
        assertThat(store.state.items.isEmpty()).isTrue()
        assertThat(store.state.emptyPlaceholderVisible).isTrue()
    }

    @Test
    fun initialFailureRetriesOnceAndOnlySuccessRevealsEmpty() = runTest {
        val first = CompletableDeferred<StatusPage>()
        pending = first
        store.init()
        assertThat(store.state.initialProgressVisible).isTrue()
        assertThat(store.state.emptyPlaceholderVisible).isFalse()
        first.completeExceptionally(IllegalStateException("Offline"))
        assertThat(store.state.initialProgressVisible).isFalse()
        assertThat(store.state.emptyPlaceholderVisible).isFalse()
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        val retry = StatusListStore.Intent.RetryRead(store.state.failureId)
        pending = null
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(emptyList(), null)
        repeat(2) { store.accept(retry) }
        assertThat(store.state.failedRequest).isEqualTo(null)
        assertThat(store.state.emptyPlaceholderVisible).isTrue()
        verifySuspend(exactly(1)) { api.homeTimeline(firstPage) }
    }

    @Test
    fun `store init should load initial status list`() = runTest {
        // given
        // when
        store.init()
        // then
        assertThat(store.state.items.size).isEqualTo(StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        assertThat(store.state.hasMoreItems).isTrue()
        assertThat(store.state.initialProgressVisible).isFalse()
        assertThat(store.state.loadMoreProgressVisible).isFalse()
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
    }

    @Test
    fun `store init should publish ErrorCaught label on failure`() = runTest {
        // given
        everySuspend { api.homeTimeline(any()) } throws IllegalStateException("Test")
        // when
        store.init()
        // then
        assertThat(labels.count { it is StatusListStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `empty timeline should show no items placeholder`() = runTest {
        // given
        everySuspend { api.homeTimeline(any()) } returns StatusPage(emptyList(), null)
        // when
        store.init()
        // then
        assertThat(store.state.initialProgressVisible).isFalse()
        assertThat(store.state.emptyPlaceholderVisible).isTrue()
    }


    @Test
    fun safetyRefreshSupersedesAppendAndDropsItsEditsAndCursor() = runTest {
        store.init()
        val old = CompletableDeferred<StatusPage>()
        pending = old
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        store.accept(StatusListStore.Intent.StatusUpdated(items.first().copy(content = "stale")))
        val fresh = CompletableDeferred<StatusPage>()
        pending = fresh
        store.accept(StatusListStore.Intent.SafetyChanged)
        assertThat(store.state.items.isEmpty()).isTrue()
        assertThat(store.state.initialProgressVisible).isTrue()
        assertThat(store.state.hasMoreItems).isFalse()
        assertThat(store.state.loadMoreProgressVisible).isFalse()
        fresh.complete(StatusPage(listOf(items.first()), "new"))
        old.complete(StatusPage(items, "old"))
        assertThat(store.state.items).isEqualTo(listOf(items.first()))
        assertThat(store.state.nextMaxId).isEqualTo("new")
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun localBookmarkCannotResurrectQuoteButAFreshServerPageCanReauthorizeIt() = runTest {
        val denied = items.first().copy(quote = StatusQuote(QuoteState.REVOKED))
        val accepted = denied.copy(quote = StatusQuote(QuoteState.ACCEPTED, items.last()))
        val stale = accepted.copy(bookmarked = true)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(denied), null)
        store.init()
        store.accept(StatusListStore.Intent.StatusUpdated(stale))
        assertThat(store.state.items.single()).isEqualTo(denied.copy(bookmarked = true))
        val delayed = CompletableDeferred<StatusPage>()
        pending = delayed
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        store.accept(StatusListStore.Intent.StatusUpdated(stale))
        delayed.complete(StatusPage(listOf(denied), null))
        assertThat(store.state.items.single().quote).isEqualTo(denied.quote)
        pending = CompletableDeferred(StatusPage(listOf(accepted), null))
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items.single().quote?.openableId).isEqualTo(items.last().id)
    }

    @Test
    fun delayedRefreshKeepsLatestEditOnlyUntilRequestCompletes() = runTest {
        store.init()
        val original = items.first()
        val boost = original.copy(id = "boost", reblog = original)
        val edited = original.copy(content = "edited")
        val delayed = CompletableDeferred<StatusPage>()
        pending = delayed
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        store.accept(StatusListStore.Intent.StatusUpdated(original.copy(content = "draft")))
        store.accept(StatusListStore.Intent.StatusUpdated(edited))
        pending = null
        val head = listOf(original, boost) + items.drop(1).dropLast(1)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(head, "next")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "next")) } returns StatusPage(items.takeLast(1), nextPage.maxId)
        delayed.complete(StatusPage(emptyList(), null))
        assertThat(store.state.items).isEqualTo(listOf(edited, boost.copy(reblog = edited)) + items.drop(1))
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)

        val otherEdit = original.copy(content = "edited elsewhere")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(otherEdit), "next")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "next")) } returns StatusPage(emptyList(), null)
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items.first()).isEqualTo(otherEdit)
    }

    @Test
    fun delayedAppendCannotRestoreADeletedPostOrItsBoost() = runTest {
        store.init()
        val original = items.first()
        val boost = original.copy(id = "boost", reblog = original)
        val delayed = CompletableDeferred<StatusPage>()
        pending = delayed
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        store.accept(StatusListStore.Intent.StatusUpdated(original.copy(content = "edited")))
        store.accept(StatusListStore.Intent.StatusDeleted(original.id))
        delayed.complete(StatusPage(listOf(original, boost), "older"))
        assertThat(store.state.items).isEqualTo(items.drop(1))
        assertThat(store.state.nextMaxId).isEqualTo("older")
        assertThat(store.state.deletedDuringLoad.isEmpty()).isTrue()
    }

    @Test
    fun delayedAppendAppliesEditToNewlyLoadedBoost() = runTest {
        store.init()
        val original = items.first()
        val boost = original.copy(id = "boost", reblog = original)
        val edited = original.copy(content = "edited")
        val delayed = CompletableDeferred<StatusPage>()
        pending = delayed
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        store.accept(StatusListStore.Intent.StatusUpdated(edited))
        delayed.complete(StatusPage(listOf(original, boost), null))
        assertThat(store.state.items.first()).isEqualTo(edited)
        assertThat(store.state.items.last()).isEqualTo(boost.copy(reblog = edited))
        assertThat(store.state.items.size).isEqualTo(items.size + 1)
        assertThat(store.state.hasMoreItems).isFalse()
    }

    @Test
    fun `OnPullToRefreshCalled should refresh items list`() = runTest {
        // given
        store.init()
        val refreshed = listOf(Responses.status.copy(id = "new"))
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(refreshed, "new-cursor")
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(refreshed + items.first(), "new-cursor")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "new-cursor")) } returns StatusPage(items.drop(1), nextPage.maxId)
        // when
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        // then
        assertThat(store.state.items).isEqualTo(refreshed + items)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
        verifySuspend(exactly(1)) { api.homeTimeline(newerPage) }
    }

    @Test
    fun homeRefreshReconcilesRemoteChangesWithoutNewPostsAndKeepsOlderPages() = runTest {
        val older = Responses.status.copy(id = "older")
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(listOf(older), "end")
        store.init()
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        val edited = items[1].copy(content = "edited elsewhere")
        val head = listOf(edited, items[3])
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(head, "head-cursor")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "head-cursor")) } returns StatusPage(items.drop(4) + older, "end")

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        assertThat(store.state.items).isEqualTo(head + items.drop(4) + older)
        assertThat(store.state.newestId).isEqualTo(edited.id)
        assertThat(store.state.nextMaxId).isEqualTo("end")
        verifySuspend(exactly(1)) { api.getMarker(any()) }
    }

    @Test
    fun refreshEndingAtLastCachedRowCanReopenExhaustedPagination() = runTest {
        val head = items.take(1)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(head, null)
        store.init()
        assertThat(store.state.hasMoreItems).isFalse()
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(head, nextPage.maxId)
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(listOf(items[1]), null)

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(items.take(2))
        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(1)) { api.homeTimeline(nextPage) }
    }

    @Test
    fun fullTailCheckEndingAtLastCachedRowUsesTheNewServerCursor() = runTest {
        val head = Responses.status.copy(id = "head")
        val probe = firstPage.copy(maxId = "probe")
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(head) + items.dropLast(1), "initial")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "initial")) } returns StatusPage(items.takeLast(1), null)
        store.init()
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.hasMoreItems).isFalse()
        everySuspend { api.homeTimeline(firstPage.copy(minId = head.id)) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(head), probe.maxId)
        everySuspend { api.homeTimeline(probe) } returns StatusPage(items, nextPage.maxId)

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(listOf(head) + items)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
    }

    @Test
    fun shortHomeHeadWithANextLinkDropsDeletedTailWhenTheFollowingPageIsEmpty() = runTest {
        val remaining = items.first()
        val probe = firstPage.copy(maxId = "probe")
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(items.take(2), nextPage.maxId)
        store.init()
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(remaining), probe.maxId)
        everySuspend { api.homeTimeline(probe) } returns StatusPage(emptyList(), null)

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        assertThat(store.state.items).isEqualTo(listOf(remaining))
        assertThat(store.state.newestId).isEqualTo(remaining.id)
        assertThat(store.state.nextMaxId).isEqualTo(null)
        assertThat(store.state.failedRequest).isEqualTo(null)
        verifySuspend(exactly(1)) { api.homeTimeline(probe) }
    }

    @Test
    fun failedTailCheckKeepsRowsUntilRetryAndDoesNotFollowARepeatedCursor() = runTest {
        store.init()
        val probe = firstPage.copy(maxId = "probe")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(items.take(1), probe.maxId)
        everySuspend { api.homeTimeline(probe) } throws IllegalStateException("Offline")
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(items)
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)

        everySuspend { api.homeTimeline(probe) } returns StatusPage(listOf(items.last()), probe.maxId)
        store.accept(StatusListStore.Intent.Retry)
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(listOf(items.first(), items.last()))
        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(2)) { api.homeTimeline(probe) }
    }

    @Test
    fun homeRefreshRetriesBothReadsWhenRevalidationFailsAndReplacesDisjointRows() = runTest {
        store.init()
        val replacement = Responses.status.copy(id = "replacement")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } throws IllegalStateException("Offline")

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(items)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        assertThat(labels.size).isEqualTo(1)

        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(replacement), "replacement-next")
        store.accept(StatusListStore.Intent.Retry)
        verifySuspend(exactly(2)) { api.homeTimeline(newerPage) }
        assertThat(store.state.items).isEqualTo(listOf(replacement))
        assertThat(store.state.nextMaxId).isEqualTo("replacement-next")
        assertThat(store.state.failedRequest).isEqualTo(null)
    }

    @Test
    fun fullPageOfNewPostsDoesNotRetainUnverifiedRowsBelowGap() = runTest {
        store.init()
        val head = items.map { it.copy(id = "new-${it.id}") }
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(head, null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(head, "fresh-next")
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(head)
        assertThat(store.state.nextMaxId).isEqualTo("fresh-next")
    }

    @Test
    fun concurrentPostAlreadyOnServerKeepsServerRevisionAndOrder() = runTest {
        store.init()
        val delayed = CompletableDeferred<StatusPage>()
        pending = delayed
        val own = Responses.status.copy(id = "own")
        val head = listOf(own.copy(id = "newer"), own.copy(content = "server"))
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        store.accept(StatusListStore.Intent.StatusCreated(own))
        delayed.complete(StatusPage(head, null))
        assertThat(store.state.items).isEqualTo(head)
    }

    @Test
    fun localPostCreatedBeforeRefreshSurvivesOneLaggingResponseEvenAfterRetry() = runTest {
        val head = Responses.status.copy(id = "100")
        val own = Responses.status.copy(id = "101")
        val gap = firstPage.copy(minId = head.id)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(head), null)
        store.init()
        store.accept(StatusListStore.Intent.StatusCreated(own))
        everySuspend { api.homeTimeline(gap) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } throws IllegalStateException("Offline")
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        assertThat(store.state.items).isEqualTo(listOf(own, head))

        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(head), null)
        store.accept(StatusListStore.Intent.Retry)
        assertThat(store.state.failedRequest).isEqualTo(null)
        assertThat(store.state.items).isEqualTo(listOf(own, head))
        assertThat(store.state.newestId).isEqualTo(head.id)
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(listOf(head))
        assertThat(store.state.failedRequest).isEqualTo(null)
    }

    @Test
    fun emptyHomeRefreshDoesNotDiscardPostCreatedDuringRequest() = runTest {
        store.init()
        val delayed = CompletableDeferred<StatusPage>()
        pending = delayed
        val own = Responses.status.copy(id = "own")
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        store.accept(StatusListStore.Intent.StatusCreated(own))
        delayed.complete(StatusPage(emptyList(), null))

        assertThat(store.state.items).isEqualTo(listOf(own))
        assertThat(store.state.emptyPlaceholderVisible).isFalse()
    }

    @Test
    fun homeRefreshClearsLastDeletedRowsAndObsoleteCursor() = runTest {
        store.init()
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(emptyList(), null)

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        assertThat(store.state.items.isEmpty()).isTrue()
        assertThat(store.state.emptyPlaceholderVisible).isTrue()
        assertThat(store.state.newestId).isEqualTo(null)
        assertThat(store.state.nextMaxId).isEqualTo(null)
        assertThat(store.state.hasMoreItems).isFalse()
    }

    @Test
    fun `OnPullToRefreshCalled should publish ErrorCaught label on failure`() = runTest {
        // given
        store.init()
        everySuspend { api.homeTimeline(any()) } throws IllegalStateException("Test")
        // when
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        // then
        assertThat(labels.count { it is StatusListStore.Label.ErrorCaught }).isEqualTo(1)
    }

    @Test
    fun `short page follows server cursor and appends only new statuses`() = runTest {
        val first = items.first()
        val second = items.last()
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(first), nextPage.maxId)
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(listOf(first, second), "third-page")
        store.init()

        store.accept(StatusListStore.Intent.OnLoadMoreRequested)

        assertThat(store.state.items).isEqualTo(listOf(first, second))
        assertThat(store.state.nextMaxId).isEqualTo("third-page")
        verifySuspend(exactly(1)) { api.homeTimeline(nextPage) }
    }

    @Test
    fun `full page without next cursor stops loading`() = runTest {
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(items, null)
        store.init()

        store.accept(StatusListStore.Intent.OnLoadMoreRequested)

        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(1)) { api.homeTimeline(any()) }
    }

    @Test
    fun `repeated cursor stops further requests`() = runTest {
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(items, nextPage.maxId)
        store.init()

        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)

        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(2)) { api.homeTimeline(any()) }
    }

    @Test
    fun retryRefreshIgnoresOldCursorAndRepeatedRetryAfterSuccess() = runTest {
        store.init()
        everySuspend { api.homeTimeline(newerPage) } throws IllegalStateException("Unavailable")
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        assertThat(store.state.items).isEqualTo(items)
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        val retry = StatusListStore.Intent.RetryRead(store.state.failureId)
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        verifySuspend(exactly(0)) { api.homeTimeline(nextPage) }
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        repeat(2) { store.accept(retry) }
        assertThat(store.state.failedRequest).isEqualTo(null)
        assertThat(store.state.items).isEqualTo(items)
        verifySuspend(exactly(2)) { api.homeTimeline(newerPage) }
    }

    @Test
    fun ownPostDoesNotAdvanceGapAnchorOrAppearTwice() = runTest {
        val own = Responses.status.copy(id = "own")
        val missing = Responses.status.copy(id = "other")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(listOf(own, missing), null)
        store.init()
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(own, missing, items.first()), "head")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "head")) } returns StatusPage(items.drop(1), nextPage.maxId)
        store.accept(StatusListStore.Intent.StatusCreated(own))
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(listOf(own, missing) + items)
        assertThat(store.state.failedRequest).isEqualTo(null)
    }

    @Test
    fun failedGapRetriesFromOriginalAnchorAndKeepsTheOlderCursor() = runTest {
        val third = newerPage.copy(minId = "server-prev")
        val a = Responses.status.copy(id = "a")
        val b = Responses.status.copy(id = "b")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(listOf(a, items.first()), "unused", third.minId)
        everySuspend { api.homeTimeline(third) } throws IllegalStateException("Offline")
        store.init()
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(items)
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        assertThat(labels.size).isEqualTo(1)
        everySuspend { api.homeTimeline(third) } returns StatusPage(listOf(b, a), "other", third.minId)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(listOf(b), "head")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "head")) } returns StatusPage(listOf(a) + items.dropLast(1), "probe-next")
        everySuspend { api.homeTimeline(firstPage.copy(maxId = "probe-next")) } returns StatusPage(items.takeLast(1), nextPage.maxId)
        store.accept(StatusListStore.Intent.Retry)
        assertThat(store.state.items).isEqualTo(listOf(b, a) + items)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
        verifySuspend(exactly(2)) { api.homeTimeline(third) }
        everySuspend { api.homeTimeline(firstPage.copy(minId = "b")) } returns StatusPage(emptyList(), null)
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        assertThat(store.state.items).isEqualTo(listOf(b, a) + items)
        assertThat(store.state.failedRequest).isEqualTo(null)
    }

    @Test
    fun `failed append preserves items and retries the same cursor`() = runTest {
        store.init()
        everySuspend { api.homeTimeline(nextPage) } throws IllegalStateException("Test")
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)

        assertThat(labels.count { it is StatusListStore.Label.ErrorCaught }).isEqualTo(1)
        assertThat(store.state.items).isEqualTo(items)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)
        assertThat(store.state.loadMoreProgressVisible).isFalse()

        val retry = StatusListStore.Intent.RetryRead(store.state.failureId)
        val last = Responses.status.copy(id = "last")
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(listOf(last), null)
        repeat(2) { store.accept(StatusListStore.Intent.OnLoadMoreRequested) }
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.APPEND)
        repeat(2) { store.accept(retry) }

        verifySuspend(exactly(2)) { api.homeTimeline(nextPage) }
        assertThat(store.state.items).isEqualTo(items + last)
        assertThat(store.state.hasMoreItems).isFalse()
    }

    @Test
    fun `StatusDeleted should delete item from state`() = runTest {
        // given
        store.init()
        assertThat(store.state.items.size).isEqualTo(StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        assertThat(store.state.hasMoreItems).isTrue()
        val itemToDelete: Status = store.state.items[1]
        assertThat(store.state.items.contains(itemToDelete))
        // when
        store.accept(StatusListStore.Intent.StatusDeleted(itemToDelete.id))
        // then
        assertThat(store.state.items).doesNotContain(itemToDelete)
        assertThat(store.state.lastDeletedId == null).isTrue()
        val selected = store.state.items.first()
        store.accept(StatusListStore.Intent.StatusDeleted(selected.id, selected.id))
        store.accept(StatusListStore.Intent.StatusDeleted(selected.id))
        assertThat(store.state.lastDeletedId).isEqualTo(selected.id)
    }

    @Test
    fun `NewStatusCreated should prepend new status to beginning of the items list`() = runTest {
        // given
        store.init()
        val newStatus = Responses.status.copy(id = "new status")
        // when
        store.accept(StatusListStore.Intent.StatusCreated(newStatus))
        // then
        assertThat(store.state.items.first()).isEqualTo(newStatus)
    }

    override fun createStore(): Store<StatusListStore.Intent, StatusListStore.State, StatusListStore.Label> =
        StatusListStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            timeline = timeline
        ).create(autoInit = false)
}
