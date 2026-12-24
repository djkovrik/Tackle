@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

class ListTimelineNavigationTest : PostCommandsFixture() {
    private var catalog = List(40) { index ->
        MastodonList("00$index", "Group $index", ListRepliesPolicy.LIST, index % 2 == 0)
    }
    private val opened = catalog[13]
    private val posts = List(25) { index ->
        val body = "Message $index"
        other.copy(id = (900 - index).toString(), content = body, contentAsPlainText = body)
    }
    private val timelineReads = mutableListOf<String>()
    private val accountReads = mutableListOf<String>()
    private val membershipWrites = mutableListOf<String>()
    private var pending: CompletableDeferred<StatusPage>? = null
    private var catalogReads = 0
    private var failCatalog = false

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getList(id: String) = catalog.single { it.id == id }
        override suspend fun getListAccounts(id: String, maxId: String?) =
            com.sedsoftware.tackle.domain.model.AccountPage(emptyList(), null)

        override suspend fun getLists(): List<MastodonList> {
            catalogReads++
            check(!failCatalog)
            return catalog
        }

        override suspend fun getAccountLists(accountId: String): List<MastodonList> {
            accountReads += accountId
            return listOf(opened)
        }

        override suspend fun addListAccounts(id: String, accountIds: List<String>) {
            membershipWrites += id
        }

        override suspend fun removeListAccounts(id: String, accountIds: List<String>) {
            membershipWrites += id
        }

        override suspend fun getListTimeline(
            listId: String, maxId: String?, sinceId: String?, minId: String?, limit: Int?,
        ): StatusPage {
            timelineReads += listId
            return pending?.await() ?: StatusPage(posts, null)
        }

        override suspend fun getStatus(id: String) = posts.single { it.id == id }
        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), emptyList())
    }

    @Test
    fun readerMenuOpensReactionsForTheSelectedPost() = mounted { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-open-000").performClick()
        openReaderReactions(root, posts.first().id)
        assertTrue(membershipWrites.isEmpty())
    }

    @Test
    fun memberButtonRestoresClippedAnchorAndReopensMembersOnEnter() = mounted { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-manage").performClick()
        val anchor = clip("lists-rows", 12, "lists-open-0012")
        val button = onNodeWithTag("lists-members-${opened.id}")
        button.requestFocus().key(Key.Enter)
        onNodeWithTag("members-rows").assertIsDisplayed()
        runOnIdle { root.onBack() }
        button.assertIsFocused()
        assertEquals(anchor, offset("lists-rows", "lists-open-0012"))
        button.key(Key.Enter)
        onNodeWithTag("members-rows").assertIsDisplayed()
        assertEquals(emptyList<String>(), timelineReads)
    }

    @Test
    fun managingChangesRowHeightsWithoutMovingTheReaderAndBothBackActionsRestoreTheirSource() = mounted(sheet = true) { root ->
        openHomeSection("Lists")
        val anchor = clip("lists-rows", 12, "lists-open-0012")
        val mode = onNodeWithTag("lists-manage")
        val next = onNodeWithTag("lists-open-${opened.id}")
        val top = next.getUnclippedBoundsInRoot().top
        onNodeWithText("Members").assertDoesNotExist()
        mode.requestFocus().key(Key.Enter)
        mode.assertIsFocused()
        onNodeWithText("Done").assertIsDisplayed()
        assertEquals(anchor, offset("lists-rows", "lists-open-0012"))
        assertTrue(next.getUnclippedBoundsInRoot().top > top)
        mode.key(Key.Enter)
        mode.assertIsFocused()
        onNodeWithText("Manage").assertIsDisplayed()
        onNodeWithText("Members").assertDoesNotExist()
        assertEquals(anchor, offset("lists-rows", "lists-open-0012"))
        assertEquals(top, next.getUnclippedBoundsInRoot().top)
        roundTrip(root, anchor)
        assertTrue(accountReads.isEmpty())
    }

    @Test
    fun profilePickerOpensTheTimelineWithoutChangingMembershipAndRestoresItsKeyboardRow() {
        rows = listOf(other)
        mounted(sheet = true, locale = Locale.forLanguageTag("ru"), dark = true) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithContentDescription("Действия профиля").performClick()
            onNodeWithText("Списки").performScrollTo().performClick()
            onNodeWithTag("lists-manage").assertDoesNotExist()
            val anchor = clip("lists-rows", 13, "lists-open-0012")
            roundTrip(root, anchor, removeEarlierPost = true)
            runOnIdle {
                assertEquals(listOf(other.account.id), accountReads)
                assertEquals(setOf(opened.id), root.chooser().model.value.memberships)
            }
        }
    }

    @Test
    fun invalidatedExpandedCatalogRetainsDeeplyClippedRowAndManageMode() = mounted { root ->
        openHomeSection("Lists")
        val source = runOnIdle { root.chooser() }
        onNodeWithTag("lists-manage").performClick()
        val list = onNodeWithTag("lists-rows").performScrollToIndex(12)
        val row = onNodeWithTag("lists-open-0012")
        val top = list.getUnclippedBoundsInRoot().top
        val distance = row.getUnclippedBoundsInRoot().bottom - top + 5.dp
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, distance.value) }
        val origin = onNodeWithTag("lists-open-${opened.id}")
        val before = origin.getUnclippedBoundsInRoot().top
        assertTrue(before > top)
        origin.requestFocus().key(Key.Enter)
        onNodeWithTag("list.timeline").assertIsDisplayed()
        runOnIdle {
            source.onInvalidate()
            root.onBack()
        }
        onNodeWithText("Done").assertIsDisplayed()
        origin.assertIsFocused()
        assertEquals(before, origin.getUnclippedBoundsInRoot().top)
        assertTrue(row.getUnclippedBoundsInRoot().bottom < top)
    }

    @Test
    fun invalidatedCatalogRestoresFocusToTheSuccessorOfTheRemovedList() = mounted { root ->
        openHomeSection("Lists")
        val source = runOnIdle { root.chooser() }
        val anchor = clip("lists-rows", 12, "lists-open-0012")
        onNodeWithTag("lists-open-${opened.id}").requestFocus().key(Key.Enter)
        onNodeWithTag("list.timeline").assertIsDisplayed()
        runOnIdle {
            catalog = catalog.filterNot { it.id == opened.id }
            source.onInvalidate()
            root.onBack()
        }
        onNodeWithTag("lists-open-${opened.id}").assertDoesNotExist()
        onNodeWithTag("lists-open-0014").assertIsDisplayed().assertIsFocused()
        assertEquals(anchor, offset("lists-rows", "lists-open-0012"))
    }

    @Test
    fun catalogRetriesOnlyTheDisplayedFailureAndFallsBackToBackWhenAllRowsDisappear() = mounted { root ->
        failCatalog = true
        openHomeSection("Lists")
        onNodeWithText("Could not load lists.").assertIsDisplayed()
        val retry = onNodeWithText("Retry")
        val stale = retry.action()
        runOnIdle { assertEquals(1, catalogReads) }
        retry.requestFocus().key(Key.Enter)
        runOnIdle {
            stale()
            assertEquals(2, catalogReads)
            failCatalog = false
        }
        retry.performClick()
        val source = runOnIdle { root.chooser() }
        onNodeWithTag("lists-open-000").performClick()
        onNodeWithTag("list.timeline").assertIsDisplayed()
        runOnIdle {
            catalog = emptyList()
            source.onInvalidate()
            root.onBack()
        }
        onNodeWithTag("lists-back").assertIsFocused()
        onNodeWithTag("lists-new").assertDoesNotExist()
        onNodeWithText("New list").assertIsDisplayed()
        runOnIdle { assertEquals(4, catalogReads) }
    }

    @Test
    fun initialFailureWaitsForExplicitRetryAndIgnoresDuplicateActivation() = mounted { root ->
        val first = CompletableDeferred<StatusPage>()
        pending = first
        openHomeSection("Lists")
        onNodeWithTag("lists-open-000").performClick()
        runOnIdle { first.completeExceptionally(IllegalStateException("Offline")) }
        onNodeWithText("Could not load the feed").assertIsDisplayed()
        val retry = onNodeWithText("Retry")
        val duplicate = retry.action()
        val second = CompletableDeferred<StatusPage>()
        runOnIdle {
            assertEquals(listOf("000"), timelineReads)
            pending = second
        }
        retry.requestFocus().key(Key.Enter)
        runOnIdle {
            duplicate()
            assertEquals(listOf("000", "000"), timelineReads)
            second.complete(StatusPage(posts, null))
        }
        onNodeWithText("Message 0").assertIsDisplayed()
        runOnIdle {
            assertEquals(posts, root.listTimeline().component.items.value.items)
            assertEquals(listOf("000", "000"), timelineReads)
        }
    }

    @Test
    fun removingTheReadingPostInAThreadReturnsToItsSuccessor() = mounted { root ->
        openHomeSection("Lists")
        onNodeWithTag("lists-open-000").performClick()
        val timeline = runOnIdle { root.listTimeline().component }
        clip("list.timeline", 8, "list.post.${posts[8].id}")
        onNodeWithText(posts[8].contentAsPlainText).performClick()
        runOnIdle {
            assertTrue(root.childStack.value.active.instance is RootComponent.Child.Thread)
            timeline.removeStatus(posts[8].id)
            root.onBack()
        }
        val top = onNodeWithTag("list.timeline").getUnclippedBoundsInRoot().top
        val successor = onNodeWithTag("list.post.${posts[9].id}").assertIsDisplayed()
        assertEquals(0.dp, successor.getUnclippedBoundsInRoot().top - top)
    }

    private fun ComposeUiTest.roundTrip(root: RootComponent, anchor: Dp, removeEarlierPost: Boolean = false) {
        val source = runOnIdle { root.chooser() }
        val row = onNodeWithTag("lists-open-${opened.id}")
        row.requestFocus().assertIsFocused().key(Key.Enter)
        onNodeWithText(opened.title).assertIsDisplayed()
        val timeline = runOnIdle { root.listTimeline() }
        runOnIdle {
            assertEquals(opened.title, timeline.title)
            assertEquals(Timeline.List(opened.id), timeline.component.model.value.timeline)
        }
        val post = posts[8]
        val tag = "list.post.${post.id}"
        val position = clip("list.timeline", 8, tag)
        onNodeWithText(post.contentAsPlainText).performClick()
        runOnIdle {
            val thread = root.childStack.value.active.instance as RootComponent.Child.Thread
            assertEquals(post.id, thread.component.model.value.statusId)
            if (removeEarlierPost) timeline.component.removeStatus(posts.first().id)
            root.onBack()
        }
        assertEquals(position, offset("list.timeline", tag))
        runOnIdle {
            assertSame(timeline.component, root.listTimeline().component)
            root.onBack()
        }
        row.assertIsDisplayed().assertIsFocused()
        assertEquals(anchor, offset("lists-rows", "lists-open-0012"))
        runOnIdle {
            assertSame(source, root.chooser())
            assertEquals(listOf(opened.id), timelineReads)
            assertTrue(membershipWrites.isEmpty())
        }
    }

    private fun RootComponent.chooser() = (childStack.value.active.instance as RootComponent.Child.Lists).component
    private fun RootComponent.listTimeline() = childStack.value.active.instance as RootComponent.Child.ViewTimeline

    private fun ComposeUiTest.clip(container: String, index: Int, row: String): Dp {
        val list = onNodeWithTag(container).performScrollToIndex(index)
        val padding = onNodeWithTag(row).getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, padding.value + 17f) }
        return offset(container, row)
    }

    private fun ComposeUiTest.offset(container: String, row: String): Dp {
        val bounds = onNodeWithTag(row).getUnclippedBoundsInRoot()
        val top = onNodeWithTag(container).getUnclippedBoundsInRoot().top
        assertTrue(bounds.top < top && bounds.bottom > top, "Expected a clipped $row at $top, got $bounds")
        return bounds.top - top
    }
}
