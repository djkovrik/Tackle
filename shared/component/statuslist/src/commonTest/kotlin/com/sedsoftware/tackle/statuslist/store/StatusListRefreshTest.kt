package com.sedsoftware.tackle.statuslist.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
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
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StatusListRefreshTest : StoreTest<StatusListStore.Intent, StatusListStore.State, StatusListStore.Label>() {

    private val timeline: Timeline = Timeline.Home

    private val firstPage = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
    private val nextPage = firstPage.copy(maxId = "server-next")
    private val newerPage = firstPage.copy(minId = "0")
    private val items = List(StatusListStoreProvider.DEFAULT_PAGE_SIZE) { Responses.status.copy(id = "$it") }

    private val api: StatusComponentGateways.Api = mock {
        everySuspend { getMarker(any()) } returns null
        everySuspend { homeTimeline(firstPage) } returns StatusPage(items, nextPage.maxId)
    }

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun fullHeadRefreshReconcilesAnEditAndDeletionOnTheSecondPage() = runTest {
        val older = List(5) { Responses.status.copy(id = "older-$it") }
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(older, "old-end")
        store.init()
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(items + older)

        val latest = Responses.status.copy(id = "latest")
        val head = listOf(latest) + items.dropLast(1)
        val edited = older[2].copy(content = "remote revision")
        val tail = listOf(items.last(), older.first(), edited, older[3], older[4])
        val probe = firstPage.copy(maxId = "fresh-head")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(listOf(latest), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(head, probe.maxId)
        everySuspend { api.homeTimeline(probe) } returns StatusPage(tail, "fresh-end")

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        assertThat(store.state.items).isEqualTo(head + tail)
        assertThat(store.state.newestId).isEqualTo(latest.id)
        assertThat(store.state.nextMaxId).isEqualTo("fresh-end")
        assertThat(store.state.failedRequest).isEqualTo(null)
        verifySuspend(exactly(1)) { api.homeTimeline(probe) }

        val continuation = firstPage.copy(maxId = "fresh-end")
        val last = Responses.status.copy(id = "last")
        everySuspend { api.homeTimeline(continuation) } returns StatusPage(listOf(last), null)
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(head + tail + last)
        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(1)) { api.homeTimeline(continuation) }
    }

    @Test
    fun hiddenRowOnTheSecondPageDoesNotDisplaceTheLastVisibleRowOnRefresh() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = Responses.status.copy(id = "hidden", filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val middle = items.dropLast(1).map { it.copy(id = "middle-${it.id}") }
        val third = firstPage.copy(maxId = "third")
        val last = Responses.status.copy(id = "last")
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(middle + hidden, third.maxId)
        everySuspend { api.homeTimeline(third) } returns StatusPage(listOf(last), null)
        store.init()
        repeat(2) { store.accept(StatusListStore.Intent.OnLoadMoreRequested) }
        assertThat(store.state.items).isEqualTo(items + middle + last)

        val edited = last.copy(content = "remote revision")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(third) } returns StatusPage(listOf(edited), null)
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        assertThat(store.state.items).isEqualTo(items + middle + edited)
        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(2)) { api.homeTimeline(third) }
    }

    @Test
    fun refreshStopsAfterTwentyAdditionalPagesAndResumesWithTheFreshCursor() = runTest {
        val older = List(21) { Responses.status.copy(id = "older-$it") }
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(older, "old-end")
        store.init()
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(items + older)

        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(items, "fresh-0")
        older.forEachIndexed { index, row ->
            val cursor = firstPage.copy(maxId = "fresh-$index")
            val next = if (index == older.lastIndex) null else "fresh-${index + 1}"
            everySuspend { api.homeTimeline(cursor) } returns StatusPage(listOf(row), next)
        }
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        val continuation = firstPage.copy(maxId = "fresh-20")
        assertThat(store.state.items).isEqualTo(items + older.take(20))
        assertThat(store.state.nextMaxId).isEqualTo(continuation.maxId)
        verifySuspend(exactly(0)) { api.homeTimeline(continuation) }
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        assertThat(store.state.items).isEqualTo(items + older)
        assertThat(store.state.hasMoreItems).isFalse()
        verifySuspend(exactly(1)) { api.homeTimeline(continuation) }
    }

    @Test
    fun refreshReplacesTheThirdPageAndStopsWhenItsCursorLeadsBackToTheSecond() = runTest {
        val middle = items.map { it.copy(id = "middle-${it.id}") }
        val oldest = Responses.status.copy(id = "oldest")
        val deleted = Responses.status.copy(id = "deleted")
        val lastPage = firstPage.copy(maxId = "third")
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(middle, lastPage.maxId)
        everySuspend { api.homeTimeline(lastPage) } returns StatusPage(listOf(deleted, oldest), "old-end")
        store.init()
        repeat(2) { store.accept(StatusListStore.Intent.OnLoadMoreRequested) }
        assertThat(store.state.items).isEqualTo(items + middle + deleted + oldest)

        val edited = oldest.copy(content = "remote revision")
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(lastPage) } returns StatusPage(listOf(edited), nextPage.maxId)
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)

        assertThat(store.state.items).isEqualTo(items + middle + edited)
        assertThat(store.state.hasMoreItems).isFalse()
        assertThat(store.state.failedRequest).isEqualTo(null)
        verifySuspend(exactly(2)) { api.homeTimeline(nextPage) }
        verifySuspend(exactly(2)) { api.homeTimeline(lastPage) }
    }

    @Test
    fun retryReplacesRateLimitWithLatestFailureAndKeepsRowsUntilRecovery() = runTest {
        store.init()
        val limited = TackleException.RemoteServerException(null, 429, "Rate limited", retryAfter = "30")
        everySuspend { api.homeTimeline(newerPage) } throws limited
        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)
        val firstFailure = store.state.failureId
        assertThat(store.state.readError?.retryAfter).isEqualTo("30")
        assertThat(store.state.items).isEqualTo(items)

        everySuspend { api.homeTimeline(newerPage) } throws TackleException.RemoteServerException(null, 503, null)
        store.accept(StatusListStore.Intent.RetryRead(firstFailure))
        assertThat(store.state.readError?.code).isEqualTo(503)
        assertThat(store.state.readError?.retryAfter).isNull()
        assertThat(store.state.items).isEqualTo(items)
        assertThat(store.state.nextMaxId).isEqualTo(nextPage.maxId)

        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        store.accept(StatusListStore.Intent.RetryRead(store.state.failureId))
        assertThat(store.state.readError).isNull()
        assertThat(store.state.failedRequest).isNull()
        assertThat(store.state.items).isEqualTo(items)
    }

    @Test
    fun failedSecondPageRefreshKeepsTheOriginalSnapshotUntilRetry() = runTest {
        val older = Responses.status.copy(id = "older")
        everySuspend { api.homeTimeline(nextPage) } returns StatusPage(listOf(older), "old-end")
        store.init()
        store.accept(StatusListStore.Intent.OnLoadMoreRequested)
        val probe = firstPage.copy(maxId = "fresh-head")
        val editedHead = listOf(items.first().copy(content = "remote revision")) + items.drop(1)
        everySuspend { api.homeTimeline(newerPage) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(firstPage) } returns StatusPage(editedHead, probe.maxId)
        everySuspend { api.homeTimeline(probe) } throws IllegalStateException("Offline")

        store.accept(StatusListStore.Intent.OnPullToRefreshCalled)

        assertThat(store.state.items).isEqualTo(items + older)
        assertThat(store.state.nextMaxId).isEqualTo("old-end")
        assertThat(store.state.failedRequest).isEqualTo(StatusListStore.Request.REFRESH)
        assertThat(labels.count { it is StatusListStore.Label.ErrorCaught }).isEqualTo(1)
        everySuspend { api.homeTimeline(probe) } returns StatusPage(emptyList(), null)
        store.accept(StatusListStore.Intent.RetryRead(store.state.failureId))
        assertThat(store.state.items).isEqualTo(editedHead)
        assertThat(store.state.hasMoreItems).isFalse()
        assertThat(store.state.failedRequest).isEqualTo(null)
        verifySuspend(exactly(2)) { api.homeTimeline(probe) }
    }

    override fun createStore(): Store<StatusListStore.Intent, StatusListStore.State, StatusListStore.Label> =
        StatusListStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = StatusListManager(timeline, api),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            timeline = timeline
        ).create(autoInit = false)
}
