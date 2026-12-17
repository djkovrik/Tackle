package com.sedsoftware.tackle.notifications.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.notifications.Instances
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class NotificationsTabComponentTest : ComponentTest<NotificationsTabComponent>() {
    private val api = mock<NotificationsApi>()
    private val account = Instances.account
    private val empty = AccountPage(emptyList(), null)

    override fun createComponent(): NotificationsTabComponent = NotificationsTabComponentDefault(
        DefaultComponentContext(lifecycle), DefaultStoreFactory(), api, testDispatchers, componentOutput::add,
    )

    @BeforeTest
    fun before() {
        everySuspend { api.getFollowRequests(null) } returns empty
        setUp()
    }

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun rejectionFromNotificationSurvivesReturningToRequests() {
        val id = account.id
        everySuspend { api.getFollowRequestNotifications(null) } returns AccountPage(listOf(account), null)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(Relationship(id, requestedBy = true))
        component.onSourceClick(true)
        component.onAccountClick(id)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.AuthorRequested(id))

        val failure = IllegalStateException("offline")
        everySuspend { api.respondToFollowRequest(id, false) } throws failure
        component.onDecision(id, false)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Common.ErrorCaught(failure))
        assertThat(component.model.value.outcomes.isEmpty()).isEqualTo(true)
        everySuspend { api.respondToFollowRequest(id, false) } returns Relationship(id)
        component.onDecision(id, false)
        assertThat(component.model.value.outcomes).isEqualTo(mapOf(id to false))
        component.onSourceClick(false)
        lifecycle.pause()
        lifecycle.resume()
        verifySuspend(exactly(3)) { api.getFollowRequests(null) }
        assertThat(component.model.value.items).isEqualTo(listOf(account))
        assertThat(component.model.value.outcomes).isEqualTo(mapOf(id to false))
    }

    @Test
    fun retryAfterFailedRefreshDoesNotRepeatTheDecision() {
        val error = IllegalStateException("offline")
        everySuspend { api.getFollowRequests(null) } returns AccountPage(listOf(account), null)
        component.onRefresh()
        everySuspend { api.respondToFollowRequest(account.id, true) } returns Relationship(account.id, followedBy = true)
        component.onDecision(account.id, true)
        everySuspend { api.getFollowRequests(null) } throws error
        component.onRefresh()
        assertThat(component.model.value.failed).isEqualTo(true)
        everySuspend { api.getFollowRequests(null) } returns empty
        component.onRetry()
        component.onLoadMore()
        verifySuspend(exactly(1)) { api.respondToFollowRequest(account.id, true) }
        assertThat(component.model.value.outcomes).isEqualTo(mapOf(account.id to true))
    }
}
