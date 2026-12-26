package com.sedsoftware.tackle.main.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.main.domain.PollSession
import com.sedsoftware.tackle.main.domain.PollSessionOwner
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.sedsoftware.tackle.main.Responses
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StatusPollComponentTest : ComponentTest<StatusComponent>() {
    private val testStatus = Responses.status.copy(language = "ru")
    private val api: StatusComponentGateways.Api = mock {
        everySuspend { translationLanguages() } returns mapOf("ru" to listOf("en"))
    }
    private val tools: StatusComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
    }
    private val activeModel get() = component.model.value

    @BeforeTest
    fun beforeTest() = setUp()

    @AfterTest
    fun afterTest() = tearDown()

    @Test
    fun singleChoiceChangesOnlyLocallyUntilConfirmedAndCannotBeSubmittedTwice() = runTest {
        val initial = requireNotNull(testStatus.poll).copy(multiple = false)
        val confirmed = initial.copy(voted = true, ownVotes = listOf(0))
        everySuspend { api.vote(initial.id, listOf(0)) } returns confirmed
        val row = createRow(testStatus.copy(poll = initial))
        row.onPollSelect(1, false)
        assertThat(row.model.value.status.poll?.ownVotes).isEqualTo(listOf(1))
        row.onPollSelect(0, false)
        assertThat(row.model.value.status.poll?.ownVotes).isEqualTo(listOf(0))
        verifySuspend(exactly(0)) { api.vote(any(), any()) }
        row.onVoteClick()
        row.onPollSelect(2, false)
        row.onVoteClick()
        assertThat(row.model.value.status.poll).isEqualTo(confirmed)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.Updated(testStatus.copy(poll = confirmed)))
        verifySuspend(exactly(1)) { api.vote(initial.id, listOf(0)) }
    }

    @Test
    fun pendingVoteBlocksAllMutationsAndDenialRetainsMultipleChoicesForRetry() = runTest {
        val initial = requireNotNull(testStatus.poll)
        val choices = listOf(0, 2)
        val requests = mutableListOf<Pair<String, List<Int>>>()
        var pending = CompletableDeferred<Poll>()
        val gateway = object : StatusComponentGateways.Api by api {
            override suspend fun vote(pollId: String, choices: List<Int>): Poll {
                requests.add(pollId to choices)
                return pending.await()
            }
        }
        val row = createRow(testStatus, gateway = gateway)
        row.onPollSelect(2, true)
        row.onPollSelect(0, true)
        row.onVoteClick()
        row.onVoteClick()
        row.onRefreshPollClick()
        row.onPollSelect(1, true)
        assertThat(requests).isEqualTo(listOf(initial.id to choices))
        verifySuspend(exactly(0)) { api.getPoll(any()) }
        assertThat(row.model.value.pollInProgress).isTrue()
        assertThat(row.model.value.pollSubmitting).isTrue()
        val denied = TackleException.RemoteServerException(null, 422, "denied")
        pending.completeExceptionally(denied)
        val failure = (componentOutput.single() as ComponentOutput.Common.ErrorCaught).throwable
        assertThat(failure is TackleException.RemoteServerException).isTrue()
        assertThat(failure.message).isEqualTo(denied.message)
        assertThat(row.model.value.pollFailed).isTrue()
        assertThat(row.model.value.pollSubmitting).isFalse()
        assertThat(row.model.value.pollInProgress).isFalse()
        assertThat(row.model.value.status.poll?.ownVotes).isEqualTo(choices)

        pending = CompletableDeferred()
        row.onVoteClick()
        assertThat(row.model.value.pollFailed).isFalse()
        val hidden = initial.copy(
            voted = true,
            ownVotes = choices,
            hideTotals = true,
            votersCount = null,
            votesCount = null,
            options = initial.options.map { it.copy(votesCount = null) },
        )
        pending.complete(hidden)
        row.onVoteClick()
        assertThat(requests).isEqualTo(List(2) { initial.id to choices })
        assertThat(row.model.value.status.poll).isEqualTo(hidden)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.SingleStatus.Updated(testStatus.copy(poll = hidden)))
    }

    @Test
    fun pendingRefreshBlocksVoteAndExpiryClearsDraft() = runTest {
        val initial = requireNotNull(testStatus.poll)
        val pending = CompletableDeferred<Poll>()
        var calls = 0
        val gateway = object : StatusComponentGateways.Api by api {
            override suspend fun getPoll(id: String): Poll {
                calls++
                return pending.await()
            }
        }
        val row = createRow(testStatus, gateway = gateway)
        row.onPollSelect(0, true)
        row.onRefreshPollClick()
        row.onRefreshPollClick()
        row.onVoteClick()
        assertThat(calls).isEqualTo(1)
        assertThat(row.model.value.pollInProgress).isTrue()
        assertThat(row.model.value.pollSubmitting).isFalse()
        val expired = initial.copy(expired = true)
        pending.complete(expired)
        row.onPollSelect(1, true)
        row.onVoteClick()
        assertThat(row.model.value.status.poll).isEqualTo(expired)
        assertThat(row.model.value.pollInProgress).isFalse()
        verifySuspend(exactly(0)) { api.vote(any(), any()) }
    }

    @Test
    fun destroyedRowDoesNotPublishALateVoteOrCancellationError() = runTest {
        val pending = CompletableDeferred<Poll>()
        val gateway = object : StatusComponentGateways.Api by api {
            override suspend fun vote(pollId: String, choices: List<Int>): Poll = pending.await()
        }
        val row = createRow(testStatus, gateway = gateway)
        row.onPollSelect(0, true)
        row.onVoteClick()
        assertThat(row.model.value.pollSubmitting).isTrue()
        lifecycle.destroy()
        pending.complete(requireNotNull(testStatus.poll).copy(voted = true, ownVotes = listOf(0)))
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun wrongPollCannotReplaceDraftAndStaleRefreshCannotReopenConfirmedVote() = runTest {
        val initial = requireNotNull(testStatus.poll)
        val draft = initial.copy(ownVotes = listOf(0))
        val confirmed = draft.copy(voted = true)
        everySuspend { api.vote(any(), any()) } returns confirmed.copy(id = "other")
        component.onPollSelect(0, true)
        component.onVoteClick()
        assertThat(activeModel.pollFailed).isTrue()
        assertThat(activeModel.status.poll).isEqualTo(draft.copy(requiresRefresh = true))
        everySuspend { api.getPoll(initial.id) } returns confirmed
        component.onRefreshPollClick()
        assertThat(activeModel.status.poll).isEqualTo(confirmed)
        everySuspend { api.getPoll(initial.id) } returns initial
        component.onRefreshPollClick()
        component.onVoteClick()
        assertThat(activeModel.pollFailed).isTrue()
        assertThat(activeModel.status.poll).isEqualTo(confirmed)
        verifySuspend(exactly(1)) { api.vote(any(), any()) }
    }

    @Test
    fun onlySubmittingCopyReceivesConfirmationEvenWhenResponseIsImmediate() = runTest {
        val initial = requireNotNull(testStatus.poll)
        val confirmed = initial.copy(voted = true, ownVotes = listOf(0))
        everySuspend { api.vote(initial.id, listOf(0)) } returns confirmed
        everySuspend { api.getPoll(initial.id) } returns confirmed
        val gateway = object : StatusComponentGateways.Api by api, PollSessionOwner {
            override val pollSession = PollSession()
        }
        val first = createRow(testStatus, gateway)
        val other = createRow(testStatus, gateway)
        val events = mutableListOf<Poll>()
        val subscription = first.observeVote { events.add(it) }
        other.observeVote { error("Synchronized copy received a local event") }
        first.onPollSelect(0, true)
        first.onVoteClick()
        assertThat(other.model.value.status.poll).isEqualTo(confirmed)
        first.onVoteClick()
        first.onRefreshPollClick()
        subscription.cancel()
        first.observeVote { error("Replayed confirmation") }
        assertThat(events).isEqualTo(listOf(confirmed))
    }

    @Test
    fun twoCopiesShareOneSubmissionAndReconcileAnUnknownOutcomeBeforeRetry() = runTest {
        val initial = requireNotNull(testStatus.poll)
        val confirmed = initial.copy(voted = true, ownVotes = listOf(0))
        val pending = CompletableDeferred<Poll>()
        var calls = 0
        var refreshed = confirmed
        val gateway = object : StatusComponentGateways.Api by api, PollSessionOwner {
            override val pollSession = PollSession()
            override suspend fun vote(pollId: String, choices: List<Int>): Poll {
                calls++
                return pending.await()
            }
            override suspend fun getPoll(id: String) = refreshed
        }
        val first = createRow(testStatus, gateway)
        val second = createRow(testStatus, gateway)
        first.observeVote { error("Ambiguous response confirmed a vote") }
        second.observeVote { error("Refreshing a poll confirmed a vote") }
        first.onPollSelect(0, true)
        second.onPollSelect(1, true)
        first.onVoteClick()
        second.onVoteClick()
        assertThat(calls).isEqualTo(1)
        pending.completeExceptionally(IllegalStateException("lost response"))
        second.onVoteClick()
        assertThat(second.model.value.status.poll?.requiresRefresh).isEqualTo(true)
        assertThat(calls).isEqualTo(1)
        second.onRefreshPollClick()
        assertThat(first.model.value.status.poll).isEqualTo(confirmed)
        val update = testStatus.copy(poll = confirmed)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.SingleStatus.Updated(update))
        assertThat(listOf(update).withUpdatedStatus(testStatus).single().poll).isEqualTo(confirmed)
        refreshed = initial
        first.onRefreshPollClick()
        first.onVoteClick()
        assertThat(first.model.value.status.poll).isEqualTo(confirmed)
        assertThat(createRow(testStatus, gateway).model.value.status.poll).isEqualTo(confirmed)
        assertThat(createRow(testStatus).model.value.status.poll).isEqualTo(initial)
        assertThat(calls).isEqualTo(1)
    }

    @Test
    fun staleGetCannotRollBackAVoteFromAnotherMountedCopy() = runTest {
        val initial = requireNotNull(testStatus.poll)
        val confirmed = initial.copy(voted = true, ownVotes = listOf(1))
        val pending = CompletableDeferred<Poll>()
        val gateway = object : StatusComponentGateways.Api by api, PollSessionOwner {
            override val pollSession = PollSession()
            override suspend fun getPoll(id: String): Poll = pending.await()
        }
        val first = createRow(testStatus, gateway)
        first.onRefreshPollClick()
        createRow(testStatus.copy(poll = confirmed), gateway)
        pending.complete(initial)
        assertThat(first.model.value.status.poll).isEqualTo(confirmed)
        first.onPollSelect(0, true)
        first.onVoteClick()
        verifySuspend(exactly(0)) { api.vote(any(), any()) }
    }

    @Test
    fun partialConfirmationCannotEnableAnotherSubmission() = runTest {
        val initial = requireNotNull(testStatus.poll)
        everySuspend { api.vote(any(), any()) } returns initial.copy(voted = true, options = emptyList())
        component.onPollSelect(0, true)
        component.onVoteClick()
        component.onVoteClick()
        val confirmed = requireNotNull(activeModel.status.poll)
        assertThat(confirmed.voted).isTrue()
        assertThat(confirmed.resultsHidden).isTrue()
        assertThat(confirmed.options.map { it.title }).isEqualTo(initial.options.map { it.title })
        verifySuspend(exactly(1)) { api.vote(any(), any()) }
    }

    override fun createComponent(): StatusComponent = createRow(testStatus)

    private fun createRow(
        status: Status,
        gateway: StatusComponentGateways.Api = api,
    ): StatusComponent =
        StatusComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = gateway,
            tools = tools,
            dispatchers = testDispatchers,
            output = { componentOutput.add(it) },
            status = status,
            extendedInfo = false,
            ownId = testStatus.account.id,
        )
}
