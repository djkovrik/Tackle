package com.sedsoftware.tackle.scheduled.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.scheduled.ScheduledApi
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.State
import com.sedsoftware.tackle.utils.ScheduledTime
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class ScheduledDetailsStoreTest : StoreTest<Intent, State, Label>() {

    private val item = ScheduledStatus("42", LocalDateTime(2027, 1, 1, 0, 0), ScheduledStatusParams("Hello"))
    private val failure = IllegalStateException("offline")
    private val gateway: ScheduledApi = mock {
        everySuspend { getScheduledStatus(item.id) } returns item
    }
    private val pendingDelete = CompletableDeferred<Unit>()
    private var deleteRequests = 0
    private val api = object : ScheduledApi by gateway {
        override suspend fun deleteScheduledStatus(id: String) {
            deleteRequests++
            pendingDelete.await()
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
    fun loadFailureCanBeRetried() = runTest {
        everySuspend { gateway.getScheduledStatus(item.id) } throws failure
        store.init()
        assertThat(store.state).isEqualTo(State(loading = false, failed = true))
        assertThat(labels.single() is Label.ErrorCaught).isTrue()

        everySuspend { gateway.getScheduledStatus(item.id) } returns item
        store.accept(Intent.Retry)
        store.accept(Intent.Retry)
        assertThat(store.state).isEqualTo(State(loading = false, status = item))
        verifySuspend(exactly(2)) { gateway.getScheduledStatus(item.id) }
    }

    @Test
    fun invalidTimeDoesNotSubmitAndFailedUpdatePreservesStatusForRetry() = runTest {
        val date = Instant.parse("2090-01-01T00:00:00Z").toEpochMilliseconds()
        val scheduledAt = requireNotNull(ScheduledTime.resolve(date, 12, 30))
        everySuspend { gateway.updateScheduledStatus(item.id, scheduledAt) } throws failure
        store.init()
        store.accept(Intent.Reschedule(0L, 12, 30))
        assertThat(store.state.invalidTime).isTrue()
        assertThat(labels.isEmpty()).isTrue()

        store.accept(Intent.Reschedule(date, 12, 30))
        assertThat(store.state).isEqualTo(State(loading = false, status = item, failed = true))
        assertThat(labels.single() is Label.ErrorCaught).isTrue()

        everySuspend { gateway.updateScheduledStatus(item.id, scheduledAt) } returns item
        store.accept(Intent.Reschedule(date, 12, 30))
        assertThat(labels.last()).isEqualTo(Label.Saved(item))
        verifySuspend(exactly(2)) { gateway.updateScheduledStatus(item.id, scheduledAt) }
    }

    @Test
    fun pendingDeleteBlocksFurtherWritesAndMissingPostClearsActions() = runTest {
        store.init()
        store.accept(Intent.Delete)
        store.accept(Intent.Delete)
        store.accept(Intent.Reschedule(0L, 0, 0))
        assertThat(store.state).isEqualTo(State(loading = false, status = item, saving = true))
        pendingDelete.completeExceptionally(TackleException.RemoteServerException(null, 404, null))
        store.accept(Intent.Delete)
        assertThat(deleteRequests).isEqualTo(1)
        assertThat(store.state).isEqualTo(State(loading = false, gone = true))
        assertThat(labels.isEmpty()).isTrue()
    }

    override fun createStore(): Store<Intent, State, Label> =
        ScheduledDetailsStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = ScheduledManager(api),
            id = item.id,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
}
