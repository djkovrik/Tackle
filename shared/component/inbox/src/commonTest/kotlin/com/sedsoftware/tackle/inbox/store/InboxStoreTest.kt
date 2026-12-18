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

    override fun createStore(): Store<Intent, State, Label> =
        InboxStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = InboxManager(api),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
}
