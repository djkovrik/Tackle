@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

abstract class PostCommandsFixture : NavigationTestSession() {
    // Inspect late callbacks while their old route is still mounted. Advance separately
    // to check the replacement, without racing the JVM timer on a background thread.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    protected val visitClock = kotlinx.coroutines.test.UnconfinedTestDispatcher()
    override val mainDispatcher: kotlinx.coroutines.CoroutineDispatcher = visitClock

    protected val sample = StatusPreviewStubs.status
    protected val own = sample.copy(
        id = "41", account = sample.account.copy(id = credentials.id, acct = credentials.username, displayName = "Owner"),
        contentAsPlainText = "Original text", editedAt = null, editedAtPretty = null,
        quoteApproval = QuoteApproval(currentUser = "automatic"),
    )
    protected val other = own.copy(
        id = "40", account = sample.account.copy(id = "2", acct = "alex@example.org", displayName = "Alex"),
        contentAsPlainText = "Another post",
    )
    protected val boost = other.copy(id = "42", reblog = own)
    protected var nextPage: CompletableDeferred<StatusPage>? = null
    protected var rows = listOf(boost, own, other)
    protected var replies = listOf(boost, other)
    protected val bookmarks = mutableListOf<String>()
    protected val calls = mutableListOf<Pair<String, Boolean>>()
    private val reactionReads = mutableListOf<String>()
    protected val reports = mutableListOf<AccountReport>()
    protected val favourite = CompletableDeferred<Status>()
    protected var reconciliations = 0
    protected var response = CompletableDeferred<Unit>()

    protected lateinit var account: TackleSettings

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val defaults = super.testSettings(instance, own)
        account = object : TackleSettings by defaults {
            override var token = defaults.token
            override var ownId = own.id
            override var domainNormalized = defaults.domainNormalized
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getFavouritedBy(id: String, maxId: String?): AccountPage {
            reactionReads += id
            return AccountPage(emptyList(), null)
        }

        override suspend fun getMarker(timeline: MarkerTimeline): Marker? = null
        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) = Marker(lastReadId, 1)
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?): StatusPage =
            if (maxId == null) StatusPage(rows, nextPage?.let { "older" }) else requireNotNull(nextPage).await()
        override suspend fun favouriteStatus(id: String): Status = favourite.await()
        override suspend fun getStatus(id: String): Status {
            reconciliations++
            return rows.single { it.id == id }
        }
        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), replies)
        override suspend fun reportAccount(report: AccountReport) {
            reports.add(report)
        }

        override suspend fun bookmarkStatus(id: String) = other.also { bookmarks += id }

        override suspend fun deleteStatus(id: String, deleteMedia: Boolean) {
            calls.add(id to deleteMedia)
            response.await()
        }
    }

    protected fun ComposeUiTest.openReaderReactions(root: RootComponent, id: String) {
        trigger().performScrollTo().performClick()
        onNodeWithText("Edit").assertDoesNotExist()
        onNodeWithText("Delete").assertDoesNotExist()
        onNodeWithText("Boosted by").assertExists()
        onNodeWithText("Favourited by").performScrollTo().performClick()
        runOnIdle {
            val route = root.childStack.value.active.instance as RootComponent.Child.Reactions
            assertTrue(!route.component.model.value.reblogs)
            assertEquals(listOf(id), reactionReads)
            assertTrue(calls.isEmpty() && reports.isEmpty())
        }
    }

    protected fun ComposeUiTest.verifyCancellation() {
        val menu = trigger()
        onAllNodesWithContentDescription("Share")[0].requestFocus().key(Key.Tab)
        menu.assertIsFocused().key(Key.Enter)
        onNodeWithText("Edit").assertIsFocused().key(Key.Escape)
        menu.assertIsFocused()
        confirmDialog()
        menu.performTouchInput { click() }
        onNodeWithText("Delete post?").assertDoesNotExist()
        menu.assertIsFocused()
        runOnIdle { assertTrue(calls.isEmpty()) }
        for (key in listOf(Key.Enter, Key.Escape, Key.Back)) {
            confirmDialog()
            onNodeWithText("Cancel").assertIsFocused().key(key)
            onNodeWithText("Delete post?").assertDoesNotExist()
            menu.assertIsFocused()
            runOnIdle { assertTrue(calls.isEmpty()) }
        }
    }

    protected fun ComposeUiTest.failAndRetry() {
        val menu = trigger()
        val original = onAllNodesWithText("Original text")
        val offset = original[0].getUnclippedBoundsInRoot().top
        confirmDialog()
        onNodeWithText("Cancel").key(Key.Tab)
        val delete = onNodeWithText("Delete").assertIsFocused()
        val obsolete = delete.action()
        delete.performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Enter)
        }
        original.assertCountEquals(2)
        runOnIdle {
            assertEquals(listOf(own.id to true), calls)
            response.completeExceptionally(IllegalStateException("test failure"))
        }
        onNodeWithText("Could not delete post.").assertIsDisplayed()
        original.assertCountEquals(2)
        assertEquals(offset, original[0].getUnclippedBoundsInRoot().top)
        menu.assertIsFocused()
        confirmDialog()
        runOnIdle {
            response = CompletableDeferred()
            obsolete()
            assertEquals(listOf(own.id to true), calls)
        }
        onNodeWithText("Delete").performClick()
        original.assertCountEquals(2)
        runOnIdle { assertEquals(List(2) { own.id to true }, calls) }
    }

    protected fun RootComponent.assertSavingTwice() {
        repeat(2) {
            windowClose.request { error("closed during an active write") }
            assertEquals(com.sedsoftware.tackle.root.WindowClose.Prompt.Saving, windowClose.prompt.value)
        }
    }

    protected fun RootComponent.assertNoQueuedExit() {
        assertEquals(com.sedsoftware.tackle.root.WindowClose.Prompt.Idle, windowClose.prompt.value)
    }

    protected fun ComposeUiTest.trigger(index: Int = 0) = onAllNodesWithContentDescription("Post actions")[index]

    protected fun ComposeUiTest.confirmDialog(index: Int = 0) {
        trigger(index).requestFocus().key(Key.Enter)
        onNodeWithText("Edit").assertIsFocused().key(Key.MoveEnd)
        onNodeWithText("Delete").assertIsFocused().assertIsDisplayed().key(Key.Enter)
        onNodeWithText("Delete post?").assertIsDisplayed()
        onNodeWithText("This cannot be undone.", substring = true).assertIsDisplayed()
        onNodeWithText("Cancel").assertIsFocused()
    }

    protected fun ComposeUiTest.assertFocusedPost(text: String) {
        val focused = SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)
        onNode(focused and (hasText(text) or hasAnyDescendant(hasText(text)))).assertIsDisplayed()
    }

    protected fun SemanticsNodeInteraction.key(key: Key) = performKeyInput { pressKey(key) }

    protected fun SemanticsNodeInteraction.action() = checkNotNull(fetchSemanticsNode().config[SemanticsActions.OnClick].action)

    protected fun RootComponent.timeline() = (childStack.value.active.instance as RootComponent.Child.Main).component
        .childStack.value.active.instance.let { (it as MainComponent.Child.HomeTab).component.homeTimeline }

    protected fun mounted(
        sheet: Boolean = false,
        locale: Locale = Locale.ENGLISH,
        dark: Boolean = false,
        version: Int = 7,
        wrap: @Composable (@Composable () -> Unit) -> Unit = { it() },
        width: Float = if (sheet) 320f else 480f,
        lifecycle: LifecycleRegistry = LifecycleRegistry(),
        block: ComposeUiTest.(RootComponent) -> Unit,
    ) {
        val previous = Locale.getDefault()
        val size = Size(width, if (sheet) 640f else 1200f)
        val density = Density(1f, if (sheet) 1.6f else 1f)
        val presentation = if (sheet) MenuPresentation.Sheet else MenuPresentation.Dropdown
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = size, density = density) {
                val root = runOnUiThread { createHomeRoot(lifecycle, version = version).also { lifecycle.resume() } }
                val settings = FileKitDialogSettings.createDefault()
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalLifecycleOwner provides remember { TestAudioLifecycle() },
                            LocalInspectionMode provides true,
                            LocalFileKitDialogSettings provides settings,
                            LocalPostMenuPresentation provides presentation,
                        ) { TackleTheme(systemIsDark = dark) { wrap { RootContent(root) } } }
                    }
                    block(root)
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}

class RetainedPostCommandsTest : PostCommandsFixture() {
    @Test
    fun inactiveHomeRejectsRetainedCommandsIncludingDirectCalls() {
        rows = listOf(other)
        mounted { root ->
            trigger().performClick()
            val captured = onNodeWithText("Favourited by").action()
            val main = (root.childStack.value.active.instance as RootComponent.Child.Main).component
            val row = runOnIdle { root.timeline().items[other] }
            runOnIdle {
                main.onTabClick(com.sedsoftware.tackle.main.model.MainScreenTab.EXPLORE)
                captured()
                row.onMenuActionClick(com.sedsoftware.tackle.main.model.StatusContextAction.FAVOURITED_BY)
                row.onMenuActionClick(com.sedsoftware.tackle.main.model.StatusContextAction.BOOKMARK)
            }
            runOnIdle {
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                assertTrue(bookmarks.isEmpty())
            }
        }
    }

    @Test
    fun opaqueOriginalDeleteBlocksCloseWithoutQueuingExit() {
        rows = listOf(boost.copy(reblog = own.copy(id = "007-A")))
        mounted { root ->
            confirmDialog()
            onNodeWithText("Delete").performClick()
            runOnIdle {
                root.assertSavingTwice()
                response.complete(Unit)
            }
            runOnIdle {
                root.assertNoQueuedExit()
                assertEquals(listOf("007-A" to true), calls)
            }
        }
    }


    @Test
    fun tokenChangeCannotAuthorizeDeleteFromAnOldPrompt() = mounted {
        confirmDialog()
        val stale = onNodeWithText("Delete").action()
        runOnIdle {
            account.token = "replacement"
            stale()
            assertTrue(calls.isEmpty())
        }
    }
}

class PostCommandsTest : PostCommandsFixture() {
    @Test
    fun feedConfirmationDoesNotRemoveEitherCopyBeforeSuccess() = mounted { root ->
        val timeline = root.timeline()
        trigger().performClick()
        onNodeWithText("Edit").assertIsFocused()
        onNodeWithContentDescription("Home menu").performTouchInput { click() }
        trigger().assertIsFocused()
        verifyCancellation()
        failAndRetry()
        runOnIdle {
            assertEquals(rows, timeline.items.value.items)
            response.complete(Unit)
        }
        onNodeWithText("Original text").assertDoesNotExist()
        assertFocusedPost("Another post")
        runOnIdle { assertEquals(listOf(other.id), timeline.items.value.items.map { it.id }) }
    }

    @Test
    fun threadConfirmationUsesOriginalAndRemovesCopiesFromRetainedFeed() = mounted { root ->
        val timeline = root.timeline()
        onAllNodesWithText("Original text")[0].performClick()
        onNodeWithText("Selected post").assertIsDisplayed()
        verifyCancellation()
        failAndRetry()
        runOnIdle { response.complete(Unit) }
        assertFocusedPost("Another post")
        runOnIdle {
            val thread = (root.childStack.value.active.instance as RootComponent.Child.Thread).component
            assertEquals(listOf(other.id), thread.items.value.items.map { it.id })
            assertEquals(listOf(other.id), timeline.items.value.items.map { it.id })
        }
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Original text").assertDoesNotExist()
        onNodeWithText("Another post").assertIsDisplayed()
    }

    @Test
    fun deletingOnlyThreadPostFocusesUnavailableHeading() {
        rows = listOf(own)
        replies = emptyList()
        mounted {
            onNodeWithText("Original text").performClick()
            confirmDialog()
            onNodeWithText("Delete").performClick()
            runOnIdle { response.complete(Unit) }
            onNodeWithText("This post was deleted or is unavailable.").assertIsDisplayed().assertIsFocused()
        }
    }

    @Test
    fun concurrentConfirmationsFromTwoCopiesSendOneRequest() = mounted {
        confirmDialog()
        onNodeWithText("Delete").performClick()
        trigger(1).performClick()
        onNodeWithText("Delete").assertDoesNotExist()
        onNodeWithText("Edit").key(Key.Escape)
        runOnIdle {
            assertEquals(listOf(own.id to true), calls)
            response.complete(Unit)
        }
        onNodeWithText("Original text").assertDoesNotExist()
        assertFocusedPost("Another post")
    }

    @Test
    fun threadReplyDeletionLeavesSelectedPostAndFocusesFollowingReply() {
        rows = listOf(other, boost, own)
        val secondBoost = boost.copy(id = "43", account = other.account.copy(id = "3", displayName = "Sam"))
        replies = listOf(boost, secondBoost, other.copy(id = "39", contentAsPlainText = "Next reply"))
        mounted {
            onNodeWithText("Another post").performClick()
            onNodeWithText("Selected post").assertIsDisplayed()
            onAllNodesWithText("Original text").assertCountEquals(2)
            confirmDialog(index = 2)
            onNodeWithText("Delete").performClick()
            runOnIdle {
                assertEquals(listOf(own.id to true), calls)
                response.complete(Unit)
            }
            onNodeWithText("Original text").assertDoesNotExist()
            onNodeWithText("Selected post").assertIsDisplayed()
            assertFocusedPost("Next reply")
        }
    }

    @Test
    fun focusWaitsForAnInFlightPageAfterLastVisiblePostIsDeleted() {
        rows = listOf(own)
        nextPage = CompletableDeferred()
        mounted {
            confirmDialog()
            onNodeWithText("Delete").performClick()
            runOnIdle { response.complete(Unit) }
            onNodeWithText("Original text").assertDoesNotExist()
            onNodeWithText("No posts yet").assertDoesNotExist()
            runOnIdle { requireNotNull(nextPage).complete(StatusPage(listOf(other), null)) }
            assertFocusedPost("Another post")
        }
    }

    @Test
    fun rapidClicksOnLastPostOnlyDeleteOnceAndFocusEmptyFeed() {
        rows = listOf(own)
        mounted {
            confirmDialog()
            val click = onNodeWithText("Delete").action()
            runOnUiThread {
                click()
                click()
            }
            onNodeWithText("Original text").assertIsDisplayed()
            runOnIdle {
                assertEquals(listOf(own.id to true), calls)
                response.complete(Unit)
            }
            onNodeWithText("No posts yet").assertIsDisplayed().assertIsFocused()
            runOnIdle {
                click()
                assertEquals(listOf(own.id to true), calls)
            }
        }
    }

    @Test
    fun replacingBoostSourceInvalidatesEvenCapturedConfirmation() {
        rows = listOf(boost)
        mounted { root ->
            confirmDialog()
            val click = onNodeWithText("Delete").action()
            val replacement = own.copy(id = "39", contentAsPlainText = "Replacement")
            runOnIdle { root.timeline().updateStatus(boost.copy(reblog = replacement)) }
            onNodeWithText("Replacement").assertIsDisplayed()
            onNodeWithText("Delete post?").assertDoesNotExist()
            runOnIdle {
                click()
                assertTrue(calls.isEmpty())
            }
        }
    }

    @Test
    fun changingInstanceWithSameUserIdRejectsAnOpenDialog() = mounted {
        confirmDialog()
        runOnIdle { account.domainNormalized = "https://second.example" }
        onNodeWithText("Delete").performClick()
        onNodeWithText("Delete post?").assertDoesNotExist()
        runOnIdle { assertTrue(calls.isEmpty()) }
    }

    @Test
    fun retainedReaderCommandCannotNavigateAfterAccountChange() {
        rows = listOf(other)
        mounted { root ->
            trigger().performClick()
            val open = onNodeWithText("Favourited by").action()
            runOnIdle {
                account.ownId = "replacement"
                open()
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                assertTrue(calls.isEmpty() && reports.isEmpty())
            }
        }
    }

    @Test
    fun changingAccountOnSameInstanceRejectsAnOpenDialog() = mounted {
        confirmDialog()
        runOnIdle { account.ownId = "2" }
        onNodeWithText("Delete").performClick()
        onNodeWithText("Delete post?").assertDoesNotExist()
        runOnIdle { assertTrue(calls.isEmpty()) }
    }

    @Test
    fun narrowSheetSupportsKeyboardAndOpensReportForOriginalWithoutSending() {
        rows = listOf(boost.copy(reblog = other))
        mounted(sheet = true) {
            val menu = trigger().performScrollTo().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            menu.requestFocus().key(Key.Enter)
            onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Post actions")).assertExists()
            onNodeWithText("Delete").assertDoesNotExist()
            onNodeWithText("Edit").assertDoesNotExist()
            for (label in listOf("Bookmark", "Quotes", "Favourited by", "Boosted by", "Mute")) {
                onNodeWithText(label).assertHeightIsAtLeast(48.dp)
            }
            val first = onNodeWithText("Quote")
            first.assertIsFocused().key(Key.MoveEnd)
            val report = onNodeWithText("Report post")
            report.assertIsFocused().assertIsDisplayed().assertHeightIsAtLeast(48.dp).key(Key.MoveHome)
            first.assertIsFocused().assertIsDisplayed().key(Key.Escape)
            menu.assertIsFocused().performClick()
            report.performScrollTo().performClick()
            onNodeWithTag("report-list").performScrollToIndex(1)
            onNodeWithTag("report-posts").performClick()
            onNodeWithTag("report-list").performScrollToIndex(2)
            onNodeWithText("Original post #40").performScrollTo().assertIsOn()
            runOnIdle {
                assertTrue(calls.isEmpty())
                assertTrue(reports.isEmpty())
            }
        }
    }

    @Test
    fun tabSwitchAndViewerBackKeepSamePartialPostAndOffset() {
        val photos = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.take(2).mapIndexed { index, photo ->
            photo.copy(
                id = "photo-$index", url = "https://photos.example/full/$index", previewUrl = "https://photos.example/thumb/$index",
                description = "",
            )
        }
        rows = listOf(own.copy(mediaAttachments = photos)) + (40 downTo 25).map { other.copy(id = it.toString()) }
        mounted { root ->
            val author = onNodeWithText("Owner", useUnmergedTree = true)
            val top = author.getUnclippedBoundsInRoot().top
            onNode(hasScrollToIndexAction()).performMouseInput {
                moveTo(center)
                scroll(0.5f)
            }
            val offset = author.assertIsDisplayed().getUnclippedBoundsInRoot().top
            assertTrue(offset < top)
            onNodeWithContentDescription("Explore").performClick()
            onNodeWithContentDescription("Home").performClick()
            assertEquals(offset, author.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            onNodeWithContentDescription("Photo 2 of 2.").performTouchInput { click() }
            runOnIdle {
                val viewer = (root.childStack.value.active.instance as RootComponent.Child.ViewImage).component
                assertEquals(1, viewer.model.value.selectedIndex)
                assertEquals(photos, viewer.model.value.attachments)
                root.onBack()
            }
            onNodeWithText("Original text").assertIsDisplayed()
            assertEquals(offset, author.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        }
    }
}

class PostDeletionRaceTest : PostCommandsFixture() {
    @Test
    fun lateSuccessDoesNotRemoveTheNewAccountsPost() = mounted { root ->
        confirmDialog()
        onNodeWithText("Delete").performClick()
        runOnIdle {
            account.ownId = "replacement"
            response.complete(Unit)
        }
        onAllNodesWithText("Original text").assertCountEquals(2)
        runOnIdle {
            assertEquals(rows, root.timeline().items.value.items)
            assertEquals(listOf(own.id to true), calls)
        }
    }

    @Test
    fun threadDisposalDoesNotCancelPendingDeletionOrUnlockTheFeedCopy() = mounted {
        onAllNodesWithText("Original text")[0].performClick()
        confirmDialog()
        onNodeWithText("Delete").performClick()
        onNodeWithContentDescription("Close screen").performClick()
        trigger().performClick()
        onNodeWithText("Delete").assertDoesNotExist()
        onNodeWithText("Edit").key(Key.Escape)
        runOnIdle {
            assertEquals(listOf(own.id to true), calls)
            response.complete(Unit)
        }
        onNodeWithText("Original text").assertDoesNotExist()
        assertFocusedPost("Another post")
    }

    @Test
    fun replacingPendingRowKeepsOneRequestAcrossFeedAndThread() = mounted { root ->
        confirmDialog()
        onNodeWithText("Delete").performClick()
        runOnIdle { root.timeline().updateStatus(own.copy(favourited = true)) }
        onAllNodesWithText("Original text")[0].performClick()
        onNodeWithText("Selected post").assertIsDisplayed()
        trigger().performClick()
        onNodeWithText("Delete").assertDoesNotExist()
        onNodeWithText("Edit").key(Key.Escape)
        runOnIdle {
            assertEquals(listOf(own.id to true), calls)
            response.complete(Unit)
        }
        onNodeWithText("Original text").assertDoesNotExist()
        assertFocusedPost("Another post")
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("Original text").assertDoesNotExist()
        onNodeWithText("Another post").assertIsDisplayed()
    }

    @Test
    fun deletionFailureSurvivesFavouriteResult() = parallelFavourite(favouriteFirst = false)

    @Test
    fun favouriteResultDoesNotDropLaterDeletionFailure() = parallelFavourite(favouriteFirst = true)

    private fun parallelFavourite(favouriteFirst: Boolean) {
        rows = listOf(own, other)
        mounted {
            onAllNodesWithContentDescription("Add to favourites")[0].performClick()
            confirmDialog()
            onNodeWithText("Delete").performClick()
            fun save() = favourite.complete(own.copy(favourited = true))
            fun fail() = response.completeExceptionally(IllegalStateException("interrupted"))
            runOnIdle { if (favouriteFirst) save() else fail() }
            runOnIdle { if (favouriteFirst) fail() else save() }
            onNodeWithText("Could not delete post.").assertIsDisplayed()
            onNodeWithText("Original text").assertIsDisplayed()
            trigger().assertIsFocused()
            runOnIdle { assertEquals(listOf(own.id to true), calls) }
        }
    }

    @Test
    fun failedReconciliationCannotSendASecondDelete() = mounted {
        confirmDialog()
        onNodeWithText("Delete").performClick()
        runOnIdle { response.completeExceptionally(IllegalStateException("interrupted")) }
        onNodeWithText("Could not delete post.").assertIsDisplayed()
        runOnIdle { rows = listOf(other) }
        confirmDialog()
        onNodeWithText("Delete").performClick()
        onNodeWithText("Could not delete post.").assertIsDisplayed()
        runOnIdle {
            assertEquals(1, reconciliations)
            assertEquals(listOf(own.id to true), calls)
        }
    }
}
