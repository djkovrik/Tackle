package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.onNodeWithTag
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.CollectionsPage
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.root.integration.RootComponentDefault
import java.lang.reflect.Proxy
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
class SafetyNavigationTest : NavigationTestSession() {
    @Test
    fun preferencesSurviveClosingAndReopeningTheScreen() = withProfile {
        onNodeWithText("App settings").performScrollTo().performClick()
        onNodeWithTag("preferences.toggle").assertIsOn().performClick()
        onNodeWithTag("preferences.privacy").performScrollTo().performClick()
        onNodeWithTag("preferences.clear").performScrollTo().performClick()
        onNodeWithTag("preferences.confirm").performClick()
        onNodeWithTag("preferences.cleared").performScrollTo().assertIsDisplayed()
        repeat(2) { onNodeWithTag("preferences.back").performClick() }
        onNodeWithText("App settings").performScrollTo().performClick()
        onNodeWithTag("preferences.toggle").assertIsOff()
    }

    @Test
    fun signedInProfileOpensFiltersAndBlockedAccounts() = withProfile {
        onNodeWithText("Content filters").performScrollTo().performClick()
        onNodeWithText("New filter").performClick()
        onNodeWithText("Filter name").performTextInput("Sports")
        onNodeWithText("Blur media").performScrollTo().assertIsDisplayed()
        onNodeWithText("Save").assertIsDisplayed().performClick()
        onNodeWithText("Add keyword").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("New filter").assertIsDisplayed()
        // Wait for the toolbar's clickableOnce debounce before leaving the list.
        mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Mutes and blocks").performScrollTo().performClick()
        onNodeWithTag("moderation-BLOCKED").performClick()
        onNodeWithText("@alex@example.org").assertIsDisplayed()
    }

    @Test
    fun lookingUpAnAccountOffersMuteAndReport() = withProfile {
        onNodeWithText("Find by address").performScrollTo().performClick()
        onNodeWithText("Account address").performScrollTo().performTextInput("alex@example.org")
        onNodeWithText("Find profile").performScrollTo().performClick()
        onNodeWithContentDescription("Profile actions").performClick()
        onNodeWithText("Account safety").performClick()
        onNodeWithTag("moderation-MUTE_WITH_NOTIFICATIONS").performScrollTo().performClick()
        onNodeWithTag("moderation-MUTE_WITH_NOTIFICATIONS").assertIsSelected()
        onNodeWithTag("moderation-report").performScrollTo().performClick()
        onNodeWithText("Spam").performClick()
        onNodeWithText("Send report").performClick()
        onNodeWithTag("report-target").performScrollTo().assertIsDisplayed()
        onNodeWithText("No posts attached").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun revealFilteredPostAndOpenReportWithOriginalSelected() = withSession {
        onNodeWithText("Sports").assertIsDisplayed()
        onNodeWithContentDescription("Post actions").assertDoesNotExist()
        onNodeWithText("Show").performClick()
        onNodeWithContentDescription("Post actions").performClick()
        onNodeWithText("Report post").performScrollTo().performClick()
        onNodeWithTag("report-list").performScrollToIndex(1)
        onNodeWithTag("report-posts").performClick()
        onNodeWithTag("report-list").performScrollToIndex(2)
        onNodeWithText("Original post #42").performScrollTo().assertIsOn()
    }

    @Test
    fun removingAFavouriteUpdatesTheHomeCard() = withSession(library = true) {
        onNodeWithContentDescription("Remove from favourites").assertIsDisplayed()
        openHomeSection("Favourites")
        onNodeWithText("Favourites").assertIsDisplayed()
        onNodeWithContentDescription("Remove from favourites").performClick()
        onNodeWithText("No favourites yet.", substring = true).assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithContentDescription("Add to favourites").assertIsDisplayed()
    }

    @Test
    fun unbookmarkViaSavedPostMenuUpdatesTheHomeMenu() = withSession(library = true) {
        openHomeSection("Bookmarks")
        onNodeWithText("Bookmarks").assertIsDisplayed()
        onNodeWithContentDescription("Post actions").performClick()
        onNodeWithText("Unbookmark").performClick()
        onNodeWithText("No bookmarks yet.", substring = true).assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithContentDescription("Post actions").performClick()
        onNodeWithText("Bookmark").assertIsDisplayed()
    }

    @Test
    fun listsOpenMembersAndAnEmptyTimelineFromHome() = withSession {
        openHomeSection("Lists")
        onNodeWithText("Manage").performClick()
        onNodeWithText("Members").performClick()
        onNodeWithTag("member-remove-2").performClick()
        onNodeWithTag("member-confirm").performClick()
        onNodeWithText("No members yet").assertIsDisplayed()
        onNodeWithTag("lists-back").performClick()
        onNodeWithText("Friends").performClick()
        onNodeWithText("No posts in this list yet.").assertIsDisplayed()
        onNodeWithText("Friends").assertIsDisplayed()
    }

    @Test
    fun listEditorCreatesRenamesAndConfirmsDeletion() = withSession {
        openHomeSection("Lists")
        onNodeWithContentDescription("New list").performClick()
        onNodeWithTag("list-name").performTextInput("Nature")
        onNodeWithTag("list-policy").performScrollTo().performClick()
        onNodeWithTag("list-policy-NONE").performScrollTo().performClick()
        onNodeWithTag("list-exclusive").performScrollTo().performClick()
        onNodeWithTag("list-save").performClick()
        onNodeWithText("Manage").performClick()
        onNodeWithContentDescription("Edit Nature").performScrollTo().performClick()
        onNodeWithTag("list-name").performTextReplacement("Birds")
        onNodeWithTag("list-save").performClick()
        onNodeWithContentDescription("Edit Birds").performScrollTo().performClick()
        onNodeWithTag("list-name").performTextReplacement("Unsaved")
        onNodeWithTag("list-delete").performScrollTo().performClick()
        onNodeWithText("Delete “Birds”? You will still follow its members.").assertIsDisplayed()
        onNodeWithTag("list-confirm-delete").performClick()
        onNodeWithText("Birds").assertDoesNotExist()
        onNodeWithText("Friends").assertIsDisplayed()
    }

    @Test
    fun followedProfileCanJoinAndLeaveAList() = withProfile {
        onNodeWithText("Find by address").performScrollTo().performClick()
        onNodeWithText("Account address").performScrollTo().performTextInput("alex@example.org")
        onNodeWithText("Find profile").performScrollTo().performClick()
        onNodeWithContentDescription("Profile actions").performClick()
        onNodeWithText("Lists").performScrollTo().performClick()
        val membership = onNodeWithContentDescription("Membership in Friends")
        membership.assertIsOff().performClick()
        membership.assertIsOn().performClick()
        membership.assertIsOff()
    }

    @Test
    fun openPublicTimelinesFromMain() = withSession {
        onNodeWithContentDescription("Publications").performClick()
        for (tab in listOf("All", "Local", "Remote")) {
            onNodeWithText(tab).performClick().assertIsSelected()
            onNodeWithText("No public posts here yet.").assertIsDisplayed()
        }
    }

    @Test
    fun scheduledPostsReturnToTheSelectedRowAndMenuTrigger() {
        val writes = mutableListOf<String>()
        withSession(writes = writes, ids = 52 downTo 32) {
            onNodeWithText("Author 42").assertIsDisplayed()
            val authorIndex = (52 downTo 32).indexOf(47)
            onNode(hasScrollToIndexAction()).performScrollToIndex(authorIndex)
            val author = onNodeWithText("Author 47")
            val before = author.assertIsDisplayed().getUnclippedBoundsInRoot().top
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            openHomeSection("Scheduled")
            onNodeWithText("No scheduled posts").assertIsDisplayed()
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithContentDescription("Home menu").assertIsFocused()
            kotlin.test.assertEquals(before, author.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            kotlin.test.assertEquals(listOf("47"), writes)
        }
    }

    @Test
    fun homeRestoresTheServerRowBeforeSavingNewerVisiblePosts() {
        val writes = mutableListOf<String>()
        withSession(writes = writes, ids = 52 downTo 32) {
            onNodeWithText("Author 42").assertIsDisplayed()
            onNodeWithText("Author 52").assertDoesNotExist()
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            kotlin.test.assertTrue(writes.isEmpty())
            onNode(hasScrollToIndexAction()).performScrollToIndex(0)
            onNodeWithText("Author 52").assertIsDisplayed()
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            waitForIdle()
            kotlin.test.assertEquals(listOf("52"), writes)
        }
    }

    @Test
    fun clampedHomeRestorationDoesNotMarkNewerPostsAsRead() {
        val writes = mutableListOf<String>()
        withSession(writes = writes, ids = 43 downTo 42) {
            onNodeWithText("Author 43").assertIsDisplayed()
            onNodeWithText("Author 42").assertIsDisplayed()
            mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
            waitForIdle()
            kotlin.test.assertTrue(writes.isEmpty())
        }
    }

    private fun withProfile(block: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = withSession {
        onNodeWithContentDescription("Profile").performClick()
        block()
    }
}

@OptIn(ExperimentalTestApi::class)
class ExploreNavigationTest : NavigationTestSession() {
    @Test
    fun findPeopleOpensFreshAccountSearchWithoutReplayingPosts() {
        val writes = mutableListOf<String>()
        val requests = mutableListOf<SearchRequestBundle>()
        withSession(writes = writes, search = { request ->
            requests.add(request)
            Search(emptyList(), emptyList(), emptyList())
        }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput("cycling")
            onNode(hasText("Posts") and hasClickAction()).performClick().assertIsSelected()
            onNodeWithContentDescription("Search").performClick()
            onNodeWithText("No results").assertIsDisplayed()
            onNodeWithContentDescription("Home").performClick()
            onNodeWithText("Find people").performClick()
            onNodeWithText("cycling").assertDoesNotExist()
            onNodeWithText("No results").assertDoesNotExist()
            onNode(hasSetTextAction()).performTextInput("alex")
            onNode(hasText("People") and hasClickAction()).assertIsSelected()
            assertEquals(listOf(SearchRequestBundle("cycling", limit = 20, type = "statuses")), requests)
            assertEquals(emptyList(), writes)
        }
    }

    @Test
    fun exploreResolvesAnAddressAndReturnsToResultsFromTheProfile() {
        val requests = mutableListOf<SearchRequestBundle>()
        val alex = StatusPreviewStubs.status.account.copy(id = "2", acct = "alex@example.org", avatar = "", avatarStatic = "")
        withSession(search = { request ->
            requests.add(request)
            Search(listOf(alex), emptyList(), emptyList())
        }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput(alex.acct)
            waitForIdle()
            assertEquals(emptyList(), requests)
            onNodeWithContentDescription("Search").performClick()
            onNodeWithText("@alex@example.org").performClick()
            onNodeWithContentDescription("Profile actions").assertIsDisplayed()
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithText("@alex@example.org").assertIsDisplayed()
            assertEquals(listOf(SearchRequestBundle(alex.acct, resolve = true, limit = 20)), requests)
        }
    }

    @Test
    fun exploreLoadsMorePostsAndOpensTheThread() {
        val requests = mutableListOf<SearchRequestBundle>()
        val first = StatusPreviewStubs.status.copy(id = "41", contentAsPlainText = "First ride")
        val next = first.copy(id = "42", contentAsPlainText = "Second ride")
        withSession(search = { request ->
            requests.add(request)
            val post = if (request.offset == null) first else next
            Search(emptyList(), listOf(post), emptyList())
        }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput("ride")
            onNodeWithContentDescription("Search").performClick()
            onNodeWithContentDescription("All · Posts").assertDoesNotExist()
            onNode(hasText("Posts") and hasClickAction()).performClick()
            onNodeWithText("Load more").performScrollTo().performClick()
            onNodeWithText("First ride").assertIsDisplayed()
            onNodeWithText("Second ride").performScrollTo().performClick()
            onNodeWithText("Thread").assertIsDisplayed()
            onNodeWithText("Selected post").assertIsDisplayed()
            val query = SearchRequestBundle("ride", limit = 20)
            assertEquals(listOf(query, query.copy(type = "statuses"), query.copy(type = "statuses", offset = 20)), requests)
        }
    }

    @Test
    fun exploreOpensTheHashtagTimelineAfterKeyboardSubmit() {
        val tag = HashTag("cycling", "https://example.org/tags/cycling", emptyList(), false, true, true, false)
        withSession(search = { Search(emptyList(), emptyList(), listOf(tag)) }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput("cycling")
            onNodeWithText("Tags").performClick()
            onNode(hasSetTextAction()).performImeAction()
            onNodeWithText("#cycling").performClick()
            onNodeWithContentDescription("Close screen").assertIsDisplayed()
            onNodeWithText("#cycling").assertIsDisplayed()
            onNode(hasSetTextAction()).assertDoesNotExist()
        }
    }

    @Test
    fun exploreRetriesAndCanSwitchAnEmptySearchToPosts() {
        val requests = mutableListOf<SearchRequestBundle>()
        withSession(search = { request ->
            requests.add(request)
            if (requests.size == 1) {
                throw TackleException.RemoteServerException(null, java.net.HttpURLConnection.HTTP_UNAVAILABLE, "Offline")
            }
            Search(emptyList(), emptyList(), emptyList())
        }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput("cycling")
            onNodeWithContentDescription("Search").performClick()
            onNodeWithText("Retry").performClick()
            onNodeWithText("No results").assertIsDisplayed()
            onNode(hasText("Posts") and hasClickAction()).performClick()
            onNodeWithText("No results").assertIsDisplayed()
            onNodeWithText("Your server may limit full-text search", substring = true).assertIsDisplayed()
            onNodeWithContentDescription("Clear search").performClick()
            onNodeWithText("No results").assertDoesNotExist()
            val first = SearchRequestBundle("cycling", limit = 20)
            assertEquals(listOf(first, first, first.copy(type = "statuses")), requests)
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class DiscoveryNavigationTest : NavigationTestSession() {
    @Test
    fun resolveExactCollectionUrlOpenDetailsAndReturnToResult() {
        val url = "https://remote.example/@alex/collections/984"
        val requests = mutableListOf<SearchRequestBundle>()
        withSession(version = 10, search = { request ->
            requests.add(request)
            val result = AccountCollection("7", "2", "Trail guides", url = url)
            Search(emptyList(), emptyList(), emptyList(), listOf(result))
        }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput(url)
            onNodeWithContentDescription("Search").performClick()
            onNodeWithText("Trail guides").performClick()
            onNodeWithText("Details from the local instance").assertIsDisplayed()
            onNodeWithText("Leave collection").assertIsDisplayed()
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithText("Trail guides").assertIsDisplayed()
            assertEquals(listOf(SearchRequestBundle(url, resolve = true, limit = 20)), requests)
        }
    }

    @Test
    fun blockedMemberIsGoneWhenReturningFromSafetyToCollection() = withSession(version = 10) {
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithText("Collections").performScrollTo().performClick()
        onNodeWithText("Weekend rides").performClick()
        onNodeWithText("@alex@example.org").performScrollTo().performClick()
        onNodeWithContentDescription("Profile actions").performClick()
        onNodeWithText("Account safety").performClick()
        onNodeWithTag("moderation-BLOCK").performScrollTo().performClick()
        onNodeWithTag("moderation-confirm").performClick()
        onNodeWithTag("moderation-UNBLOCK").performScrollTo().assertIsDisplayed()
        onNodeWithTag("moderation-back").performClick()
        mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Weekend rides").assertIsDisplayed()
        onNodeWithText("@alex@example.org").assertDoesNotExist()
    }

    @Test
    fun unsupportedServerDoesNotOfferCollectionsEvenIfSearchContainsOne() {
        withSession(search = {
            Search(emptyList(), emptyList(), emptyList(), listOf(AccountCollection("7", "2", "Trail guides")))
        }) {
            onNodeWithContentDescription("Explore").performClick()
            onNode(hasSetTextAction()).performTextInput("https://remote.example/@alex/collections/984")
            onNodeWithContentDescription("Search").performClick()
            onNodeWithText("No results").assertIsDisplayed()
            onNodeWithText("Trail guides").assertDoesNotExist()
            onNodeWithContentDescription("Profile").performClick()
            onNodeWithText("Collections").assertDoesNotExist()
            onNodeWithText("Followed hashtags").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun trendingTagOpensFollowControlAndSuggestionsCanBeDismissed() = withSession {
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("#cycling").performClick()
        onNodeWithText("Follow").performClick()
        onNodeWithText("Unfollow").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("People").performClick()
        onNodeWithText("Who to follow").assertIsSelected()
        onNodeWithContentDescription("Hide suggestion for @alex@example.org").performClick()
        onNodeWithText("Nothing to show yet").assertIsDisplayed()
        onNode(hasText("Directory") and hasClickAction()).performClick()
        onNodeWithTag("directory.filters").performClick()
        onNodeWithText("Local only").performClick()
        onNodeWithText("Apply").performClick()
        onNodeWithText("@alex@example.org").performClick()
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
    }

    @Test
    fun profileCollectionFormSurvivesInvalidInputAndMissingConsentBlocksAdding() = withSession(version = 10) {
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithText("Collections").performScrollTo().performClick()
        onNodeWithContentDescription("Create collection").performClick()
        val name = onNodeWithTag("collection.name")
        val tooLong = "a".repeat(41)
        name.performTextInput(tooLong)
        onNodeWithText("Create").assertIsNotEnabled()
        onNodeWithText("Remove extra characters").assertIsDisplayed()
        name.performTextReplacement("Friends")
        onNodeWithText("Create").performClick()
        onNodeWithText("Manage").performClick()
        onNodeWithText("Add account").performScrollTo().performClick()
        onNodeWithTag("picker.address").performScrollTo().performTextInput("alex@example.org")
        onNodeWithTag("picker.search").performScrollTo().performClick()
        onNodeWithText("This account has not granted permission to be featured.").performScrollTo().assertIsDisplayed()
        onNodeWithTag("picker.action").assertDoesNotExist()
    }
}

@OptIn(ExperimentalTestApi::class)
abstract class NavigationTestSession {
    protected lateinit var systemBack: BackDispatcher
        private set

    protected data class Credentials(val id: String, val token: String, val username: String)
    protected open val credentials = Credentials(id = "1", token = "test", username = "me")
    protected open fun cachedInstances(instance: Instance): kotlinx.coroutines.flow.Flow<Instance> = flowOf(instance)
    protected open val savedPreferences = UserPreferences()
    protected open val mainDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Unconfined
    protected open fun collectionsApi(default: CollectionsApi): CollectionsApi = default
    protected open fun authorizedApi(default: AuthorizedApi): AuthorizedApi = default
    protected open fun unauthorizedApi(default: UnauthorizedApi): UnauthorizedApi = default

    protected fun withSession(
        library: Boolean = false,
        version: Int? = 5,
        writes: MutableList<String>? = null,
        ids: IntProgression = IntRange.EMPTY,
        search: ((SearchRequestBundle) -> Search)? = null,
        block: androidx.compose.ui.test.ComposeUiTest.() -> Unit,
    ) = runComposeUiTest {
        val lifecycle = LifecycleRegistry()
        val root = runOnUiThread { createRoot(lifecycle, library, writes, ids, search, version).also { lifecycle.resume() } }
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.ENGLISH)
            setContent {
                // Render the bundled sample instead of downloading avatars.
                CompositionLocalProvider(LocalInspectionMode provides true) { TackleTheme { RootContent(root) } }
            }
            block()
        } finally {
            Locale.setDefault(locale)
            runOnUiThread { lifecycle.destroy() }
        }
    }

    protected open fun testSettings(instance: Instance, own: Account): TackleSettings = fake<TackleSettings>(
            "getDeletionStep" to 0,
            "getDomainNormalized" to "https://example.org", "getDomainShort" to instance.domain,
            "getToken" to credentials.token, "getOwnUsername" to own.acct, "getOwnId" to own.id, "getOwnAvatar" to "",
            "getUseServerPreferences" to true, "getPreferences" to savedPreferences,
            "getEmojiLastCachedTimestamp" to "2020-01-01", "setEmojiLastCachedTimestamp" to Unit,
            "getRecentLanguageCodes" to emptyList<String>(),
            "getLastSelectedLanguageCode" to "", "getLastSelectedLanguageName" to "",
            "setUseServerPreferences" to Unit, "setPreferences" to Unit,
            "setOwnAvatar" to Unit, "setOwnUsername" to Unit, "setOwnId" to Unit,
        )

    protected open val editorEmojis: List<com.sedsoftware.tackle.domain.model.CustomEmoji> = emptyList()

    protected open fun oauth(api: com.sedsoftware.tackle.domain.api.OAuthApi) = api

    private fun testDatabase(instance: Instance): TackleDatabase = fake(
        "getCachedInstanceInfo" to cachedInstances(instance), "cacheInstanceInfo" to Unit,
        "observeEmojis" to flowOf(editorEmojis.groupBy { it.category }), "insertEmojis" to Unit,
        "findEmoji" to flowOf(editorEmojis),
    )

    protected open val editorLocales = listOf(AppLocale("English", "en"))

    protected open fun testTools(): TacklePlatformTools = fake(
        "getSupportsFirebaseDeletion" to false, "imageCacheBytes" to 0L,
        "getCurrentLocale" to AppLocale("English", "en"), "clearImageCaches" to Unit,
        "getAvailableLocales" to editorLocales,
    )

    protected open fun discoveryApi(default: DiscoveryApi): DiscoveryApi = default

    protected var retainedRoot: com.arkivanov.essenty.instancekeeper.InstanceKeeperDispatcher? = null

    protected fun createHomeRoot(
        lifecycle: LifecycleRegistry,
        keeper: StateKeeperDispatcher = StateKeeperDispatcher(),
        version: Int = HOME_API_VERSION,
    ): RootComponentDefault = createRoot(lifecycle, false, null, IntRange.EMPTY, null, version, keeper)

    private fun ownAccount() = StatusPreviewStubs.status.account.copy(
        id = credentials.id, acct = credentials.username, avatar = "", avatarStatic = "",
    )

    private fun rootContext(lifecycle: LifecycleRegistry, keeper: StateKeeperDispatcher) =
        retainedRoot?.let { DefaultComponentContext(lifecycle, stateKeeper = keeper, backHandler = systemBack, instanceKeeper = it) }
            ?: DefaultComponentContext(lifecycle, stateKeeper = keeper, backHandler = systemBack)

    private fun navigationDispatchers() = object : TackleDispatchers {
        override val main = mainDispatcher
        override val io = Dispatchers.Unconfined
        override val unconfined = Dispatchers.Unconfined
    }

    private fun createRoot(
        lifecycle: LifecycleRegistry,
        library: Boolean,
        writes: MutableList<String>?,
        ids: IntProgression,
        search: ((SearchRequestBundle) -> Search)?,
        version: Int?,
        keeper: StateKeeperDispatcher = StateKeeperDispatcher(),
    ): RootComponentDefault {
        val own = ownAccount()
        val config = Instance.Config(mastodonApiVersion = version, statuses = Instance.Config.Statuses(maxCharacters = 500))
        val instance = Instance("example.org", config = config)
        val settings = testSettings(instance, own)
        val other = own.copy(id = "2", acct = "alex@example.org", header = "", headerStatic = "")
        val flags = SafetyRelationship(other.id, false, false, false, false)
        val warning = Filter("1", "Sports", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val post = StatusPreviewStubs.status.copy(
            id = "42", account = other, favourited = library, bookmarked = library,
            filtered = if (library) emptyList() else listOf(FilterResult(warning, emptyList(), emptyList())),
        )
        val rows = if (writes == null) listOf(post) else ids.map { id ->
            post.copy(id = id.toString(), account = other.copy(displayName = "Author $id"), filtered = emptyList())
        }
        val friends = MastodonList("7", "Friends", ListRepliesPolicy.LIST, false)
        val nature = MastodonList("8", "Nature", ListRepliesPolicy.NONE, true)
        val api = fake<AuthorizedApi>(
            "getLists" to listOf(friends),
            "getList" to friends,
            "getAccountLists" to emptyList<Any>(),
            "getListAccounts" to AccountPage(listOf(other), null),
            "addListAccounts" to Unit,
            "removeListAccounts" to Unit,
            "getListTimeline" to StatusPage(emptyList(), null),
            "createList" to nature,
            "updateList" to nature.copy(title = "Birds"),
            "deleteList" to Unit,
            "getPreferences" to UserPreferences(expandSpoilers = true, expandMedia = "show_all"),
            "lookupAccount" to other,
            "getAccount" to other,
            "accountStatuses" to StatusPage(emptyList(), null),
            "getStatus" to post,
            "getStatusContext" to StatusContext(emptyList(), emptyList()),
            "getRelationships" to listOf(Relationship(other.id, following = true)),
            "getFamiliarFollowers" to emptyList<Any>(),
            "getSafetyRelationship" to flags,
            "setAccountBlocked" to flags.copy(blocking = true),
            "muteAccount" to flags.copy(muting = true, mutingNotifications = true),
            "getRules" to emptyList<Any>(),
            "reportStatuses" to StatusPage(emptyList(), null),
            "createFilter" to warning,
            "verifyCredentials" to own,
            "getMarker" to Marker("42", 1),
            "getPublicTimeline" to StatusPage(emptyList(), null),
            "publicFeedAccess" to null,
            "getHashTagTimeline" to StatusPage(emptyList(), null),
            "favourites" to StatusPage(listOf(post), null),
            "bookmarks" to StatusPage(listOf(post), null),
            "unfavouriteStatus" to post.copy(favourited = false),
            "unbookmarkStatus" to post.copy(bookmarked = false),
            "getScheduledStatuses" to ScheduledStatusPage(emptyList(), null),
            "getHomeTimeline" to StatusPage(rows, null),
            "getProfileLocked" to false,
            "getFilters" to emptyList<Any>(),
            "getMutes" to AccountPage(emptyList(), null),
            "getBlocks" to AccountPage(listOf(other), null),
            writes = writes,
            search = search,
        )
        val publicApi = fake<UnauthorizedApi>("getServerInfo" to instance, "getServerEmojis" to editorEmojis)
        val tag = HashTag("cycling", "https://example.org/tags/cycling", emptyList(), false, true, true, false)
        val details = AccountCollection(
            "7", other.id, "Trail guides", "Details from the local instance",
            items = listOf(CollectionItem("3", own.id, "accepted")), accounts = listOf(other, own),
        )
        val discovery = fake<DiscoveryApi>(
            "getTrendingTags" to listOf(tag), "getTag" to tag, "followTag" to tag.copy(following = true),
            "getDirectory" to listOf(other), "getSuggestions" to listOf(other), "dismissSuggestion" to Unit,
        )
        val mine = AccountCollection(
            "8", own.id, "Weekend rides", items = listOf(CollectionItem("44", other.id, "accepted")), accounts = listOf(other),
        )
        val collections = fake<CollectionsApi>(
            "getCollection" to if (search == null) mine else details,
            "getCollections" to CollectionsPage(listOf(mine), null),
            "createCollection" to AccountCollection("9", own.id, "Friends"),
        )
        systemBack = BackDispatcher()
        return RootComponentDefault(
            rootContext(lifecycle, keeper),
            DefaultStoreFactory(), unauthorizedApi(publicApi), authorizedApi(api),
            discoveryApi(discovery), collectionsApi(collections), oauth(fake()), testDatabase(instance), settings, testTools(), navigationDispatchers(),
        )
    }

    // Compose 1.8.2 cannot infer stability for the mock classes generated by Mokkery in desktopTest.
    private inline fun <reified T> fake(
        vararg replies: Pair<String, Any?>,
        writes: MutableList<String>? = null,
        noinline search: ((SearchRequestBundle) -> Search)? = null,
    ): T {
        val responses = replies.toMap()
        return Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            if (method.name == "search" && search != null) {
                search(args[0] as SearchRequestBundle)
            } else if (method.name == "saveMarker" && writes != null) {
                val id = args[1] as String
                writes.add(id)
                Marker(id, 2)
            } else responses.getValue(method.name)
        } as T
    }
}

private const val HOME_API_VERSION = 5
