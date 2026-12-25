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
import dev.mokkery.matcher.any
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
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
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
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
        assertThat(store.state.model.merging).isTrue()
        dispatchers.io.scheduler.advanceUntilIdle()
        assertThat(store.state.model.merging).isFalse()
        assertThat(store.state.model.mergePending).isTrue()
        store.accept(Intent.Respond(third.id, false))
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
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
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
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
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
        assertThat(store.state.model.mergePending).isTrue()
        assertThat(store.state.model.accepted).isEqualTo(true)
        store.accept(Intent.Retry)
        store.accept(Intent.Load())
        assertThat(store.state.model.items.isEmpty()).isTrue()
        assertThat(labels.isEmpty()).isTrue()
        verifySuspend(exactly(1)) { api.respondToAlertRequests(batch, true) }
    }

    @Test
    fun onlyTheLivePromptCanWriteAndNewReadsInvalidateItEvenForTheSameRows() = runTest {
        batch.reversed().forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, false))
        val cancelled = checkNotNull(store.state.model.confirmation)
        store.accept(Intent.Cancel(cancelled))
        store.accept(Intent.Respond(null, false))
        val stale = checkNotNull(store.state.model.confirmation)
        store.accept(Intent.Confirm(cancelled))
        store.accept(Intent.Load())
        store.accept(Intent.Confirm(stale))
        assertThat(store.state.model.confirmation).isNull()
        assertThat(store.state.model.selected.toList()).isEqualTo(batch.reversed())
        store.accept(Intent.Respond(null, false))
        val current = checkNotNull(store.state.model.confirmation)
        store.accept(Intent.Cancel(stale))
        store.accept(Intent.Toggle(first.id))
        assertThat(current.ids).isEqualTo(batch.reversed())
        assertThat(current.accept).isFalse()
        verifySuspend(exactly(0)) { api.respondToAlertRequests(batch.reversed(), false) }
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(first, second), "next")
        everySuspend { api.alertRequests("next") } returns AlertRequestPage(listOf(third), null)
        everySuspend { api.respondToAlertRequests(batch.reversed(), false) } returns Unit
        store.accept(Intent.Confirm(current))
        store.accept(Intent.Confirm(current))
        assertThat(store.state.model.items).isEqualTo(listOf(first))
        assertThat(store.state.model.decisionCount).isEqualTo(2)
        assertThat(store.state.model.selecting).isFalse()
        verifySuspend(exactly(1)) { api.alertRequests("next") }
        verifySuspend(exactly(1)) { api.respondToAlertRequests(batch.reversed(), false) }
    }

    @Test
    fun acceptanceNeedsFreshConfirmationWhenAnotherClientRemovedASelectedRequest() = runTest {
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, true))
        val prompt = checkNotNull(store.state.model.confirmation)
        val replacement = third.copy(id = "004")
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(replacement, first), "next")
        everySuspend { api.alertRequests("next") } returns AlertRequestPage(listOf(second), null)
        store.accept(Intent.Confirm(prompt))
        store.accept(Intent.Confirm(prompt))
        assertThat(store.state.model.items).isEqualTo(listOf(replacement, first, second))
        assertThat(store.state.model.selected).isEqualTo(setOf(second.id))
        assertThat(store.state.model.confirmation).isNull()
        assertThat(store.state.model.accepted).isNull()
        assertThat(store.state.model.decisionCount).isEqualTo(0)
        assertThat(labels.isEmpty()).isTrue()
        verifySuspend(exactly(0)) { api.respondToAlertRequests(any(), any()) }

        everySuspend { api.respondToAlertRequests(listOf(second.id), true) } returns Unit
        everySuspend { api.alertRequestsMerged() } returns true
        store.accept(Intent.Respond(null, true))
        val current = checkNotNull(store.state.model.confirmation)
        assertThat(current.ids).isEqualTo(listOf(second.id))
        store.accept(Intent.Confirm(current))
        assertThat(store.state.model.items).isEqualTo(listOf(replacement, first))
        assertThat(store.state.model.decisionCount).isEqualTo(1)
        assertThat(labels.single()).isEqualTo(Label.RefreshFeed)
        verifySuspend(exactly(1)) { api.respondToAlertRequests(listOf(second.id), true) }
    }

    @Test
    fun staleRejectionKeepsOnlyRemainingSelectionAndClearsPreviousReceipt() = runTest {
        everySuspend { api.respondToAlertRequest(first.id, false) } returns Unit
        store.accept(Intent.Respond(first.id, false))
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
        assertThat(store.state.model.decisionCount).isEqualTo(1)
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, false))
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(third), null)
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
        assertThat(store.state.model.items).isEqualTo(listOf(third))
        assertThat(store.state.model.selected).isEqualTo(setOf(third.id))
        assertThat(store.state.model.selecting).isTrue()
        assertThat(store.state.model.confirmation).isNull()
        assertThat(store.state.model.accepted).isNull()
        assertThat(store.state.model.decisionCount).isEqualTo(0)
        assertThat(labels.single()).isEqualTo(Label.RefreshFeed)
        verifySuspend(exactly(0)) { api.respondToAlertRequests(any(), any()) }
    }

    @Test
    fun failedSelectionReadRetriesOnlyTheReadWithoutAssumingAPartialWrite() = runTest {
        val failure = IllegalStateException("offline")
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, false))
        val prompt = checkNotNull(store.state.model.confirmation)
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(second), "next")
        everySuspend { api.alertRequests("next") } throws failure
        store.accept(Intent.Confirm(prompt))
        assertThat(store.state.model.items).isEqualTo(page.items)
        assertThat(store.state.model.selected.toList()).isEqualTo(batch)
        assertThat(store.state.model.failed).isTrue()
        assertThat(store.state.model.responding).isFalse()
        assertThat(store.state.model.loading).isFalse()
        assertThat(store.state.model.reconcile).isFalse()
        assertThat(labels.single()).isEqualTo(Label.Error(failure))

        everySuspend { api.alertRequests("next") } returns AlertRequestPage(listOf(third), null)
        store.accept(Intent.Retry)
        store.accept(Intent.Confirm(prompt))
        assertThat(store.state.model.items).isEqualTo(listOf(second, third))
        assertThat(store.state.model.selected.toList()).isEqualTo(batch)
        assertThat(store.state.model.confirmation).isNull()
        verifySuspend(exactly(0)) { api.respondToAlertRequests(any(), any()) }
    }

    @Test
    fun leavingWhileRecheckingSelectionPreventsTheWrite() = runTest {
        val pending = CompletableDeferred<AlertRequestPage>()
        batch.forEach { store.accept(Intent.Toggle(it)) }
        store.accept(Intent.Respond(null, true))
        everySuspend { api.alertRequests(null) } calls { pending.await() }
        store.accept(Intent.Confirm(checkNotNull(store.state.model.confirmation)))
        assertThat(store.state.model.loading).isTrue()
        store.accept(Intent.Leave)
        pending.complete(page)
        assertThat(store.state.model.loading).isFalse()
        assertThat(store.state.model.accepted).isNull()
        verifySuspend(exactly(0)) { api.respondToAlertRequests(any(), any()) }
    }

    @Test
    fun partialWriteAndFailedReconciliationPreserveRowsUntilFreshRead() = runTest {
        batch.forEach { store.accept(Intent.Toggle(it)) }
        everySuspend { api.respondToAlertRequests(batch, true) } throws IllegalStateException("lost receipt")
        store.accept(Intent.Respond(null, true))
        val prompt = checkNotNull(store.state.model.confirmation)
        store.accept(Intent.Confirm(prompt))
        store.accept(Intent.Load(append = true))
        store.accept(Intent.Respond(null, true))
        assertThat(store.state.model.confirmation).isNull()
        assertThat(store.state.model.reconcile).isTrue()
        everySuspend { api.alertRequests(null) } throws IllegalStateException("offline")
        store.accept(Intent.Retry)
        assertThat(store.state.model.failed).isTrue()
        assertThat(store.state.model.reconcile).isTrue()
        assertThat(store.state.model.items).isEqualTo(page.items)
        assertThat(store.state.model.selected.toList()).isEqualTo(batch)
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(third, first), null)
        store.accept(Intent.Retry)
        store.accept(Intent.Confirm(prompt))
        assertThat(store.state.model.selected).isEqualTo(setOf(third.id))
        assertThat(store.state.model.reconcile).isFalse()
        assertThat(store.state.model.accepted).isNull()
        verifySuspend(exactly(0)) { api.alertRequests("007") }
        verifySuspend(exactly(1)) { api.respondToAlertRequests(batch, true) }
        verifySuspend(exactly(0)) { api.respondToAlertRequests(listOf(third.id), true) }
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
