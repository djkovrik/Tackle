@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import com.sedsoftware.tackle.compose.ui.reactions.initial
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.reactions.ReactionsContent
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.integration.ReactionsComponentPreview
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ReactionsNavigationTest : PostCommandsFixture() {
    // The inline post also contains its author's address. Check the profile header.
    private fun profileAddress(id: Int) = hasText("@user$id") and !hasAnyAncestor(hasTestTag("public.post.91"))

    private val remote = "alex@a-very-long-foreign-server-name-for-cycling.community.example.org"
    private val people = (10..65).map { id ->
        other.account.copy(
            id = "$id", username = "user$id", displayName = "Reader $id", acct = "user$id",
            avatarStatic = "", avatar = "", note = "",
        )
    }.toMutableList().apply {
        this[0] = first().copy(acct = remote, displayName = "Велосипедное сообщество / Cycling community")
        this[1] = this[1].copy(displayName = "")
    }
    private val reads = mutableListOf<Pair<String, String?>>()
    private var initialPage: CompletableDeferred<AccountPage>? = null
    private var append = CompletableDeferred<AccountPage>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi {
        val base = super.authorizedApi(default)
        return object : AuthorizedApi by base {
            override suspend fun getFavouritedBy(id: String, maxId: String?) = page("favourites/$id", maxId)
            override suspend fun getRebloggedBy(id: String, maxId: String?) = page("boosts/$id", maxId)
            override suspend fun accountConnections(id: String, followers: Boolean, maxId: String?) =
                page(if (followers) "followers/$id" else "following/$id", maxId)

            override suspend fun accountStatuses(
                id: String,
                section: ProfileSection,
                pagination: ParamsPagination,
                tagged: String?,
            ): StatusPage {
                val photo = MediaAttachment("1", MediaAttachmentType.IMAGE, "", "", "", "At the pier", "", null)
                val post = other.copy(id = "91", account = getAccount(id), sensitive = true, mediaAttachments = listOf(photo))
                return StatusPage(listOf(post), null)
            }

            override suspend fun getAccount(id: String) = if (id == other.account.id) other.account else people.single { it.id == id }
            override suspend fun getRelationships(ids: List<String>) = ids.map { Relationship(it) }
        }
    }

    private suspend fun page(route: String, cursor: String?): AccountPage {
        reads.add(route to cursor)
        if (cursor != null) return append.await()
        return initialPage?.await() ?: AccountPage(people.take(50), "next")
    }

    @Test
    fun allFourRoutesRestoreTheSelectedKeyboardRowAndPartialScroll() {
        rows = listOf(other)
        for ((title, route) in listOf(
            "Favourited by" to "favourites/40", "Boosted by" to "boosts/40",
            "Followers" to "followers/2", "Following" to "following/2",
        )) {
            reads.clear()
            mounted { root ->
                if (route.startsWith("follow")) onNodeWithText("Alex").performClick() else trigger().performClick()
                onNodeWithText(title).performScrollTo().performClick()
                val list = onNodeWithTag("reactions.list").assertIsDisplayed()
                onNodeWithText(title).assertIsDisplayed()
                val retained = runOnIdle { root.reactions() }
                assertEquals(listOf<Pair<String, String?>>(route to null), reads)
                val section = when (title) {
                    "Followers" -> ProfileSection.FOLLOWERS
                    "Following" -> ProfileSection.FOLLOWING
                    else -> null
                }
                assertEquals(section, retained.model.value.section)
                assertEquals(title == "Boosted by", retained.model.value.reblogs)
                list.performScrollToIndex(13)
                val row = onNodeWithTag("reactions.row.25").assertHeightIsAtLeast(56.dp)
                val before = row.getUnclippedBoundsInRoot().top
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
                val top = row.requestFocus().assertIsFocused().getUnclippedBoundsInRoot().top
                assertEquals(before - 17.dp, top)
                row.key(Key.Enter)
                onNode(profileAddress(25)).assertIsDisplayed()
                runOnIdle {
                    val profile = root.childStack.value.active.instance as RootComponent.Child.AccountProfile
                    assertEquals("25", profile.component.model.value.account?.id)
                }
                onNodeWithContentDescription("Close screen").performClick()
                assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
                runOnIdle { assertSame(retained, root.reactions()) }
                onNodeWithContentDescription("Close screen").performClick()
                list.assertDoesNotExist()
            }
        }
    }

    @Test
    fun profilePostsDismissAltBeforeReturningToReactionAndFeed() {
        rows = listOf(other)
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Favourited by").performScrollTo().performClick()
            onNodeWithTag("reactions.list").performScrollToIndex(13)
            val row = onNodeWithTag("reactions.row.25")
            val top = row.requestFocus().getUnclippedBoundsInRoot().top
            row.key(Key.Enter)
            onNodeWithTag("public.POSTS").performScrollTo().performClick()
            val alt = onNodeWithText("ALT").performScrollTo()
            val readingPoint = alt.getUnclippedBoundsInRoot().top
            alt.performClick()
            onNodeWithText("At the pier").assertIsDisplayed()
            runOnIdle { root.onBack() }
            assertEquals(readingPoint, alt.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle { root.onBack() }
            assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
            onNodeWithContentDescription("Close screen").performClick()
            trigger().assertIsDisplayed()
        }
    }

    @Test
    fun foreignAddressWrapsWithoutLosingTheDomainAt320() {
        rows = listOf(other)
        for (ru in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = ru) {
                onNodeWithContentDescription(if (ru) "Действия с публикацией" else "Post actions").performScrollTo().performClick()
                val title = if (ru) "Кто сделал репост" else "Boosted by"
                onNodeWithText(title).performScrollTo().performClick()
                onNodeWithTag("reactions.list").assertIsDisplayed()
                val layouts = mutableListOf<TextLayoutResult>()
                onNodeWithText("@$remote", useUnmergedTree = true).assertIsDisplayed()
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val layout = layouts.single()
                assertTrue(layout.lineCount > 2)
                assertFalse(layout.hasVisualOverflow)
                assertEquals(remote.length + 1, layout.getLineEnd(layout.lineCount - 1))
                onNodeWithText("user11").assertIsDisplayed()
                onNodeWithText("@user11").assertIsDisplayed()
            }
        }
    }

    @Test
    fun initialLoadingAndRetryStartBelowTheBarAndKeyboardRetryCanResolveEmpty() {
        rows = listOf(other)
        for (dark in listOf(false, true)) {
            reads.clear()
            val pending = CompletableDeferred<AccountPage>()
            initialPage = pending
            mounted(sheet = true, dark = dark) {
                trigger().performScrollTo().performClick()
                onNodeWithText("Favourited by").performScrollTo().performClick()
                val top = onNodeWithTag("reactions.list").getUnclippedBoundsInRoot().top
                val loading = onNodeWithContentDescription("Loading accounts…").assertIsDisplayed()
                assertTrue(loading.getUnclippedBoundsInRoot().top - top in 0.dp..48.dp)
                runOnIdle {
                    pending.completeExceptionally(TackleException.RemoteServerException(null, 503, null))
                    initialPage = CompletableDeferred(AccountPage(emptyList(), null))
                }
                val error = onNodeWithText("Couldn’t load accounts").assertIsDisplayed()
                assertTrue(error.getUnclippedBoundsInRoot().top - top in 0.dp..48.dp)
                onNodeWithText("Retry").assertIsDisplayed().requestFocus().assertIsFocused().key(Key.Enter)
                onNodeWithText("No accounts to show").assertIsDisplayed()
                    .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                assertEquals(List<Pair<String, String?>>(2) { "favourites/40" to null }, reads)
            }
        }
    }

    @Test
    fun retryFinishesBehindProfileWithoutMovingTheSelectedAccount() {
        rows = listOf(other)
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Favourited by").performScrollTo().performClick()
            val list = onNodeWithTag("reactions.list")
            list.performScrollToIndex(50)
            onNodeWithText("Load more").performClick()
            runOnIdle {
                root.reactions().onLoadMore()
                append.completeExceptionally(TackleException.RemoteServerException(null, 503, null))
                append = CompletableDeferred()
            }
            onNodeWithText("Couldn’t load accounts").assertIsDisplayed()
            onNodeWithTag("reactions.row.59").assertIsDisplayed()
            onNodeWithText("Retry").performScrollTo().performClick()
            list.performScrollToIndex(10)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
            val row = onNodeWithTag("reactions.row.23")
            val top = row.assertIsDisplayed().getUnclippedBoundsInRoot().top
            row.performClick()
            onNode(profileAddress(23)).assertIsDisplayed()
            runOnIdle {
                append.complete(AccountPage(people.drop(49), "next"))
                root.onBack()
            }
            assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle {
                assertEquals(people, root.reactions().model.value.accounts)
                assertFalse(root.reactions().model.value.hasMore)
                assertEquals(listOf(null, "next", "next"), reads.map { it.second })
            }
        }
    }

    @Test
    fun delayedTargetUsesItsNewIndexAndConsumesFocusOnce() = runSkikoComposeUiTest(size = Size(480f, 640f)) {
        val target = ReactionsComponent.ReturnRow("35", 91)
        val state = MutableValue(ReactionsComponent.Model(accounts = people.take(8), returnRow = target))
        val fixture = object : ReactionsComponent by ReactionsComponentPreview(state.value) {
            override val model = state
            override fun onRowRestored(row: ReactionsComponent.ReturnRow) {
                assertSame(target, row)
                state.value = state.value.copy(returnRow = null)
            }
        }
        setContent { TackleTheme { ReactionsContent(fixture) } }
        val list = onNodeWithTag("reactions.list").assertIsDisplayed()
        val row = onNodeWithTag("reactions.row.35")
        row.assertDoesNotExist()
        runOnIdle { state.value = state.value.copy(accounts = people.drop(5), loading = false) }
        val top = row.assertIsFocused().getUnclippedBoundsInRoot().top
        assertEquals(91.dp, top - list.getUnclippedBoundsInRoot().top)
        val next = onNodeWithTag("reactions.row.36").requestFocus()
        runOnIdle { state.value = state.value.copy(accounts = people.toList()) }
        next.assertIsFocused()
        assertEquals(top, row.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun partiallyVisibleEdgeRowsRetainExactOffsetsAfterTouch() {
        rows = listOf(other)
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Favourited by").performScrollTo().performClick()
            val list = onNodeWithTag("reactions.list")
            list.performScrollToIndex(13)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val row = onNodeWithTag("reactions.row.23")
            val top = row.getUnclippedBoundsInRoot().top
            assertEquals(list.getUnclippedBoundsInRoot().top - 17.dp, top)
            val viewport = list.getUnclippedBoundsInRoot()
            val height = row.getUnclippedBoundsInRoot().bottom - top
            val last = 23 + ((viewport.bottom - top) / height).toInt()
            for (id in listOf(23, last)) {
                val edge = onNodeWithTag("reactions.row.$id")
                val before = edge.getUnclippedBoundsInRoot()
                assertTrue(before.top < viewport.top || before.bottom > viewport.bottom)
                edge.performTouchInput { click() }
                onNode(profileAddress(id)).assertIsDisplayed()
                onNodeWithContentDescription("Close screen").performClick()
                waitForIdle()
                assertEquals(before, edge.assertIsFocused().getUnclippedBoundsInRoot())
                runOnIdle { assertEquals(null, root.reactions().model.value.returnRow) }
            }
        }
    }

    @Test
    fun avatarInitialPreservesSupplementaryCharacters() {
        assertEquals("🚴", "🚴 Rider".initial())
        assertEquals("Б", "борис".initial())
    }

    @Test
    fun absentTargetCannotStealFocusDuringALaterAppend() = runSkikoComposeUiTest(size = Size(480f, 640f)) {
        val target = ReactionsComponent.ReturnRow("35", 91)
        val state = MutableValue(ReactionsComponent.Model(accounts = people.take(8), loading = false, returnRow = target))
        val fixture = object : ReactionsComponent by ReactionsComponentPreview(state.value) {
            override val model = state
            override fun onRowRestored(row: ReactionsComponent.ReturnRow) {
                assertSame(target, row)
                state.value = state.value.copy(returnRow = null)
            }
        }
        setContent { TackleTheme { ReactionsContent(fixture) } }
        val focused = onNodeWithTag("reactions.row.11").requestFocus()
        runOnIdle { state.value = state.value.copy(accounts = people.toList()) }
        focused.assertIsFocused()
        onNodeWithTag("reactions.row.35").assertDoesNotExist()
    }

    private fun RootComponent.reactions() = (childStack.value.active.instance as RootComponent.Child.Reactions).component
}
