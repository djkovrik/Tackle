package com.sedsoftware.tackle.notifications.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AlertsApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline.HOME
import com.sedsoftware.tackle.domain.model.MarkerTimeline.NOTIFICATIONS
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.notifications.AlertFixtures.filtered
import com.sedsoftware.tackle.notifications.AlertFixtures.previous
import com.sedsoftware.tackle.notifications.AlertFixtures.recent
import com.sedsoftware.tackle.notifications.AlertFixtures.status
import com.sedsoftware.tackle.notifications.domain.AlertsManager
import com.sedsoftware.tackle.notifications.store.AlertsStore.Intent
import com.sedsoftware.tackle.notifications.store.AlertsStore.Label
import com.sedsoftware.tackle.notifications.store.AlertsStore.State
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class AlertsStoreTest : StoreTest<Intent, State, Label>() {
    private val failure = IllegalStateException("offline")
    private val conflict = TackleException.RemoteServerException(null, 409, "Conflict")
    private val page = AlertPage(listOf(recent, previous), null)
    private val api = mock<AlertsApi> {
        everySuspend { alerts(null, null, true) } returns page
        everySuspend { unreadAlerts(true) } returns 1
    }
    private val markers = mock<StatusComponentGateways.Api> {
        everySuspend { getMarker(NOTIFICATIONS) } returns null
    }

    override fun createStore(): AlertsStore =
        AlertsStoreProvider(DefaultStoreFactory(), AlertsManager(api, markers), Dispatchers.Unconfined, Dispatchers.Unconfined)
            .create(autoInit = false)

    @BeforeTest
    fun before() {
        setUp()
    }

    @AfterTest
    fun after() {
        tearDown()
    }

    @Test
    fun restoreSkipsHiddenAnchorAndSavesOnlyTheNewerNotificationIdAfterScroll() = runTest {
        val hidden = recent.copy(key = "hidden", notificationId = "100", status = filtered(FilterAction.HIDE))
        everySuspend { markers.getMarker(NOTIFICATIONS) } returns Marker(hidden.notificationId, 1)
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(recent, hidden), "007")
        everySuspend { api.alerts(null, "007", true) } returns AlertPage(listOf(previous), "008")
        store.init()
        assertThat(store.state.restoreKey).isEqualTo(previous.key)
        assertThat(store.state.items).isEqualTo(listOf(recent, previous))
        assertThat(store.state.nextMaxId).isEqualTo("008")
        store.accept(Intent.PositionChanged(recent.key))
        store.accept(Intent.Restored)
        store.accept(Intent.PositionChanged(hidden.key))
        store.accept(Intent.PositionChanged(previous.key))
        verifySuspend(exactly(0)) { markers.saveMarker(any(), any()) }
        everySuspend { markers.saveMarker(NOTIFICATIONS, recent.notificationId) } returns Marker(recent.notificationId, 2)
        everySuspend { api.unreadAlerts(true) } returns 0
        store.accept(Intent.PositionChanged(recent.key))
        store.accept(Intent.PositionChanged(previous.key))
        store.accept(Intent.PositionChanged(recent.key))
        verifySuspend(exactly(1)) { markers.saveMarker(NOTIFICATIONS, recent.notificationId) }
        verifySuspend(exactly(0)) { markers.getMarker(HOME) }
        verifySuspend(exactly(0)) { markers.saveMarker(HOME, any()) }
        assertThat(store.state.unread).isEqualTo(0)
    }

    @Test
    fun restoreIgnoresOlderOccurrencesOfAlreadyRenderedGroups() = runTest {
        val first = recent.copy(key = "A", notificationId = "110")
        val second = recent.copy(key = "B", notificationId = "105")
        val duplicate = first.copy(notificationId = "100")
        val target = previous.copy(key = "C", notificationId = "99")
        everySuspend { markers.getMarker(NOTIFICATIONS) } returns Marker("100", 1)
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(first, second), "007")
        everySuspend { api.alerts(null, "007", true) } returns AlertPage(listOf(duplicate, target), "008")
        store.init()
        assertThat(store.state.items).isEqualTo(listOf(first, second, target))
        assertThat(store.state.restoreKey).isEqualTo(target.key)
        assertThat(store.state.nextMaxId).isEqualTo("008")

        everySuspend { api.alerts(null, "007", true) } returns AlertPage(listOf(duplicate), "008")
        everySuspend { api.alerts(null, "008", true) } returns AlertPage(listOf(target), null)
        store.accept(Intent.Refresh())
        assertThat(store.state.items).isEqualTo(listOf(first, second, target))
        assertThat(store.state.restoreKey).isEqualTo(target.key)
        assertThat(store.state.nextMaxId).isNull()
        verifySuspend(exactly(0)) { markers.saveMarker(any(), any()) }
    }

    @Test
    fun missingAnchorStopsAtRepeatedLinkWithoutWritingTheFallbackPosition() = runTest {
        everySuspend { markers.getMarker(NOTIFICATIONS) } returns Marker("20", 1)
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(recent), "007")
        everySuspend { api.alerts(null, "007", true) } returns AlertPage(listOf(recent, previous), "007")
        store.init()
        assertThat(store.state.restoreKey).isEqualTo(previous.key)
        assertThat(store.state.items).isEqualTo(page.items)
        store.accept(Intent.Restored)
        verifySuspend(exactly(1)) { api.alerts(null, "007", true) }
        verifySuspend(exactly(0)) { markers.saveMarker(any(), any()) }
    }

    @Test
    fun concurrentReaderAlreadyAheadWinsConflict() = runTest {
        var remote = Marker(previous.notificationId, 1)
        everySuspend { markers.getMarker(NOTIFICATIONS) } calls { remote }
        everySuspend { markers.saveMarker(NOTIFICATIONS, recent.notificationId) } calls {
            remote = Marker("18446744073709551617", 2)
            throw conflict
        }
        store.init()
        store.accept(Intent.Restored)
        store.accept(Intent.PositionChanged(recent.key))
        store.accept(Intent.PositionChanged(recent.key))
        verifySuspend(exactly(1)) { markers.saveMarker(NOTIFICATIONS, recent.notificationId) }
        assertThat(store.state.failedPosition).isNull()
        assertThat(labels.isEmpty()).isTrue()
    }

    @Test
    fun repeatedConflictIsBoundedAndExplicitRetryKeepsTheFurthestPosition() = runTest {
        val trace = mutableListOf<String>()
        everySuspend { markers.getMarker(NOTIFICATIONS) } calls {
            trace.add("GET")
            Marker(previous.notificationId, 1)
        }
        everySuspend { markers.saveMarker(NOTIFICATIONS, recent.notificationId) } calls {
            trace.add("POST")
            throw conflict
        }
        store.init()
        store.accept(Intent.Restored)
        store.accept(Intent.PositionChanged(recent.key))
        store.accept(Intent.PositionChanged(previous.key))
        assertThat(trace).isEqualTo(listOf("GET", "GET", "POST", "GET", "POST"))
        assertThat(store.state.failedPosition).isEqualTo(recent.notificationId)
        assertThat(store.state.items).isEqualTo(page.items)
        everySuspend { markers.saveMarker(NOTIFICATIONS, recent.notificationId) } returns Marker(recent.notificationId, 2)
        store.accept(Intent.Retry)
        store.accept(Intent.PositionChanged(previous.key))
        verifySuspend(exactly(3)) { markers.saveMarker(NOTIFICATIONS, recent.notificationId) }
        assertThat(store.state.failedPosition).isNull()
    }

    @Test
    fun failedMarkerReadKeepsAlertsVisibleAndBlocksWritesUntilRetry() = runTest {
        everySuspend { markers.getMarker(NOTIFICATIONS) } throws failure
        store.init()
        assertThat(store.state.items).isEqualTo(page.items)
        assertThat(store.state.restoreFailed).isTrue()
        store.accept(Intent.PositionChanged(recent.key))
        verifySuspend(exactly(0)) { markers.saveMarker(any(), any()) }
        everySuspend { markers.getMarker(NOTIFICATIONS) } returns Marker(previous.notificationId, 1)
        store.accept(Intent.Retry)
        assertThat(store.state.restoreKey).isEqualTo(previous.key)
        assertThat(store.state.restoreFailed).isFalse()
    }

    @Test
    fun filteredPagesNeverAdvanceGlobalReadProgressAndRetryUsesTheSameCursor() = runTest {
        val type = recent.type
        val older = previous.copy(type = type)
        everySuspend { api.alerts(type, null, true) } returns AlertPage(listOf(recent), "007")
        everySuspend { api.alerts(type, "007", true) } throws failure
        store.init()
        store.accept(Intent.Filter(type))
        store.accept(Intent.PositionChanged(recent.key))
        store.accept(Intent.LoadMore)
        assertThat(store.state.failed).isTrue()
        assertThat(store.state.items).isEqualTo(listOf(recent))
        everySuspend { api.alerts(type, "007", true) } returns AlertPage(listOf(recent, older), "007")
        store.accept(Intent.Retry)
        store.accept(Intent.LoadMore)
        assertThat(store.state.items).isEqualTo(listOf(recent, older))
        assertThat(store.state.nextMaxId).isNull()
        verifySuspend(exactly(2)) { api.alerts(type, "007", true) }
        store.accept(Intent.Filter(null))
        assertThat(store.state.items).isEqualTo(page.items)
        verifySuspend(exactly(0)) { markers.saveMarker(any(), any()) }
    }

    @Test
    fun singleMentionKeepsTheFreshParticipantWithoutRequestingAnAccountsPage() = runTest {
        val mention = recent.copy(type = "mention", count = 1)
        val fresh = mention.copy(accounts = listOf(status.account.copy(id = "fresh")))
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(mention), null)
        everySuspend { api.alert(mention.key, true) } returns fresh
        everySuspend { api.alertAccounts(mention.key, null) } returns AccountPage(emptyList(), null)
        store.init()
        store.accept(Intent.Details(mention.key))
        assertThat(store.state.detailsKey).isEqualTo(mention.key)
        assertThat(store.state.participants).isEqualTo(fresh.accounts)
        assertThat(store.state.participantPage).isNull()
        store.accept(Intent.MoreAccounts)
        verifySuspend(exactly(0)) { api.alertAccounts(any(), any()) }
        store.accept(Intent.Details(mention.key))
        assertThat(store.state.detailsKey).isNull()
        assertThat(store.state.participants.isEmpty()).isTrue()
    }

    @Test
    fun singleMentionWithoutAnActorInDetailsLoadsTheParticipantInsteadOfReusingTheFeedPreview() = runTest {
        val mention = recent.copy(type = "mention", count = 1)
        val participants = listOf(status.account.copy(id = "resolved"))
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(mention), null)
        everySuspend { api.alert(mention.key, true) } returns mention.copy(accounts = emptyList())
        everySuspend { api.alertAccounts(mention.key, null) } returns AccountPage(participants, null)
        store.init()
        store.accept(Intent.Details(mention.key))
        verifySuspend(exactly(1)) { api.alertAccounts(mention.key, null) }
        assertThat(store.state.participants).isEqualTo(participants)
        assertThat(store.state.loading).isFalse()
    }

    @Test
    fun legacyFeedUsesUngroupedDetailsPagingAndDismissal() = runTest {
        val first = recent.copy(key = recent.notificationId, grouped = false)
        val last = previous.copy(key = previous.notificationId, grouped = false)
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(first), "007", grouped = false)
        everySuspend { api.alerts(null, "007", false) } returns AlertPage(listOf(last), null, grouped = false)
        everySuspend { api.unreadAlerts(false) } returns null
        everySuspend { api.alert(first.key, false) } returns first
        everySuspend { api.dismissAlert(first.key, false) } returns Unit
        store.init()
        assertThat(store.state.unread).isNull()
        store.accept(Intent.LoadMore)
        store.accept(Intent.Details(first.key))
        assertThat(store.state.detailsKey).isEqualTo(first.key)
        verifySuspend(exactly(0)) { api.alertAccounts(any(), any()) }
        store.accept(Intent.Dismiss(first.key))
        assertThat(store.state.items).isEqualTo(listOf(last))
        assertThat(store.state.detailsKey).isNull()
        verifySuspend(exactly(1)) { api.dismissAlert(first.key, false) }
    }

    @Test
    fun unknownNeedsValidUnfilteredTargetAndZeroNeverMarks() = runTest {
        everySuspend { api.unreadAlerts(true) } returns null
        store.init()
        assertThat(store.state.unread).isNull()
        assertThat(store.state.markTarget).isEqualTo(recent.notificationId)
        for (id in listOf("", "000", "group:opaque")) {
            everySuspend { api.alerts(null, null, true) } returns page.copy(items = listOf(recent.copy(notificationId = id)))
            store.accept(Intent.Refresh())
            assertThat(store.state.markTarget).isNull()
            store.accept(Intent.MarkRead)
            store.accept(Intent.PositionChanged(recent.key))
        }
        everySuspend { api.alerts(null, null, true) } returns page.copy(items = emptyList())
        store.accept(Intent.Refresh())
        assertThat(store.state.markTarget).isNull()
        everySuspend { api.alerts(null, null, true) } returns page
        everySuspend { api.unreadAlerts(true) } returns 0
        store.accept(Intent.Refresh())
        store.accept(Intent.MarkRead)
        everySuspend { api.alerts("mention", null, true) } returns page
        everySuspend { api.unreadAlerts(true) } returns 2
        store.accept(Intent.Filter("mention"))
        store.accept(Intent.MarkRead)
        assertThat(store.state.unread).isEqualTo(2)
        verifySuspend(exactly(0)) { markers.saveMarker(any(), any()) }
        val longId = "9".repeat(48)
        everySuspend { markers.saveMarker(NOTIFICATIONS, longId) } returns Marker(longId, 1)
        everySuspend { api.alerts(null, null, true) } returns page.copy(items = listOf(recent.copy(notificationId = longId)))
        store.accept(Intent.Filter(null))
        store.accept(Intent.PositionChanged(recent.key))
        verifySuspend(exactly(1)) { markers.saveMarker(NOTIFICATIONS, longId) }
    }

    @Test
    fun duplicateMarkAndLostResponseReadBackBeforeRetry() = runTest {
        val pending = CompletableDeferred<Marker>()
        everySuspend { markers.saveMarker(NOTIFICATIONS, recent.notificationId) } calls { pending.await() }
        store.init()
        store.accept(Intent.MarkRead)
        store.accept(Intent.MarkRead)
        pending.completeExceptionally(failure)
        assertThat(store.state.failedPosition).isEqualTo(recent.notificationId)
        everySuspend { markers.getMarker(NOTIFICATIONS) } returns Marker(recent.notificationId, 2)
        store.accept(Intent.Retry)
        assertThat(store.state.failedPosition).isNull()
        verifySuspend(exactly(3)) { markers.getMarker(NOTIFICATIONS) }
        verifySuspend(exactly(1)) { markers.saveMarker(NOTIFICATIONS, recent.notificationId) }
        verifySuspend(exactly(0)) { markers.saveMarker(HOME, any()) }
    }

    @Test
    fun destructiveActionsPreserveRowsOnFailure() = runTest {
        everySuspend { api.dismissAlert(recent.key, true) } throws failure
        everySuspend { api.clearAlerts() } throws failure
        store.init()
        store.accept(Intent.Dismiss(recent.key))
        assertThat(store.state.items).isEqualTo(page.items)
        store.accept(Intent.Clear)
        assertThat(store.state.items).isEqualTo(page.items)
        assertThat(labels.map { it.exception.message }).isEqualTo(listOf("offline", "offline"))
        everySuspend { api.clearAlerts() } returns Unit
        everySuspend { api.unreadAlerts(true) } returns 0
        store.accept(Intent.Clear)
        assertThat(store.state.items.isEmpty()).isTrue()
        assertThat(store.state.unread).isEqualTo(0)
    }

    @Test
    fun conflictRetriesOnceWhenTheOtherDeviceReadOnlyAnOlderNotification() = runTest {
        var remote = Marker(previous.notificationId, 1)
        everySuspend { markers.getMarker(NOTIFICATIONS) } calls { remote }
        everySuspend { markers.saveMarker(NOTIFICATIONS, recent.notificationId) } calls {
            if (remote.version == 1) {
                remote = Marker("100", 2)
                throw conflict
            }
            remote = Marker(recent.notificationId, 3)
            remote
        }
        store.init()
        store.accept(Intent.Restored)
        store.accept(Intent.PositionChanged(recent.key))
        store.accept(Intent.PositionChanged(previous.key))
        assertThat(remote).isEqualTo(Marker(recent.notificationId, 3))
        assertThat(labels.isEmpty()).isTrue()
        verifySuspend(exactly(3)) { markers.getMarker(NOTIFICATIONS) }
        verifySuspend(exactly(2)) { markers.saveMarker(NOTIFICATIONS, recent.notificationId) }
    }

    @Test
    fun refreshingDuringDismissWaitsForCompletionAndDoesNotReplayTheMutation() = runTest {
        val pending = CompletableDeferred<Unit>()
        everySuspend { api.dismissAlert(recent.key, true) } calls { pending.await() }
        store.init()
        store.accept(Intent.Dismiss(recent.key))
        store.accept(Intent.Dismiss(recent.key))
        store.accept(Intent.Clear)
        store.accept(Intent.Refresh(clear = true))
        assertThat(store.state.items.isEmpty()).isTrue()
        assertThat(store.state.loading).isTrue()
        everySuspend { api.alerts(null, null, true) } returns AlertPage(listOf(previous), null)
        pending.complete(Unit)
        assertThat(store.state.items).isEqualTo(listOf(previous))
        assertThat(store.state.loading).isFalse()
        verifySuspend(exactly(1)) { api.dismissAlert(recent.key, true) }
        verifySuspend(exactly(0)) { api.clearAlerts() }
    }

    @Test
    fun delayedRefreshCannotBringBackDeletedStatusAndDismissedGroupStaysOutOfOverlap() = runTest {
        val pending = CompletableDeferred<AlertPage>()
        store.init()
        everySuspend { api.alerts(null, null, true) } calls { pending.await() }
        store.accept(Intent.Refresh())
        store.accept(Intent.StatusChanged(status.id, null))
        pending.complete(page.copy(nextMaxId = "older"))
        assertThat(store.state.items).isEqualTo(listOf(previous))
        everySuspend { api.dismissAlert(previous.key, true) } returns Unit
        store.accept(Intent.Dismiss(previous.key))
        val other = previous.copy(key = "other", notificationId = "98")
        everySuspend { api.alerts(null, "older", true) } returns AlertPage(listOf(previous, other), null)
        store.accept(Intent.LoadMore)
        assertThat(store.state.items).isEqualTo(listOf(other))
    }

    private fun quotingRows(quote: StatusQuote): List<Alert> {
        val post = status.copy(id = "parent", quote = quote)
        val boost = status.copy(id = "boost", reblog = post)
        return listOf(recent.copy(status = post), previous.copy(type = "reblog", status = boost))
    }

    @Test
    fun quoteChangesPreserveFiltersAndKeepBothAlertsUntilTheParentIsDeleted() = runTest {
        val hidden = filtered(FilterAction.HIDE)
        val quote = StatusQuote(QuoteState.ACCEPTED, hidden)
        everySuspend { api.alerts(null, null, true) } returns AlertPage(quotingRows(quote), null)
        store.init()
        store.accept(Intent.StatusChanged(status.id, status.copy(bookmarked = true)))
        assertThat(store.state.items).isEqualTo(quotingRows(quote.copy(quotedStatus = hidden.copy(bookmarked = true))))
        val edited = status.copy(content = "edited", contentAsPlainText = "edited")
        store.accept(Intent.StatusChanged(status.id, edited))
        assertThat(store.state.items).isEqualTo(quotingRows(quote.copy(quotedStatus = edited)))
        store.accept(Intent.StatusChanged(status.id, null))
        assertThat(store.state.items).isEqualTo(quotingRows(StatusQuote(QuoteState.DELETED)))
        store.accept(Intent.StatusChanged("parent", null))
        assertThat(store.state.items.isEmpty()).isTrue()
    }

    @Test
    fun delayedRefreshReplaysQuoteEditsAndRemovalsOnIncomingAlerts() = runTest {
        val quote = StatusQuote(QuoteState.ACCEPTED, status)
        val pending = CompletableDeferred<AlertPage>()
        val stale = AlertPage(quotingRows(quote), null)
        val edited = status.copy(content = "edited", contentAsPlainText = "edited")
        store.init()
        everySuspend { api.alerts(null, null, true) } calls { pending.await() }
        store.accept(Intent.Refresh())
        store.accept(Intent.StatusChanged(status.id, edited))
        pending.complete(stale)
        assertThat(store.state.items).isEqualTo(quotingRows(quote.copy(quotedStatus = edited)))

        val next = CompletableDeferred<AlertPage>()
        everySuspend { api.alerts(null, null, true) } calls { next.await() }
        store.accept(Intent.Refresh())
        store.accept(Intent.StatusChanged(status.id, null))
        next.complete(stale)
        assertThat(store.state.loading).isFalse()
        assertThat(store.state.items).isEqualTo(quotingRows(StatusQuote(QuoteState.DELETED)))
    }

    @Test
    fun delayedDetailsReplayQuoteEditsAndRemovalsWithoutCollapsingTheParent() = runTest {
        val quote = StatusQuote(QuoteState.ACCEPTED, status)
        val rows = quotingRows(quote)
        val edited = status.copy(content = "edited", contentAsPlainText = "edited")
        everySuspend { api.alerts(null, null, true) } returns AlertPage(rows, null)
        everySuspend { api.alertAccounts(any(), null) } returns AccountPage(emptyList(), null)
        store.init()
        val pending = CompletableDeferred<Alert>()
        everySuspend { api.alert(recent.key, true) } calls { pending.await() }
        store.accept(Intent.Details(recent.key))
        store.accept(Intent.StatusChanged(status.id, edited))
        pending.complete(rows.first())
        assertThat(store.state.detailsKey).isEqualTo(recent.key)
        assertThat(store.state.items).isEqualTo(quotingRows(quote.copy(quotedStatus = edited)))

        val next = CompletableDeferred<Alert>()
        everySuspend { api.alert(previous.key, true) } calls { next.await() }
        store.accept(Intent.Details(previous.key))
        store.accept(Intent.StatusChanged(status.id, null))
        next.complete(rows.last())
        assertThat(store.state.detailsKey).isEqualTo(previous.key)
        assertThat(store.state.items).isEqualTo(quotingRows(StatusQuote(QuoteState.DELETED)))
    }

    @Test
    fun failedDetailsCanRetryAndAHiddenResponseRemovesTheRowBeforeLoadingParticipants() = runTest {
        everySuspend { api.alert(recent.key, true) } throws failure
        store.init()
        store.accept(Intent.Details(recent.key))
        assertThat(store.state.loading).isFalse()
        assertThat(store.state.items).isEqualTo(page.items)
        assertThat(labels.single().exception.message).isEqualTo(failure.message)
        everySuspend { api.alert(recent.key, true) } returns recent.copy(status = filtered(FilterAction.HIDE))
        store.accept(Intent.Details(recent.key))
        assertThat(store.state.items).isEqualTo(listOf(previous))
        assertThat(store.state.detailsKey).isNull()
        verifySuspend(exactly(0)) { api.alertAccounts(any(), any()) }
    }
}
