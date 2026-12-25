package com.sedsoftware.tackle.inbox.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.api.ConversationsApi
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.inbox.domain.InboxManager
import com.sedsoftware.tackle.inbox.integration.InboxFixtures.status
import com.sedsoftware.tackle.inbox.store.InboxStore.Intent
import com.sedsoftware.tackle.inbox.store.InboxStore.Label
import com.sedsoftware.tackle.inbox.store.InboxStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class InboxStoreTest : StoreTest<Intent, State, Label>() {
    private val first = Conversation("conversation", true, listOf(status.account), status)
    private val other = Conversation("other", true, emptyList(), null)
    private val failure = IllegalStateException("offline")
    private val requests = mutableListOf<String?>()
    private val reads = mutableListOf<String>()
    private val removals = mutableListOf<String>()
    private val pages = ArrayDeque<CompletableDeferred<ConversationPage>>()
    private var read = CompletableDeferred<Conversation>()
    private var removal = CompletableDeferred<Unit>()
    private val api = object : ConversationsApi {
        override suspend fun conversations(maxId: String?): ConversationPage {
            requests.add(maxId)
            return pages.removeFirst().await()
        }

        override suspend fun readConversation(id: String): Conversation {
            reads.add(id)
            return read.await()
        }

        override suspend fun deleteConversation(id: String) {
            removals.add(id)
            removal.await()
        }
    }

    @BeforeTest
    fun beforeTest() {
        setUp()
        pages.add(CompletableDeferred(ConversationPage(listOf(first), "A")))
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun appendRetriesSameCursorAndStopsAtCycle() = runTest {
        val append = CompletableDeferred<ConversationPage>()
        pages.add(append)
        pages.add(CompletableDeferred(ConversationPage(listOf(first, other), "B")))
        pages.add(CompletableDeferred(ConversationPage(emptyList(), "A")))
        store.init()
        store.accept(Intent.LoadMore)
        store.accept(Intent.LoadMore)
        store.accept(Intent.Read(first.id))
        assertThat(store.state.loading).isTrue()
        append.completeExceptionally(failure)
        store.accept(Intent.LoadMore)
        assertThat(store.state).isEqualTo(State(listOf(first), loading = false, failed = true, nextMaxId = "A"))
        assertThat(labels.single().exception.message).isEqualTo(failure.message)
        store.accept(Intent.Retry)
        store.accept(Intent.LoadMore)
        store.accept(Intent.LoadMore)
        assertThat(requests).isEqualTo(listOf(null, "A", "A", "B"))
        assertThat(store.state).isEqualTo(State(listOf(first, other), loading = false))
        assertThat(reads.isEmpty()).isTrue()
    }

    @Test
    fun failuresPreserveRowsForExplicitRetryAndRemovedRowsStayRemovedOnOverlap() = runTest {
        store.init()
        store.accept(Intent.Read(first.id))
        store.accept(Intent.Read(first.id))
        assertThat(store.state.busyId).isEqualTo(first.id)
        read.completeExceptionally(failure)
        assertThat(store.state.conversations).isEqualTo(listOf(first))
        pages.add(CompletableDeferred(ConversationPage(listOf(first), "A")))
        read = CompletableDeferred(first.copy(unread = false))
        store.accept(Intent.Read(first.id))
        assertThat(reads).isEqualTo(listOf(first.id, first.id))
        store.accept(Intent.Remove(first.id))
        store.accept(Intent.Confirm)
        store.accept(Intent.Confirm)
        removal.completeExceptionally(failure)
        assertThat(labels.map { it.exception.message }).isEqualTo(listOf("offline", "offline"))
        assertThat(store.state.conversations).isEqualTo(listOf(first.copy(unread = false)))
        removal = CompletableDeferred(Unit)
        store.accept(Intent.Remove(first.id))
        store.accept(Intent.Confirm)
        assertThat(removals).isEqualTo(listOf(first.id, first.id))
        assertThat(store.state.conversations.isEmpty()).isTrue()
        pages.add(CompletableDeferred(ConversationPage(listOf(first, other), null)))
        store.accept(Intent.LoadMore)
        assertThat(store.state).isEqualTo(State(listOf(other), loading = false))
    }

    @Test
    fun refreshWhileReadingRunsAfterMutationAndKeepsDeletedPostOutOfPreview() = runTest {
        store.init()
        val refresh = CompletableDeferred<ConversationPage>()
        pages.add(refresh)
        store.accept(Intent.Read(first.id))
        store.accept(Intent.Refresh())
        assertThat(requests.size).isEqualTo(1)
        val updated = status.copy(content = "edited")
        store.accept(Intent.StatusChanged(status.id, updated))
        val seen = first.copy(unread = false)
        read.complete(seen)
        assertThat(store.state.conversations).isEqualTo(listOf(seen.copy(lastStatus = updated)))
        assertThat(store.state.loading).isTrue()
        store.accept(Intent.StatusChanged(status.id, null))
        refresh.complete(ConversationPage(listOf(other, seen), null))
        assertThat(store.state).isEqualTo(State(listOf(other, seen.copy(lastStatus = null)), loading = false))
    }

    @Test
    fun refreshReplacesInFlightAppendAndRetryAfterRefreshFailureStartsAtFirstPage() = runTest {
        val append = CompletableDeferred<ConversationPage>()
        pages.add(append)
        pages.add(CompletableDeferred<ConversationPage>().apply { completeExceptionally(failure) })
        pages.add(CompletableDeferred(ConversationPage(emptyList(), null)))
        store.init()
        store.accept(Intent.LoadMore)
        store.accept(Intent.Refresh())
        append.complete(ConversationPage(listOf(other), null))
        assertThat(store.state).isEqualTo(State(listOf(first), loading = false, failed = true))
        store.accept(Intent.Retry)
        assertThat(requests).isEqualTo(listOf(null, "A", null, null))
        assertThat(store.state).isEqualTo(State(loading = false))
    }

    @Test
    fun safetyChangeDropsPreviewsBeforeInFlightReadAndFailedRefresh() = runTest {
        store.init()
        store.accept(Intent.Read(first.id))
        pages.add(CompletableDeferred<ConversationPage>().apply { completeExceptionally(failure) })
        store.accept(Intent.Refresh(clear = true))
        assertThat(store.state).isEqualTo(State(busyId = first.id))
        read.complete(first.copy(unread = false))
        assertThat(store.state).isEqualTo(State(loading = false, failed = true))
        pages.add(CompletableDeferred(ConversationPage(listOf(other), null)))
        store.accept(Intent.Retry)
        assertThat(store.state).isEqualTo(State(listOf(other), loading = false))
    }

    @Test
    fun overlapUpdatesInPlaceAndDeletionSurvivesLaterPagesAndReceipt() = runTest {
        val latest = status.copy(id = "latest", content = "new", contentAsPlainText = "new")
        val updated = first.copy(lastStatus = latest)
        pages.add(CompletableDeferred(ConversationPage(listOf(other, first, updated), "B")))
        pages.add(CompletableDeferred(ConversationPage(listOf(updated), null)))
        store.init()
        store.accept(Intent.LoadMore)
        assertThat(store.state.conversations).isEqualTo(listOf(updated, other))
        store.accept(Intent.StatusChanged(latest.id, null))
        store.accept(Intent.LoadMore)
        val deleted = updated.copy(lastStatus = null)
        assertThat(store.state.conversations).isEqualTo(listOf(deleted, other))
        store.accept(Intent.Read(first.id))
        read.complete(updated.copy(unread = false))
        assertThat(store.state.conversations).isEqualTo(listOf(deleted.copy(unread = false), other))
    }

    @Test
    fun acknowledgedMissingAndDeletedPostsCannotBecomeUnreadOnOverlap() = runTest {
        val missing = first.copy(lastStatus = null)
        pages.clear()
        pages.add(CompletableDeferred(ConversationPage(listOf(missing, other.copy(lastStatus = status)), "A")))
        store.init()
        store.accept(Intent.Read(first.id))
        read.complete(missing.copy(unread = false))
        store.accept(Intent.StatusChanged(status.id, null))
        read = CompletableDeferred(other.copy(unread = false))
        store.accept(Intent.Read(other.id))
        pages.add(CompletableDeferred(ConversationPage(listOf(missing, other.copy(lastStatus = status)), "B")))
        store.accept(Intent.LoadMore)
        store.accept(Intent.Read(first.id))
        store.accept(Intent.Read(other.id))
        assertThat(store.state.conversations).isEqualTo(listOf(missing.copy(unread = false), other.copy(unread = false)))
        assertThat(reads).isEqualTo(listOf(first.id, other.id))
        pages.add(CompletableDeferred(ConversationPage(listOf(first.copy(lastStatus = status.copy(id = "new"))), null)))
        store.accept(Intent.LoadMore)
        assertThat(store.state.conversations.first().unread).isTrue()
    }

    @Test
    fun refreshReplacesRemotelyDeletedReplyWithOlderOriginalButAppendDoesNot() = runTest {
        val original = first.copy(
            unread = false,
            lastStatus = status.copy(id = "original", createdAt = kotlinx.datetime.LocalDateTime(2026, 1, 1, 0, 0)),
        )
        val reply = first.copy(lastStatus = status.copy(id = "reply", createdAt = kotlinx.datetime.LocalDateTime(2026, 1, 2, 0, 0)))
        pages.clear()
        pages.add(CompletableDeferred(ConversationPage(listOf(reply), "A")))
        pages.add(CompletableDeferred(ConversationPage(listOf(original), null)))
        pages.add(CompletableDeferred(ConversationPage(listOf(original), "B")))
        store.init()

        store.accept(Intent.LoadMore)
        assertThat(store.state.conversations.single()).isEqualTo(reply)

        store.accept(Intent.Refresh())
        assertThat(store.state).isEqualTo(State(listOf(original), loading = false, nextMaxId = "B"))
        assertThat(requests).isEqualTo(listOf(null, "A", null))
    }

    @Test
    fun staleReceiptAndOlderEditsCannotReplaceNewerPost() = runTest {
        val now = kotlinx.datetime.LocalDateTime(2026, 1, 2, 0, 0)
        val earlier = kotlinx.datetime.LocalDateTime(2026, 1, 1, 0, 0)
        val fresh = first.copy(lastStatus = status.copy(createdAt = now, editedAt = now))
        val stale = first.copy(lastStatus = status.copy(id = "old", createdAt = earlier))
        pages.clear()
        pages.add(CompletableDeferred(ConversationPage(listOf(stale, fresh, stale), "A")))
        store.init()
        store.accept(Intent.Read(first.id))
        read.complete(stale.copy(unread = false))
        assertThat(store.state.conversations.single()).isEqualTo(fresh)
        val oldEdit = first.copy(lastStatus = status.copy(createdAt = now, editedAt = earlier))
        pages.add(CompletableDeferred(ConversationPage(listOf(oldEdit, stale), null)))
        store.accept(Intent.LoadMore)
        assertThat(store.state.conversations.single()).isEqualTo(fresh)
        pages.add(CompletableDeferred(ConversationPage(listOf(oldEdit), null)))
        store.accept(Intent.Refresh())
        assertThat(store.state.conversations.single()).isEqualTo(fresh)
    }

    @Test
    fun lostReadChecksPagesWithoutChangingTheCursorOrAcknowledgingANewPost() = runTest {
        store.init()
        store.accept(Intent.Read(first.id))
        read.completeExceptionally(failure)
        pages.add(CompletableDeferred(ConversationPage(listOf(other), "X")))
        pages.add(CompletableDeferred(ConversationPage(emptyList(), "X")))
        store.accept(Intent.Read(first.id))
        assertThat(store.state.conversations).isEqualTo(listOf(first))
        val fresh = first.copy(lastStatus = status.copy(id = "fresh"))
        pages.add(CompletableDeferred(ConversationPage(listOf(other), "Y")))
        pages.add(CompletableDeferred(ConversationPage(listOf(fresh), null)))
        store.accept(Intent.Read(first.id))
        assertThat(requests).isEqualTo(listOf(null, null, "X", null, "Y"))
        assertThat(reads).isEqualTo(listOf(first.id))
        assertThat(store.state.conversations).isEqualTo(listOf(fresh))
        assertThat(store.state.nextMaxId).isEqualTo("A")
    }

    @Test
    fun mismatchedReceiptCannotChangeAnotherConversationOrLoseCursor() = runTest {
        pages.add(CompletableDeferred(ConversationPage(listOf(other), "B")))
        store.init()
        store.accept(Intent.LoadMore)
        val before = store.state
        store.accept(Intent.Read(first.id))
        store.accept(Intent.Read(first.id))
        store.accept(Intent.LoadMore)
        read.complete(other.copy(unread = false))
        assertThat(store.state).isEqualTo(before)
        assertThat(labels.size).isEqualTo(1)
        assertThat(reads).isEqualTo(listOf(first.id))
        assertThat(requests).isEqualTo(listOf(null, "A"))
    }

    @Test
    fun overlappingPageKeepsAcknowledgementUntilTheLastPostChanges() = runTest {
        val newer = first.copy(lastStatus = status.copy(id = "new"))
        pages.add(CompletableDeferred(ConversationPage(listOf(first), "B")))
        pages.add(CompletableDeferred(ConversationPage(listOf(newer), null)))
        store.init()
        store.accept(Intent.Read(first.id))
        read.complete(first.copy(unread = false))
        store.accept(Intent.LoadMore)
        store.accept(Intent.Read(first.id))
        assertThat(reads).isEqualTo(listOf(first.id))
        assertThat(store.state.conversations.single().unread).isEqualTo(false)
        store.accept(Intent.LoadMore)
        assertThat(store.state.conversations).isEqualTo(listOf(newer))
    }

    override fun createStore(): Store<Intent, State, Label> =
        InboxStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = InboxManager(api),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
}
