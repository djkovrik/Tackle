package com.sedsoftware.tackle.discover.discovery.integration

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryPrivacy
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
    private val back = BackDispatcher()
    private var activeSession = true
    private val changed = mutableListOf<HashTag>()
    private var version: Int? = 1
    private var versionError: Throwable? = null
    private val privacy = DiscoveryPrivacy()
    private val state get() = component.model.value

    override fun createComponent(): DiscoveryComponent = DiscoveryComponentDefault(
        componentContext = DefaultComponentContext(lifecycle, backHandler = back),
        privacy = privacy,
        api = api,
        mastodonApiVersion = { versionError?.let { throw it } ?: version },
        dispatcher = testDispatchers.main,
        sessionActive = { activeSession },
        onTagChanged = { changed += it },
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
    fun interruptedDirectoryAppendResumesAtTheSameCursor() = runTest {
        val late = CompletableDeferred<Unit>()
        val rows = List(40) { account.copy(id = it.toString()) }
        everySuspend { api.getDirectory(0, 20, false, true) } returns rows.take(20)
        everySuspend { api.getDirectory(20, 20, false, true) } returns rows.drop(20)
        everySuspend { api.getDirectory(40, 20, false, true) } calls {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { late.await() }
            listOf(account.copy(id = "stale"))
        }
        everySuspend { api.getSuggestions(20) } returns emptyList()
        component.onSection(state.directory)
        component.onLoadMore()
        component.onLoadMore()
        assertThat(state.busy).isTrue()
        component.onSection(Section.Tags)
        component.onSection(Section.Suggestions)
        component.onSection(state.directory)
        assertThat(state.busy).isFalse()
        assertThat(state.accounts).isEqualTo(rows)
        everySuspend { api.getDirectory(40, 20, false, true) } returns listOf(account.copy(id = "new"))
        component.onLoadMore()
        late.complete(Unit)
        assertThat(state.accounts.last().id).isEqualTo("new")
        verifySuspend(exactly(1)) { api.getDirectory(0, 20, false, true) }
        verifySuspend(exactly(2)) { api.getDirectory(40, 20, false, true) }
    }

    @Test
    fun peopleRememberBothPagesAndApplyOnlyChangedPairs() = runTest {
        everySuspend { api.getSuggestions(20) } returns listOf(account)
        everySuspend { api.getDirectory(0, 20, false, true) } returns emptyList()
        everySuspend { api.getDirectory(0, 20, true, false) } returns listOf(account.copy(id = "local"))
        component.onSection(state.people)
        assertThat(state.section).isEqualTo(Section.Suggestions)
        component.onSection(state.directory)
        component.onOpenFilters()
        val old = checkNotNull(component.editor.value)
        old.local(true)
        old.active(false)
        old.reset()
        assertThat(old.draft.value).isEqualTo(Section.Directory())
        old.local(true)
        assertThat(back.back()).isTrue()
        assertThat(component.editor.value).isNull()
        assertThat(state.filterCount).isEqualTo(0)
        component.onOpenFilters()
        val edit = checkNotNull(component.editor.value)
        old.applyFilters()
        old.cancel()
        assertThat(component.editor.value).isEqualTo(edit)
        edit.local(true)
        edit.active(false)
        verifySuspend(exactly(1)) { api.getDirectory(0, 20, false, true) }
        edit.applyFilters()
        edit.applyFilters()
        assertThat(state.filterCount).isEqualTo(2)
        assertThat(state.accounts.single().id).isEqualTo("local")
        component.onOpenFilters()
        checkNotNull(component.editor.value).applyFilters()
        component.onSection(Section.Tags)
        component.onSection(state.people)
        assertThat(state.section).isEqualTo(Section.Directory(true, false))
        component.onSection(Section.Suggestions)
        assertThat(state.accounts.single()).isEqualTo(account)
        component.onSection(state.directory)
        assertThat(state.accounts.single().id).isEqualTo("local")
        component.onOpenFilters()
        checkNotNull(component.editor.value).run { reset(); cancel() }
        assertThat(state.filterCount).isEqualTo(2)
        verifySuspend(exactly(1)) { api.getDirectory(0, 20, true, false) }
        verifySuspend(exactly(0)) { api.getDirectory(0, 20, false, true) }
        component.onOpenFilters()
        checkNotNull(component.editor.value).run { reset(); applyFilters() }
        assertThat(state.filterCount).isEqualTo(0)
        assertThat(state.accounts).isEmpty()
        verifySuspend(exactly(1)) { api.getDirectory(0, 20, false, true) }
    }

    @Test
    fun initialOverridesAndDestroyedEditorsAreSessionLocal() = runTest {
        val initial = Section.Directory(true, false)
        everySuspend { api.getDirectory(0, 20, true, false) } returns listOf(account)
        everySuspend { api.getDirectory(0, 20, false, false) } returns emptyList()
        val other = LifecycleRegistry()
        val second = DiscoveryComponentDefault(DefaultComponentContext(other), api, { 1 }, initial, testDispatchers.main) {}
        other.resume()
        assertThat(second.model.value.filterCount).isEqualTo(0)
        second.onOpenFilters()
        checkNotNull(second.editor.value).run { local(false); applyFilters() }
        assertThat(second.model.value.filterCount).isEqualTo(1)
        second.onOpenFilters()
        val pending = checkNotNull(second.editor.value)
        pending.reset()
        assertThat(pending.draft.value).isEqualTo(initial)
        other.destroy()
        pending.applyFilters()
        assertThat(second.editor.value).isNull()
        assertThat(state.people).isEqualTo(Section.Suggestions)
        assertThat(state.directory).isEqualTo(Section.Directory())
        verifySuspend(exactly(1)) { api.getDirectory(0, 20, true, false) }
    }

    @Test
    fun supersededReadCannotReplaceRetryOrUnsupportedPeopleState() = runTest {
        val slow = CompletableDeferred<List<com.sedsoftware.tackle.domain.model.Account>>()
        everySuspend { api.getDirectory(0, 20, false, true) } calls { slow.await() }
        everySuspend { api.getDirectory(0, 20, true, true) } throws offline
        everySuspend { api.getSuggestions(20) } throws TackleException.RemoteServerException(null, 404, null)
        component.onSection(state.directory)
        assertThat(state.busy).isTrue()
        component.onOpenFilters()
        checkNotNull(component.editor.value).run { local(true); applyFilters() }
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        component.onSection(Section.Suggestions)
        component.onRetry()
        assertThat(state.feedback).isEqualTo(Feedback.PEOPLE_UNAVAILABLE)
        component.onSection(state.directory)
        component.onRetry()
        slow.complete(listOf(account))
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        assertThat(state.accounts).isEmpty()
        everySuspend { api.getDirectory(0, 20, true, true) } returns emptyList()
        component.onRetry()
        assertThat(state.feedback).isNull()
        assertThat(state.accounts).isEmpty()
        assertThat(state.filterCount).isEqualTo(1)
        verifySuspend(exactly(1)) { api.getSuggestions(20) }
        verifySuspend(exactly(3)) { api.getDirectory(0, 20, true, true) }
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
    fun lateProtectionUpdatesAlreadyVisibleSiblingAndSurvivesItsDisposal() = runTest {
        val pending = CompletableDeferred<List<com.sedsoftware.tackle.domain.model.Status>>()
        everySuspend { api.getTrendingStatuses(0, 20) } calls { pending.await() }
        component.onSection(Section.Posts)
        val other = LifecycleRegistry().also { it.resume() }
        everySuspend { api.getTrendingStatuses(0, 20) } returns listOf(post)
        val shortcut = DiscoveryComponentDefault(
            DefaultComponentContext(other), api, { 1 }, Section.Posts, testDispatchers.main, privacy = privacy,
        ) {}
        assertThat(shortcut.model.value.statuses).isEqualTo(listOf(post))
        val hide = Filter("f", "blocked", listOf(FilterContext.PUBLIC), null, FilterAction.HIDE, emptyList(), emptyList())
        pending.complete(listOf(post.copy(id = "boost", reblog = post, filtered = listOf(FilterResult(hide, emptyList(), emptyList())))))
        assertThat(shortcut.model.value.statuses).isEmpty()
        other.destroy()
        component.onRefresh()
        assertThat(state.statuses).isEmpty()
        shortcut.onStatusClick(post.id)
        assertThat(componentOutput).isEmpty()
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
    fun articleRequiresExactAbsoluteUrlAndLiveSheet() = runTest {
        val invalid = listOf("example.org/path", "javascript:alert(1)", "https://bad host/", "https://name@host.invalid/")
        val valid = "HTTP://Example.org:8080/a%2Fb?a=1+2&x=%23#part"
        everySuspend { api.getTrendingLinks(0, 20) } returns (invalid + valid).map { link.copy(url = it) }
        component.onSection(Section.Links)
        for (address in invalid) {
            component.onSelectArticle(address)
            val selection = requireNotNull(state.article)
            assertThat(component.onWebsite(selection)).isNull()
            component.onOpenLink(address)
            assertThat(state.section).isEqualTo(Section.Links)
            assertThat(back.back()).isTrue()
            assertThat(state.article).isNull()
        }
        component.onSelectArticle(valid)
        val old = requireNotNull(state.article)
        assertThat(component.onWebsite(old)).isEqualTo(valid)
        component.onSelectArticle(valid)
        assertThat(component.onWebsite(old)).isNull()
        val current = requireNotNull(state.article)
        activeSession = false
        assertThat(component.onWebsite(current)).isNull()
        component.onOpenLink(valid)
        assertThat(state.links).isEmpty()
        verifySuspend(exactly(0)) { api.getLinkTimeline(any(), any(), any()) }
    }

    @Test
    fun closedLinkHasNoRetryAndBackRestoresFailedListAppend() = runTest {
        everySuspend { api.getTrendingLinks(0, 20) } returns List(20) { link }
        everySuspend { api.getTrendingLinks(20, 20) } throws offline
        everySuspend { api.getLinkTimeline(url, null, 20) } throws TackleException.RemoteServerException(null, 403, null)
        component.onSection(Section.Links)
        component.onLoadMore()
        val failedPage = state
        component.onSelectArticle(url)
        component.onOpenLink(url)
        component.onRefresh()
        component.onRetry()
        assertThat(state.feedback).isEqualTo(Feedback.LINK_UNAVAILABLE)
        assertThat(back.back()).isTrue()
        assertThat(state).isEqualTo(failedPage)
        everySuspend { api.getTrendingLinks(20, 20) } returns emptyList()
        component.onRetry()
        assertThat(state.feedback).isNull()
        verifySuspend(exactly(2)) { api.getTrendingLinks(20, 20) }
        verifySuspend(exactly(1)) { api.getLinkTimeline(url, null, 20) }
    }

    @Test
    fun hiddenDuplicateAndReappliedWarningSurviveOverlapsAndTabCache() = runTest {
        val filter = Filter("hide", "Hidden", listOf(FilterContext.PUBLIC), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = post.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
        val another = post.copy(id = "next")
        everySuspend { api.getTrendingStatuses(0, 20) } returns List(20) { post }
        everySuspend { api.getTrendingStatuses(20, 20) } returns List(19) { hidden } + another
        everySuspend { api.getTrendingStatuses(40, 20) } returns listOf(post, another)
        component.onSection(Section.Posts)
        component.onLoadMore()
        assertThat(state.statuses).isEqualTo(listOf(another))
        component.onSection(Section.Links)
        component.updateStatus(another.copy(spoilerText = "Warning", sensitive = true))
        component.updateStatus(another)
        component.onSection(Section.Posts)
        component.onLoadMore()
        assertThat(state.statuses.single().spoilerText).isEqualTo("Warning")
        assertThat(state.statuses.single().sensitive).isTrue()
        component.onStatusClick(post.id)
        assertThat(componentOutput).isEmpty()
        verifySuspend(exactly(1)) { api.getTrendingStatuses(0, 20) }
    }

    @Test
    fun versionLookupFailureAllowsExplicitRetryUnlessUnauthorized() = runTest {
        versionError = offline
        component.onSection(Section.Links)
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        versionError = null
        component.onRetry()
        assertThat(state.links).isEqualTo(listOf(link))
        assertThat(state.canOpenLink).isTrue()
        versionError = TackleException.RemoteServerException(null, 401, null)
        component.onRefresh()
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        assertThat(componentOutput.single() is ComponentOutput.Common.ErrorCaught).isTrue()
    }

    @Test
    fun openingAndAppendingRetryTheFailedCapabilityLookupWithoutLosingCursor() = runTest {
        everySuspend { api.getLinkTimeline(url, null, 20) } returns StatusPage(listOf(post), "cursor")
        everySuspend { api.getLinkTimeline(url, "cursor", 20) } returns StatusPage(emptyList(), null)
        component.onSection(Section.Links)
        versionError = offline
        component.onOpenLink(url)
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        versionError = null
        component.onRetry()
        versionError = offline
        component.onLoadMore()
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        assertThat(state.statuses).isEqualTo(listOf(post))
        versionError = null
        component.onRetry()
        assertThat(state.feedback).isNull()
        component.onCloseLink()
        assertThat(state.canOpenLink).isTrue()
        verifySuspend(exactly(1)) { api.getLinkTimeline(url, null, 20) }
        verifySuspend(exactly(1)) { api.getLinkTimeline(url, "cursor", 20) }
    }

    @Test
    fun notImplementedIsRememberedAfterAppendAndRefresh() = runTest {
        everySuspend { api.getTrendingLinks(0, 20) } returns List(20) { link }
        everySuspend { api.getTrendingLinks(20, 20) } returns listOf(link)
        everySuspend { api.getLinkTimeline(url, null, 20) } throws TackleException.RemoteServerException(null, 501, null)
        component.onSection(Section.Links)
        component.onOpenLink(url)
        assertThat(state.feedback).isEqualTo(Feedback.LINK_UNSUPPORTED)
        component.onCloseLink()
        component.onLoadMore()
        assertThat(state.canOpenLink).isFalse()
        component.onSelectArticle(url)
        component.onOpenLink(url)
        assertThat(component.onWebsite(requireNotNull(state.article))).isEqualTo(url)
        component.onRefresh()
        assertThat(state.canOpenLink).isFalse()
        verifySuspend(exactly(1)) { api.getLinkTimeline(url, null, 20) }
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
        assertThat(state.feedback).isEqualTo(Feedback.LINK_UNSUPPORTED)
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
    fun tagWriteIsSingleFlightAndAnExpiredSessionCannotPublishOrRetry() = runTest {
        val pending = CompletableDeferred<HashTag>()
        everySuspend { api.getTag(tag.name) } returns tag
        everySuspend { api.followTag(tag.name) } calls { pending.await() }
        component.onSection(Section.Tag(tag.name))
        component.onSetFollowing(true)
        component.onSetFollowing(true)
        component.onRetry()
        assertThat(state.busy).isTrue()
        activeSession = false
        pending.complete(tag.copy(following = true))
        component.onSetFollowing(true)
        component.onRetry()
        assertThat(changed).isEmpty()
        assertThat(state.tag).isNull()
        assertThat(state.busy).isFalse()
        verifySuspend(exactly(1)) { api.followTag(tag.name) }
    }

    @Test
    fun tagAppendRetrySurvivesChangingTabsAndKeepsServerOrder() = runTest {
        val tags = List(20) { tag.copy(name = "topic$it") }
        everySuspend { api.getTrendingTags(0, 20) } returns tags
        everySuspend { api.getTrendingTags(20, 20) } throws offline
        component.onRefresh()
        component.onLoadMore()
        component.onSection(Section.Links)
        component.onSection(Section.Tags)
        assertThat(state.tags).isEqualTo(tags)
        assertThat(state.feedback).isEqualTo(Feedback.LOAD_FAILED)
        everySuspend { api.getTrendingTags(20, 20) } returns listOf(tag)
        component.onRetry()
        assertThat(state.tags).isEqualTo(tags + tag)
        verifySuspend(exactly(2)) { api.getTrendingTags(20, 20) }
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
