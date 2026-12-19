package com.sedsoftware.tackle.discover.discovery.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.ComponentOutput.SingleStatus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagPage
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.PreviewCardType
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class DiscoveryComponentTest : ComponentTest<DiscoveryComponent>() {
    private val tag = HashTag("Kotlin", "https://example.org/tags/Kotlin", emptyList(), false, true, true, false)
    private val post = DiscoveryFixtures.status
    private val account = post.account
    private val url = "https://example.org/article?a=1&b=2"
    private val link = PreviewCard(url, "Article", "", PreviewCardType.LINK, emptyList(), "", "", "", 0, 0, "", "", "")
    private val offline = TackleException.NetworkException(IllegalStateException("Offline"))
    private val api = mock<DiscoveryApi>()
    private var version: Int? = 1
    private var versionError: Throwable? = null
    private val state get() = component.model.value

    override fun createComponent(): DiscoveryComponent = DiscoveryComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        api = api,
        mastodonApiVersion = { versionError?.let { throw it } ?: version },
        dispatcher = testDispatchers.main,
        output = { componentOutput += it },
    )

    @BeforeTest
    fun before() {
        everySuspend { api.getTrendingTags(0, 20) } returns listOf(tag)
        everySuspend { api.getTrendingLinks(0, 20) } returns listOf(link)
        setUp()
    }

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun trendRefreshRetainsRowsOnFailureAndPaginationCountsDuplicates() = runTest {
        everySuspend { api.getTrendingTags(0, 20) } throws offline
        component.onRefresh()
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        assertThat(state.tags).isEqualTo(listOf(tag))
        everySuspend { api.getTrendingTags(0, 20) } returns List(20) { tag }
        everySuspend { api.getTrendingTags(20, 20) } returns listOf(tag.copy(name = "kotlin"), tag.copy(name = "KMP"))
        component.onRetry()
        assertThat(state.hasMore).isTrue()
        component.onLoadMore()
        assertThat(state.tags.map { it.name }).isEqualTo(listOf("Kotlin", "KMP"))
        assertThat(state.hasMore).isFalse()
        component.onTagClick("unlisted")
        component.onTagClick("KMP")
        assertThat(componentOutput.single()).isEqualTo(SingleStatus.HashTagClicked("KMP"))
    }

    @Test
    fun openingABoostUsesTheOriginalThreadWhileTheRowIsVisible() = runTest {
        val boost = post.copy(id = "boost", reblog = post)
        everySuspend { api.getTrendingStatuses(0, 20) } returns listOf(boost)
        component.onSection(Section.Posts)
        component.onStatusClick(boost.id)
        component.removeStatus(post.id)
        component.onStatusClick(boost.id)
        assertThat(componentOutput.single()).isEqualTo(SingleStatus.ThreadRequested(post.id))
    }

    @Test
    fun publicFiltersAreAppliedBeforeOpeningTrendingPosts() = runTest {
        val filter = Filter("f", "blocked", listOf(FilterContext.PUBLIC), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = post.copy(id = "hidden", filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        everySuspend { api.getTrendingStatuses(0, 20) } returns List(20) { hidden }
        everySuspend { api.getTrendingStatuses(20, 20) } returns listOf(post)
        component.onSection(Section.Posts)
        assertThat(state.statuses).isEmpty()
        assertThat(state.hasMore).isTrue()
        component.onLoadMore()
        component.onStatusClick(hidden.id)
        component.onStatusClick(post.id)
        assertThat(componentOutput.single()).isEqualTo(SingleStatus.ThreadRequested(post.id))
    }

    @Test
    fun directoryRetryKeepsOrderLocalityAndOffset() = runTest {
        everySuspend { api.getDirectory(0, 20, true, false) } returns List(20) { account }
        everySuspend { api.getDirectory(20, 20, true, false) } throws offline
        component.onSection(Section.Directory(local = true, active = false))
        component.onLoadMore()
        assertThat(state.accounts).isEqualTo(listOf(account))
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        everySuspend { api.getDirectory(20, 20, true, false) } returns listOf(account.copy(id = "next"))
        component.onRetry()
        assertThat(state.accounts.last().id).isEqualTo("next")
        assertThat(state.hasMore).isFalse()
        component.onAccountClick("missing")
        component.onAccountClick("next")
        assertThat(componentOutput.single()).isEqualTo(SingleStatus.AuthorRequested("next"))
        component.onDismissSuggestion("next")
        verifySuspend(exactly(0)) { api.dismissSuggestion(any()) }
    }

    @Test
    fun suggestionIsRemovedOnlyAfterConfirmationAndCannotBeDismissedTwice() = runTest {
        val pending = CompletableDeferred<Unit>()
        everySuspend { api.getSuggestions(20) } returns listOf(account, account.copy(id = "other"))
        everySuspend { api.dismissSuggestion(account.id) } throws offline
        component.onSection(Section.Suggestions)
        component.onDismissSuggestion(account.id)
        assertThat(state.accounts.size).isEqualTo(2)
        assertThat(state.feedback).isEqualTo(Feedback.SAVE_FAILED)
        everySuspend { api.dismissSuggestion(account.id) } calls { pending.await() }
        component.onRetry()
        component.onDismissSuggestion(account.id)
        component.onSection(Section.Tags)
        assertThat(state.busy).isTrue()
        pending.complete(Unit)
        assertThat(state.accounts.single().id).isEqualTo("other")
        assertThat(state.feedback).isNull()
        component.onDismissSuggestion(account.id)
        verifySuspend(exactly(2)) { api.dismissSuggestion(account.id) }
    }

    @Test
    fun versionLookupFailureDisablesOnlyTheLinkTimelineUnlessUnauthorized() = runTest {
        versionError = offline
        component.onSection(Section.Links)
        assertThat(state.links).isEqualTo(listOf(link))
        assertThat(state.canOpenLink).isFalse()
        versionError = TackleException.RemoteServerException(null, 401, null)
        component.onRefresh()
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        assertThat(componentOutput.single() is ComponentOutput.Common.ErrorCaught).isTrue()
    }

    @Test
    fun linkFeedRequiresCapabilityEvenAfterSelectingAnArticle() = runTest {
        version = null
        component.onSection(Section.Links)
        assertThat(state.links.single()).isEqualTo(link)
        assertThat(state.canOpenLink).isFalse()
        component.onOpenLink(url)
        assertThat(state.section).isEqualTo(Section.Links)
        version = 1
        component.onRefresh()
        assertThat(state.canOpenLink).isTrue()
        version = 0
        component.onSection(Section.Link(url))
        assertThat(state.feedback).isEqualTo(Feedback.LINK_UNAVAILABLE)
        verifySuspend(exactly(0)) { api.getLinkTimeline(any(), any(), any()) }
    }

    @Test
    fun linkFeedUsesTheSameUrlAndServerCursorThenRestoresTheTrendingPage() = runTest {
        everySuspend { api.getTrendingLinks(0, 20) } returns List(20) { link }
        everySuspend { api.getTrendingLinks(20, 20) } returns emptyList()
        everySuspend { api.getLinkTimeline(url, null, 20) } returns StatusPage(listOf(post), "cursor")
        everySuspend { api.getLinkTimeline(url, "cursor", 20) } throws offline
        component.onSection(Section.Links)
        val list = state
        component.onOpenLink("https://unlisted.example")
        assertThat(state).isEqualTo(list)
        component.onOpenLink(url)
        component.onLoadMore()
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        assertThat(state.statuses).isEqualTo(listOf(post))
        everySuspend { api.getLinkTimeline(url, "cursor", 20) } returns StatusPage(listOf(post, post.copy(id = "2")), "cursor")
        component.onRetry()
        assertThat(state.statuses.map { it.id }).isEqualTo(listOf(post.id, "2"))
        assertThat(state.hasMore).isFalse()
        component.onCloseLink()
        assertThat(state).isEqualTo(list)
        component.onLoadMore()
        assertThat(state.hasMore).isFalse()
        verifySuspend(exactly(1)) { api.getTrendingLinks(0, 20) }
    }

    @Test
    fun expiredArticleAndLateResultsDoNotReplaceTheLinksList() = runTest {
        everySuspend { api.getLinkTimeline(url, null, 20) } throws TackleException.RemoteServerException(null, 404, null)
        component.onSection(Section.Links)
        component.onOpenLink(url)
        assertThat(state.feedback).isEqualTo(Feedback.LINK_UNAVAILABLE)
        component.onCloseLink()
        val pending = CompletableDeferred<StatusPage>()
        everySuspend { api.getLinkTimeline(url, null, 20) } calls { pending.await() }
        component.onOpenLink(url)
        assertThat(state.busy).isTrue()
        component.onCloseLink()
        pending.complete(StatusPage(listOf(post), "cursor"))
        assertThat(state.section).isEqualTo(Section.Links)
        assertThat(state.statuses).isEmpty()
        assertThat(state.hasMore).isFalse()
    }

    @Test
    fun tagFollowAndUnfollowRequireMatchingServerState() = runTest {
        everySuspend { api.getTag("kotlin") } returns tag
        everySuspend { api.followTag(tag.name) } returns tag
        component.onSection(Section.Tag("#kotlin"))
        assertThat(state.tag).isEqualTo(tag)
        component.onSetFollowing(true)
        assertThat(state.feedback).isEqualTo(Feedback.SAVE_FAILED)
        assertThat(state.tag).isEqualTo(tag)
        everySuspend { api.followTag(tag.name) } returns tag.copy(following = true)
        component.onRetry()
        assertThat(state.tag?.following).isEqualTo(true)
        component.onSetFollowing(true)
        verifySuspend(exactly(2)) { api.followTag(tag.name) }
        everySuspend { api.unfollowTag(tag.name) } returns tag.copy(name = "wrong")
        component.onSetFollowing(false)
        assertThat(state.feedback).isEqualTo(Feedback.SAVE_FAILED)
        assertThat(state.tag?.following).isEqualTo(true)
        everySuspend { api.unfollowTag(tag.name) } returns tag
        component.onRetry()
        assertThat(state.tag).isEqualTo(tag)
        assertThat(state.feedback).isNull()
    }

    @Test
    fun updatedAndDeletedPostsStayConsistentWhenReturningToDiscover() = runTest {
        everySuspend { api.getTrendingStatuses(0, 20) } returns listOf(post)
        component.onSection(Section.Posts)
        val edited = post.copy(contentAsPlainText = "Edited")
        component.updateStatus(edited)
        assertThat(state.statuses).isEqualTo(listOf(edited))
        component.removeStatus(post.id)
        assertThat(state.statuses).isEmpty()
        everySuspend { api.getTrendingStatuses(0, 20) } throws offline
        component.invalidateResults()
        assertThat(state.statuses).isEmpty()
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
    }

    @Test
    fun concurrentRowActionsPreservePendingPageAndDiscardDeletedPosts() = runTest {
        val first = CompletableDeferred<List<com.sedsoftware.tackle.domain.model.Status>>()
        val more = CompletableDeferred<List<com.sedsoftware.tackle.domain.model.Status>>()
        everySuspend { api.getTrendingStatuses(0, 20) } calls { first.await() }
        everySuspend { api.getTrendingStatuses(20, 20) } calls { more.await() }
        component.onSection(Section.Posts)
        component.updateStatus(post.copy(id = "unrelated"))
        assertThat(state.busy).isTrue()
        first.complete(List(20) { post })
        assertThat(state.statuses).isEqualTo(listOf(post))
        component.onLoadMore()
        component.removeStatus(post.id)
        val next = post.copy(id = "next")
        more.complete(listOf(post, next))
        assertThat(state.statuses).isEqualTo(listOf(next))
        assertThat(state.busy).isFalse()
    }

    @Test
    fun followedTagsForwardSessionErrorsAndStopOnMissingLink() = runTest {
        val expired = TackleException.RemoteServerException(null, 401, null)
        everySuspend { api.getFollowedTags(null, 200) } throws expired
        component.onSection(Section.FollowedTags)
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.Common.ErrorCaught(expired))
        everySuspend { api.getFollowedTags(null, 200) } returns HashTagPage(listOf(tag), "cursor")
        everySuspend { api.getFollowedTags("cursor", 200) } returns HashTagPage(listOf(tag, tag.copy(name = "kmp")), null)
        component.onRetry()
        component.onLoadMore()
        assertThat(state.tags.map { it.name }).isEqualTo(listOf(tag.name, "kmp"))
        assertThat(state.hasMore).isFalse()
        component.onLoadMore()
        verifySuspend(exactly(1)) { api.getFollowedTags("cursor", 200) }
    }
}
