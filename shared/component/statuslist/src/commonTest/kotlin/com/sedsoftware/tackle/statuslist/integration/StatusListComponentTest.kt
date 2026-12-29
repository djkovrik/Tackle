@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.statuslist.integration

import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.decompose.router.items.Items
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.router.items.ChildItems
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.statuslist.PublicFeedRestriction.Scope
import com.sedsoftware.tackle.statuslist.Responses
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.store.StatusListStoreProvider
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.resetAnswers
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StatusListComponentTest : ComponentTest<StatusListComponent>() {

    private val testUserId: String = "testUserId"
    private val timeline: Timeline = Timeline.Home

    private val api: StatusComponentGateways.Api = mock {
        everySuspend { getMarker(any()) } returns null
        everySuspend { homeTimeline(any()) } returns StatusPage(
            items = List(StatusListStoreProvider.DEFAULT_PAGE_SIZE) { Responses.status.copy(id = "$it") },
            nextMaxId = "server-next",
        )
        everySuspend { delete(any(), any()) } returns Unit
    }

    private val settings: StatusComponentGateways.Settings = mock {
        every { ownUserId } returns testUserId
    }

    private val tools: StatusComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
        every { openUrl(any()) } returns Unit
        every { shareUrl(any(), any()) } returns Unit
    }

    private val activeModel: StatusListComponent.Model
        get() = component.model.value

    private val activeComponents: ChildItems<Status, StatusComponent>
        get() = component.items.value

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun restrictionIsSpecificToTheSelectedSourceAndClearedByAnOrdinaryRefresh() = runTest {
        val blocked = StatusPage(emptyList(), null, publicFeedAccess = PublicFeedAccess(false, true))
        everySuspend { api.publicTimeline(any(), any()) } returns blocked
        val local = createList(Timeline.Public(local = true))
        assertThat(local.model.value.publicFeedRestriction?.scope).isEqualTo(Scope.LOCAL)
        assertThat(local.model.value.publicFeedRestriction?.alternativeAvailable).isEqualTo(true)
        val all = createList(Timeline.Public(local = false, remote = false))
        assertThat(all.model.value.publicFeedRestriction).isNull()
        assertThat(all.model.value.emptyPlaceholderVisible).isEqualTo(true)
        everySuspend { api.publicTimeline(any(), any()) } returns blocked.copy(publicFeedAccess = PublicFeedAccess(false, null))
        local.onPullToRefresh()
        assertThat(local.model.value.publicFeedRestriction?.alternativeAvailable).isEqualTo(false)
        everySuspend { api.publicTimeline(any(), any()) } returns blocked.copy(publicFeedAccess = null)
        local.onPullToRefresh()
        assertThat(local.model.value.publicFeedRestriction).isNull()
        assertThat(local.model.value.emptyPlaceholderVisible).isEqualTo(true)
    }

    @Test
    fun publicRestrictionsNeverMaskErrorsOrActualRows() = runTest {
        val blocked = StatusPage(emptyList(), null, publicFeedAccess = PublicFeedAccess(false, false))
        everySuspend { api.publicTimeline(any(), any()) } returns blocked
        val feed = createList(Timeline.Public(local = false))
        assertThat(feed.model.value.publicFeedRestriction?.scope).isEqualTo(Scope.ALL)
        everySuspend { api.publicTimeline(any(), any()) } throws TackleException.RemoteServerException(null, 403, null)
        feed.onPullToRefresh()
        assertThat(feed.model.value.publicFeedRestriction).isNull()
        assertThat(feed.model.value.readError?.code).isEqualTo(403)
        everySuspend { api.publicTimeline(any(), any()) } returns blocked.copy(items = listOf(Responses.status))
        feed.onRetryRead(requireNotNull(feed.model.value.readFailureId))
        assertThat(feed.items.value.items).isEqualTo(listOf(Responses.status))
        assertThat(feed.model.value.publicFeedRestriction).isNull()
    }

    @Test
    fun publicFeedUnauthorizedOnBootstrapStillReachesRoot() = runTest {
        val expired = TackleException.RemoteServerException(null, 401, "Expired")
        everySuspend { api.publicTimeline(any(), any()) } throws expired
        createList(Timeline.Public(local = true))
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(expired))
    }

    @Test
    fun refreshingPublicTimelineReflectsFilterChangesWithoutChangingHome() = runTest {
        val filter = Filter("1", "Music", listOf(FilterContext.PUBLIC), null, FilterAction.WARN, emptyList(), emptyList())
        val match = FilterResult(filter, emptyList(), emptyList())
        val post = Responses.status.copy(id = "festival")
        val warned = post.copy(filtered = listOf(match))
        everySuspend { api.publicTimeline(any(), any()) } returns StatusPage(listOf(warned), null)
        val publicList = createList(Timeline.Public(local = true))
        assertThat(publicList.items[warned].model.value.postVisible).isFalse()
        component.showCreatedStatus(warned)
        assertThat(component.items[warned].model.value.postVisible).isEqualTo(true)

        val hidden = post.copy(filtered = listOf(match.copy(filter = filter.copy(filterAction = FilterAction.HIDE))))
        everySuspend { api.publicTimeline(any(), any()) } returns StatusPage(listOf(hidden), null)
        publicList.onPullToRefresh()
        assertThat(publicList.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(publicList.model.value.lastItemId).isNull()
        everySuspend { api.publicTimeline(any(), any()) } returns StatusPage(listOf(post), null)
        publicList.onPullToRefresh()
        assertThat(publicList.items.value.items).isEqualTo(listOf(post))
        assertThat(publicList.items[post].model.value.postVisible).isEqualTo(true)
    }

    @Test
    fun publicRefreshDropsDeletedPostsAndUsesTheReplacementCursorBeforeClearingTheFeed() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val next = first.copy(maxId = "new-next")
        val remaining = Responses.status.copy(id = "remaining")
        val deleted = Responses.status.copy(id = "deleted")
        val older = Responses.status.copy(id = "older")
        everySuspend { api.publicTimeline(first, any()) } returns StatusPage(listOf(remaining, deleted), "old-next")
        val publicList = createList(Timeline.Public(local = true))
        assertThat(publicList.items.value.items).isEqualTo(listOf(remaining, deleted))

        everySuspend { api.publicTimeline(first.copy(minId = remaining.id), any()) } returns StatusPage(emptyList(), null)
        everySuspend { api.publicTimeline(first, any()) } returns StatusPage(listOf(remaining), "probe")
        everySuspend { api.publicTimeline(first.copy(maxId = "probe"), any()) } returns StatusPage(emptyList(), next.maxId)
        publicList.onPullToRefresh()
        assertThat(publicList.items.value.items).isEqualTo(listOf(remaining))
        everySuspend { api.publicTimeline(next, any()) } returns StatusPage(listOf(older), null)
        publicList.onLoadMoreRequest()
        assertThat(publicList.items.value.items).isEqualTo(listOf(remaining, older))

        everySuspend { api.publicTimeline(first, any()) } returns StatusPage(emptyList(), null)
        publicList.onPullToRefresh()
        assertThat(publicList.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(publicList.model.value.emptyPlaceholderVisible).isEqualTo(true)
        assertThat(publicList.model.value.loadMoreKey).isNull()
    }

    @Test
    fun publicTimelineExposesRateLimitAndServerErrorsOnlyForTheFailedRead() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val post = Responses.status.copy(id = "visible")
        val limited = TackleException.RemoteServerException(null, 429, "Limited", retryAfter = "30")
        everySuspend { api.publicTimeline(first, any()) } throws limited
        val feed = createList(Timeline.Public(local = true))
        assertThat(feed.model.value.readError?.code).isEqualTo(429)
        assertThat(feed.model.value.readError?.retryAfter).isEqualTo("30")
        assertThat(feed.model.value.refreshFailed).isFalse()

        everySuspend { api.publicTimeline(first, any()) } returns StatusPage(listOf(post), "older")
        feed.onRetryRead(requireNotNull(feed.model.value.readFailureId))
        assertThat(feed.model.value.readError).isNull()
        assertThat(feed.items.value.items).isEqualTo(listOf(post))

        val newer = first.copy(minId = post.id)
        everySuspend { api.publicTimeline(newer, any()) } throws TackleException.RemoteServerException(null, 504, null)
        feed.onPullToRefresh()
        assertThat(feed.model.value.readError?.code).isEqualTo(504)
        assertThat(feed.model.value.refreshFailed).isEqualTo(true)
        assertThat(feed.items.value.items).isEqualTo(listOf(post))
        everySuspend { api.publicTimeline(newer, any()) } returns StatusPage(emptyList(), null)
        feed.onRetryRead(requireNotNull(feed.model.value.readFailureId))
        assertThat(feed.model.value.readError).isNull()
        assertThat(feed.model.value.readFailureId).isNull()
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
    }

    @Test
    fun refreshRetryCannotRepeatAMarkerWriteOrRetryALaterPage() = runTest {
        val marker = MarkerTimeline.HOME
        val next = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE, maxId = "server-next")
        val newer = next.copy(maxId = null, minId = "0")
        val rows = activeComponents.items
        everySuspend { api.saveMarker(marker, "1") } throws IllegalStateException("Offline")
        component.onPositionChanged("1")
        assertThat(activeModel.positionFailed).isEqualTo(true)
        everySuspend { api.homeTimeline(newer) } throws IllegalStateException("Offline")
        component.onPullToRefresh()
        val refreshId = requireNotNull(activeModel.readFailureId)
        assertThat(activeModel.refreshFailed).isEqualTo(true)
        assertThat(activeModel.positionFailed).isEqualTo(true)
        component.onLoadMoreRequest()
        verifySuspend(exactly(0)) { api.homeTimeline(next) }
        assertThat(activeModel.readFailureId).isEqualTo(refreshId)
        assertThat(activeComponents.items).isEqualTo(rows)
        everySuspend { api.homeTimeline(newer) } returns StatusPage(emptyList(), null)
        component.onRetryRead(refreshId)
        verifySuspend(exactly(2)) { api.homeTimeline(newer) }
        verifySuspend(exactly(1)) { api.saveMarker(marker, "1") }
        assertThat(activeModel.positionFailed).isEqualTo(true)
        everySuspend { api.homeTimeline(next) } throws TackleException.RemoteServerException(null, 502, null)
        component.onLoadMoreRequest()
        assertThat(activeModel.refreshFailed).isFalse()
        assertThat(activeModel.readError?.code).isEqualTo(502)
        val pageId = requireNotNull(activeModel.readFailureId)
        assertThat(pageId).isNotEqualTo(refreshId)
        assertThat(activeModel.positionFailed).isEqualTo(true)
        everySuspend { api.saveMarker(marker, "1") } returns Marker("1", 1)
        repeat(2) { component.onRetryPosition() }
        verifySuspend(exactly(1)) { api.saveMarker(marker, "1") }
        assertThat(activeModel.positionFailed).isFalse()
        assertThat(activeModel.readFailureId).isEqualTo(pageId)
        component.onRetryRead(refreshId)
        component.onLoadMoreRequest()
        assertThat(activeModel.readFailureId).isEqualTo(pageId)
        assertThat(activeModel.readError?.code).isEqualTo(502)
        assertThat(activeComponents.items).isEqualTo(rows)
        everySuspend { api.homeTimeline(next) } returns StatusPage(emptyList(), null)
        component.onRetryRead(pageId)
        verifySuspend(exactly(2)) { api.homeTimeline(next) }
        assertThat(activeModel.readFailureId).isNull()
        assertThat(activeModel.readError).isNull()
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
    }

    @Test
    fun sessionExpiryStillReachesRoot() = runTest {
        val expired = TackleException.RemoteServerException(null, 401, "Expired")
        everySuspend { api.homeTimeline(any()) } throws expired
        component.onPullToRefresh()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(expired))
    }

    @Test
    fun failedSafetyRefreshRemovesRowsUntilRetryWhilePullRefreshPreservesThem() = runTest {
        val old = activeComponents.items
        everySuspend { api.homeTimeline(any()) } throws IllegalStateException("Offline")
        component.onPullToRefresh()
        assertThat(activeComponents.items).isEqualTo(old)
        component.refreshAfterSafetyChange()
        assertThat(activeModel.failed).isEqualTo(true)
        assertThat(activeModel.loadMoreKey).isNull()
        assertThat(activeComponents.items.isEmpty()).isEqualTo(true)
        assertThat(activeModel.emptyPlaceholderVisible).isFalse()
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
        val fresh = Responses.status.copy(id = "fresh")
        everySuspend { api.homeTimeline(any()) } returns StatusPage(listOf(fresh), null)
        component.onRetry()
        assertThat(activeModel.failed).isFalse()
        assertThat(activeComponents.items).isEqualTo(listOf(fresh))
    }

    @Test
    fun profileAccessChangeDropsPrivateRowsAndPendingPageEvenWhenReloadFails() = runTest {
        val account = Timeline.Account("42", ProfileSection.POSTS)
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val next = first.copy(maxId = "old-cursor")
        val restricted = Responses.status.copy(visibility = StatusVisibility.PRIVATE)
        val stale = CompletableDeferred<StatusPage>()
        val replacement = CompletableDeferred<StatusPage>()
        everySuspend { api.accountStatuses(account.id, account.section, first) } returns StatusPage(listOf(restricted), next.maxId)
        everySuspend { api.accountStatuses(account.id, account.section, next) } calls { stale.await() }
        val profile = createList(account)
        profile.onLoadMoreRequest()
        assertThat(profile.model.value.loadMoreProgressVisible).isEqualTo(true)

        everySuspend { api.accountStatuses(account.id, account.section, first) } calls { replacement.await() }
        profile.refreshAfterSafetyChange()
        assertThat(profile.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(profile.model.value.loadMoreKey).isNull()
        assertThat(profile.model.value.initialProgressVisible).isEqualTo(true)
        replacement.completeExceptionally(IllegalStateException("Offline"))
        stale.complete(StatusPage(listOf(restricted.copy(id = "stale")), "old-tail"))
        assertThat(profile.model.value.failed).isEqualTo(true)
        assertThat(profile.items.value.items.isEmpty()).isEqualTo(true)

        val fresh = Responses.status.copy(id = "fresh", visibility = StatusVisibility.PUBLIC)
        everySuspend { api.accountStatuses(account.id, account.section, first) } returns StatusPage(listOf(fresh), null)
        profile.onRetry()
        assertThat(profile.items.value.items).isEqualTo(listOf(fresh))
        verifySuspend(exactly(1)) { api.accountStatuses(account.id, account.section, next) }
    }

    @Test
    fun profileUsesAccountFiltersAndRetriesFailedPageWithoutLosingPosts() = runTest {
        val account = Timeline.Account("42", ProfileSection.MEDIA)
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val next = first.copy(maxId = "profile-cursor")
        val filter = Filter("1", "private", listOf(FilterContext.ACCOUNT), null, FilterAction.HIDE, emptyList(), emptyList())
        val quoted = Responses.status.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val post = Responses.status.copy(id = "post", quote = StatusQuote(QuoteState.ACCEPTED, quoted))
        everySuspend { api.accountStatuses(account.id, account.section, first) } returns StatusPage(listOf(post), next.maxId)
        val profile = createList(account)
        assertThat(profile.model.value.timeline).isEqualTo(account)
        assertThat(profile.items[post].model.value.status.quote?.openableId).isNull()

        everySuspend { api.accountStatuses(account.id, account.section, next) } throws IllegalStateException("Offline")
        profile.onLoadMoreRequest()
        assertThat(profile.model.value.failed).isEqualTo(true)
        assertThat(profile.items.value.items).isEqualTo(listOf(post))
        val last = Responses.status.copy(id = "last")
        everySuspend { api.accountStatuses(account.id, account.section, next) } returns StatusPage(listOf(post, last), null)
        profile.onRetry()
        profile.onLoadMoreRequest()
        assertThat(profile.model.value.failed).isFalse()
        assertThat(profile.model.value.loadMoreKey).isNull()
        assertThat(profile.items.value.items).isEqualTo(listOf(post, last))
        verifySuspend(exactly(2)) { api.accountStatuses(account.id, account.section, next) }
    }

    @Test
    fun updatingAnIdOnlyQuoteRetainsTheFilterInItsApplicableContext() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.HIDE, emptyList(), emptyList())
        val original = Responses.status.copy(id = "original", filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val link = StatusQuote(QuoteState.ACCEPTED, quotedStatusId = original.id)
        val post = Responses.status.copy(id = "post", quote = link)
        everySuspend { api.publicTimeline(any(), any()) } returns StatusPage(listOf(post), null)
        val publicList = createList(Timeline.Public(local = true))
        component.showCreatedStatus(post)
        for (list in listOf(component, publicList)) {
            list.updateStatus(original)
            list.updateStatus(post.copy(bookmarked = true))
            val row = list.items.value.items.first()
            assertThat(row.quote?.quotedStatus).isEqualTo(original)
            list.items[row].onStatusClick(quoted = true)
        }
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.SingleStatus.ThreadRequested(original.id))
    }

    @Test
    fun quotesInPostsAndBoostsRespectFiltersAcrossUpdatesAndDeletion() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.HIDE, emptyList(), emptyList())
        val original = Responses.status.copy(id = "original")
        val hidden = original.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val post = Responses.status.copy(id = "post", quote = StatusQuote(QuoteState.ACCEPTED, hidden))
        val boost = post.copy(id = "boost", reblog = post)
        component.showCreatedStatus(post)
        component.showCreatedStatus(boost)
        fun quotes() = activeComponents.items.take(2).map { component.items[it].model.value.status.quote }

        component.updateStatus(original.copy(bookmarked = true))
        component.updateStatus(post.copy(quote = StatusQuote(QuoteState.ACCEPTED, original)))
        assertThat(quotes().map { it?.openableId }).isEqualTo(listOf(null, null))
        val edited = original.copy(content = "changed", contentAsPlainText = "changed")
        component.updateStatus(edited)
        assertThat(quotes().map { it?.quotedStatus }).isEqualTo(listOf(edited, edited))
        component.removeStatus(original.id)
        component.updateStatus(post.copy(bookmarked = true))
        assertThat(quotes()).isEqualTo(List(2) { StatusQuote(QuoteState.DELETED) })
        assertThat(activeComponents.items.take(2).map { it.id }).isEqualTo(listOf("boost", "post"))
    }

    @Test
    fun editsRefreshOriginalAndBoostWithoutReloadingOrMovingRows() = runTest {
        val original = activeComponents.items[1]
        val boost = original.copy(id = "boost", reblog = original, sensitive = false)
        component.showCreatedStatus(boost)
        val before = activeComponents.items
        val model = activeModel
        val edited = original.copy(content = "revised", contentAsPlainText = "revised", sensitive = true)
        repeat(2) { component.updateStatus(edited) }
        assertThat(activeComponents.items.map { it.id }).isEqualTo(before.map { it.id })
        assertThat(activeComponents.items.first()).isEqualTo(boost.copy(reblog = edited))
        val boostedModel = component.items[activeComponents.items.first()].model.value
        assertThat(boostedModel.status).isEqualTo(edited)
        assertThat(boostedModel.hideMedia(UserPreferences())).isEqualTo(true)
        assertThat(activeComponents.items[2]).isEqualTo(edited)
        assertThat(activeModel).isEqualTo(model)
        verifySuspend(exactly(1)) { api.homeTimeline(any()) }
    }

    @Test
    fun `component creation loads timeline`() = runTest {
        // given
        // when
        // then
        assertThat(activeModel.initialProgressVisible).isFalse()
        assertThat(activeModel.loadMoreProgressVisible).isFalse()
        assertThat(activeModel.emptyPlaceholderVisible).isFalse()
        assertThat(activeComponents.items.size).isEqualTo(StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        verifySuspend(exactly(1)) { api.homeTimeline(any()) }
    }

    @Test
    fun `onPullToRefresh should call for components refresh`() = runTest {
        // given
        verifySuspend(exactly(1)) { api.homeTimeline(any()) }
        // when
        component.onPullToRefresh()
        // then
        verifySuspend(exactly(1)) { api.homeTimeline(ParamsPagination(minId = "0", limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)) }
    }

    @Test
    fun homeRefreshReplacesRenderedPostAfterRemoteEditThenRemovesItAfterDeletion() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val original = activeComponents.items.first()
        val edited = original.copy(content = "updated", contentAsPlainText = "updated")
        assertThat(component.items[original].model.value.status).isEqualTo(original)
        everySuspend { api.homeTimeline(first.copy(minId = original.id)) } returns StatusPage(emptyList(), null)
        everySuspend { api.homeTimeline(first) } returns StatusPage(listOf(edited), null)

        component.onPullToRefresh()
        assertThat(activeComponents.items.single()).isEqualTo(edited)
        assertThat(component.items[edited].model.value.status).isEqualTo(edited)

        everySuspend { api.homeTimeline(first) } returns StatusPage(emptyList(), null)
        component.onPullToRefresh()
        assertThat(activeComponents.items.isEmpty()).isEqualTo(true)
        assertThat(activeModel.emptyPlaceholderVisible).isEqualTo(true)
        assertThat(activeModel.lastItemId).isNull()
    }

    @Test
    fun `refreshing the same empty page enables another load after failure`() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val next = first.copy(maxId = "more")
        everySuspend { api.homeTimeline(first) } returns StatusPage(emptyList(), next.maxId)
        everySuspend { api.homeTimeline(next) } throws IllegalStateException("Unavailable")
        component.refreshAfterSafetyChange()
        val key = requireNotNull(activeModel.loadMoreKey)
        assertThat(activeModel.lastItemId).isNull()

        component.onLoadMoreRequest()
        assertThat(activeModel.loadMoreKey).isEqualTo(key)

        component.onPullToRefresh()
        assertThat(requireNotNull(activeModel.loadMoreKey)).isNotEqualTo(key)
        everySuspend { api.homeTimeline(next) } returns StatusPage(listOf(Responses.status), null)
        component.onLoadMoreRequest()
        assertThat(activeComponents.items.single()).isEqualTo(Responses.status)
        assertThat(activeModel.loadMoreKey).isNull()
    }

    @Test
    fun `onLoadMoreRequest should call for loading more components`() = runTest {
        // given
        assertThat(activeModel.loadMoreKey).isNotNull()
        assertThat(activeModel.lastItemId).isEqualTo(activeComponents.items.last().id)
        verifySuspend(exactly(1)) { api.homeTimeline(any()) }
        resetAnswers(api)
        val pagination = ParamsPagination(maxId = "server-next", limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        everySuspend { api.homeTimeline(pagination) } returns StatusPage(
            items = List(StatusListStoreProvider.DEFAULT_PAGE_SIZE) { Responses.status.copy(id = "$it $it") },
            nextMaxId = null,
        )
        // when
        component.onLoadMoreRequest()
        // then
        verifySuspend(exactly(1)) { api.homeTimeline(pagination) }
        assertThat(activeModel.loadMoreKey).isNull()
        assertThat(activeModel.lastItemId).isEqualTo(activeComponents.items.last().id)
        assertThat(activeComponents.items.size).isEqualTo(StatusListStoreProvider.DEFAULT_PAGE_SIZE * 2)
    }

    @Test
    fun `deleting a status from its menu removes only that row`() = runTest {
        val original = activeComponents.items
        val selected = original[1]
        every { settings.ownUserId } returns selected.account.id

        component.items.setActiveItems { mapOf(selected to Items.ActiveLifecycleState.RESUMED) }
        component.items[selected].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }

        assertThat(activeModel.lastDeletedId).isEqualTo(selected.id)
        verifySuspend(exactly(1)) { api.delete(selected.id, true) }
        assertThat(activeComponents.items.map { it.id }).isEqualTo(original.map { it.id } - selected.id)
    }

    @Test
    fun `showCreatedStatus should prepend status to items list`() = runTest {
        // given
        val newStatus = Responses.status.copy(id = "new status")
        // when
        component.showCreatedStatus(newStatus)
        // then
        assertThat(activeComponents.items.first()).isEqualTo(newStatus)
    }

    @Test
    fun `createChild should create child component`() = runTest {
        // given
        val newStatus = Responses.status.copy(id = "New status")
        val comp = component as StatusListComponentDefault
        // when
        val result = comp.createChild(newStatus, DefaultComponentContext(lifecycle))
        // then
        assertThat(result.model.value.status).isEqualTo(newStatus)
    }


    @Test
    fun `onStatusComponentOutput should delete status`() = runTest {
        // given
        val comp = component as StatusListComponentDefault
        val statusIdToDelete = activeComponents.items[0].id
        // when
        comp.onStatusComponentOutput(ComponentOutput.SingleStatus.Deleted(statusIdToDelete))
        // then
        assertThat(activeComponents.items[0].id).isNotEqualTo(statusIdToDelete)
    }

    @Test
    fun `onStatusComponentOutput should call for outer output`() = runTest {
        // given
        val comp = component as StatusListComponentDefault
        val statusOutput = ComponentOutput.SingleStatus.AuthorRequested("42")
        // when
        comp.onStatusComponentOutput(statusOutput)
        // then
        assertThat(componentOutput).contains(statusOutput)
    }


    @Test
    fun homeRestoresFromOlderPageAndNeverOverwritesNewerReadProgressAfterConflict() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val home = MarkerTimeline.HOME
        val recent = Responses.status.copy(id = "100")
        val previous = Responses.status.copy(id = "99")
        var remote = Marker(previous.id, 1)
        everySuspend { api.getMarker(home) } calls { remote }
        everySuspend { api.homeTimeline(first) } returns StatusPage(listOf(recent), "older")
        everySuspend { api.homeTimeline(first.copy(maxId = "older")) } returns StatusPage(listOf(previous), "end")
        everySuspend { api.saveMarker(home, recent.id) } calls {
            remote = Marker("101", 2)
            throw TackleException.RemoteServerException(null, 409, "Conflict")
        }
        val list = createList(Timeline.Home)
        assertThat(list.model.value.restoreId).isEqualTo(previous.id)
        assertThat(list.items.value.items).isEqualTo(listOf(recent, previous))
        list.onPositionChanged(recent.id)
        verifySuspend(exactly(0)) { api.saveMarker(any(), any()) }
        list.onRestored()
        assertThat(list.model.value.restoreId).isNull()
        list.onPositionChanged(previous.id)
        list.onPositionChanged(recent.id)
        list.onPositionChanged(recent.id)
        verifySuspend(exactly(1)) { api.saveMarker(home, recent.id) }
        assertThat(list.model.value.failed).isFalse()
    }

    @Test
    fun returningToConfirmedRowDoesNotLoseFailedNewerPosition() = runTest {
        val home = MarkerTimeline.HOME
        val confirmed = Responses.status.copy(id = "42")
        val recent = Responses.status.copy(id = "52")
        everySuspend { api.getMarker(home) } returns Marker(confirmed.id, 1)
        everySuspend { api.homeTimeline(any()) } returns StatusPage(listOf(recent, confirmed), null)
        everySuspend { api.saveMarker(home, recent.id) } throws IllegalStateException("Offline")
        val list = createList(Timeline.Home)
        assertThat(list.model.value.hasMarker).isEqualTo(true)
        list.onRestored()
        list.onPositionChanged(recent.id)
        list.onPositionChanged(confirmed.id)
        assertThat(list.model.value.positionFailed).isEqualTo(true)
        everySuspend { api.saveMarker(home, recent.id) } returns Marker(recent.id, 2)
        list.onRetryPosition()
        verifySuspend(exactly(2)) { api.saveMarker(home, recent.id) }
        assertThat(list.model.value.positionFailed).isFalse()
    }

    @Test
    fun markerFailureKeepsHomeReadableAndBothReadAndWriteCanRetry() = runTest {
        val home = MarkerTimeline.HOME
        everySuspend { api.getMarker(home) } throws IllegalStateException("Offline")
        val list = createList(Timeline.Home)
        assertThat(list.model.value.positionFailed).isEqualTo(true)
        assertThat(list.items.value.items.first().id).isEqualTo("0")
        list.onPositionChanged("1")
        verifySuspend(exactly(0)) { api.saveMarker(any(), any()) }
        everySuspend { api.getMarker(home) } returns null
        list.onRetryPosition()
        assertThat(list.model.value.failed).isFalse()
        everySuspend { api.saveMarker(home, "1") } throws TackleException.RemoteServerException(null, 409, "Conflict")
        list.onPositionChanged("1")
        verifySuspend(exactly(2)) { api.saveMarker(home, "1") }
        assertThat(list.model.value.positionFailed).isEqualTo(true)
        everySuspend { api.saveMarker(home, "1") } returns Marker("1", 1)
        list.onRetryPosition()
        list.onPositionChanged("0")
        list.onPositionChanged("1")
        verifySuspend(exactly(1)) { api.saveMarker(home, "1") }
        assertThat(list.model.value.failed).isFalse()
    }

    @Test
    fun restoreSkipsHiddenMarkerAndPreservesCursorBeyondIt() = runTest {
        val filter = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = Responses.status.copy(id = "50", filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val before = Responses.status.copy(id = "60")
        val after = Responses.status.copy(id = "42")
        everySuspend { api.getMarker(MarkerTimeline.HOME) } returns Marker(hidden.id, 1)
        everySuspend { api.homeTimeline(first) } returns StatusPage(listOf(before, hidden), "later")
        everySuspend { api.homeTimeline(first.copy(maxId = "later")) } returns StatusPage(listOf(after), "end")
        val list = createList(Timeline.Home)
        assertThat(list.items.value.items).isEqualTo(listOf(before, after))
        assertThat(list.model.value.restoreId).isEqualTo(after.id)
        list.onRestored()
        assertThat(list.model.value.hasMarker).isEqualTo(true)
        everySuspend { api.homeTimeline(first.copy(maxId = "end")) } returns StatusPage(emptyList(), null)
        list.onLoadMoreRequest()
        assertThat(list.model.value.failed).isFalse()
        assertThat(list.model.value.loadMoreKey).isNull()
    }

    @Test
    fun savedPagesUseTheirOwnCursorAndRemoveOnlyMatchingMembership() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val next = first.copy(maxId = "saved-cursor")
        val saved = Responses.status.copy(id = "both", favourited = true, bookmarked = true)
        val more = saved.copy(id = "more")
        everySuspend { api.favourites(first) } returns StatusPage(listOf(saved), next.maxId)
        everySuspend { api.bookmarks(first) } returns StatusPage(listOf(saved), next.maxId)
        everySuspend { api.favourites(next) } throws IllegalStateException("Offline")
        everySuspend { api.bookmarks(next) } returns StatusPage(listOf(saved, more), null)
        val favourites = createList(Timeline.Favourites)
        val bookmarks = createList(Timeline.Bookmarks)
        bookmarks.onLoadMoreRequest()
        favourites.onLoadMoreRequest()
        assertThat(favourites.model.value.failed).isEqualTo(true)
        assertThat(favourites.items.value.items).isEqualTo(listOf(saved))
        everySuspend { api.favourites(next) } returns StatusPage(listOf(more), null)
        favourites.onRetry()
        assertThat(favourites.model.value.failed).isFalse()
        assertThat(favourites.items.value.items).isEqualTo(listOf(saved, more))
        assertThat(bookmarks.items.value.items).isEqualTo(listOf(saved, more))
        val unstarred = saved.copy(favourited = false)
        favourites.updateStatus(unstarred)
        bookmarks.updateStatus(unstarred)
        assertThat(favourites.items.value.items).isEqualTo(listOf(more))
        assertThat(bookmarks.items.value.items).isEqualTo(listOf(unstarred, more))
        bookmarks.updateStatus(unstarred.copy(bookmarked = false))
        bookmarks.updateStatus(more.copy(bookmarked = false))
        assertThat(bookmarks.model.value.emptyPlaceholderVisible).isEqualTo(true)
        verifySuspend(exactly(2)) { api.favourites(next) }
        verifySuspend(exactly(1)) { api.bookmarks(next) }
    }

    @Test
    fun wrappedListsBecomeEmptyAfterLastRemovalAndKeepTheTagOnRetry() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val post = Responses.status.copy(id = "42", favourited = true, bookmarked = true)
        val page = StatusPage(listOf(post), null)
        everySuspend { api.favourites(first) } returns page
        everySuspend { api.bookmarks(first) } returns page
        val favourites = createList(Timeline.Favourites)
        val bookmarks = createList(Timeline.Bookmarks)
        favourites.updateStatus(post.copy(favourited = false))
        assertThat(bookmarks.items.value.items).isEqualTo(listOf(post))
        bookmarks.updateStatus(post.copy(bookmarked = false))

        val tagged = Timeline.Account("7", ProfileSection.POSTS, tagged = "cycling")
        everySuspend { api.accountStatuses("7", ProfileSection.POSTS, first, "cycling") } throws IllegalStateException("Offline")
        val posts = createList(tagged)
        assertThat(posts.model.value.emptyPlaceholderVisible).isFalse()
        everySuspend { api.accountStatuses("7", ProfileSection.POSTS, first, "cycling") } returns page
        posts.onRetryRead(requireNotNull(posts.model.value.readFailureId))
        assertThat(posts.items.value.items).isEqualTo(listOf(post))
        posts.removeStatus(post.id)
        listOf(favourites, bookmarks, posts).forEach { list ->
            assertThat(list.items.value.items.isEmpty()).isEqualTo(true)
            assertThat(list.model.value.emptyPlaceholderVisible).isEqualTo(true)
            assertThat(list.model.value.readFailureId).isNull()
        }
    }

    override fun createComponent(): StatusListComponent = createList(timeline)

    private fun createList(timeline: Timeline): StatusListComponent =
        StatusListComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            settings = settings,
            tools = tools,
            dispatchers = testDispatchers,
            output = { componentOutput.add(it) },
            onBackClicked = {},
            timeline = timeline,
        )
}
