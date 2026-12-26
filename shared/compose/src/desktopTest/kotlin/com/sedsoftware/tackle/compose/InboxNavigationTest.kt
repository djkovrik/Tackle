package com.sedsoftware.tackle.compose

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import java.net.HttpURLConnection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalTestApi::class)
class InboxNavigationTest : NavigationTestSession() {
    override val savedPreferences = UserPreferences(visibility = StatusVisibility.PUBLIC)
    private val unread = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Unread")
    private val alex = StatusPreviewStubs.status.account.copy(id = "2", acct = "alex@remote.example", avatar = "", avatarStatic = "")
    private val post = StatusPreviewStubs.status.copy(
        id = "82", account = alex, visibility = StatusVisibility.DIRECT,
        mentions = listOf(StatusMention("1", "me", "https://example.org/@me", "me")),
    )
    private var conversation = Conversation("17", true, listOf(alex), post)
    private val reads = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val contexts = mutableListOf<String>()
    private val removed = mutableListOf<String>()
    private val deletedStatuses = mutableListOf<String>()
    private val attempts = mutableListOf<NewStatusBundle>()
    private var failFirstSend = false
    private var failNextLoad = false

    private fun offline() = TackleException.RemoteServerException(null, HttpURLConnection.HTTP_UNAVAILABLE, "Offline")

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getPreferences() = savedPreferences

        override suspend fun conversations(maxId: String?): ConversationPage {
            if (failNextLoad) {
                failNextLoad = false
                throw offline()
            }
            return ConversationPage(listOf(conversation).filterNot { it.id in removed }, null)
        }

        override suspend fun readConversation(id: String): Conversation {
            reads.add(id)
            conversation = conversation.copy(unread = false)
            return conversation
        }

        override suspend fun getStatus(id: String): Status {
            opened.add(id)
            return post
        }

        override suspend fun getStatusContext(id: String): StatusContext {
            contexts.add(id)
            return StatusContext(emptyList(), emptyList())
        }

        override suspend fun deleteConversation(id: String) {
            removed.add(id)
        }

        override suspend fun deleteStatus(id: String, deleteMedia: Boolean) {
            deletedStatuses.add(id)
        }

        override suspend fun sendStatus(bundle: NewStatusBundle): Status {
            attempts.add(bundle)
            if (failFirstSend && attempts.size == 1) {
                throw offline()
            }
            val sent = post.copy(
                id = "83", account = alex.copy(id = "1", acct = "me"), contentAsPlainText = bundle.status,
                inReplyToId = bundle.inReplyToId, visibility = bundle.visibility,
            )
            conversation = conversation.copy(unread = false, lastStatus = sent)
            return sent
        }
    }

    @Test
    fun readAndRemoveUseConversationIdButThreadUsesLastStatusId() = withSession {
        openHomeSection("Inbox")
        onNodeWithTag("inbox-open-17").assertIsDisplayed().assert(unread)
        onNodeWithTag("inbox-menu-17").performClick()
        onNodeWithText("Mark as read").performClick()
        waitUntil { onAllNodes(unread).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("inbox-open-17").assert(!unread)
        assertEquals(listOf("17"), reads)
        onNodeWithTag("inbox-open-17").performClick()
        onNodeWithText("Selected post").assertIsDisplayed()
        assertEquals(listOf("82"), opened)
        assertEquals(listOf("82"), contexts)
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithTag("inbox-menu-17").performClick()
        onNodeWithText("Remove from inbox").performClick()
        assertTrue(removed.isEmpty())
        onNodeWithText("Remove").performClick()
        onNodeWithText("No direct messages yet.").assertIsDisplayed()
        onNodeWithText("@alex@remote.example").assertDoesNotExist()
        assertEquals(listOf("17"), removed)
        assertTrue(deletedStatuses.isEmpty())
    }

    @Test
    fun retryRestoresConversationWithoutOfferingAMissingThread() = withSession {
        failNextLoad = true
        conversation = conversation.copy(lastStatus = null)
        openHomeSection("Inbox")
        onNodeWithText("Retry").performClick()
        onNodeWithText("Last post unavailable").assertIsDisplayed()
        onNodeWithTag("inbox-open-17").assertHasNoClickAction()
        onNodeWithTag("inbox-menu-17").performClick()
        onNodeWithText("Mark as read").performClick()
        waitUntil { onAllNodes(unread).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag("inbox-open-17").assert(!unread)
        assertEquals(listOf("17"), reads)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun newMessageKeepsTheDraftAndRetriesTheSameDirectSubmission() = withSession {
        failFirstSend = true
        openHomeSection("Inbox")
        onNodeWithContentDescription("New message").performClick()
        onNodeWithText("Direct").assertIsDisplayed()
        onNode(hasSetTextAction()).performTextInput("Meet at noon")
        onNodeWithContentDescription("Send").assertIsNotEnabled()
        val draft = "@alex@remote.example @sam Meet at noon"
        onNode(hasSetTextAction()).performTextReplacement(draft)
        onNodeWithContentDescription("Send").performClick()
        onNodeWithText(draft).assertIsDisplayed()
        assertEquals(1, attempts.size)
        mainClock.advanceTimeBy(1.seconds.inWholeMilliseconds)
        onNodeWithContentDescription("Send").performClick()
        onNodeWithText("Inbox").assertIsDisplayed()
        onNodeWithText(draft).assertIsDisplayed()
        assertEquals(2, attempts.size)
        val first = attempts.first()
        assertEquals(StatusVisibility.DIRECT, first.visibility)
        assertEquals(draft, first.status)
        assertEquals("", first.inReplyToId)
        assertEquals(first, attempts.last())
        assertEquals(first.idempotencyKey, attempts.last().idempotencyKey)
    }

    @Test
    fun threadReplyAddressesTheSenderAndStaysDirect() = withSession {
        openHomeSection("Inbox")
        onNodeWithTag("inbox-open-17").performClick()
        // The reply button shows the selected post's reply count.
        onNodeWithContentDescription("Reply")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, post.repliesCount.toString()))
            .performScrollTo().performClick()
        onNodeWithText("Direct").performClick()
        onNodeWithText("Visible to mentioned users only").assertIsDisplayed()
        onNodeWithText("Public").assertDoesNotExist()
        onNodeWithText("Quiet").assertDoesNotExist()
        onNodeWithText("Private").assertDoesNotExist()
        onNodeWithContentDescription("Cancel").performClick()
        onNodeWithText("Replying to @alex@remote.example").assertIsDisplayed()
        onNodeWithText("Everyone you mention will see this message. There’s no end-to-end encryption.", substring = true)
            .assertIsDisplayed()
        onNode(hasSetTextAction()).performTextReplacement("See you")
        onNodeWithContentDescription("Send").assertIsNotEnabled()
        onNodeWithText("Replying to @alex@remote.example").assertIsDisplayed()
        assertTrue(attempts.isEmpty())
        onNode(hasSetTextAction()).performTextReplacement("@alex@remote.example See you")
        onNodeWithContentDescription("Send").performClick()
        onNodeWithText("Thread").assertIsDisplayed()
        val reply = attempts.single()
        assertEquals("82", reply.inReplyToId)
        assertEquals("@alex@remote.example See you", reply.status)
        assertEquals(StatusVisibility.DIRECT, reply.visibility)
    }
}
