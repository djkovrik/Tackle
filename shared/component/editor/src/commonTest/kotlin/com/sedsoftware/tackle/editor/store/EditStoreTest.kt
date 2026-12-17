package com.sedsoftware.tackle.editor.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.PollOption
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.EditGateway
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.editor.domain.EditManager
import com.sedsoftware.tackle.editor.store.EditStore.Intent
import com.sedsoftware.tackle.editor.store.EditStore.Label
import com.sedsoftware.tackle.editor.store.EditStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds

internal class EditStoreTest : StoreTest<Intent, State, Label>() {
    private var post = Responses.statusNormal
    private var now = Instant.parse("2026-12-17T12:00:00Z")
    private val minimumSeconds = 300L
    private var accountId = post.account.id
    private var sourceError: Throwable? = null
    private var loads = 0
    private val writes = mutableListOf<StatusUpdate>()
    private var result = CompletableDeferred<Status>()
    private val gateway = object : EditGateway {
        override val ownId get() = accountId

        override suspend fun minPollSeconds() = minimumSeconds

        override suspend fun getStatus(id: String) = post

        override suspend fun getStatusSource(id: String): StatusSource {
            loads++
            sourceError?.let { throw it }
            return StatusSource(id, "Source", "Warning")
        }

        override suspend fun updateStatus(id: String, edit: StatusUpdate): Status {
            check(id == post.id)
            writes.add(edit)
            return result.await()
        }
    }

    @BeforeTest
    fun beforeTest() = setUp()

    @AfterTest
    fun afterTest() = tearDown()

    @Test
    fun foreignPostCannotLoadSourceOrSave() = runTest {
        accountId = "other"
        store.init()
        store.accept(Intent.Text("change"))
        store.accept(Intent.Save)
        assertThat(store.state).isEqualTo(State(loading = false, failed = true))
        assertThat(loads).isEqualTo(0)
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun sourceRetryRestoresExactTextAndRejectsEmptyOrUnchangedPost() = runTest {
        sourceError = TackleException.RemoteServerException(null, 404, null)
        store.init()
        assertThat(store.state.failed).isTrue()
        sourceError = null
        store.accept(Intent.Retry)
        store.accept(Intent.Retry)
        assertThat(loads).isEqualTo(2)
        assertThat(store.state.original).isEqualTo(StatusUpdate("Source", "Warning", false, emptyList(), language = "en"))
        store.accept(Intent.Save)
        store.accept(Intent.Text("  "))
        store.accept(Intent.Save)
        assertThat(store.state.canSave).isFalse()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun pendingSaveLocksDraftAndFailurePreservesMediaAndChangesForRetry() = runTest {
        val file = Instances.fileToAttach
        post = post.copy(mediaAttachments = listOf(file, file.copy(id = "2")))
        store.init()
        store.accept(Intent.Text("New text"))
        store.accept(Intent.Spoiler(""))
        store.accept(Intent.Sensitive(true))
        store.accept(Intent.Save)
        store.accept(Intent.Text("ignored"))
        store.accept(Intent.Save)
        val expected = StatusUpdate("New text", "", true, listOf(file.id, "2"), language = "en")
        assertThat(writes).isEqualTo(listOf(expected))
        assertThat(store.state.saving).isTrue()
        val failure = TackleException.RemoteServerException(null, 422, null)
        result.completeExceptionally(failure)
        assertThat(labels.single()).isEqualTo(Label.ErrorCaught(failure))
        assertThat(store.state.failed).isTrue()
        assertThat(store.state.canSave).isTrue()
        assertThat(store.state.draft?.update).isEqualTo(expected)
        val saved = post.copy(content = "New text")
        result = CompletableDeferred(saved)
        store.accept(Intent.Save)
        assertThat(writes).isEqualTo(listOf(expected, expected))
        assertThat(labels.last()).isEqualTo(Label.Saved(saved))
    }

    @Test
    fun pollSurvivesWarningChangeWithoutForcingSensitivity() = runTest {
        val poll = pollClosingIn(minimumSeconds)
        post = post.copy(poll = poll)
        store.init()
        store.accept(Intent.Spoiler("New warning"))
        assertThat(store.state.pollLocked).isFalse()
        assertThat(store.state.canSave).isTrue()
        result.complete(post)
        store.accept(Intent.Save)
        assertThat(writes.single()).isEqualTo(StatusUpdate("Source", "New warning", false, emptyList(), poll, "en"))
    }

    @Test
    fun expiredPollCannotBeReopenedEvenWhenClientClockIsBehind() = runTest {
        post = post.copy(poll = pollClosingIn(minimumSeconds).copy(expired = true))
        assertPollLockedOnLoad()
    }

    @Test
    fun pollOneSecondBelowMinimumCannotBeSaved() = runTest {
        post = post.copy(poll = pollClosingIn(minimumSeconds - 1))
        assertPollLockedOnLoad()
    }

    @Test
    fun crossingPollLimitWhileEditingKeepsDraftAndSkipsUpdate() = runTest {
        post = post.copy(poll = pollClosingIn(minimumSeconds))
        store.init()
        store.accept(Intent.Text("Keep this draft"))
        assertThat(store.state.canSave).isTrue()
        now += 1.seconds
        store.accept(Intent.Save)
        assertThat(store.state.pollLocked).isTrue()
        assertThat(store.state.canSave).isFalse()
        assertThat(store.state.saving).isFalse()
        assertThat(store.state.draft?.update?.text).isEqualTo("Keep this draft")
        assertThat(writes.isEmpty()).isTrue()
    }

    private fun assertPollLockedOnLoad() {
        store.init()
        assertThat(store.state.pollLocked).isTrue()
        store.accept(Intent.Text("Edited"))
        assertThat(store.state.canSave).isFalse()
        store.accept(Intent.Save)
        assertThat(writes.isEmpty()).isTrue()
    }

    private fun pollClosingIn(secondsLeft: Long): Poll {
        val deadline = now + secondsLeft.seconds
        return Poll(
            id = "poll", expiresAt = deadline.toLocalDateTime(TimeZone.UTC), expiresAtStr = "", expired = false, multiple = true,
            votesCount = 2, votersCount = 1, options = listOf(PollOption("A", 1), PollOption("B", 1)),
            emojis = emptyList(), voted = false, hideTotals = true, ownVotes = emptyList(),
            expiresAtEpochMillis = deadline.toEpochMilliseconds(),
        )
    }

    override fun createStore(): EditStore =
        EditStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = EditManager(gateway, now = { now }),
            id = post.id,
            dispatchers = object : TackleDispatchers {
                override val main = Dispatchers.Unconfined
                override val io = Dispatchers.Unconfined
                override val unconfined = Dispatchers.Unconfined
            },
        ).create(autoInit = false)
}
