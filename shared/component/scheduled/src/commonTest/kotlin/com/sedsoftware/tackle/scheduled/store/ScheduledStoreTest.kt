package com.sedsoftware.tackle.scheduled.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.scheduled.ScheduledApi
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.mock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class ScheduledStoreTest : StoreTest<Intent, State, Label>() {

    private val created = ScheduledStatus("new", LocalDateTime(2027, 1, 1, 0, 0), ScheduledStatusParams("Hello"))
    private val older = created.copy(id = "old")
    private val requests = mutableListOf<String?>()
    private val responses = ArrayDeque<CompletableDeferred<ScheduledStatusPage>>()
    private val api = object : ScheduledApi by mock<ScheduledApi>() {
        override suspend fun getScheduledStatuses(maxId: String?): ScheduledStatusPage {
            requests.add(maxId)
            return responses.removeFirst().await()
        }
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
    fun failedRefreshAndStaleRetryCannotUndoConfirmedTime() = runTest {
        val changed = older.copy(scheduledAt = LocalDateTime(2027, 1, 3, 12, 0))
        val stale = ScheduledStatusPage(listOf(older), null)
        responses.add(CompletableDeferred(stale))
        responses.add(CompletableDeferred(stale))
        responses.add(CompletableDeferred<ScheduledStatusPage>().apply { completeExceptionally(IllegalStateException("offline")) })
        responses.add(CompletableDeferred(stale))
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(changed), null)))
        responses.add(CompletableDeferred(stale))
        store.init()
        store.accept(Intent.Reconcile(older.id, changed))
        store.accept(Intent.Refresh)
        assertThat(store.state.failed).isTrue()
        store.accept(Intent.Retry)
        assertThat(store.state.items).isEqualTo(listOf(changed))
        store.accept(Intent.Refresh)
        assertThat(store.state.items).isEqualTo(listOf(changed))
        store.accept(Intent.Refresh)
        assertThat(store.state.items).isEqualTo(listOf(older))
    }

    @Test
    fun unrelatedDeleteRetainsSeedUntilOverlappingPageArrives() = runTest {
        val stale = ScheduledStatusPage(listOf(older), "two")
        responses.add(CompletableDeferred(stale))
        responses.add(CompletableDeferred(stale))
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(created, created, older), null)))
        store.init()
        store.accept(Intent.Reconcile(older.id, null))
        assertThat(store.state.items).isEqualTo(listOf(created))
        store.accept(Intent.LoadMore)
        assertThat(store.state.items).isEqualTo(listOf(created))
        assertThat(requests).isEqualTo(listOf(null, null, "two"))
    }

    @Test
    fun `created status stays first during loading and overlapping pages do not duplicate it`() = runTest {
        val first = CompletableDeferred<ScheduledStatusPage>()
        val second = CompletableDeferred<ScheduledStatusPage>()
        responses.addAll(listOf(first, second))
        store.init()
        assertThat(store.state.loading).isTrue()
        assertThat(store.state.items).isEqualTo(listOf(created))

        first.complete(ScheduledStatusPage(listOf(older), "page-two"))
        store.accept(Intent.LoadMore)
        store.accept(Intent.LoadMore)
        store.accept(Intent.Retry)
        assertThat(store.state.loading).isTrue()
        second.complete(ScheduledStatusPage(listOf(older, created), "page-two"))
        store.accept(Intent.LoadMore)

        assertThat(requests).isEqualTo(listOf(null, "page-two"))
        assertThat(store.state).isEqualTo(State(listOf(created, older), loading = false, pageRevision = 2))
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun `append failure keeps rows and waits for explicit retry of the same cursor`() = runTest {
        val failure = IllegalStateException("offline")
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(older), "next")))
        responses.add(CompletableDeferred<ScheduledStatusPage>().apply { completeExceptionally(failure) })
        val last = older.copy(id = "last")
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(last), null)))

        store.init()
        store.accept(Intent.LoadMore)
        store.accept(Intent.LoadMore)
        assertThat(requests).isEqualTo(listOf(null, "next"))
        assertThat(store.state.items).isEqualTo(listOf(created, older))
        assertThat(store.state.failed).isTrue()
        assertThat(store.state.loading).isFalse()
        val error = (labels.single() as Label.ErrorCaught).exception
        assertThat(error::class).isEqualTo(failure::class)
        assertThat(error.message).isEqualTo(failure.message)

        store.accept(Intent.Retry)
        store.accept(Intent.LoadMore)
        assertThat(requests).isEqualTo(listOf(null, "next", "next"))
        assertThat(store.state).isEqualTo(State(listOf(created, older, last), loading = false, pageRevision = 2))
    }

    @Test
    fun exhaustedCursorCycleStopsEvenWithEmptyPages() = runTest {
        for (cursor in listOf("A", "B", "A")) {
            responses.add(CompletableDeferred(ScheduledStatusPage(emptyList(), cursor)))
        }
        store.init()
        repeat(3) { store.accept(Intent.LoadMore) }
        assertThat(requests).isEqualTo(listOf(null, "A", "B"))
        assertThat(store.state.nextMaxId).isEqualTo(null)
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun refreshCancelsAppendAndClearsSeed() = runTest {
        val append = CompletableDeferred<ScheduledStatusPage>()
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(older), "cursor")))
        responses.add(append)
        responses.add(CompletableDeferred(ScheduledStatusPage(emptyList(), null)))
        store.init()
        store.accept(Intent.LoadMore)
        store.accept(Intent.Refresh)
        append.complete(ScheduledStatusPage(listOf(older), "stale"))
        assertThat(requests).isEqualTo(listOf(null, "cursor", null))
        assertThat(store.state).isEqualTo(State(loading = false, pageRevision = 2))
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun confirmedChangeWinsOverLateAppendAndFailedReconciliation() = runTest {
        val append = CompletableDeferred<ScheduledStatusPage>()
        val changed = older.copy(scheduledAt = LocalDateTime(2027, 1, 2, 12, 0))
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(older), "two")))
        responses.add(append)
        responses.add(CompletableDeferred<ScheduledStatusPage>().apply { completeExceptionally(IllegalStateException("offline")) })
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(older, created), "three")))
        responses.add(CompletableDeferred(ScheduledStatusPage(listOf(older, created), null)))
        store.init()
        store.accept(Intent.LoadMore)
        store.accept(Intent.Reconcile(older.id, changed))
        append.complete(ScheduledStatusPage(listOf(older), "late"))
        assertThat(store.state.failed).isTrue()
        assertThat(store.state.items).isEqualTo(listOf(created, changed))
        store.accept(Intent.Retry)
        assertThat(store.state.items).isEqualTo(listOf(changed, created))
        assertThat(store.state.nextMaxId).isEqualTo("three")
        store.accept(Intent.Reconcile(created.id, null))
        assertThat(store.state.items).isEqualTo(listOf(changed))
        assertThat(requests).isEqualTo(listOf(null, "two", null, null, null))
        assertThat(labels.size).isEqualTo(1)
    }

    override fun createStore(): Store<Intent, State, Label> =
        ScheduledStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = ScheduledManager(api),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            initialStatus = created,
        ).create(autoInit = false)
}
