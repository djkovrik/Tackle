package com.sedsoftware.tackle.instance.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.InstanceApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.instance.InstanceComponent.Failure
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import com.sedsoftware.tackle.instance.domain.InstanceManager
import com.sedsoftware.tackle.instance.store.InstanceStore.Intent
import com.sedsoftware.tackle.instance.store.InstanceStore.State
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
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class InstanceStoreTest : StoreTest<Intent, State, Nothing>() {
    private val fresh = Instance(description = "Current")
    private val cached = CompletableDeferred<Instance>()
    private val row = Announcement("007", "News", false, listOf(AnnouncementReaction("party", 3, false)))
    private val reaction = AnnouncementReaction("party", 4, true)
    private val api = mock<InstanceApi> {
        everySuspend { getServerInfo() } returns fresh
        everySuspend { getInstanceDocument(InstanceDocument.EXTENDED_DESCRIPTION) } returns null
        everySuspend { getInstanceDocument(InstanceDocument.PRIVACY_POLICY) } returns "Policy"
        everySuspend { getInstanceDocument(InstanceDocument.TERMS_OF_SERVICE) } returns "Terms"
        everySuspend { getAnnouncements() } returns listOf(row)
    }
    private val dispatchers = object : TackleDispatchers {
        override val main = Dispatchers.Unconfined
        override val io = Dispatchers.Unconfined
        override val unconfined = Dispatchers.Unconfined
    }
    private var active = true
    private val model get() = store.state.model

    override fun createStore(): InstanceStore =
        InstanceStoreProvider(
            DefaultStoreFactory(),
            InstanceManager(api, { cached.await() }, { active }),
            dispatchers,
        ).create(autoInit = false)

    @BeforeTest
    fun before() {
        setUp()
    }

    @AfterTest
    fun after() {
        store.dispose()
        tearDown()
    }

    @Test
    fun independentLoadingAndLateCacheNeverOverwriteServerData() = runTest {
        val policy = CompletableDeferred<String>()
        everySuspend { api.getInstanceDocument(InstanceDocument.PRIVACY_POLICY) } calls { policy.await() }
        store.init()
        cached.complete(Instance(description = "Old"))
        assertThat(model.info).isEqualTo(fresh)
        assertThat(model.loading).isEqualTo(setOf(Section.PRIVACY_POLICY))
        assertThat(model.documents).isEqualTo(mapOf(InstanceDocument.TERMS_OF_SERVICE to "Terms"))
        assertThat(model.announcements).isEqualTo(listOf(row))
        store.accept(Intent.Refresh)
        verifySuspend(exactly(1)) { api.getServerInfo() }
        verifySuspend(exactly(1)) { api.getAnnouncements() }
        policy.completeExceptionally(IllegalStateException("offline"))
        assertThat(model.errors).isEqualTo(mapOf(Section.PRIVACY_POLICY to Failure.TEMPORARY))
        assertThat(model.loading.isEmpty()).isTrue()
        verifySuspend(exactly(1)) { api.getInstanceDocument(InstanceDocument.PRIVACY_POLICY) }
    }

    @Test
    fun failedCacheAndFailedReloadDoNotReplaySuccessfulWrite() = runTest {
        cached.completeExceptionally(IllegalStateException("cache unavailable"))
        store.init()
        assertThat(model.info).isEqualTo(fresh)
        val ack = CompletableDeferred<Unit>()
        everySuspend { api.dismissAnnouncement(row.id) } calls { ack.await() }
        everySuspend { api.getAnnouncements() } throws RemoteServerException(null, 429, null)
        store.accept(Intent.Read(row.id))
        store.accept(Intent.Read(row.id))
        store.accept(Intent.Refresh)
        assertThat(model.busyId).isEqualTo(row.id)
        ack.complete(Unit)
        assertThat(model.errors).isEqualTo(mapOf(Section.ANNOUNCEMENTS to Failure.RATE_LIMITED))
        assertThat(model.failedId).isEqualTo(null)
        assertThat(model.announcements).isEqualTo(listOf(row.copy(read = true)))
        store.accept(Intent.RetryWrite)
        store.accept(Intent.Read(row.id))
        everySuspend { api.getAnnouncements() } returns listOf(row.copy(read = true))
        store.accept(Intent.Retry(Section.ANNOUNCEMENTS))
        assertThat(model.announcements.single().read).isTrue()
        verifySuspend(exactly(1)) { api.dismissAnnouncement(row.id) }
    }

    @Test
    fun quickReactionCanBeRemovedBeforeCountersArriveWithoutInventingServerCounts() = runTest {
        val name = Announcement.quickReactions.first()
        everySuspend { api.addAnnouncementReaction(row.id, name) } returns Unit
        everySuspend { api.removeAnnouncementReaction(row.id, name) } returns Unit
        store.init()
        store.accept(Intent.React(row.id, name))
        store.accept(Intent.Refresh)
        assertThat(model.announcements.single()).isEqualTo(row.copy(confirmedAdditions = setOf(name)))
        store.accept(Intent.React(row.id, name))
        assertThat(model.announcements.single()).isEqualTo(row)
        verifySuspend(exactly(1)) { api.addAnnouncementReaction(row.id, name) }
        verifySuspend(exactly(1)) { api.removeAnnouncementReaction(row.id, name) }
    }

    @Test
    fun rejectedReactionRetriesSameOperationOnlyAfterCheckingServer() = runTest {
        store.init()
        val writes = mutableListOf<String>()
        everySuspend { api.addAnnouncementReaction(row.id, reaction.name) } calls {
            writes.add(row.id)
            if (writes.size == 1) throw RemoteServerException(null, 401, null)
        }
        store.accept(Intent.React(row.id, reaction.name))
        assertThat(model.announcements).isEqualTo(listOf(row))
        assertThat(model.failedId).isEqualTo(row.id)
        assertThat(model.errors).isEqualTo(mapOf(Section.ANNOUNCEMENTS to Failure.UNAUTHORIZED))
        everySuspend { api.getAnnouncements() } calls {
            if (writes.size == 1) listOf(row) else listOf(row.copy(reactions = listOf(reaction)))
        }
        store.accept(Intent.RetryWrite)
        assertThat(writes).isEqualTo(listOf(row.id))
        assertThat(model.failedId).isEqualTo(null)
        store.accept(Intent.React(row.id, reaction.name))
        assertThat(writes).isEqualTo(listOf(row.id, row.id))
        assertThat(model.announcements.single().reactions).isEqualTo(listOf(reaction))
        assertThat(model.failedId).isEqualTo(null)
        everySuspend { api.removeAnnouncementReaction(row.id, reaction.name) } throws IllegalStateException("lost response")
        store.accept(Intent.React(row.id, reaction.name))
        assertThat(model.failedId).isEqualTo(row.id)
        everySuspend { api.getAnnouncements() } returns listOf(row)
        store.accept(Intent.RetryWrite)
        assertThat(model.announcements).isEqualTo(listOf(row))
        verifySuspend(exactly(1)) { api.removeAnnouncementReaction(row.id, reaction.name) }
    }

    @Test
    fun sessionChangeDuringRetryCannotWriteAsAnotherAccount() = runTest {
        store.init()
        everySuspend { api.dismissAnnouncement(row.id) } throws IllegalStateException("offline")
        store.accept(Intent.Read(row.id))
        val retry = CompletableDeferred<List<Announcement>>()
        everySuspend { api.getAnnouncements() } calls { retry.await() }
        store.accept(Intent.RetryWrite)
        active = false
        retry.complete(listOf(row))
        assertThat(model.announcements.isEmpty()).isTrue()
        store.accept(Intent.Refresh)
        store.accept(Intent.Read(row.id))
        verifySuspend(exactly(1)) { api.dismissAnnouncement(row.id) }
        verifySuspend(exactly(2)) { api.getAnnouncements() }
    }

    @Test
    fun missingReadOnlyOrInactiveRowsRejectWrites() = runTest {
        val disabled = row.copy(id = "008", reactionsAllowed = false)
        everySuspend { api.getAnnouncements() } returns listOf(row, disabled)
        store.init()
        store.accept(Intent.React("absent", reaction.name))
        store.accept(Intent.React(disabled.id, reaction.name))
        store.accept(Intent.React(row.id, " "))
        store.accept(Intent.React(row.id, "unknown"))
        verifySuspend(exactly(0)) { api.addAnnouncementReaction(row.id, "unknown") }
        assertThat(model.errors.isEmpty()).isTrue()
        active = false
        store.accept(Intent.React(row.id, reaction.name))
        assertThat(model.announcements.isEmpty()).isTrue()
        verifySuspend(exactly(0)) { api.addAnnouncementReaction(row.id, reaction.name) }
        verifySuspend(exactly(0)) { api.addAnnouncementReaction(disabled.id, reaction.name) }
    }

    @Test
    fun lateAnnouncementResponseFromPreviousSessionIsIgnored() = runTest {
        val response = CompletableDeferred<List<Announcement>>()
        everySuspend { api.getAnnouncements() } calls { response.await() }
        store.init()
        active = false
        response.complete(listOf(row))
        assertThat(model.announcements.isEmpty()).isTrue()
        assertThat(model.documents.isEmpty()).isTrue()
    }
}
