@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.ProfileSection.MEDIA
import com.sedsoftware.tackle.domain.model.type.ProfileSection.PINNED
import com.sedsoftware.tackle.domain.model.type.ProfileSection.POSTS
import com.sedsoftware.tackle.domain.model.type.ProfileSection.REPLIES
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import com.sedsoftware.tackle.main.model.StatusAction
import com.sedsoftware.tackle.main.model.StatusContextAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class ProfileSectionsNavigationTest : PostCommandsFixture() {
    private val reads = mutableListOf<Pair<ProfileSection, String?>>()
    private val pending = mutableMapOf<ProfileSection, CompletableDeferred<StatusPage>>()
    private val posts = List(30) { index -> post(900 - index, "Road $index") }
    private val conversations = List(30) { index -> post(700 - index, "Reply $index") }
    private val narrow = mutableStateOf(false)
    private val writes = mutableListOf<String>()
    private var self = false
    private val revision = MutableStateFlow(0L)

    init {
        rows = listOf(other)
    }

    private fun post(id: Int, body: String) = other.copy(
        id = id.toString(), content = body, contentAsPlainText = body,
        inReplyToId = "22", inReplyToAccountId = other.account.id,
    )

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = revision
            override var token = base.token
                set(value) {
                    field = value
                    revision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getPreferences() = UserPreferences()
        override suspend fun getAccount(id: String) =
            (if (self) own else other).account.copy(displayName = "Rider", showFeatured = false)

        override suspend fun favouriteStatus(id: String): Status {
            writes += "fav:$id"
            return favourite.await()
        }

        override suspend fun bookmarkStatus(id: String): Status {
            writes += "bookmark:$id"
            return posts.single { it.id == id }.copy(bookmarked = true)
        }

        override suspend fun pinStatus(id: String): Status {
            writes += "pin:$id"
            return own.copy(pinned = true)
        }

        override suspend fun unpinStatus(id: String): Status {
            writes += "unpin:$id"
            return own.copy(pinned = false)
        }
        override suspend fun getStatus(id: String) = (posts + conversations).single { it.id == id }
        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), emptyList())

        override suspend fun accountStatuses(
            id: String,
            section: ProfileSection,
            pagination: ParamsPagination,
            tagged: String?,
        ): StatusPage {
            check(id == (if (self) own else other).account.id && tagged == null)
            reads += section to pagination.maxId
            pending[section]?.let { return it.await() }
            return when {
                self -> StatusPage(listOf(own.copy(pinned = false)), null)
                pagination.maxId != null -> StatusPage(emptyList(), null)
                section == POSTS -> StatusPage(posts, "870")
                section == REPLIES -> StatusPage(conversations, "670")
                else -> StatusPage(emptyList(), null)
            }
        }
    }

    private fun RootComponent.profile() = assertIs<Child.AccountProfile>(childStack.value.active.instance).component

    private fun ComposeUiTest.clip(index: Int, row: Status, pixels: Float): Dp {
        val list = onNodeWithTag("public.scroll").performScrollToIndex(index + 2)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, pixels) }
        return offset(row)
    }

    private fun ComposeUiTest.offset(row: Status): Dp {
        val bounds = onNodeWithTag("public.post.${row.id}").getUnclippedBoundsInRoot()
        val edge = onNodeWithTag("public.scroll").getUnclippedBoundsInRoot().top
        assertTrue(bounds.top < edge && bounds.bottom > edge, "Expected clipped ${row.id}, got $bounds at $edge")
        return bounds.top - edge
    }

    private fun ComposeUiTest.chooseReplies() {
        onNodeWithTag("public.tab.POSTS").requestFocus().key(Key.Enter)
        onNodeWithText("Posts and replies").performClick()
        onNodeWithTag("public.tab.REPLIES").assertIsFocused().assertIsSelected()
    }

    @Test
    fun readerMenuOpensReactionsForTheSelectedPost() = mounted { root ->
        onNodeWithText("Alex").performClick()
        onNodeWithTag("public.scroll").performScrollToIndex(2)
        openReaderReactions(root, posts.first().id)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun groupedTabAndHeaderCounterRestoreDifferentClippedRowsAndBackSurvivesResize() = mounted(
        locale = Locale.ENGLISH,
        wrap = { content ->
            Box(Modifier.width(if (narrow.value) 320.dp else 480.dp)) {
                CompositionLocalProvider(LocalDensity provides Density(1f, if (narrow.value) LARGE_FONT else 1f)) { content() }
            }
        },
    ) { root ->
        onNodeWithText("Alex").performClick()
        val profile = runOnIdle { root.profile() }
        val original = runOnIdle { profile.model.value }
        val first = clip(ROAD_INDEX, posts[ROAD_INDEX], 13f)
        val staleRow = runOnIdle { requireNotNull(original.feed).items[posts[ROAD_INDEX]] }
        chooseReplies()
        val second = clip(REPLY_INDEX, conversations[REPLY_INDEX], 21f)
        onNodeWithTag("public.tab.MEDIA").performClick()
        onNodeWithTag("public.tab.REPLIES").assertTextContains("Posts and replies").performClick()
        assertEquals(second, offset(conversations[REPLY_INDEX]))
        runOnIdle {
            staleRow.onStatusClick()
            profile.onSectionClick(PINNED, original)
            assertEquals(REPLIES, root.profile().model.value.section)
        }
        onNodeWithText("Reply 12").performClick()
        runOnIdle {
            val thread = assertIs<Child.Thread>(root.childStack.value.active.instance)
            assertEquals(conversations[REPLY_INDEX].id, thread.component.model.value.statusId)
            narrow.value = true
        }
        runOnIdle {
            requireNotNull(profile.model.value.feed).removeStatus(conversations.first().id)
            root.onBack()
        }
        onNodeWithTag("public.picker").assertIsSelected().assertTextContains("Posts and replies")
        assertEquals(second, offset(conversations[REPLY_INDEX]))
        onNode(isFocused() and hasAnyAncestor(hasTestTag("public.post.688"))).assertExists()
        runOnIdle { narrow.value = false }
        onNodeWithTag("public.tab.REPLIES").assertIsSelected()
        assertEquals(second, offset(conversations[REPLY_INDEX]))
        onNodeWithTag("public.scroll").performScrollToIndex(0)
        onNodeWithTag("public.POSTS").performScrollTo().performClick()
        onNodeWithTag("public.tab.POSTS").assertIsSelected().assertIsFocused()
        runOnIdle { staleRow.onAuthorClick() }
        assertEquals(first, offset(posts[ROAD_INDEX]))
        runOnIdle {
            assertSame(profile, root.profile())
            assertSame(original.feed, profile.model.value.feed)
            assertEquals(POSTS, profile.model.value.section)
            assertEquals(listOf(POSTS, REPLIES, MEDIA), reads.map { it.first })
        }
    }

    @Test
    fun lateMediaAndExplicitPinnedRetryLeaveBothCursorsAndPositionsAlone() = mounted(dark = true) { root ->
        val media = CompletableDeferred<StatusPage>()
        pending[MEDIA] = media
        pending[PINNED] = CompletableDeferred<StatusPage>().also { it.completeExceptionally(error503()) }
        onNodeWithText("Alex").performClick()
        val first = clip(NARROW_ROAD, posts[NARROW_ROAD], 15f)
        assertEquals(listOf(POSTS), reads.map { it.first })
        chooseReplies()
        val second = clip(NARROW_REPLY, conversations[NARROW_REPLY], 23f)
        onNodeWithTag("public.tab.MEDIA").performClick()
        val hidden = runOnIdle { requireNotNull(root.profile().model.value.feed) }
        onNodeWithTag("public.tab.PINNED").performClick()
        val retry = onNodeWithText("Retry").performScrollTo().requestFocus()
        val duplicate = retry.action()
        val again = CompletableDeferred<StatusPage>()
        runOnIdle {
            assertTrue(hidden.model.value.initialProgressVisible)
            media.complete(StatusPage(listOf(posts.first()), null))
            pending[PINNED] = again
        }
        retry.assertIsDisplayed().key(Key.Enter)
        runOnIdle {
            duplicate()
            assertEquals(listOf(posts.first()), hidden.items.value.items)
            assertEquals(PINNED, root.profile().model.value.section)
            assertEquals(listOf(POSTS, REPLIES, MEDIA, PINNED, PINNED), reads.map { it.first })
            again.complete(StatusPage(emptyList(), null))
        }
        onNodeWithText("No pinned posts").assertIsDisplayed()
        onNodeWithTag("public.tab.REPLIES").performClick()
        assertEquals(second, offset(conversations[NARROW_REPLY]))
        onNodeWithTag("public.scroll").performScrollToIndex(posts.size + 1)
        onNodeWithTag("public.tab.REPLIES").performClick()
        onNodeWithText("Posts").performClick()
        assertEquals(first, offset(posts[NARROW_ROAD]))
        onNodeWithTag("public.scroll").performScrollToIndex(posts.size + 1)
        runOnIdle {
            duplicate()
            assertEquals(listOf(REPLIES to "670", POSTS to "870"), reads.filter { it.second != null })
            assertEquals(2, reads.count { it.first == PINNED })
        }
    }

    @Test
    fun narrowMenuOffersFourKeyboardChoicesInBothLanguages() {
        for (ru in listOf(true, false)) {
            reads.clear()
            mounted(sheet = true, locale = if (ru) Locale("ru") else Locale.ENGLISH, dark = ru) { root ->
                onNodeWithText("Alex").performClick()
                onNodeWithTag("public.scroll").performScrollToIndex(1)
                val picker = onNodeWithTag("public.picker").assertIsDisplayed().requestFocus()
                picker.key(Key.Enter)
                val reply = onNodeWithText(if (ru) "Посты и ответы" else "Posts and replies")
                onNodeWithText(if (ru) "Медиа" else "Media").assertExists()
                onNodeWithText(if (ru) "Закреплённые" else "Pinned").assertExists()
                reply.requestFocus().key(Key.Enter)
                picker.assertIsFocused().assertIsSelected().key(Key.Enter)
                onNodeWithText(if (ru) "Посты" else "Posts").assertIsFocused().key(Key.Escape)
                picker.assertIsFocused()
                runOnIdle {
                    assertEquals(REPLIES, root.profile().model.value.section)
                    assertEquals(listOf(POSTS, REPLIES), reads.map { it.first })
                }
            }
        }
    }

    @Test
    fun sameCredentialsAfterSessionChangeRejectLateSuccessUnauthorizedAndOldTab() = mounted { root ->
        val success = CompletableDeferred<StatusPage>()
        val failure = CompletableDeferred<StatusPage>()
        pending[MEDIA] = success
        pending[PINNED] = failure
        onNodeWithText("Alex").performClick()
        onNodeWithTag("public.tab.MEDIA").performClick()
        val media = runOnIdle { requireNotNull(root.profile().model.value.feed) }
        onNodeWithTag("public.tab.PINNED").performClick()
        val stale = onNodeWithTag("public.tab.POSTS").action()
        runOnIdle {
            account.token = "other"
            account.token = credentials.token
            success.complete(StatusPage(posts, null))
            failure.completeExceptionally(TackleException.RemoteServerException(null, UNAUTHORIZED, null))
            stale()
        }
        runOnIdle {
            assertEquals(PINNED, root.profile().model.value.section)
            assertTrue(media.items.value.items.isEmpty())
            assertTrue(requireNotNull(root.profile().model.value.feed).model.value.initialProgressVisible)
            assertEquals(credentials.token, account.token)
            assertEquals(listOf(POSTS, MEDIA, PINNED), reads.map { it.first })
        }
    }

    @Test
    fun accountFilterAndWarningKeepBodyImageAndAltOutOfComposition() {
        val hide = Filter("1", "Hidden", listOf(FilterContext.ACCOUNT), null, FilterAction.HIDE, emptyList(), emptyList())
        val url = "https://profile.invalid/hidden.jpg"
        val photo = MediaAttachment("1", MediaAttachmentType.IMAGE, url, url, "", "Private description", "", null)
        val guarded = other.copy(
            id = "555", spoilerText = "Results", sensitive = true, content = "Private words", contentAsPlainText = "Private words",
            mediaAttachments = listOf(photo),
            filtered = listOf(FilterResult(hide.copy(filterAction = FilterAction.WARN), emptyList(), emptyList())),
        )
        val removed = guarded.copy(id = "556", filtered = listOf(FilterResult(hide, emptyList(), emptyList())))
        pending[POSTS] = CompletableDeferred(StatusPage(listOf(removed, guarded), null))
        val images = mutableSetOf<String>()
        mounted(wrap = { content ->
            CompositionLocalProvider(LocalImageRequestObserver provides { images.add(it) }) { content() }
        }) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("public.POSTS").performClick()
            onNodeWithText("Results", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Show").performScrollTo().performClick()
            onNodeWithText("Results").assertIsDisplayed()
            onNodeWithText("Private words", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("ALT", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithContentDescription("Private description", substring = true).assertDoesNotExist()
            onNodeWithText("Results").performScrollTo().performClick()
            onNodeWithText("Private words").assertExists()
            onNodeWithContentDescription("Private description", substring = true).assertDoesNotExist()
            runOnIdle { assertTrue(url !in images) }
            runOnIdle {
                assertEquals(listOf(guarded), requireNotNull(root.profile().model.value.feed).items.value.items)
                assertTrue(url !in images)
            }
        }
    }

    @Test
    fun retainedRowsCannotWriteOrPublishIntoReplacementSession() = mounted { root ->
        onNodeWithText("Alex").performClick()
        val feed = runOnIdle { requireNotNull(root.profile().model.value.feed) }
        val row = runOnIdle { feed.items[posts.first()] }
        runOnIdle { row.onStatusAction(StatusAction.FAVOURITE) }
        runOnIdle {
            assertEquals(listOf("fav:900"), writes)
            account.token = "another"
            row.onMenuActionClick(StatusContextAction.BOOKMARK)
            account.token = credentials.token
            row.onMenuActionClick(StatusContextAction.BOOKMARK)
            feed.items[posts[1]].onStatusAction(StatusAction.FAVOURITE)
            favourite.completeExceptionally(TackleException.RemoteServerException(null, UNAUTHORIZED, null))
        }
        runOnIdle {
            assertEquals(listOf("fav:900"), writes)
            assertSame(feed, root.profile().model.value.feed)
            assertEquals(posts, feed.items.value.items)
            assertEquals(credentials.token, account.token)
        }
    }

    @Test
    fun pinDuringDelayedReadAndUnpinUpdateOnlyMembership() {
        self = true
        rows = listOf(own.copy(pinned = false))
        val deferred = CompletableDeferred<StatusPage>()
        pending[PINNED] = deferred
        mounted { root ->
            onNodeWithText("Owner").performClick()
            val profile = runOnIdle { root.profile() }
            val road = runOnIdle { requireNotNull(profile.model.value.feed) }
            onNodeWithTag("public.tab.PINNED").performClick()
            val pins = runOnIdle { requireNotNull(profile.model.value.feed) }
            onNodeWithTag("public.tab.POSTS").performClick()
            runOnIdle { road.items[road.items.value.items.single()].onMenuActionClick(StatusContextAction.PIN) }
            runOnIdle { deferred.complete(StatusPage(emptyList(), null)) }
            onNodeWithTag("public.tab.PINNED").performClick()
            runOnIdle {
                val pinned = pins.items.value.items.single()
                assertTrue(pinned.pinned)
                pins.items[pinned].onMenuActionClick(StatusContextAction.UNPIN)
            }
            runOnIdle {
                assertTrue(pins.items.value.items.isEmpty())
                assertTrue(!road.items.value.items.single().pinned)
                assertEquals(listOf("pin:41", "unpin:41"), writes)
                assertEquals(listOf(POSTS, PINNED), reads.map { it.first })
            }
        }
    }

    @Test
    fun deletedThreadReturnsToNextRowThenEmptySelector() {
        pending[POSTS] = CompletableDeferred(StatusPage(posts.take(2), null))
        mounted { root ->
            onNodeWithText("Alex").performClick()
            val feed = runOnIdle { requireNotNull(root.profile().model.value.feed) }
            posts.take(2).forEach { post ->
                onNodeWithText(post.content).performScrollTo().performClick()
                runOnIdle {
                    assertIs<Child.Thread>(root.childStack.value.active.instance)
                    feed.removeStatus(post.id)
                    root.onBack()
                }
                if (post == posts.first()) {
                    onNode(isFocused() and hasAnyAncestor(hasTestTag("public.post.899"))).assertExists()
                }
            }
            onNodeWithTag("public.tab.POSTS").assertIsFocused()
        }
    }

    private fun error503() = TackleException.RemoteServerException(null, UNAVAILABLE, null)
}

private const val LARGE_FONT = 1.6f
private const val UNAUTHORIZED = 401
private const val UNAVAILABLE = 503
private const val ROAD_INDEX = 8
private const val REPLY_INDEX = 12
private const val NARROW_REPLY = 9
private const val NARROW_ROAD = 10
