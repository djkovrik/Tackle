package com.sedsoftware.tackle.notifications.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.notifications.Instances
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.domain.RequestsManager
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.RequestsStore.State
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class RequestsStoreTest : StoreTest<Intent, State, Throwable>() {
    private val api = mock<NotificationsApi>()
    private val first = Instances.account
    private val second = first.copy(id = "other")
    private val pending = CompletableDeferred<Relationship>()
    private var delayedPage: CompletableDeferred<AccountPage>? = null
    private val manager = RequestsManager(object : NotificationsApi by api {
        override suspend fun getFollowRequests(maxId: String?): AccountPage =
            delayedPage?.await() ?: api.getFollowRequests(maxId)

        override suspend fun respondToFollowRequest(id: String, accept: Boolean): Relationship =
            if (id == first.id && accept) pending.await() else api.respondToFollowRequest(id, accept)
    })

    override fun createStore(): RequestsStore {
        val dispatchers = object : TackleDispatchers {
            override val main = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
            override val unconfined = Dispatchers.Unconfined
        }
        return RequestsStoreProvider(DefaultStoreFactory(), manager, dispatchers).create(autoInit = false)
    }

    @BeforeTest
    fun before() {
        setUp()
        everySuspend { api.getFollowRequests(null) } returns AccountPage(listOf(first), "cursor")
        store.init()
        store.accept(Intent.Load(false))
    }

    @AfterTest
    fun after() {
        tearDown()
    }

    @Test
    fun blockedRequestCannotBeRestoredByAnEarlierRefreshOrItsNextPage() = runTest {
        val old = CompletableDeferred<AccountPage>()
        delayedPage = old
        store.accept(Intent.Load(false))
        store.accept(Intent.AccountBlocked(first.id))
        old.complete(AccountPage(listOf(first), "cursor"))
        assertThat(store.state.actionable(first.id)).isEqualTo(false)
        delayedPage = null
        everySuspend { api.getFollowRequests("cursor") } returns AccountPage(listOf(first, second), null)
        store.accept(Intent.Load(false, append = true))
        assertThat(store.state.actionable(first.id)).isEqualTo(false)
        assertThat(store.state.actionable(second.id)).isEqualTo(true)
        // A fresh server-confirmed request after an unblock can be acted on again.
        store.accept(Intent.Load(false))
        assertThat(store.state.actionable(first.id)).isEqualTo(true)
    }

    @Test
    fun blockingTheApplicantSupersedesPendingDecisionWithoutPublishingFailure() = runTest {
        store.accept(Intent.Respond(first.id, true))
        store.accept(Intent.AccountBlocked(first.id))
        pending.complete(Relationship(first.id, followedBy = true))
        assertThat(store.state.busy).isEqualTo(false)
        assertThat(store.state.model.inactive).isEqualTo(setOf(first.id))
        assertThat(store.state.model.outcomes.isEmpty()).isEqualTo(true)
        assertThat(labels.isEmpty()).isEqualTo(true)
    }

    @Test
    fun blockingAnotherAccountLeavesPendingDecisionAlone() = runTest {
        store.accept(Intent.Respond(first.id, true))
        store.accept(Intent.AccountBlocked(second.id))
        assertThat(store.state.model.busyId).isEqualTo(first.id)
        pending.complete(Relationship(first.id, followedBy = true))
        assertThat(store.state.model.outcomes).isEqualTo(mapOf(first.id to true))
    }

    @Test
    fun failedAppendRetriesItsCursorAndStopsAtRepeatedLink() = runTest {
        val error = IllegalStateException("offline")
        everySuspend { api.getFollowRequests("cursor") } throws error
        store.accept(Intent.Load(false, append = true))
        assertThat(labels.single()).isEqualTo(error)
        assertThat(store.state.model.failed).isEqualTo(true)
        assertThat(store.state.model.items).isEqualTo(listOf(first))
        everySuspend { api.getFollowRequests("cursor") } returns AccountPage(listOf(first, second), "cursor")
        store.accept(Intent.Retry)
        assertThat(store.state.model.items).isEqualTo(listOf(first, second))
        assertThat(store.state.model.hasMore).isEqualTo(false)
        assertThat(store.state.model.failed).isEqualTo(false)
        store.accept(Intent.Load(false, append = true))
        verifySuspend(exactly(2)) { api.getFollowRequests("cursor") }
    }

    @Test
    fun responseSerializesActionsAndAllowsNewRequestFromSameAccount() = runTest {
        store.accept(Intent.Respond(first.id, true))
        store.accept(Intent.Respond(first.id, false))
        store.accept(Intent.Load(true))
        assertThat(store.state.model.busyId).isEqualTo(first.id)
        pending.complete(Relationship(first.id, followedBy = true))
        store.accept(Intent.Respond(first.id, false))
        verifySuspend(exactly(0)) { api.respondToFollowRequest(first.id, false) }
        assertThat(store.state.model.outcomes).isEqualTo(mapOf(first.id to true))
        store.accept(Intent.Load(false))
        assertThat(store.state.actionable(first.id)).isEqualTo(true)
    }

    @Test
    fun notificationsOnlyOfferActionsForVerifiedRequests() = runTest {
        val old = first.copy(id = "unknown")
        val active = first.copy(id = "active")
        val rows = listOf(first, second, old, active)
        everySuspend { api.getFollowRequestNotifications(null) } returns AccountPage(rows, "notification-cursor")
        everySuspend { api.getRelationships(rows.map { it.id }) } returns listOf(
            Relationship(second.id, requestedBy = false, followedBy = true),
            Relationship(first.id, requestedBy = false),
            Relationship(active.id, requestedBy = true),
        )
        store.accept(Intent.Load(true))
        assertThat(store.state.model.outcomes).isEqualTo(mapOf(second.id to true))
        assertThat(store.state.model.inactive).isEqualTo(setOf(first.id))
        assertThat(store.state.model.unverified).isEqualTo(setOf(old.id))
        assertThat(rows.filter { store.state.actionable(it.id) }).isEqualTo(listOf(active))
        everySuspend { api.getFollowRequestNotifications("notification-cursor") } returns AccountPage(emptyList(), null)
        store.accept(Intent.Load(true, append = true))
        assertThat(store.state.model.items).isEqualTo(rows)
        assertThat(store.state.model.hasMore).isEqualTo(false)
    }
}
