@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.type.PreviewCardType
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Instance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class DiscoveryArticlesTest : PostCommandsFixture() {
    override var savedPreferences = UserPreferences()
    private val url = "http://News.example:8080/Story%2FOne?q=a+b&next=%23read#intro"
    private val article = PreviewCard(
        url, "River news", "", PreviewCardType.LINK, emptyList(), "Provider", "https://wrong.invalid/", "", 0, 0,
        "https://preview.invalid/article", "https://wrong.invalid/embed", "hidden",
    )
    private var articles = listOf(article)
    private var posts = listOf(other)
    private val links = mutableListOf<Int>()
    private val trends = mutableListOf<Int>()
    private val reads = mutableListOf<Pair<String, String?>>()
    private val sites = mutableListOf<String>()
    private val threads = mutableListOf<String>()
    private val images = mutableListOf<String>()
    private var timeline: suspend (String?) -> StatusPage = { StatusPage(posts, null) }
    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            sites += uri
        }
    }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base {
            override var token = base.token
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getPreferences() = savedPreferences
        override suspend fun publicFeedAccess() = PublicFeedAccess(local = false, remote = false)
        override suspend fun getPublicTimeline(
            local: Boolean?,
            remote: Boolean?,
            onlyMedia: Boolean?,
            maxId: String?,
            sinceId: String?,
            minId: String?,
            limit: Int?,
        ) = StatusPage(emptyList(), null)
        override suspend fun getStatus(id: String): Status {
            threads += id
            return other.copy(id = id)
        }
        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), emptyList())
    }

    override fun discoveryApi(default: DiscoveryApi) = object : DiscoveryApi by default {
        override suspend fun getTrendingLinks(offset: Int, limit: Int): List<PreviewCard> {
            links += offset
            return articles.drop(offset).take(limit)
        }

        override suspend fun getTrendingStatuses(offset: Int, limit: Int): List<Status> {
            trends += offset
            return posts.drop(offset).take(limit)
        }

        override suspend fun getLinkTimeline(url: String, maxId: String?, limit: Int): StatusPage {
            reads += url to maxId
            return timeline(maxId)
        }
    }

    private fun explore(
        version: Int = 7,
        narrow: Boolean = false,
        block: ComposeUiTest.(RootComponent) -> Unit,
    ) = mounted(sheet = narrow, version = version, dark = narrow, wrap = { content ->
        CompositionLocalProvider(LocalUriHandler provides browser, LocalImageRequestObserver provides { images.add(it) }) {
            content()
        }
    }) { root ->
        onNodeWithContentDescription("Explore").performClick()
        block(root)
        runOnIdle { assertTrue(calls.isEmpty() && reports.isEmpty()) }
    }

    private fun ComposeUiTest.openArticle(index: Int = 0) {
        onNodeWithTag("discovery.article.$index").requestFocus().key(Key.Enter)
        onNodeWithText("Open website").assertIsFocused()
    }

    private fun ComposeUiTest.openFeed() {
        onNodeWithText("Posts sharing this link").performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithContentDescription("Back to links").assertIsDisplayed()
    }

    @Test
    fun exactSiteAndFeedKeepSecondPageAnchorAndCursor() {
        articles = List(41) { article.copy(url = if (it == 22) url else "https://example.org/$it") }
        explore {
            onNodeWithText("Links").performClick()
            val list = onNodeWithTag("discovery.list")
            list.performScrollToIndex(20)
            onNodeWithText("Load more").performClick()
            list.performScrollToIndex(20)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val anchor = onNodeWithTag("discovery.article.20")
            val y = anchor.getUnclippedBoundsInRoot().top
            assertTrue(y < list.getUnclippedBoundsInRoot().top)
            openArticle(22)
            onNodeWithText(url).assertIsDisplayed()
            val stale = onNodeWithText("Open website").action()
            onNodeWithText("Open website").key(Key.Enter)
            onNodeWithTag("discovery.article.22").assertIsFocused()
            openArticle(22)
            runOnIdle {
                stale()
                assertEquals(listOf(url), sites)
                assertTrue(reads.isEmpty())
            }
            openFeed()
            onNodeWithContentDescription("Back to links").assertIsFocused().key(Key.Escape)
            onNodeWithTag("discovery.article.22").assertIsFocused()
            assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
            list.performScrollToIndex(40)
            onNodeWithText("Load more").performClick()
            runOnIdle {
                assertEquals(listOf(0, 20, 40), links)
                assertEquals(listOf<Pair<String, String?>>(url to null), reads)
            }
        }
    }

    @Test
    fun unsupportedServerOffersOnlyTheOriginalSiteAndHidesThumbnails() {
        savedPreferences = UserPreferences(expandMedia = "hide_all")
        val https = "https://Example.org/Read?q=x%2By#part"
        articles = listOf(article.copy(url = https))
        explore(version = 0, narrow = true) {
            onNodeWithText("Links").performClick()
            onNodeWithText("Link timelines aren’t available on this server.").assertIsDisplayed()
            openArticle()
            onNodeWithText("Posts sharing this link").assertDoesNotExist()
            onNodeWithText("Open website").key(Key.Escape)
            onNodeWithTag("discovery.article.0").assertIsFocused()
            openArticle()
            onNodeWithText("Open website").performClick()
            runOnIdle {
                assertEquals(listOf(https), sites)
                assertTrue(reads.isEmpty() && article.image !in images)
            }
        }
    }

    @Test
    fun forbiddenAndExpiredReturnWithoutRetry() = explore {
        onNodeWithText("Links").performClick()
        for (code in listOf(403, 404)) {
            timeline = { throw TackleException.RemoteServerException(null, code, null) }
            openArticle()
            openFeed()
            onNodeWithText("Posts for this link are no longer available.").assertIsDisplayed()
            onNodeWithText("Retry").assertDoesNotExist()
            onNodeWithText("Back to links").performClick()
            onNodeWithTag("discovery.article.0").assertIsFocused()
        }
        runOnIdle {
            assertEquals(List<Pair<String, String?>>(2) { url to null }, reads)
            assertTrue(sites.isEmpty())
        }
    }

    @Test
    fun explicitPageRetryIsSingleFlightAndLateResultCannotReplaceReopenedFeed() {
        val gate = CompletableDeferred<StatusPage>()
        timeline = {
            when (reads.size) {
                1 -> StatusPage(posts, "007")
                2 -> throw TackleException.RemoteServerException(null, 503, null)
                3 -> withContext(NonCancellable) { gate.await() }
                else -> StatusPage(listOf(own), null)
            }
        }
        explore {
            onNodeWithText("Links").performClick()
            openArticle()
            openFeed()
            onNodeWithText("Load more").performClick()
            onNodeWithText("Another post").assertIsDisplayed()
            val retry = onNodeWithText("Retry")
            val old = retry.action()
            runOnIdle { assertEquals(listOf(url to null, url to "007"), reads) }
            retry.requestFocus().key(Key.Enter)
            runOnIdle { old() }
            onNodeWithContentDescription("Back to links").performClick()
            openArticle()
            openFeed()
            runOnIdle {
                gate.complete(StatusPage(listOf(other.copy(contentAsPlainText = "Stale")), null))
                old()
                assertEquals(listOf(url to null, url to "007", url to "007", url to null), reads)
            }
            onNodeWithText("Original text").assertIsDisplayed()
            onNodeWithText("Stale").assertDoesNotExist()
        }
    }

    @Test
    fun threadBackRestoresClippedTrendingPostByIdAfterRemoval() = threadReturn(false)

    @Test
    fun threadBackRestoresClippedLinkPostByIdAfterRemoval() = threadReturn(true)

    private fun threadReturn(link: Boolean) {
        posts = List(40) { other.copy(id = "7$it", contentAsPlainText = "River $it", reblog = if (it == 22) own else null) }
        timeline = { cursor ->
            if (cursor == null) StatusPage(posts.take(20), "second") else StatusPage(posts.drop(20), null)
        }
        explore { root ->
            if (link) {
                onNodeWithText("Links").performClick()
                openArticle()
                openFeed()
            } else {
                onNodeWithText("Posts").performClick()
            }
            val main = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Main).component }
            val list = onNodeWithTag("discovery.list")
            list.performScrollToIndex(20)
            onNodeWithText("Load more").performClick()
            list.performScrollToIndex(20)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val anchor = onNodeWithTag("discovery.post.720")
            val y = anchor.getUnclippedBoundsInRoot().top
            assertTrue(y < list.getUnclippedBoundsInRoot().top)
            val target = onNodeWithTag("discovery.post.722")
            target.requestFocus().key(Key.Enter)
            list.assertDoesNotExist()
            runOnIdle { main.removeStatus(posts.first().id) }
            onNodeWithContentDescription("Close screen").performClick()
            target.assertIsFocused()
            assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
            runOnIdle {
                assertEquals(listOf(own.id), threads)
                if (link) assertEquals(listOf(url to null, url to "second"), reads)
                else assertEquals(listOf(0, 20), trends)
            }
        }
    }

    private fun match(action: FilterAction) = listOf(
        FilterResult(Filter("1", "Private", listOf(FilterContext.PUBLIC), null, action, emptyList(), emptyList()), emptyList(), emptyList()),
    )

    private fun ComposeUiTest.noSecrets() {
        for (unmerged in listOf(false, true)) {
            onAllNodesWithText("SECRET", substring = true, useUnmergedTree = unmerged).assertCountEquals(0)
            onAllNodesWithContentDescription("SECRET", substring = true, useUnmergedTree = unmerged).assertCountEquals(0)
        }
        runOnIdle { assertTrue(images.none { "SECRET" in it }) }
    }

    @Test
    fun bothFeedsGateBoostWarningsSensitivePhotosAndAltBeforeLoading() {
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "SECRET-full", "SECRET-preview", "", "SECRET-alt", "", null)
        val secret = other.copy(contentAsPlainText = "SECRET-text", mediaAttachments = listOf(image))
        posts = listOf(
            secret.copy(id = "1", spoilerText = "Results"),
            boost.copy(id = "2", reblog = secret, filtered = match(FilterAction.WARN)),
            secret.copy(id = "3", filtered = match(FilterAction.HIDE)),
            secret.copy(id = "4", contentAsPlainText = "Sensitive", sensitive = true),
            secret.copy(id = "5", contentAsPlainText = "Blurred", filtered = match(FilterAction.BLUR)),
            other.copy(id = "6", mediaAttachments = listOf(image.copy(previewUrl = "safe-preview", description = "Safe photo"))),
        )
        explore { root ->
            onNodeWithText("Posts").performClick()
            val main = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Main).component }
            repeat(2) { pass ->
                onNodeWithText("Results", substring = true).assertIsDisplayed()
                onNodeWithText("Hidden by your filters").assertIsDisplayed()
                onNodeWithTag("discovery.post.3").assertDoesNotExist()
                onNodeWithText("Sensitive").assertIsDisplayed()
                onNodeWithText("Blurred").assertIsDisplayed()
                onNodeWithContentDescription("Safe photo").assertIsDisplayed()
                runOnIdle { assertTrue("safe-preview" in images) }
                noSecrets()
                if (pass == 0) {
                    onNodeWithText("Links").performClick()
                    openArticle()
                    openFeed()
                }
            }
            runOnIdle {
                images.clear()
                main.updateStatus(posts.last().copy(filtered = match(FilterAction.WARN)))
            }
            onNodeWithContentDescription("Safe photo").assertDoesNotExist()
            onNodeWithContentDescription("Back to links").performClick()
            onNodeWithText("Posts").performClick()
            onNodeWithContentDescription("Safe photo").assertDoesNotExist()
            noSecrets()
            runOnIdle { assertTrue("safe-preview" !in images) }
        }
    }

    @Test
    fun preferencesCloseWarningBeforePendingPageReturns() {
        savedPreferences = UserPreferences(expandSpoilers = true, expandMedia = "show_all")
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "SECRET-full", "SECRET-preview", "", "SECRET-alt", "", null)
        val warned = other.copy(
            contentAsPlainText = "SECRET-body", mediaAttachments = listOf(image), spoilerText = "Forecast", sensitive = true,
        )
        val gate = CompletableDeferred<StatusPage>()
        timeline = { if (it == null) StatusPage(listOf(warned), "older") else gate.await() }
        explore { root ->
            onNodeWithText("Links").performClick()
            openArticle()
            openFeed()
            onNodeWithText("SECRET-body").assertIsDisplayed()
            onNodeWithContentDescription("SECRET-alt").assertIsDisplayed()
            onNodeWithText("Load more").performClick()
            runOnIdle {
                assertTrue("SECRET-preview" in images)
                images.clear()
                (root.childStack.value.active.instance as RootComponent.Child.Main).preferences.onUseServerPreferencesChange(false)
            }
            onNodeWithText("Forecast", substring = true).assertIsDisplayed()
            noSecrets()
            runOnIdle { gate.complete(StatusPage(listOf(warned.copy(id = "88")), null)) }
            onNodeWithTag("discovery.post.88").assertIsDisplayed()
            noSecrets()
        }
    }

    @Test
    fun removedTargetReturnsToNearestVisiblePostWithoutMovingAnchor() {
        posts = List(20) { other.copy(id = "8$it", contentAsPlainText = "City $it") }
        explore { root ->
            onNodeWithText("Posts").performClick()
            val main = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Main).component }
            val list = onNodeWithTag("discovery.list")
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val anchor = onNodeWithTag("discovery.post.80")
            val y = anchor.getUnclippedBoundsInRoot().top
            onNodeWithTag("discovery.post.82").requestFocus().key(Key.Enter)
            list.assertDoesNotExist()
            runOnIdle { main.removeStatus("82") }
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithTag("discovery.post.83").assertIsFocused()
            assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun boostRestrictionsAlsoProtectOriginalAndOtherBoostAcrossFeeds() {
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "SECRET-full", "SECRET-preview", "", "SECRET-alt", "", null)
        val warn = other.copy(id = "101", contentAsPlainText = "SECRET-body", mediaAttachments = listOf(image))
        val hide = warn.copy(id = "102")
        posts = listOf(
            boost.copy(id = "111", filtered = match(FilterAction.WARN), reblog = warn),
            boost.copy(id = "112", filtered = match(FilterAction.HIDE), reblog = hide),
        )
        timeline = { StatusPage(listOf(warn, hide, boost.copy(id = "113", reblog = warn), boost.copy(id = "114", reblog = hide)), null) }
        explore {
            onNodeWithText("Posts").performClick()
            noSecrets()
            onNodeWithText("Links").performClick()
            openArticle()
            openFeed()
            onNodeWithTag("discovery.post.101").assertIsDisplayed()
            onNodeWithTag("discovery.post.113").assertIsDisplayed()
            onNodeWithTag("discovery.post.102").assertDoesNotExist()
            onNodeWithTag("discovery.post.114").assertDoesNotExist()
            noSecrets()
        }
    }

    @Test
    fun publicFeedShortcutKeepsBoostRestrictionsAndTombstonesAcrossVisits() {
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "SECRET-full", "SECRET-preview", "", "SECRET-alt", "", null)
        val warn = other.copy(id = "101", contentAsPlainText = "SECRET-body", mediaAttachments = listOf(image))
        val hide = warn.copy(id = "102")
        val deleted = warn.copy(id = "103")
        posts = listOf(
            boost.copy(id = "111", filtered = match(FilterAction.WARN), reblog = warn),
            boost.copy(id = "112", filtered = match(FilterAction.HIDE), reblog = hide),
        )
        explore { root ->
            onNodeWithText("Posts").performClick()
            onNodeWithTag("discovery.post.111").assertIsDisplayed()
            noSecrets()
            runOnIdle {
                (root.childStack.value.active.instance as RootComponent.Child.Main).component.removeStatus(deleted.id)
                posts = listOf(warn, hide, deleted)
            }
            onNodeWithContentDescription("Publications").performClick()
            repeat(2) {
                onNodeWithText("Trending posts").performClick()
                onNodeWithTag("discovery.post.101").assertIsDisplayed()
                onNodeWithTag("discovery.post.102").assertDoesNotExist()
                onNodeWithTag("discovery.post.103").assertDoesNotExist()
                noSecrets()
                runOnIdle { assertTrue(systemBack.back()) }
                onNodeWithText("Trending posts").assertIsDisplayed()
            }
            assertEquals(listOf(0, 0, 0), trends)
        }
    }

    @Test
    fun replacedTokenIgnoresLateUnauthorizedResult() {
        val gate = CompletableDeferred<StatusPage>()
        timeline = { withContext(NonCancellable) { gate.await() } }
        explore { root ->
            onNodeWithText("Links").performClick()
            openArticle()
            openFeed()
            runOnIdle {
                assertEquals(listOf<Pair<String, String?>>(url to null), reads)
                account.token = "replacement"
                gate.completeExceptionally(com.sedsoftware.tackle.domain.TackleException.RemoteServerException(null, 401, null))
            }
            runOnIdle {
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                assertEquals("replacement", account.token)
            }
        }
    }

    @Test
    fun changedOwnerDropsPendingPageAndInvalidatesRetainedPostAction() {
        val gate = CompletableDeferred<StatusPage>()
        timeline = { if (it == null) StatusPage(posts, "next") else gate.await() }
        explore {
            onNodeWithText("Links").performClick()
            openArticle()
            openFeed()
            val open = onNodeWithTag("discovery.post.40").action()
            onNodeWithText("Load more").performClick()
            runOnIdle {
                account.ownId = "replacement"
                gate.complete(StatusPage(listOf(own), null))
                open()
            }
            onNodeWithText("Another post").assertDoesNotExist()
            onNodeWithText("Original text").assertDoesNotExist()
            onNodeWithText(url).assertDoesNotExist()
            runOnIdle { assertTrue(threads.isEmpty()) }
        }
    }
}
