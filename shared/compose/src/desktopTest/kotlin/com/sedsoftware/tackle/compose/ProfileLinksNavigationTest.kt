@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.reactions.visibleTags
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

abstract class ProfileLinksFixture : PostCommandsFixture() {
    protected var author = other.account.copy(note = "", headerStatic = "", avatarStatic = "", showFeatured = true)
    protected val first = author.copy(id = "007", displayName = "Jo", acct = "jo@one.example")
    protected val second = first.copy(id = "7", displayName = "Mira")
    protected val third = first.copy(id = "A-7", displayName = "Lee")
    protected var people = listOf(author, first, first.copy(displayName = "Duplicate"),
        author.copy(id = " "), first.copy(id = " 007 "), second, third, author)
    protected var profileRows = emptyList<com.sedsoftware.tackle.domain.model.Status>()
    protected var follows = false
    protected var tags = listOf(FeaturedTag("009", "Café"))
    protected var pendingTags: CompletableDeferred<List<FeaturedTag>>? = null
    protected var pendingPeople: CompletableDeferred<List<Account>>? = null
    protected val tagReads = mutableListOf<String>()
    protected val pages = mutableListOf<Timeline.Account>()
    protected var loseBlockReceipt = false
    protected val blocks = mutableListOf<String>()

    init {
        rows = listOf(other)
    }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccount(id: String) = listOf(author, first, second, third, own.account).first { it.id == id }
        override suspend fun getRelationships(ids: List<String>) = listOf(Relationship(ids.single(), following = follows, note = "private note"))
        override suspend fun getFamiliarFollowers(id: String): List<Account> =
            if (id == author.id) pendingPeople?.await() ?: people else emptyList()

        override suspend fun getAccountFeaturedTags(id: String): List<FeaturedTag> {
            tagReads += id
            return pendingTags?.await() ?: tags
        }

        override suspend fun getSafetyRelationship(id: String) = SafetyRelationship(id, id in blocks, false, false, false)
        override suspend fun muteAccount(id: String, notifications: Boolean): SafetyRelationship {
            people = people.filterNot { it.id == id }
            return getSafetyRelationship(id).copy(muting = true, mutingNotifications = notifications)
        }

        override suspend fun setAccountBlocked(id: String, blocked: Boolean): SafetyRelationship {
            check(blocked)
            blocks += id
            check(!loseBlockReceipt)
            return getSafetyRelationship(id)
        }

        override suspend fun accountStatuses(
            id: String,
            section: ProfileSection,
            pagination: ParamsPagination,
            tagged: String?,
        ): StatusPage {
            pages += Timeline.Account(id, section, tagged = tagged)
            return StatusPage(if (id == author.id && tagged == null) profileRows else emptyList(), null)
        }
    }

    protected fun RootComponent.profile() = assertIs<Child.AccountProfile>(childStack.value.active.instance).component
}

class ProfileLinksNavigationTest : ProfileLinksFixture() {
    @Test
    fun readersKeepServerOrderAndOpaqueIdsAndReturnToTheSelectedRow() = mounted { root ->
        onNodeWithText("Alex").performClick()
        val profile = runOnIdle { root.profile() }
        assertEquals(listOf(first, second, third), profile.model.value.familiarFollowers)
        val summary = onNodeWithTag("public.readers").assertTextContains("Jo, Mira and 1 more")
        assertTrue(summary.getUnclippedBoundsInRoot().bottom <= onNodeWithTag("note.row").getUnclippedBoundsInRoot().top)
        summary.requestFocus().key(Key.Enter)
        val row = onNodeWithTag("reactions.row.7").assertTextContains("Mira").requestFocus()
        val top = row.getUnclippedBoundsInRoot().top
        val stale = row.action()
        row.key(Key.Enter)
        runOnIdle {
            stale()
            assertEquals("7", root.profile().model.value.account?.id)
            root.onBack()
        }
        assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
        row.key(Key.Escape)
        summary.assertIsFocused()
        runOnIdle {
            stale()
            assertSame(profile, root.profile())
        }
        onNodeWithText("private note", substring = true).assertDoesNotExist()
    }

    @Test
    fun aConfirmedBlockSurvivesAnOldServerListAndOneReaderOpensDirectly() = verifyBlockedReader()

    @Test
    fun reopeningSafetyReconcilesLostBlockBeforeReturningToStaleReaders() {
        loseBlockReceipt = true
        verifyBlockedReader()
    }

    private fun verifyBlockedReader() {
        val images = mutableListOf<String>()
        val missing = "https://profile.invalid/avatars/original/missing.png?version=3"
        val avatar = "https://profile.invalid/007.png"
        people = listOf(author, first.copy(avatarStatic = avatar), first, second.copy(avatarStatic = missing))
        mounted(wrap = { content ->
            CompositionLocalProvider(LocalImageRequestObserver provides { images.add(it) }) { content() }
        }) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("public.readers").assertTextContains("Jo and Mira").performClick()
            onNodeWithTag("reactions.row.007").performClick()
            onNodeWithContentDescription("Profile actions").performClick()
            onNodeWithText("Account safety").performClick()
            onNodeWithTag("moderation-BLOCK").performScrollTo().performClick()
            onNodeWithTag("moderation-confirm").performClick()
            if (loseBlockReceipt) {
                onNodeWithTag("moderation-check").assertExists()
                runOnIdle { root.onBack() }
                onNodeWithContentDescription("Profile actions").performClick()
                onNodeWithText("Account safety").performClick()
            }
            onNodeWithTag("moderation-UNBLOCK").performScrollTo().assertIsDisplayed()
            assertTrue(avatar in images && missing !in images)
            images.clear()
            assertEquals(listOf("007"), blocks)
            runOnIdle { root.onBack() }
            runOnIdle { root.onBack() }
            onNodeWithTag("reactions.row.007").assertDoesNotExist()
            onNodeWithTag("reactions.row.7").assertIsFocused()
            runOnIdle { root.onBack() }
            val summary = onNodeWithTag("public.readers").assertTextContains("Mira")
            summary.performClick()
            runOnIdle {
                assertEquals(second.id, root.profile().model.value.account?.id)
                root.onBack()
            }
            summary.assertIsFocused()
            runOnIdle { root.onBack() }
            onNodeWithText("Alex").performClick()
            summary.assertTextContains("Mira")
            for (tree in listOf(false, true)) {
                onNodeWithText("Jo", substring = true, useUnmergedTree = tree).assertDoesNotExist()
            }
            assertTrue(avatar !in images && missing !in images)
            assertEquals(listOf("7"), root.profile().model.value.familiarFollowers.map { it.id })
        }
    }
}

class ProfileLinksRefreshTest : ProfileLinksFixture() {
    @Test
    fun refreshedServerListAfterMuteDoesNotLeaveAPhantomReader() {
        people = listOf(first, first, author)
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("public.readers").performClick()
            onNodeWithContentDescription("Profile actions").performClick()
            onNodeWithText("Account safety").performClick()
            onNodeWithTag("moderation-MUTE_WITH_NOTIFICATIONS").performScrollTo().performClick()
            onNodeWithTag("moderation-MUTE_WITH_NOTIFICATIONS").assertIsSelected()
            runOnIdle { root.onBack() }
            runOnIdle { root.onBack() }
            onNodeWithTag("public.readers").assertDoesNotExist()
            onNodeWithTag("public.tag.0").assertExists()
        }
    }

    @Test
    fun ownPublicProfileNeverShowsOrFetchesLinks() {
        rows = listOf(own)
        mounted { root ->
            onNodeWithText("Owner").performClick()
            assertEquals(own.account.id, root.profile().model.value.account?.id)
            onNodeWithTag("public.readers").assertDoesNotExist()
            onNodeWithTag("public.tag.0").assertDoesNotExist()
            assertTrue(tagReads.isEmpty())
        }
    }

    @Test
    fun directTagKeepsTheMediaSectionAndRejectsStaleCallbacks() = mounted { root ->
        onNodeWithText("Alex").performClick()
        val profile = runOnIdle { root.profile() }
        onNodeWithTag("public.tab.MEDIA").performScrollTo().performClick()
        onNodeWithTag("public.scroll").performScrollToIndex(0)
        val chip = onNodeWithTag("public.tag.0").assertHeightIsAtLeast(48.dp).requestFocus()
        onNodeWithTag("public.more").assertDoesNotExist()
        onNodeWithContentDescription("Posts by @alex@example.org tagged #Café").assertExists()
        val stale = chip.action()
        val feed = profile.model.value.feed
        chip.key(Key.Enter)
        runOnIdle {
            stale()
            val expected = Timeline.Account(author.id, ProfileSection.POSTS, tagged = "Café")
            val child = assertIs<Child.ViewTimeline>(root.childStack.value.active.instance)
            assertEquals(expected, child.component.model.value.timeline)
            assertEquals(listOf(expected), pages.filter { it.tagged != null })
            root.onBack()
        }
        chip.assertIsFocused()
        runOnIdle {
            stale()
            assertSame(profile, root.profile())
            assertSame(feed, profile.model.value.feed)
            assertEquals(ProfileSection.MEDIA, profile.model.value.section)
            assertEquals(listOf(author.id), tagReads)
        }
    }

    @Test
    fun clippedDirectTagRestoresItsPositionWithoutScrollingIntoFullView() {
        author = author.copy(note = "Cycling ".repeat(BIO_LENGTH))
        mounted(sheet = true) { root ->
            onNodeWithText("Alex").performClick()
            val chip = onNodeWithTag("public.tag.0").performScrollTo()
            val list = onNodeWithTag("public.scroll")
            val delta = chip.getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, delta.value + CLIP) }
            val top = chip.getUnclippedBoundsInRoot().top
            assertTrue(top < list.getUnclippedBoundsInRoot().top)
            chip.performTouchInput { click() }
            runOnIdle {
                assertIs<Child.ViewTimeline>(root.childStack.value.active.instance)
                root.onBack()
            }
            assertEquals(top, chip.assertIsFocused().getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun overflowCountsOnlyHiddenTagsAndReturnsFromTheClippedList() {
        tags = List(TAG_COUNT) { FeaturedTag("0$it", "Vélo$it") }
        mounted(width = 360f) { root ->
            onNodeWithText("Alex").performClick()
            val more = onNodeWithTag("public.more").performScrollTo()
            val visible = tags.indices.takeWhile { onAllNodes(hasTestTag("public.tag.$it")).fetchSemanticsNodes().isNotEmpty() }.size
            assertTrue(visible in 1 until tags.size)
            more.assertTextContains("+${tags.size - visible}").requestFocus().key(Key.Enter)
            val list = onNodeWithTag("profile.list").performScrollToIndex(CLIPPED_INDEX)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, CLIP) }
            val item = onNodeWithTag("profile.list.tag.$CLIPPED_INDEX")
            val top = item.getUnclippedBoundsInRoot().top
            assertTrue(top < list.getUnclippedBoundsInRoot().top)
            item.performTouchInput { click() }
            runOnIdle {
                assertEquals(Timeline.Account(author.id, ProfileSection.POSTS, tagged = "Vélo$CLIPPED_INDEX"), pages.last())
                root.onBack()
            }
            assertEquals(top, item.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle { assertTrue(systemBack.back()) }
            more.assertIsFocused()
        }
    }

    @Test
    fun longFirstTagFallsBackToTheFullListAtLargeScaleInBothLocales() {
        for (ru in listOf(false, true)) {
            val name = if (ru) "ПутешествиеПоНабережнойНаВелосипеде" else "WeekendAdventuresAlongTheRiver"
            tags = listOf(FeaturedTag("007", name), FeaturedTag("099", "short"))
            mounted(sheet = true, locale = if (ru) Locale("ru") else Locale.ENGLISH, dark = ru) { root ->
                onNodeWithText("Alex").performClick()
                onNodeWithTag("public.more").assertDoesNotExist()
                onNodeWithTag("public.tag.0").assertDoesNotExist()
                val trigger = onNodeWithTag("public.tags").performScrollTo().assertTextContains("2")
                trigger.performClick()
                val item = onNodeWithTag("profile.list.tag.0").assertTextContains("#$name")
                item.requestFocus().key(Key.Enter)
                runOnIdle {
                    assertEquals(Timeline.Account(author.id, ProfileSection.POSTS, tagged = name), pages.last())
                    root.onBack()
                }
                item.assertIsFocused()
                onNodeWithTag("profile.list.close").performClick()
                trigger.assertIsFocused()
            }
        }
    }

    @Test
    fun absentUnsupportedAndDisabledTagsNeverCreateAnOverflowOrHideReaders() = mounted { root ->
        tags = emptyList()
        for (mode in listOf("empty", "unsupported", "disabled")) {
            if (mode == "unsupported") pendingTags = CompletableDeferred<List<FeaturedTag>>().also {
                it.completeExceptionally(TackleException.RemoteServerException(null, NOT_FOUND, null))
            }
            author = author.copy(showFeatured = mode != "disabled")
            onNodeWithText("Alex").performClick()
            onNodeWithTag("public.readers").assertExists()
            onNodeWithTag("public.tags").assertDoesNotExist()
            onNodeWithTag("public.tag.0").assertDoesNotExist()
            onNodeWithTag("public.more").assertDoesNotExist()
            runOnIdle { root.onBack() }
        }
        assertEquals(listOf(author.id, author.id), tagReads)
    }

    @Test
    fun failedReaderRefreshKeepsTheSummaryAndAnEmptyRetryDoesNotRefetchTags() = mounted { root ->
        onNodeWithText("Alex").performClick()
        onNodeWithTag("public.tag.0").performClick()
        pendingPeople = CompletableDeferred<List<Account>>().also {
            it.completeExceptionally(TackleException.RemoteServerException(null, NOT_FOUND, null))
        }
        runOnIdle { root.onBack() }
        onNodeWithTag("public.readers").assertTextContains("Jo, Mira and 1 more")
        pendingPeople = null
        people = listOf(author, first.copy(id = ""))
        onNodeWithTag("public.familiar").performScrollTo().performClick()
        onNodeWithTag("public.readers").assertDoesNotExist()
        onNodeWithTag("public.tag.0").assertExists()
        assertEquals(listOf(author.id), tagReads)
    }

    @Test
    fun sessionRoundTripDropsTheOpenListAndLateTags() {
        val delayed = CompletableDeferred<List<FeaturedTag>>()
        pendingTags = delayed
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("public.readers").performClick()
            val stale = onNodeWithTag("reactions.row.007").action()
            runOnIdle {
                account.token = "other"
                account.token = credentials.token
                delayed.complete(tags)
                stale()
            }
            onNodeWithTag("profile.list").assertDoesNotExist()
            onNodeWithTag("public.readers").assertDoesNotExist()
            onNodeWithTag("public.tag.0").assertDoesNotExist()
            assertEquals(author.id, root.profile().model.value.account?.id)
        }
    }

    @Test
    fun relationshipActionsFromBeforeTheListCannotOverlayItOrReopenAfterDismissal() {
        follows = true
        mounted { root ->
            onNodeWithText("Alex").performClick()
            val profile = runOnIdle { root.profile() }
            val old = profile.model.value
            fun replay() {
                profile.onDetail(com.sedsoftware.tackle.root.DetailAction.OPEN_NOTE, old)
                profile.onOpenOptions(old)
                assertTrue(profile.model.value.detail == null && profile.model.value.followSettings == null)
            }
            onNodeWithTag("public.readers").performClick()
            runOnIdle { replay() }
            onNodeWithTag("profile.list.close").performClick()
            runOnIdle { replay() }
            onNodeWithTag("profile.list").assertDoesNotExist()
        }
    }

    @Test
    fun delayedNameRefreshKeepsTheClippedSummaryFocused() {
        author = author.copy(note = "Cycling ".repeat(BIO_LENGTH))
        people = listOf(first)
        profileRows = List(PROFILE_POSTS) { other.copy(id = it.toString()) }
        mounted(sheet = true) { root ->
            onNodeWithText("Alex").performClick()
            val summary = onNodeWithTag("public.readers").performScrollTo()
            val list = onNodeWithTag("public.scroll")
            val delta = summary.getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, delta.value + CLIP) }
            val top = summary.getUnclippedBoundsInRoot().top
            assertTrue(top < list.getUnclippedBoundsInRoot().top)
            summary.performTouchInput { click() }
            val delayed = CompletableDeferred<List<Account>>()
            runOnIdle {
                pendingPeople = delayed
                root.onBack()
            }
            assertEquals(top, summary.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle { delayed.complete(listOf(first.copy(displayName = "Jan"))) }
            assertEquals(top, summary.assertTextContains("Jan").assertIsFocused().getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun oldUnauthorizedTagReadCannotSignOutTheReplacement() {
        val delayed = CompletableDeferred<List<FeaturedTag>>()
        pendingTags = delayed
        mounted { root ->
            onNodeWithText("Alex").performClick()
            runOnIdle {
                account.token = "changed"
                account.token = credentials.token
                delayed.completeExceptionally(TackleException.RemoteServerException(null, UNAUTHORIZED, null))
            }
            runOnIdle {
                assertEquals(credentials.token, account.token)
                assertEquals(author.id, root.profile().model.value.account?.id)
            }
        }
    }

    private companion object {
        const val PROFILE_POSTS = 6
        const val BIO_LENGTH = 80
        const val CLIPPED_INDEX = 6
        const val UNAUTHORIZED = 401
        const val CLIP = 11f
        const val NOT_FOUND = 404
    }
}

private const val TAG_COUNT = 36
private const val TWO_LABELS = 5

class ProfileLinksMeasurementTest {
    @Test
    fun measuredSuffixIncludesTheDigitBoundaryAndTheLastTagNeedsNoButton() {
        val labels = List(TAG_COUNT) { "x" }
        assertEquals(0, visibleTags(labels, TWO_LABELS, 1, String::length))
        assertEquals(1, visibleTags(labels, TWO_LABELS + 1, 1, String::length))
        assertEquals(2, visibleTags(labels.take(2), TWO_LABELS, 1, String::length))
    }
}
