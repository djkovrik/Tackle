@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.root.RootComponent.Child
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class InboxRowsNavigationTest : PostCommandsFixture() {
    private val unread = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unread")
    private val trace = mutableListOf<String>()
    private var first = ConversationPage(listOf(row(7), row(8)), null)
    private var next: ConversationPage? = null
    private var receipt: CompletableDeferred<Unit>? = null

    init {
        // Home has nothing to mark. Record every marker write, including those after returning.
        rows = emptyList()
    }

    private fun row(id: Int, body: String = "Note $id"): Conversation {
        val sender = other.account.copy(id = "user-$id", displayName = "Sender $id", acct = "user$id@remote.example")
        val post = other.copy(
            id = "post-$id", account = sender, visibility = StatusVisibility.DIRECT,
            content = body, contentAsPlainText = body, text = body,
        )
        return Conversation("c$id", true, listOf(sender), post)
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

    private fun offline() = TackleException.RemoteServerException(null, HTTP_UNAVAILABLE, "Offline")

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun conversations(maxId: String?): ConversationPage {
            trace += "page $maxId"
            return if (maxId == null) first else next ?: throw offline()
        }

        override suspend fun getStatus(id: String): Status {
            trace += "post $id"
            return (first.conversations + next?.conversations.orEmpty()).mapNotNull { it.lastStatus }.first { it.id == id }
        }

        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), emptyList()).also { trace += "context $id" }

        override suspend fun readConversation(id: String): Conversation {
            trace += "read $id"
            receipt?.await()
            return first.conversations.single { it.id == id }.copy(unread = false)
        }

        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) =
            Marker(lastReadId, 1).also { trace += "marker $timeline $lastReadId" }
    }

    private fun ComposeUiTest.enter(tag: String) {
        onNodeWithTag(tag).assertIsDisplayed().requestFocus().assertIsFocused().key(Key.Enter)
    }

    private fun ComposeUiTest.concealed(vararg secrets: String) {
        val leaks = SemanticsMatcher("private content") { node ->
            node.config.any { entry -> secrets.any { it in entry.value.toString() } }
        }
        for (raw in listOf(false, true)) onNode(leaks, useUnmergedTree = raw).assertDoesNotExist()
    }

    @Test
    fun readerMenuOpensReactionsForTheSelectedPost() = mounted { root ->
        openHomeSection("Inbox")
        enter("inbox-open-c8")
        onNodeWithText("Selected post").assertIsDisplayed()
        openReaderReactions(root, "post-8")
        assertEquals(listOf("page null", "post post-8", "context post-8"), trace)
    }

    @Test
    fun openingSecondThreadAndReturningDoesNotMarkEitherConversation() = mounted { root ->
        openHomeSection("Inbox")
        val inbox = root.childStack.value.active.instance
        val second = onNodeWithTag("inbox-open-c8")
        second.assert(unread).assert(hasText("Note 8")).assert(hasText("@user8@remote.example"))
        assertEquals("Open thread", second.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        enter("inbox-open-c8")
        assertIs<Child.Thread>(root.childStack.value.active.instance)
        onNodeWithText("Selected post").assertIsDisplayed()
        runOnIdle { assertTrue(systemBack.back()) }
        assertSame(inbox, root.childStack.value.active.instance)
        second.assertIsFocused().assert(unread)
        val visit = listOf("page null", "post post-8", "context post-8")
        assertEquals(visit, trace)
        enter("inbox-menu-c8")
        val mark = onNodeWithText("Mark as read").assertIsFocused()
        val duplicate = mark.action()
        val gate = CompletableDeferred<Unit>()
        receipt = gate
        mark.key(Key.Enter)
        runOnIdle { duplicate() }
        second.assert(unread)
        assertEquals(visit + "read c8", trace)
        runOnIdle { gate.complete(Unit) }
        second.assert(!unread)
        onNodeWithTag("inbox-open-c7").assert(unread)
        runOnIdle { duplicate() }
        assertEquals(visit + "read c8", trace)
    }

    @Test
    fun lostReadReceiptRechecksTheConversationBeforeAnotherWrite() = mounted {
        openHomeSection("Inbox")
        val gate = CompletableDeferred<Unit>()
        receipt = gate
        enter("inbox-menu-c8")
        onNodeWithText("Mark as read").performClick()
        runOnIdle {
            first = ConversationPage(listOf(row(7), row(8).copy(unread = false)), null)
            gate.completeExceptionally(offline())
        }
        onNodeWithTag("inbox-open-c8").assert(unread)
        enter("inbox-menu-c8")
        onNodeWithText("Mark as read").performClick()
        onNodeWithTag("inbox-open-c8").assert(!unread)
        assertEquals(listOf("page null", "read c8", "page null"), trace)
    }

    @Test
    fun failedReceiptKeepsUnreadUntilTheUserRetries() = mounted {
        openHomeSection("Inbox")
        val gate = CompletableDeferred<Unit>()
        receipt = gate
        enter("inbox-menu-c8")
        onNodeWithText("Mark as read").performClick()
        runOnIdle {
            gate.completeExceptionally(offline())
            receipt = null
        }
        onNodeWithTag("inbox-open-c8").assert(unread)
        assertEquals(listOf("page null", "read c8"), trace)
        enter("inbox-menu-c8")
        onNodeWithText("Mark as read").performClick()
        onNodeWithTag("inbox-open-c8").assert(!unread)
        onNodeWithTag("inbox-open-c7").assert(unread)
        assertEquals(listOf("page null", "read c8", "page null", "read c8"), trace)
    }

    @Test
    fun clippedSecondPageSurvivesThreadBackAndResize() {
        val width = mutableStateOf(320.dp)
        first = ConversationPage((1..5).map { row(it) }, "older")
        next = ConversationPage((6..40).map { row(it) }, null)
        mounted(width = 840f, wrap = { content -> Box(Modifier.width(width.value)) { content() } }) { root ->
            openHomeSection("Inbox")
            val list = onNodeWithTag("inbox-list")
            list.performScrollToIndex(5)
            onNodeWithTag("inbox-page").performScrollTo().performClick()
            list.performScrollToIndex(12)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            fun offset() = onNodeWithTag("inbox-row-c13").getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
            assertEquals((-17).dp, offset())
            enter("inbox-open-c14")
            runOnIdle {
                assertIs<Child.Thread>(root.childStack.value.active.instance)
                width.value = 840.dp
            }
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithTag("inbox-open-c14").assertIsFocused().assert(unread)
            assertEquals((-17).dp, offset())
            assertEquals(listOf("page null", "page older", "post post-14", "context post-14"), trace)
            onNodeWithTag("inbox-open-c13").performClick()
            onNodeWithContentDescription("Close screen").performClick()
            onNodeWithTag("inbox-open-c13").assertIsFocused().assert(unread)
            assertEquals((-17).dp, offset())
        }
    }

    @Test
    fun paginationFailureRetainsRowsAndRetriesOnlyTheFailedCursor() {
        first = first.copy(nextMaxId = "opaque-08")
        mounted { root ->
            openHomeSection("Inbox")
            val inbox = (root.childStack.value.active.instance as Child.Inbox).component
            val stale = onNodeWithTag("inbox-open-c8").action()
            val page = onNodeWithTag("inbox-page")
            val before = onNodeWithTag("inbox-row-c7").getUnclippedBoundsInRoot().top
            assertEquals(listOf("page null"), trace)
            enter("inbox-page")
            page.assertIsFocused().assert(hasText("Retry"))
            onNodeWithTag("inbox-open-c8").assert(unread).assert(hasText("Note 8"))
            assertEquals(before, onNodeWithTag("inbox-row-c7").getUnclippedBoundsInRoot().top)
            val fresh = row(8, "Replacement")
            val replacement = fresh.copy(lastStatus = requireNotNull(fresh.lastStatus).copy(id = "fresh"))
            next = ConversationPage(listOf(replacement, row(9)), null)
            page.key(Key.Enter)
            assertEquals(listOf("c7", "c8", "c9"), inbox.model.value.conversations.map { it.id })
            onNodeWithTag("inbox-open-c8").assert(hasText("Replacement"))
            concealed("Note 8")
            runOnIdle { stale() }
            assertEquals(listOf("page null", "page opaque-08", "page opaque-08"), trace)
            enter("inbox-open-c8")
            onNodeWithText("Selected post").assertIsDisplayed()
            assertEquals(listOf("post fresh", "context fresh"), trace.takeLast(2))
        }
    }

    @Test
    fun interleavedPagesRetainProtectionAndOnlyTheLatestPostOpens() {
        val secret = row(7, "Private body")
        val filter = Filter("f", "Private rule", emptyList(), null, FilterAction.HIDE, emptyList(), emptyList())
        val hidden = secret.copy(lastStatus = requireNotNull(secret.lastStatus).copy(
            filtered = listOf(FilterResult(filter, emptyList(), emptyList())),
        ))
        val middle = row(9).copy(id = secret.id)
        val latest = row(8)
        val older = latest.copy(lastStatus = requireNotNull(latest.lastStatus).copy(
            id = "earlier", createdAt = kotlinx.datetime.LocalDateTime(1900, 1, 1, 0, 0),
        ))
        first = ConversationPage(listOf(hidden, latest), "next")
        next = ConversationPage(listOf(middle, secret, older), null)
        mounted {
            openHomeSection("Inbox")
            onNodeWithTag("inbox-page").performClick()
            onNodeWithTag("inbox-open-c7").assertHasNoClickAction()
            concealed("Private")
            assertEquals(listOf("page null", "page next"), trace)
            enter("inbox-open-c8")
            assertEquals(listOf("post post-8", "context post-8"), trace.takeLast(2))
        }
    }

    @Test
    fun outgoingVisitCannotOpenOverlappingIdsAfterReplacement() = mounted { root ->
        openHomeSection("Inbox")
        val inbox = (root.childStack.value.active.instance as Child.Inbox).component
        val old = onNodeWithTag("inbox-open-c8").action()
        runOnIdle {
            inbox.onBackClick()
            old()
            account.token = "account-b"
            first = ConversationPage(listOf(row(8, "Replacement")), null)
            visitClock.scheduler.advanceUntilIdle()
            assertIs<Child.Main>(root.childStack.value.active.instance)
        }
        openHomeSection("Inbox")
        runOnIdle { old() }
        assertIs<Child.Inbox>(root.childStack.value.active.instance)
        onNodeWithTag("inbox-open-c8").assert(hasText("Replacement"))
        concealed("Note 8")
        assertEquals(listOf("page null", "page null"), trace)
    }

    @Test
    fun warningsFiltersAndMissingMessagesExposeOnlySafePreviews() {
        fun filtered(id: Int, action: FilterAction): Conversation {
            val item = row(id, "Private body")
            val match = Filter("f", "Private filter", emptyList(), null, action, emptyList(), emptyList())
            val post = requireNotNull(item.lastStatus).copy(
                spoilerText = "Private warning", filtered = listOf(FilterResult(match, listOf("Private keyword"), emptyList())),
            )
            return item.copy(lastStatus = post)
        }
        val warning = row(1, "Private content")
        val sensitive = row(2, "Private media")
        first = ConversationPage(
            listOf(
                warning.copy(lastStatus = requireNotNull(warning.lastStatus).copy(spoilerText = "Quiz result")),
                sensitive.copy(lastStatus = requireNotNull(sensitive.lastStatus).copy(sensitive = true)),
                filtered(3, FilterAction.HIDE),
                filtered(4, FilterAction.WARN),
                row(5).copy(lastStatus = null),
            ),
            null,
        )
        mounted {
            openHomeSection("Inbox")
            onNodeWithTag("inbox-open-c1").assert(hasText("Quiz result", substring = true))
            onNodeWithTag("inbox-open-c2").assertHasClickAction()
            onNodeWithTag("inbox-open-c3").assertHasNoClickAction()
            onNodeWithTag("inbox-open-c4").assertHasClickAction()
            onNodeWithTag("inbox-open-c5").assertHasNoClickAction()
            concealed("Private")
            enter("inbox-menu-c3")
            onNodeWithText("Mark as read").assertIsFocused().key(Key.Escape)
            onNodeWithTag("inbox-menu-c3").assertIsFocused()
            concealed("Private")
            assertEquals(listOf("page null"), trace)
        }
    }

    @Test
    fun deletionAndBlockingInvalidateVisibleContentAndOldActions() = mounted { root ->
        openHomeSection("Inbox")
        val inbox = (root.childStack.value.active.instance as Child.Inbox).component
        val deleted = onNodeWithTag("inbox-open-c7").action()
        val blocked = onNodeWithTag("inbox-open-c8").action()
        runOnIdle {
            inbox.removeStatus("post-7")
            inbox.onAccountBlocked("user-8")
            deleted()
            blocked()
        }
        onNodeWithTag("inbox-open-c7").assertHasNoClickAction()
        onNodeWithText("Last post unavailable").assertIsDisplayed()
        onNodeWithTag("inbox-row-c8").assertDoesNotExist()
        concealed("Note 7", "Note 8", "Sender 8", "user8@remote.example")
        assertEquals(listOf("page null"), trace)
    }

    @Test
    fun switchingAwayAndBackDiscardsPendingReceiptAndCapturedCallbacks() = mounted { root ->
        openHomeSection("Inbox")
        val inbox = (root.childStack.value.active.instance as Child.Inbox).component
        val old = onNodeWithTag("inbox-open-c8").action()
        val gate = CompletableDeferred<Unit>()
        receipt = gate
        enter("inbox-menu-c7")
        val mark = onNodeWithText("Mark as read").action()
        runOnIdle {
            mark()
            account.token = "account-b"
            account.token = credentials.token
            old()
            mark()
            gate.complete(Unit)
        }
        concealed("Note 7", "Note 8", "Sender 7", "Sender 8", "@remote.example")
        assertTrue(inbox.model.value.conversations.isEmpty())
        assertIs<Child.Inbox>(root.childStack.value.active.instance)
        assertEquals(listOf("page null", "read c7"), trace)
    }

    @Test
    fun narrowGroupHasSeparateKeyboardTargetsAtLargeScaleInBothLanguagesAndThemes() {
        first = ConversationPage(listOf(row(7).copy(accounts = (7..10).flatMap { row(it).accounts })), null)
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            trace.clear()
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
                onNodeWithContentDescription(if (ru) "Меню главной ленты" else "Home menu").performClick()
                onNodeWithText(if (ru) "Входящие" else "Inbox").performScrollTo().performClick()
                val open = onNodeWithTag("inbox-open-c7")
                val state = if (ru) "Не прочитано" else "Unread"
                open.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, state))
                for (id in 7..10) {
                    open.assert(hasContentDescription("@user$id@remote.example", substring = true))
                }
                open.assert(hasContentDescription("Note 7", substring = true))
                val menu = onNodeWithTag("inbox-menu-c7")
                for (control in listOf(open, menu)) {
                    val bounds = control.assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp)
                        .assertWidthIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                }
                val bodyBounds = open.getUnclippedBoundsInRoot()
                assertTrue(bodyBounds.right <= menu.getUnclippedBoundsInRoot().left)
                open.requestFocus().assertIsFocused().key(Key.Tab)
                menu.assertIsFocused().key(Key.Enter)
                onNodeWithText(if (ru) "Убрать из списка" else "Remove from inbox").assertIsDisplayed()
                onNodeWithText(if (ru) "Отметить прочитанной" else "Mark as read").assertIsFocused().key(Key.Enter)
                assertEquals(listOf("page null", "read c7"), trace)
            }
        }
    }
}
