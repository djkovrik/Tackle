package com.sedsoftware.tackle.notifications.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRequestPage
import com.sedsoftware.tackle.notifications.Instances
import com.sedsoftware.tackle.notifications.domain.AlertRequestsManager
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertRequestsStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class AlertRequestsStoreTest : StoreTest<Intent, State, Label>() {
    private val first = AlertRequest("001", Instances.account, 4)
    private val second = AlertRequest("002", Instances.account.copy(id = "B"), 2)
    private val third = AlertRequest("003", Instances.account.copy(id = "C"), 1)
    private val page = AlertRequestPage(listOf(first, second, third), "007")
    private val batch = listOf(second.id, third.id)
    private val api = mock<AlertsApi> {
        everySuspend { alertRequests(null) } returns page
        everySuspend { respondToAlertRequest(first.id, true) } returns Unit
        everySuspend { respondToAlertRequests(batch, true) } returns Unit
    }
    private var session = "original session"
    private val dispatchers = object : TackleDispatchers {
        override val main = Dispatchers.Unconfined
        override val io = UnconfinedTestDispatcher()
        override val unconfined = Dispatchers.Unconfined
    }

    override fun createStore(): AlertRequestsStore =
        AlertRequestsStoreProvider(DefaultStoreFactory(), AlertRequestsManager(api) { session }, dispatchers).create(autoInit = false)

    @BeforeTest
    fun before() {
        setUp()
        store.init()
        store.accept(Intent.Load())
    }

    @AfterTest
    fun after() {
        store.dispose()
        tearDown()
    }

    @Test
    fun acceptedSingleAndBatchWaitForReadinessBeforeRefreshing() = runTest {
        val probes = ArrayDeque(listOf(false, true, false, true))
        everySuspend { api.alertRequestsMerged() } calls { probes.removeFirst() }
        store.accept(Intent.Respond(first.id, true))
        store.accept(Intent.Respond(first.id, true))
        assertThat(store.state.model.items).isEqualTo(listOf(second, third))
        assertThat(store.state.model.accepted).isEqualTo(true)
        assertThat(store.state.model.merging).isTrue()
        assertThat(labels.isEmpty()).isTrue()
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(labels.single()).isEqualTo(Label.RefreshFeed)
        assertThat(store.state.model.merging).isFalse()
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, true))
        store.accept(Intent.Respond(null, true))
        assertThat(store.state.model.selected.isEmpty()).isTrue()
        assertThat(store.state.model.items.isEmpty()).isTrue()
        assertThat(labels.size).isEqualTo(1)
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(labels).isEqualTo(listOf(Label.RefreshFeed, Label.RefreshFeed))
        verifySuspend(exactly(1)) { api.respondToAlertRequest(first.id, true) }
        verifySuspend(exactly(1)) { api.respondToAlertRequests(batch, true) }
        verifySuspend(exactly(4)) { api.alertRequestsMerged() }
    }

    @Test
    fun rejectingAnotherRequestDoesNotHideAnUnfinishedMerge() = runTest {
        everySuspend { api.alertRequestsMerged() } returns false
        everySuspend { api.respondToAlertRequest(second.id, false) } returns Unit
        everySuspend { api.respondToAlertRequest(third.id, false) } returns Unit
        store.accept(Intent.Respond(first.id, true))
        store.accept(Intent.Respond(second.id, false))
        assertThat(store.state.model.merging).isTrue()
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(store.state.model.merging).isFalse()
        assertThat(store.state.model.mergePending).isTrue()
        store.accept(Intent.Respond(third.id, false))
        assertThat(store.state.model.mergePending).isTrue()
        assertThat(store.state.model.accepted).isEqualTo(false)
        assertThat(store.state.model.items.isEmpty()).isTrue()
        assertThat(labels).isEqualTo(listOf(Label.RefreshFeed, Label.RefreshFeed))
        verifySuspend(exactly(1)) { api.respondToAlertRequest(first.id, true) }
    }

    @Test
    fun secondAcceptanceReplacesEarlierPollForTheSameAccount() = runTest {
        val probes = ArrayDeque(listOf(false, false, true))
        everySuspend { api.alertRequestsMerged() } calls { probes.removeFirst() }
        store.accept(Intent.Respond(first.id, true))
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, true))
        assertThat(store.state.model.items.isEmpty()).isTrue()
        assertThat(labels.isEmpty()).isTrue()
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(labels.single()).isEqualTo(Label.RefreshFeed)
        verifySuspend(exactly(3)) { api.alertRequestsMerged() }
    }

    @Test
    fun pendingAndFailedProbesNeverRollBackOrRepeatAnAcceptance() = runTest {
        everySuspend { api.alertRequestsMerged() } returns false
        store.accept(Intent.Respond(first.id, true))
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(store.state.model.mergePending).isTrue()
        assertThat(store.state.model.merging).isFalse()
        verifySuspend(exactly(10)) { api.alertRequestsMerged() }
        everySuspend { api.alertRequestsMerged() } throws IllegalStateException("offline")
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, true))
        assertThat(store.state.model.mergePending).isTrue()
        assertThat(store.state.model.accepted).isEqualTo(true)
        store.accept(Intent.Retry)
        store.accept(Intent.Load())
        assertThat(store.state.model.items.isEmpty()).isTrue()
        assertThat(labels.isEmpty()).isTrue()
        verifySuspend(exactly(1)) { api.respondToAlertRequests(batch, true) }
    }

    @Test
    fun accountChangeBetweenProbesStopsPollingWithoutRefreshingOtherFeed() = runTest {
        everySuspend { api.alertRequestsMerged() } returns false
        store.accept(Intent.Respond(first.id, true))
        session = "new session"
        dispatchers.io.scheduler.advanceUntilIdle()
        store.accept(Intent.Load())
        store.accept(Intent.Respond(second.id, true))
        verifySuspend(exactly(1)) { api.alertRequestsMerged() }
        verifySuspend(exactly(1)) { api.alertRequests(null) }
        verifySuspend(exactly(0)) { api.respondToAlertRequest(second.id, true) }
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun delayedReadinessAfterSessionReplacementIsDiscarded() = runTest {
        everySuspend { api.alertRequestsMerged() } calls {
            session = "another account"
            true
        }
        store.accept(Intent.Respond(first.id, true))
        assertThat(labels.isEmpty()).isTrue()
        assertThat(store.state.model.accepted).isEqualTo(true)
    }

    @Test
    fun timedOutProbeLeavesRequestHandledAndManualRefreshAvailable() = runTest {
        val stalled = CompletableDeferred<Boolean>()
        everySuspend { api.alertRequestsMerged() } calls { stalled.await() }
        store.accept(Intent.Respond(first.id, true))
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(store.state.model.mergePending).isTrue()
        assertThat(store.state.model.loading).isFalse()
        assertThat(store.state.model.accepted).isEqualTo(true)
        assertThat(store.state.model.detail).isNull()
        stalled.complete(true)
        assertThat(labels.isEmpty()).isTrue()
    }
}
