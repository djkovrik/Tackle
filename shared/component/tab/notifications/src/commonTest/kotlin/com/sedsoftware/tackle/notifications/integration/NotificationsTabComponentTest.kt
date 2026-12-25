package com.sedsoftware.tackle.notifications.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRequestPage
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.notifications.FollowAction
import com.sedsoftware.tackle.notifications.Instances
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class NotificationsTabComponentTest : ComponentTest<NotificationsTabComponent>() {
    private val back = BackDispatcher()
    private val api = mock<NotificationsApi>()
    private val account = Instances.account
    private val empty = AccountPage(emptyList(), null)

    private val alerts = mock<AlertsApi>()
    private val statuses = mock<StatusComponentGateways.Api>()

    override fun createComponent(): NotificationsTabComponent = NotificationsTabComponentDefault(
        DefaultComponentContext(lifecycle, backHandler = back), DefaultStoreFactory(), api, testDispatchers,
        alerts, statuses, mock(), mock(), { "session" }, componentOutput::add,
    )

    @BeforeTest
    fun before() {
        everySuspend { api.getFollowRequests(null) } returns empty
        everySuspend { alerts.alerts(null, null, true) } returns AlertPage(emptyList(), null)
        everySuspend { alerts.unreadAlerts(true) } returns 0
        everySuspend { statuses.getMarker(MarkerTimeline.NOTIFICATIONS) } returns null
        setUp()
        component.onSectionClick(NotificationsTabComponent.Section.FOLLOW)
    }

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun followNotificationOpensIncomingRequestsWithoutUsingNotificationModeration() {
        val follow = Instances.account
        val row = Alert("opaque", "76", "follow_request", listOf(follow))
        everySuspend { alerts.alerts(null, null, true) } returns AlertPage(listOf(row), null)
        everySuspend { api.getFollowRequests(null) } returns AccountPage(listOf(follow), null)
        component.onSectionClick(NotificationsTabComponent.Section.ALERTS)
        component.alerts.refresh()
        component.alerts.onFollowRequestClick(row.key)
        assertThat(component.section.value).isEqualTo(NotificationsTabComponent.Section.FOLLOW)
        assertThat(component.model.value.items).isEqualTo(listOf(follow))
        verifySuspend(exactly(0)) { alerts.alertRequests(null) }
    }

    @Test
    fun leavingNotificationRequestsInvalidatesConfirmationAndHiddenRowCallbacks() {
        val row = AlertRequest("request-09", account, 8)
        everySuspend { alerts.alertRequests(null) } returns AlertRequestPage(listOf(row), null)
        component.onSectionClick(NotificationsTabComponent.Section.REQUESTS)
        val queue = component.alertRequests
        queue.onDecision(row.id, false)
        val stale = checkNotNull(queue.model.value.confirmation)
        component.onSectionClick(NotificationsTabComponent.Section.ALERTS)
        queue.onDecision(row.id, true)
        queue.onAccountClick(account.id)
        component.onSectionClick(NotificationsTabComponent.Section.REQUESTS)
        queue.onConfirm(stale)
        assertThat(queue.model.value.confirmation).isEqualTo(null)
        assertThat(queue.model.value.items).isEqualTo(listOf(row))
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
        verifySuspend(exactly(1)) { alerts.alertRequests(null) }
        verifySuspend(exactly(0)) { alerts.respondToAlertRequest(row.id, true) }
        verifySuspend(exactly(0)) { alerts.respondToAlertRequest(row.id, false) }
    }

    @Test
    fun backDuringBatchCheckPreventsWritingFromTheHiddenQueue() {
        val rows = listOf(AlertRequest("01", account, 1), AlertRequest("02", account.copy(id = "other"), 2))
        val page = AlertRequestPage(rows, null)
        everySuspend { alerts.alertRequests(null) } returns page
        component.onSectionClick(NotificationsTabComponent.Section.REQUESTS)
        val queue = component.alertRequests
        rows.forEach { queue.onToggle(it.id) }
        queue.onBatchDecision(false)
        val prompt = checkNotNull(queue.model.value.confirmation)
        val pending = CompletableDeferred<AlertRequestPage>()
        everySuspend { alerts.alertRequests(null) } calls { pending.await() }
        queue.onConfirm(prompt)
        assertThat(queue.model.value.loading).isEqualTo(true)
        assertThat(back.back()).isEqualTo(true)
        assertThat(component.section.value).isEqualTo(NotificationsTabComponent.Section.ALERTS)
        pending.complete(page)
        assertThat(queue.model.value.loading).isEqualTo(false)
        assertThat(queue.model.value.items).isEqualTo(rows)
        assertThat(queue.model.value.decisionCount).isEqualTo(0)
        verifySuspend(exactly(0)) { alerts.respondToAlertRequests(prompt.ids, false) }
    }

    @Test
    fun hiddenQueueStillDiscardsPendingDetailsAfterSafetyChange() {
        val row = AlertRequest("request-10", account, 3)
        val pending = CompletableDeferred<AlertRequest>()
        everySuspend { alerts.alertRequests(null) } returns AlertRequestPage(listOf(row), null)
        everySuspend { alerts.alertRequest(row.id) } calls { pending.await() }
        component.onSectionClick(NotificationsTabComponent.Section.REQUESTS)
        val queue = component.alertRequests
        queue.onDetailsClick(row.id)
        component.onSectionClick(NotificationsTabComponent.Section.ALERTS)
        queue.onDetailsDismiss()
        pending.complete(row)
        component.onSectionClick(NotificationsTabComponent.Section.REQUESTS)
        assertThat(queue.model.value.detail).isEqualTo(null)
        assertThat(queue.model.value.loading).isEqualTo(false)
    }

    @Test
    fun rejectionFromNotificationSurvivesReturningToRequests() {
        val id = account.id
        everySuspend { api.getFollowRequestNotifications(null) } returns AccountPage(listOf(account), null)
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(Relationship(id, requestedBy = true))
        component.onSourceClick(true)
        component.onAccountClick(id)
        lifecycle.pause()
        lifecycle.resume()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.AuthorRequested(id))

        val failure = IllegalStateException("offline")
        everySuspend { api.respondToFollowRequest(id, false) } throws failure
        reject(id)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Common.ErrorCaught(failure))
        assertThat(component.model.value.outcomes.isEmpty()).isEqualTo(true)
        component.onRetry()
        assertThat(component.model.value.failedId).isEqualTo(id)
        everySuspend { api.respondToFollowRequest(id, false) } returns Relationship(id, requestedBy = false)
        reject(id)
        assertThat(component.model.value.outcomes).isEqualTo(mapOf(id to false))
        component.onSourceClick(false)
        lifecycle.pause()
        lifecycle.resume()
        verifySuspend(exactly(2)) { api.getFollowRequests(null) }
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

    @Test
    fun blockedApplicantIsInactiveOnReturnWithoutLosingPagesOrOtherDecisions() {
        val later = account.copy(id = "later")
        everySuspend { api.getFollowRequests(null) } returns AccountPage(listOf(account), "next")
        everySuspend { api.getFollowRequests("next") } returns AccountPage(listOf(later), "more")
        everySuspend { api.respondToFollowRequest(account.id, false) } returns Relationship(account.id, requestedBy = false)
        component.onRefresh()
        component.onLoadMore()
        reject(account.id)
        component.onAccountClick(later.id)
        lifecycle.pause()
        component.onAccountBlocked(later.id)
        lifecycle.resume()
        assertThat(component.model.value.items).isEqualTo(listOf(account, later))
        assertThat(component.model.value.outcomes).isEqualTo(mapOf(account.id to false))
        assertThat(component.model.value.inactive).isEqualTo(setOf(later.id))
        assertThat(component.model.value.hasMore).isEqualTo(true)
        component.onDecision(later.id, true)
        verifySuspend(exactly(0)) { api.respondToFollowRequest(later.id, true) }
        everySuspend { api.getFollowRequests("more") } returns empty
        component.onLoadMore()
        verifySuspend(exactly(1)) { api.getFollowRequests("more") }
    }

    @Test
    fun returningFromProfileKeepsLaterPagesAndExpiredRequestCannotBeResubmitted() {
        val later = account.copy(id = "later")
        everySuspend { api.getFollowRequests(null) } returns AccountPage(listOf(account), "next")
        everySuspend { api.getFollowRequests("next") } returns AccountPage(listOf(later), null)
        component.onRefresh()
        component.onLoadMore()
        component.onAccountClick(later.id)
        lifecycle.pause()
        lifecycle.resume()
        assertThat(component.model.value.items).isEqualTo(listOf(account, later))
        everySuspend { api.respondToFollowRequest(later.id, true) } throws TackleException.RemoteServerException(null, 404, null)
        repeat(2) { component.onDecision(later.id, true) }
        verifySuspend(exactly(1)) { api.respondToFollowRequest(later.id, true) }
        assertThat(component.model.value.uncertainId).isEqualTo(later.id)
        everySuspend { api.getRelationships(listOf(later.id)) } returns listOf(Relationship(later.id, requestedBy = false))
        component.onRetry()
        assertThat(component.model.value.inactive).isEqualTo(setOf(later.id))
    }

    @Test
    fun legacyNotificationShowsDecisionAfterServerRemovesIt() {
        val id = account.id
        val page = AccountPage(listOf(account), null)
        everySuspend { api.getFollowRequestNotifications(null) } returns page
        everySuspend { api.getRelationships(listOf(id)) } returns listOf(Relationship(id))
        component.onSourceClick(true)
        assertThat(component.model.value.unverified).isEqualTo(setOf(id))
        everySuspend { api.getFollowRequests(null) } returns page
        component.onSourceClick(false)
        everySuspend { api.respondToFollowRequest(id, true) } returns Relationship(id, followedBy = true)
        component.onDecision(id, true)
        everySuspend { api.getFollowRequestNotifications(null) } returns empty
        component.onSourceClick(true)
        assertThat(component.model.value.items).isEqualTo(listOf(account))
        assertThat(component.model.value.outcomes).isEqualTo(mapOf(id to true))
    }

    @Test
    fun leavingAndReopeningInvalidatesEveryCapturedFollowAction() {
        everySuspend { api.getFollowRequests(null) } returns AccountPage(listOf(account), null)
        component.onRefresh()
        val first = component.model.value.revision
        component.onDecision(account.id, false)
        val prompt = component.model.value
        component.onSectionClick(NotificationsTabComponent.Section.ALERTS)
        component.onDecision(account.id, true)
        component.onSectionClick(NotificationsTabComponent.Section.FOLLOW)
        component.onFollow(first, FollowAction.Profile(account.id))
        component.onFollow(first, FollowAction.Decide(account.id, true))
        component.onFollow(first, FollowAction.Source(true))
        component.onFollow(prompt.revision, FollowAction.Confirm(checkNotNull(prompt.confirmation)))
        assertThat(component.model.value.confirmation).isEqualTo(null)
        assertThat(component.model.value.notifications).isEqualTo(false)
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
        verifySuspend(exactly(0)) { api.respondToFollowRequest(account.id, true) }
        verifySuspend(exactly(0)) { api.respondToFollowRequest(account.id, false) }
    }

    private fun reject(id: String) {
        component.onDecision(id, false)
        val prompt = component.model.value
        component.onFollow(prompt.revision, FollowAction.Confirm(checkNotNull(prompt.confirmation)))
    }
}
