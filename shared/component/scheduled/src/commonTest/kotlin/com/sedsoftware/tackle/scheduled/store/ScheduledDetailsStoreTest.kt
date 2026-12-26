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
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Draft
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import com.sedsoftware.tackle.scheduled.ScheduledSession
import com.sedsoftware.tackle.scheduled.domain.ScheduledManager
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Intent
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.Label
import com.sedsoftware.tackle.scheduled.store.ScheduledDetailsStore.State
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
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class ScheduledDetailsStoreTest : StoreTest<Intent, State, Label>() {

    private val item = ScheduledStatus("42", LocalDateTime(2027, 1, 1, 23, 40), ScheduledStatusParams("Hello"))
    private val failure = IllegalStateException("offline")
    private val gateway: ScheduledApi = mock {
        everySuspend { getScheduledStatus(item.id) } returns item
    }
    private val pendingDelete = CompletableDeferred<Unit>()
    private var deleteRequests = 0
    private var now = Instant.parse("2027-01-01T16:00:00Z")
    private var zone = TimeZone.of("+03:00")
    private var currentSession = true
    private val selection = LocalDateTime.parse("2027-01-02T00:20")
    private val puts = mutableListOf<Pair<String, String>>()
    private val api = object : ScheduledApi by gateway, ScheduledSession {
        override fun current() = currentSession

        override suspend fun updateScheduledStatus(id: String, scheduledAt: String): ScheduledStatus {
            puts += id to scheduledAt
            return gateway.updateScheduledStatus(id, scheduledAt)
        }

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
    fun midnightRetryRetainsDraftAndConsumesEachConfirmationOnce() = runTest {
        val utc = "2027-01-01T21:20:00Z"
        everySuspend { gateway.updateScheduledStatus(item.id, utc) } throws failure
        store.init()
        val original = picker()
        store.accept(Intent.Reschedule(original, selection))
        val failed = State(loading = false, status = item, failed = true, draft = Draft(selection, zone))
        assertThat(store.state).isEqualTo(failed)
        assertThat(labels.single() is Label.ErrorCaught).isTrue()
        store.accept(Intent.Retry)
        val retry = store.state.panel as Panel.Picker
        store.accept(Intent.Reschedule(original, selection))
        store.accept(Intent.Dismiss(original))
        assertThat(store.state).isEqualTo(failed.copy(panel = retry))
        assertThat(puts).isEqualTo(listOf(item.id to utc))

        val updated = item.copy(scheduledAt = selection, scheduledInstant = Instant.parse(utc))
        everySuspend { gateway.updateScheduledStatus(item.id, utc) } returns updated
        repeat(2) { store.accept(Intent.Reschedule(retry, selection)) }
        assertThat(labels.last()).isEqualTo(Label.Saved(updated))
        assertThat(puts).isEqualTo(List(2) { item.id to utc })
    }

    @Test
    fun confirmRechecksClockZoneGapAndRepeatedWallTime() = runTest {
        store.init()
        val opened = picker()
        now = Instant.parse("2027-01-01T21:15:01Z")
        store.accept(Intent.Reschedule(opened, selection))
        assertThat(store.state.invalidTime).isTrue()
        val previous = picker()
        zone = TimeZone.of("Europe/Berlin")
        store.accept(Intent.Reschedule(previous, LocalDateTime.parse("2027-03-28T04:30")))
        assertThat(store.state.invalidTime).isTrue()
        for (local in listOf("2027-03-28T02:30", "2027-10-31T02:30")) {
            store.accept(Intent.Reschedule(picker(), LocalDateTime.parse(local)))
            assertThat(store.state.invalidTime).isTrue()
        }
        assertThat(puts.isEmpty()).isTrue()
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun sessionChangeBeforeConfirmationCannotWrite() = runTest {
        store.init()
        val opened = picker()
        currentSession = false
        store.accept(Intent.Reschedule(opened, selection))
        assertThat(store.state.gone).isTrue()
        assertThat(puts.isEmpty()).isTrue()
    }

    @Test
    fun sessionChangeDuringDeleteDropsLateSuccess() = runTest {
        store.init()
        store.accept(Intent.Delete(confirmation()))
        currentSession = false
        pendingDelete.complete(Unit)
        assertThat(store.state.gone).isTrue()
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun pendingDeleteBlocksFurtherWritesAndMissingPostClearsActions() = runTest {
        store.init()
        val old = picker()
        store.accept(Intent.Dismiss(old))
        val cancel = confirmation()
        store.accept(Intent.Dismiss(cancel))
        val confirmed = confirmation()
        store.accept(Intent.Delete(cancel))
        assertThat(deleteRequests).isEqualTo(0)
        repeat(2) { store.accept(Intent.Delete(confirmed)) }
        store.accept(Intent.Reschedule(old, selection))
        assertThat(store.state).isEqualTo(State(loading = false, status = item, saving = true, deleting = true))
        pendingDelete.completeExceptionally(TackleException.RemoteServerException(null, 404, null))
        store.accept(Intent.Delete(confirmed))
        assertThat(deleteRequests).isEqualTo(1)
        assertThat(store.state).isEqualTo(State(loading = false, gone = true))
        assertThat(labels.isEmpty()).isTrue()
        assertThat(puts.isEmpty()).isTrue()
    }

    private fun picker(): Panel.Picker {
        store.accept(Intent.Edit)
        return store.state.panel as Panel.Picker
    }

    private fun confirmation(): Panel.Confirm {
        store.accept(Intent.Menu)
        val menu = store.state.panel as Panel.Menu
        repeat(2) { store.accept(Intent.CancelPost(menu)) }
        return store.state.panel as Panel.Confirm
    }

    override fun createStore(): Store<Intent, State, Label> =
        ScheduledDetailsStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = ScheduledManager(api),
            id = item.id,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            now = { now },
            zone = { zone },
        ).create(autoInit = false)
}
