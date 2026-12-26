@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.notifications.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.Items
import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.MarkerTimeline.NOTIFICATIONS
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.notifications.AlertFixtures.filtered
import com.sedsoftware.tackle.notifications.AlertFixtures.previous
import com.sedsoftware.tackle.notifications.AlertFixtures.recent
import com.sedsoftware.tackle.notifications.AlertFixtures.status
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.Instances.account
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class AlertsComponentTest : ComponentTest<AlertsComponent>() {
    private val api = mock<AlertsApi> {
        everySuspend { alerts(null, null, true) } returns AlertPage(listOf(recent, previous), null)
        everySuspend { unreadAlerts(true) } returns 2
    }
    private val statusApi = mock<StatusComponentGateways.Api> {
        everySuspend { getMarker(NOTIFICATIONS) } returns null
    }
    private var followRequests = 0
    private val model get() = component.model.value
    private val rows get() = component.items.value.items

    override fun createComponent() = AlertsComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        storeFactory = DefaultStoreFactory(),
        api = api,
        statusApi = statusApi,
        settings = mock<StatusComponentGateways.Settings> { every { ownUserId } returns "me" },
        tools = mock<StatusComponentGateways.Tools> { every { getCurrentLocale() } returns AppLocale("English", "en") },
        dispatchers = testDispatchers,
        output = componentOutput::add,
        openFollowRequests = { followRequests++ },
    )

    @BeforeTest
    fun before() {
        setUp()
    }

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun notificationsContextFiltersBoostsWithoutAffectingTheirNeighbours() = runTest {
        val hidden = recent.copy(key = "hidden", status = status.copy(id = "boost", reblog = filtered(FilterAction.HIDE)))
        val warned = recent.copy(key = "warned", status = status.copy(id = "boost2", reblog = filtered(FilterAction.WARN)))
        val blurred = recent.copy(key = "blurred", status = filtered(FilterAction.BLUR).copy(id = "media"))
        val normal = recent.copy(key = "normal", status = filtered(FilterAction.HIDE, FilterContext.HOME).copy(id = "normal"))
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(hidden, warned, blurred, normal), null)
        component.refresh()
        assertThat(rows).isEqualTo(listOf(warned, blurred, normal))
        component.onDetailsClick(hidden.key)
        verifySuspend(exactly(0)) { api.alert(any(), any()) }
        val warning = requireNotNull(component.items[warned].status)
        assertThat(warning.model.value.postVisible).isFalse()
        warning.onStatusClick()
        assertThat(componentOutput.isEmpty()).isTrue()
        warning.onFilterToggle(FilterAction.WARN)
        warning.onStatusClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ThreadRequested(status.id))
        val media = requireNotNull(component.items[blurred].status)
        assertThat(media.model.value.postVisible).isTrue()
        assertThat(media.model.value.mediaVisible).isFalse()
        media.onFilterToggle(FilterAction.BLUR)
        assertThat(media.model.value.mediaVisible).isTrue()
        requireNotNull(component.items[normal].status).onStatusClick()
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.SingleStatus.ThreadRequested("normal"))
    }

    @Test
    fun safetyRefreshClearsStaleDetailsEvenWhenOffline() = runTest {
        everySuspend { api.alert(recent.key, true) } returns recent
        everySuspend { api.alertAccounts(recent.key, null) } returns AccountPage(listOf(account), null)
        component.onDetailsClick(recent.key)
        assertThat(model.detailsKey).isEqualTo(recent.key)
        val error = IllegalStateException("offline")
        everySuspend { api.alerts(null, null, true) } throws error
        component.refreshAfterSafetyChange()
        assertThat(rows.isEmpty()).isTrue()
        assertThat(model.detailsKey).isNull()
        assertThat(model.participants.isEmpty()).isTrue()
        assertThat(model.failed).isTrue()
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Common.ErrorCaught(error))
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(previous), null)
        component.onRetry()
        assertThat(rows).isEqualTo(listOf(previous))
    }

    @Test
    fun groupParticipantsCanOpenProfilesAndOnlyFollowRequestsOpenTheSocialPath() = runTest {
        val second = account.copy(id = "other")
        val request = previous.copy(type = "follow_request")
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(recent, request), "feed")
        everySuspend { api.alert(recent.key, true) } returns recent
        everySuspend { api.alertAccounts(recent.key, null) } returns AccountPage(listOf(account), "people")
        everySuspend { api.alertAccounts(recent.key, "people") } returns AccountPage(listOf(account, second), null)
        component.refresh()
        assertThat(model.unread).isEqualTo(2)
        component.onDetailsClick(recent.key)
        assertThat(model.hasMoreAccounts).isTrue()
        component.onMoreAccounts()
        assertThat(model.hasMoreAccounts).isFalse()
        assertThat(model.hasMore).isTrue()
        assertThat(model.participants).isEqualTo(listOf(account, second))
        component.onAccountClick(second.id)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.AuthorRequested(second.id))
        component.onDetailsClick(recent.key)
        assertThat(model.detailsKey).isNull()
        component.onFollowRequestClick(recent.key)
        component.onFollowRequestClick(request.key)
        assertThat(followRequests).isEqualTo(1)
    }

    @Test
    fun replacedAlertInvalidatesItsViewerAndDisallowsOpeningFromTheOldRow() = runTest {
        val photo = MediaAttachment("i", MediaAttachmentType.IMAGE, "https://example.invalid/i", "", "", "Before", "", null)
        val post = status.copy(sensitive = false, spoilerText = "", mediaAttachments = listOf(photo))
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(recent.copy(status = post)), null)
        component.refresh()
        component.items.setActiveItems { mapOf(rows.single() to Items.ActiveLifecycleState.RESUMED) }
        val row = requireNotNull(component.items[rows.single()].status)
        row.onAttachmentClick(photo)
        val request = componentOutput.single() as ComponentOutput.SingleStatus.ViewImage
        var invalidated = false
        val stop = requireNotNull(request.source).observeRemoval { invalidated = true }
        assertThat(invalidated).isFalse()
        component.updateStatus(post.copy(mediaAttachments = emptyList()))
        assertThat(invalidated).isTrue()
        stop()
        row.onAttachmentClick(photo)
        assertThat(componentOutput.size).isEqualTo(1)
    }

    @Test
    fun detailsAndSubsequentEditsRetainWarningsOnBoostedContentUntilRevisionChanges() = runTest {
        val boost = status.copy(id = "boost", reblog = filtered(FilterAction.WARN))
        val row = recent.copy(status = boost)
        val detail = row.copy(count = 3, status = boost.copy(reblog = status))
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(row), null)
        everySuspend { api.alert(row.key, true) } returns detail
        everySuspend { api.alertAccounts(row.key, null) } returns AccountPage(listOf(account), null)
        component.refresh()
        component.onDetailsClick(row.key)
        assertThat(rows.single().count).isEqualTo(3)
        assertThat(requireNotNull(component.items[rows.single()].status).model.value.postVisible).isFalse()
        component.updateStatus(status.copy(bookmarked = true))
        assertThat(rows.single().status?.reblog?.bookmarked).isEqualTo(true)
        assertThat(requireNotNull(component.items[rows.single()].status).model.value.postVisible).isFalse()
        component.updateStatus(status.copy(content = "edited"))
        assertThat(requireNotNull(component.items[rows.single()].status).model.value.postVisible).isTrue()
        component.removeStatus(status.id)
        assertThat(rows.isEmpty()).isTrue()
        assertThat(model.detailsKey).isNull()
    }

    @Test
    fun explicitMarkReadUsesLatestNotificationThenDismissAndClearOperateOnGroups() = runTest {
        everySuspend { statusApi.saveMarker(NOTIFICATIONS, recent.notificationId) } returns Marker(recent.notificationId, 1)
        everySuspend { api.unreadAlerts(true) } returns 0
        everySuspend { api.dismissAlert(recent.key, true) } returns Unit
        everySuspend { api.clearAlerts() } returns Unit
        component.onMarkRead()
        assertThat(model.unread).isEqualTo(0)
        verifySuspend(exactly(1)) { statusApi.saveMarker(NOTIFICATIONS, recent.notificationId) }
        component.onDismiss(recent.key)
        assertThat(rows).isEqualTo(listOf(previous))
        component.onClear()
        assertThat(rows.isEmpty()).isTrue()
        verifySuspend(exactly(1)) { api.dismissAlert(recent.key, true) }
        verifySuspend(exactly(1)) { api.clearAlerts() }
    }

    @Test
    fun restoreAcknowledgementPreventsSavingTheFirstLayoutAndTypeFilterSuppressesWrites() = runTest {
        everySuspend { statusApi.getMarker(NOTIFICATIONS) } returns Marker(previous.notificationId, 1)
        everySuspend { api.alerts(recent.type, null, true) } returns AlertPage(listOf(recent), "older")
        everySuspend { api.alerts(recent.type, "older", true) } returns AlertPage(emptyList(), null)
        component.refresh()
        assertThat(model.restoreKey).isEqualTo(previous.key)
        assertThat(model.canMarkRead).isFalse()
        component.onPositionChanged(recent.key)
        component.onRestored()
        assertThat(model.canMarkRead).isTrue()
        assertThat(model.restoreKey).isNull()
        component.onTypeClick(recent.type)
        assertThat(model.type).isEqualTo(recent.type)
        component.onPositionChanged(recent.key)
        component.onLoadMore()
        assertThat(model.hasMore).isFalse()
        component.onTypeClick(null)
        assertThat(model.restoreKey).isEqualTo(previous.key)
        verifySuspend(exactly(0)) { statusApi.saveMarker(any(), any()) }
    }
}
