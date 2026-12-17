@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.statuslist.integration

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
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.statuslist.Responses
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.store.StatusListStoreProvider
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.resetAnswers
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StatusListComponentTest : ComponentTest<StatusListComponent>() {

    private val testUserId: String = "testUserId"
    private val timeline: Timeline = Timeline.Home

    private val api: StatusComponentGateways.Api = mock {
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
    fun failedSafetyRefreshRemovesRowsUntilRetryWhilePullRefreshPreservesThem() = runTest {
        val old = activeComponents.items
        everySuspend { api.homeTimeline(any()) } throws IllegalStateException("Offline")
        component.onPullToRefresh()
        assertThat(activeComponents.items).isEqualTo(old)
        component.refreshAfterSafetyChange()
        assertThat(activeModel.failed).isEqualTo(true)
        assertThat(activeModel.loadMoreKey).isNull()
        assertThat(activeComponents.items.isEmpty()).isEqualTo(true)
        val fresh = Responses.status.copy(id = "fresh")
        everySuspend { api.homeTimeline(any()) } returns StatusPage(listOf(fresh), null)
        component.onRetry()
        assertThat(activeModel.failed).isFalse()
        assertThat(activeComponents.items).isEqualTo(listOf(fresh))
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
        verifySuspend(exactly(1)) { api.homeTimeline(any()) }
    }

    @Test
    fun `refreshing the same empty page enables another load after failure`() = runTest {
        val first = ParamsPagination(limit = StatusListStoreProvider.DEFAULT_PAGE_SIZE)
        val next = first.copy(maxId = "more")
        everySuspend { api.homeTimeline(first) } returns StatusPage(emptyList(), next.maxId)
        everySuspend { api.homeTimeline(next) } throws IllegalStateException("Unavailable")
        component.onPullToRefresh()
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

        component.items[selected].onMenuActionClick(StatusContextAction.DELETE)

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
