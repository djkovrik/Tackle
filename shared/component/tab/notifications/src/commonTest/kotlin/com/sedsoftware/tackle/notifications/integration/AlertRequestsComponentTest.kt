package com.sedsoftware.tackle.notifications.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRequestPage
import com.sedsoftware.tackle.domain.model.AlertRule.ACCEPT
import com.sedsoftware.tackle.domain.model.AlertRule.DROP
import com.sedsoftware.tackle.domain.model.AlertRule.FILTER
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.notifications.AlertFixtures
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.Instances
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.notifications.PolicyField
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class AlertRequestsComponentTest : ComponentTest<AlertRequestsComponent>() {
    private val api = mock<AlertsApi>()
    private val first = AlertRequest("01", Instances.account, 2)
    private val second = first.copy(id = "02", account = Instances.account.copy(id = "later"))
    private val failure = IllegalStateException("offline")
    private val policy = AlertPolicy(ACCEPT, FILTER, DROP, FILTER, ACCEPT)
    private var refreshes = 0
    private val model get() = component.model.value

    override fun createComponent(): AlertRequestsComponent = AlertRequestsComponentDefault(
        DefaultComponentContext(lifecycle), DefaultStoreFactory(), api, testDispatchers,
        session = { "account" }, refreshFeed = { refreshes++ }, output = componentOutput::add,
    )

    @BeforeTest
    fun before() {
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(first), "007")
        setUp()
    }

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun requestPaginationRetriesCursorAndHandlesOverlappingRows() = runTest {
        component.onOpen()
        component.onToggle(first.id)
        everySuspend { api.alertRequests("007") } throws failure
        component.onLoadMore()
        assertThat(model.items).isEqualTo(listOf(first))
        assertThat(model.failed).isTrue()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(failure))
        everySuspend { api.alertRequests("007") } returns AlertRequestPage(listOf(first, second), "007")
        component.onRetry()
        component.onOpen()
        component.onLoadMore()
        assertThat(model.items).isEqualTo(listOf(first, second))
        assertThat(model.selected).isEqualTo(setOf(first.id))
        assertThat(model.hasMore).isFalse()
        verifySuspend(exactly(2)) { api.alertRequests("007") }
    }

    @Test
    fun detailsRouteUsesRequestIdAndAccountRouteUsesAccountIdWithoutExposingHiddenPreview() = runTest {
        val hidden = AlertFixtures.status.copy(reblog = AlertFixtures.filtered(FilterAction.HIDE))
        val detail = first.copy(count = 4, lastStatus = hidden)
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(first.copy(lastStatus = hidden)), null)
        component.onRefresh()
        assertThat(model.items).isEqualTo(listOf(first))
        everySuspend { api.alertRequest(first.id) } throws failure
        component.onDetailsClick(first.id)
        assertThat(model.detail).isNull()
        assertThat(model.loading).isFalse()
        everySuspend { api.alertRequest(first.id) } returns detail
        component.onDetailsClick(first.id)
        assertThat(model.detail).isEqualTo(detail.copy(lastStatus = null))
        component.onDetailsDismiss()
        assertThat(model.detail).isNull()
        component.onAccountClick(first.id)
        component.onAccountClick(first.account.id)
        assertThat(componentOutput).isEqualTo(
            listOf(ComponentOutput.Common.ErrorCaught(failure), ComponentOutput.SingleStatus.AuthorRequested(first.account.id))
        )
    }

    @Test
    fun missingFiltersInDetailsNeverRestoreSuppressedListPreviews() = runTest {
        val hidden = first.copy(lastStatus = AlertFixtures.filtered(FilterAction.HIDE))
        val warned = second.copy(lastStatus = AlertFixtures.filtered(FilterAction.WARN))
        val normal = first.copy(id = "03", lastStatus = AlertFixtures.status.copy(id = "clean"))
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(hidden, warned, normal), "007")
        everySuspend { api.alertRequests("007") } returns AlertRequestPage(listOf(first.copy(lastStatus = AlertFixtures.status)), null)
        component.onOpen()
        component.onLoadMore()
        assertThat(model.items).isEqualTo(listOf(first, second, normal))
        for (request in listOf(first, second)) {
            everySuspend { api.alertRequest(request.id) } returns request.copy(lastStatus = AlertFixtures.status)
            component.onDetailsClick(request.id)
            assertThat(model.detail).isEqualTo(request)
            component.onDetailsDismiss()
        }
        everySuspend { api.alertRequest(normal.id) } returns normal
        component.onDetailsClick(normal.id)
        assertThat(model.detail).isEqualTo(normal)
    }

    @Test
    fun filteredDetailsAlsoRedactTheListAndSubsequentResponses() = runTest {
        val plain = first.copy(lastStatus = AlertFixtures.status)
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(plain), null)
        everySuspend { api.alertRequest(first.id) } returns first.copy(lastStatus = AlertFixtures.filtered(FilterAction.WARN))
        component.onOpen()
        component.onDetailsClick(first.id)
        assertThat(model.items).isEqualTo(listOf(first))
        component.onDetailsDismiss()
        everySuspend { api.alertRequest(first.id) } returns plain
        component.onDetailsClick(first.id)
        assertThat(model.detail).isEqualTo(first)
        component.onRefresh()
        component.onDetailsClick(first.id)
        assertThat(model.detail).isEqualTo(plain)
    }

    @Test
    fun singleAndBatchRejectionsRefreshImmediatelyAndAreNotResubmitted() = runTest {
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(first, second), null)
        everySuspend { api.respondToAlertRequest(first.id, false) } throws failure
        component.onRefresh()
        component.onDecision(first.id, false)
        val cancelled = checkNotNull(model.confirmation)
        component.onCancel(cancelled)
        component.onConfirm(cancelled)
        verifySuspend(exactly(0)) { api.respondToAlertRequest(first.id, false) }
        component.onDecision(first.id, false)
        component.onConfirm(checkNotNull(model.confirmation))
        assertThat(model.reconcile).isTrue()
        component.onDecision(first.id, false)
        assertThat(model.confirmation).isNull()
        component.onRetry()
        assertThat(model.reconcile).isFalse()
        assertThat(model.items).isEqualTo(listOf(first, second))
        assertThat(refreshes).isEqualTo(0)
        everySuspend { api.respondToAlertRequest(first.id, false) } returns Unit
        component.onDecision(first.id, false)
        component.onConfirm(checkNotNull(model.confirmation))
        component.onDecision(first.id, false)
        assertThat(model.accepted).isEqualTo(false)
        assertThat(refreshes).isEqualTo(1)
        val post = CompletableDeferred<Unit>()
        everySuspend { api.respondToAlertRequests(listOf(second.id), false) } calls { post.await() }
        component.onToggle(second.id)
        component.onToggle(second.id)
        assertThat(model.selected.isEmpty()).isTrue()
        component.onToggle(second.id)
        component.onBatchDecision(false)
        val prompt = checkNotNull(model.confirmation)
        component.onConfirm(prompt)
        component.onConfirm(prompt)
        component.onSelectMode(false)
        component.onRefresh()
        component.onBatchDecision(false)
        assertThat(model.loading).isTrue()
        post.complete(Unit)
        assertThat(model.items.isEmpty()).isTrue()
        assertThat(refreshes).isEqualTo(2)
        verifySuspend(exactly(2)) { api.respondToAlertRequest(first.id, false) }
        verifySuspend(exactly(1)) { api.respondToAlertRequests(listOf(second.id), false) }
        verifySuspend(exactly(0)) { api.alertRequestsMerged() }
    }

    @Test
    fun refreshKeepsLaterSelectionsAndDropsDisappearedIdsOnlyAfterAllPagesArrive() = runTest {
        val later = second.copy(id = "opaque/000", account = second.account.copy(id = "later-account"))
        everySuspend { api.alertRequests("007") } returns AlertRequestPage(listOf(second, later), null)
        component.onOpen()
        component.onLoadMore()
        component.onSelectMode(true)
        listOf(later, first, second).forEach { component.onToggle(it.id) }
        everySuspend { api.alertRequests(null) } returns AlertRequestPage(listOf(second), "new-cursor")
        everySuspend { api.alertRequests("new-cursor") } throws failure
        component.onRefresh()
        assertThat(model.items).isEqualTo(listOf(first, second, later))
        assertThat(model.selected.toList()).isEqualTo(listOf(later.id, first.id, second.id))
        everySuspend { api.alertRequests("new-cursor") } returns AlertRequestPage(listOf(later), null)
        component.onRetry()
        assertThat(model.selected.toList()).isEqualTo(listOf(later.id, second.id))
        component.onBatchDecision(false)
        val prompt = checkNotNull(model.confirmation)
        component.onAccountBlocked(later.account.id)
        component.onConfirm(prompt)
        assertThat(model.confirmation).isNull()
        assertThat(model.selected).isEqualTo(setOf(second.id))
        component.onSelectMode(false)
        assertThat(model.selected.isEmpty()).isTrue()
        verifySuspend(exactly(0)) { api.respondToAlertRequests(prompt.ids, false) }
    }

    @Test
    fun blockingASelectedAccountDuringConfirmationPreventsTheBatchWrite() = runTest {
        val page = AlertRequestPage(listOf(first, second), null)
        everySuspend { api.alertRequests(null) } returns page
        component.onOpen()
        component.onToggle(first.id)
        component.onToggle(second.id)
        component.onBatchDecision(false)
        val prompt = checkNotNull(model.confirmation)
        val pending = CompletableDeferred<AlertRequestPage>()
        everySuspend { api.alertRequests(null) } calls { pending.await() }
        component.onConfirm(prompt)
        component.onAccountBlocked(first.account.id)
        pending.complete(page)
        assertThat(model.items).isEqualTo(listOf(second))
        assertThat(model.selected).isEqualTo(setOf(second.id))
        assertThat(model.confirmation).isNull()
        assertThat(model.loading).isFalse()
        assertThat(model.decisionCount).isEqualTo(0)
        assertThat(refreshes).isEqualTo(0)
        verifySuspend(exactly(0)) { api.respondToAlertRequests(prompt.ids, false) }
    }

    @Test
    fun blockedRequesterIsClearedEvenIfDetailsArriveLate() = runTest {
        val pending = CompletableDeferred<AlertRequest>()
        everySuspend { api.alertRequest(first.id) } calls { pending.await() }
        component.onRefresh()
        component.onToggle(first.id)
        component.onDetailsClick(first.id)
        component.onAccountBlocked(first.account.id)
        pending.complete(first)
        assertThat(model.items.isEmpty()).isTrue()
        assertThat(model.detail).isNull()
        assertThat(model.selected.isEmpty()).isTrue()
        component.onDecision(first.id, true)
        verifySuspend(exactly(0)) { api.respondToAlertRequest(first.id, true) }
    }

    @Test
    fun dismissAfterSafetyChangePreventsLatePreviewFromReappearing() = runTest {
        val pending = CompletableDeferred<AlertRequest>()
        everySuspend { api.alertRequest(first.id) } calls { pending.await() }
        component.onOpen()
        component.onDetailsClick(first.id)
        component.onDetailsDismiss()
        pending.complete(first.copy(lastStatus = AlertFixtures.status))
        assertThat(model.detail).isNull()
        assertThat(model.loading).isFalse()
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    private fun policyAction(action: PolicyAction) = component.onPolicy(model.policyVersion, action)

    @Test
    fun pickerCancelPreservesOuterDraftAndReopenedFieldRejectsOldChoice() = runTest {
        everySuspend { api.alertPolicy() } returns policy
        component.onPolicyOpen()
        policyAction(PolicyAction.Open(PolicyField.NOT_FOLLOWERS))
        policyAction(PolicyAction.Choose(DROP))
        val outer = policy.copy(notFollowers = DROP)
        policyAction(PolicyAction.Open(PolicyField.NEW_ACCOUNTS))
        val old = model.policyVersion
        policyAction(PolicyAction.Cancel)
        policyAction(PolicyAction.Open(PolicyField.NEW_ACCOUNTS))
        component.onPolicy(old, PolicyAction.Choose(ACCEPT))
        assertThat(model.policyPicker).isEqualTo(PolicyField.NEW_ACCOUNTS)
        policyAction(PolicyAction.Back)
        assertThat(model.policyDraft).isEqualTo(outer)
        policyAction(PolicyAction.Open(PolicyField.NOT_FOLLOWERS))
        policyAction(PolicyAction.Choose(FILTER))
        assertThat(model.policyDraft).isNull()
        policyAction(PolicyAction.Save)
        verifySuspend(exactly(0)) { api.updateAlertPolicy(policy) }
    }

    @Test
    fun policyFailureRetainsLastConfirmedRulesAndSuccessUsesServerResponse() = runTest {
        val change = policy.copy(newAccounts = ACCEPT)
        val confirmed = change.copy(limitedAccounts = FILTER)
        everySuspend { api.alertPolicy() } returns policy
        component.onPolicyOpen()
        component.onPolicyOpen()
        verifySuspend(exactly(1)) { api.alertPolicy() }
        everySuspend { api.updateAlertPolicy(change) } throws failure
        policyAction(PolicyAction.Open(PolicyField.NEW_ACCOUNTS))
        policyAction(PolicyAction.Choose(ACCEPT))
        val original = model.policyVersion
        policyAction(PolicyAction.Save)
        assertThat(model.policyDraft).isEqualTo(change)
        assertThat(model.policyReconcile).isTrue()
        assertThat(model.policy).isEqualTo(policy)
        assertThat(model.policyFailed).isTrue()
        assertThat(componentOutput.isEmpty()).isTrue()
        everySuspend { api.updateAlertPolicy(change) } returns confirmed
        policyAction(PolicyAction.Save)
        verifySuspend(exactly(1)) { api.updateAlertPolicy(change) }
        policyAction(PolicyAction.Check)
        component.onPolicy(original, PolicyAction.Save)
        verifySuspend(exactly(0)) { api.updateAlertPolicy(change) }
        policyAction(PolicyAction.Save)
        verifySuspend(exactly(1)) { api.updateAlertPolicy(change) }
        assertThat(model.policyDraft).isNull()
        assertThat(model.policy).isEqualTo(confirmed)
        assertThat(model.policyFailed).isFalse()
    }

    @Test
    fun legacyServerDoesNotMaskAuthenticationAndRateLimitFailures() = runTest {
        everySuspend { api.alertPolicy() } throws RemoteServerException(null, 404, null)
        everySuspend { api.alertRequests(null) } throws RemoteServerException(null, 405, null)
        policyAction(PolicyAction.Refresh)
        component.onRefresh()
        assertThat(model.policyUnsupported).isTrue()
        assertThat(model.unsupported).isTrue()
        assertThat(componentOutput.isEmpty()).isTrue()
        everySuspend { api.alertPolicy() } throws RemoteServerException(null, 401, null)
        everySuspend { api.alertRequests(null) } throws RemoteServerException(null, 429, null)
        policyAction(PolicyAction.Refresh)
        component.onRefresh()
        assertThat(model.policyFailed).isTrue()
        assertThat(model.failed).isTrue()
        assertThat(componentOutput.size).isEqualTo(2)
    }
}
