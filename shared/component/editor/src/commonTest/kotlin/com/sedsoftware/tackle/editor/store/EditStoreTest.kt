package com.sedsoftware.tackle.editor.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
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
    private var sourceText = "Source"
    private var loadingSource: CompletableDeferred<Unit>? = null
    private var loads = 0
    private val writes = mutableListOf<StatusUpdate>()
    private var result = CompletableDeferred<Status>()
    private val gateway = object : EditGateway {
        override val ownId get() = accountId

        override suspend fun limits() = EditGateway.Limits(500, minPollSeconds = minimumSeconds)

        override suspend fun getStatus(id: String) = post

        override suspend fun getStatusSource(id: String): StatusSource {
            loads++
            loadingSource?.await()
            sourceError?.let { throw it }
            return StatusSource(id, sourceText, "Warning")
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
    fun revisionDuringSourceReadNeverRevealsOldText() = runTest {
        val pending = CompletableDeferred<Unit>()
        loadingSource = pending
        store.init()
        store.accept(Intent.SourceChanged(post.copy(content = "New revision")))
        pending.complete(Unit)
        assertThat(store.state.unavailable).isTrue()
        assertThat(store.state.draft).isNull()
        assertThat(store.state.canSave).isFalse()
    }

    @Test
    fun closedPollDuringSourceReadLocksTheFirstDraft() = runTest {
        val pending = CompletableDeferred<Unit>()
        loadingSource = pending
        val poll = pollClosingIn(minimumSeconds * 2)
        post = post.copy(poll = poll)
        store.init()
        store.accept(Intent.SourceChanged(post.copy(poll = poll.copy(expired = true))))
        pending.complete(Unit)
        assertThat(store.state.draft?.update?.text).isEqualTo("Source")
        assertThat(store.state.pollLocked).isTrue()
        assertThat(store.state.editable).isFalse()
    }

    @Test
    fun expiredPollCannotMaskUnauthorizedResponseForCurrentSession() = runTest {
        post = post.copy(poll = pollClosingIn(minimumSeconds))
        store.init()
        store.accept(Intent.Text("New text"))
        store.accept(Intent.Save)
        assertThat(writes.size).isEqualTo(1)
        now += 1.seconds
        val failure = TackleException.RemoteServerException(null, 401, null)
        result.completeExceptionally(failure)
        assertThat(labels.single()).isEqualTo(Label.ErrorCaught(failure))
        assertThat(store.state.saving).isFalse()
    }

    @Test
    fun foreignPostCannotLoadSourceOrSave() = runTest {
        post = post.copy(account = post.account.copy(id = "other"))
        store.init()
        store.accept(Intent.Text("change"))
        store.accept(Intent.Save)
        assertThat(store.state.loading).isFalse()
        assertThat(store.state.canSave).isFalse()
        assertThat(store.state.draft).isEqualTo(null)
        assertThat(store.state.failed).isTrue()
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
    fun changedSourceBlocksOverwriteAndRetainsLocalText() = runTest {
        store.init()
        store.accept(Intent.Text("My revision"))
        sourceText = "Revision on another device"
        assertNoOverwrite()
    }

    @Test
    fun replacedMediaBlocksOverwriteEvenWithIdenticalSourceText() = runTest {
        post = post.copy(mediaAttachments = listOf(Instances.fileToAttach))
        store.init()
        store.accept(Intent.Text("My revision"))
        post = post.copy(mediaAttachments = emptyList())
        assertNoOverwrite()
    }

    @Test
    fun forbiddenSourceCannotBeOverwritten() = runTest {
        store.init()
        store.accept(Intent.Text("My revision"))
        sourceError = TackleException.RemoteServerException(null, 403, null)
        assertNoOverwrite()
    }

    private fun assertNoOverwrite() {
        repeat(2) { store.accept(Intent.Save) }
        assertThat(store.state.draft?.update?.text).isEqualTo("My revision")
        assertThat(store.state.canSave).isFalse()
        assertThat(store.state.saving).isFalse()
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun deletionWhileWritingWaitsForSettlementAndIgnoresTheStaleResult() = runTest {
        store.init()
        store.accept(Intent.Text("Revision"))
        store.accept(Intent.Save)
        store.accept(Intent.SourceChanged(null))
        assertThat(store.state.saving).isTrue()
        result.complete(post.copy(content = "Revision"))
        assertThat(store.state.saving).isFalse()
        assertThat(store.state.unavailable).isTrue()
        assertThat(labels.isEmpty()).isTrue()
        assertThat(writes.size).isEqualTo(1)
    }

    @Test
    fun postVanishingDuringWriteCannotBeRetried() = runTest {
        store.init()
        store.accept(Intent.Text("My revision"))
        store.accept(Intent.Save)
        result.completeExceptionally(TackleException.RemoteServerException(null, 404, null))
        store.accept(Intent.Save)
        assertThat(store.state.canSave).isFalse()
        assertThat(store.state.saving).isFalse()
        assertThat(writes.size).isEqualTo(1)
    }

    @Test
    fun switchingAccountDuringWriteSuppressesTheOldResponse() = runTest {
        store.init()
        store.accept(Intent.Sensitive(true))
        store.accept(Intent.Save)
        assertThat(writes.single()).isEqualTo(StatusUpdate("Source", "Warning", true, emptyList(), language = "en"))
        accountId = "another"
        result.complete(post.copy(sensitive = true))
        store.accept(Intent.Save)
        assertThat(labels.isEmpty()).isTrue()
        assertThat(store.state.saving).isFalse()
        assertThat(store.state.canSave).isFalse()
        assertThat(writes.size).isEqualTo(1)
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
    fun serverClosingPollDuringEditRejectsSaveEvenBeforeLocalDeadline() = runTest {
        val poll = pollClosingIn(minimumSeconds * 2)
        post = post.copy(poll = poll)
        store.init()
        store.accept(Intent.Text("Keep this draft"))
        post = post.copy(poll = poll.copy(expired = true))
        store.accept(Intent.Save)
        assertThat(store.state.pollLocked).isTrue()
        assertThat(store.state.saving).isFalse()
        assertThat(store.state.draft?.update?.text).isEqualTo("Keep this draft")
        assertThat(writes.isEmpty()).isTrue()
    }

    @Test
    fun closureAfterSubmissionKeepsWriteLockedAndPublishesSuccessfulResult() = runTest {
        val poll = pollClosingIn(minimumSeconds * 2)
        post = post.copy(poll = poll)
        store.init()
        store.accept(Intent.Text("Revision"))
        store.accept(Intent.Save)
        val closed = post.copy(poll = poll.copy(expired = true))
        store.accept(Intent.SourceChanged(closed))
        assertThat(store.state.saving).isTrue()
        store.accept(Intent.Save)
        assertThat(writes.size).isEqualTo(1)
        val saved = closed.copy(content = "Revision")
        result.complete(saved)
        assertThat(labels.single()).isEqualTo(Label.Saved(saved))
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
