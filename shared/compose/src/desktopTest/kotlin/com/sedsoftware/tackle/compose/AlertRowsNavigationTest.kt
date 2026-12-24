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
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.domain.model.QuoteState
import java.util.Locale
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AlertRowsNavigationTest : PostCommandsFixture() {
    private val width = mutableStateOf(320.dp)
    private val reads = mutableListOf<String>()
    private var thirdPage = false
    private var v2 = true
    private val actor = other.account.copy(id = "3", displayName = "Sam", acct = "sam@remote.example")
    private var target = other.copy(id = "553")
    private val key get() = if (v2) "group-89" else "89"

    private fun event(id: Int) = Alert(
        key = if (v2) "group-$id" else "$id",
        notificationId = id.toString(),
        type = "favourite",
        accounts = listOf(if (v2 && id == 89) actor else other.account),
        status = when (id) {
            95 -> other.copy(id = "101")
            89 -> target
            else -> null
        },
        count = if (v2 && id == 89) 37 else 1,
        grouped = v2,
    )

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun alerts(type: String?, maxId: String?, grouped: Boolean): AlertPage {
            reads += "feed $type $maxId"
            return when {
                type == null -> AlertPage(listOf(event(99)), null, v2)
                maxId == null -> AlertPage((98 downTo 95).map(::event), "second", v2)
                maxId == "second" -> AlertPage((94 downTo 60).map(::event), "third", v2)
                else -> AlertPage(listOf(event(59)), null, v2)
            }
        }

        override suspend fun getPreferences() = UserPreferences(expandSpoilers = false)
        override suspend fun unreadAlerts(grouped: Boolean) = 7
        override suspend fun alert(key: String, grouped: Boolean) = event(89).also { reads += "details $key $grouped" }
        override suspend fun alertAccounts(key: String, maxId: String?): AccountPage {
            reads += "accounts $key $maxId"
            if (maxId == null) return AccountPage(listOf(actor), "next")
            return AccountPage(listOf(other.account), if (thirdPage && maxId == "next") "last" else null)
        }

        override suspend fun getAccount(id: String) = other.account.copy(id = id, showFeatured = false).also { reads += "profile $id" }
        override suspend fun getStatus(id: String) = target.also { reads += "post $id" }
        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), emptyList()).also { reads += "context $id" }
    }

    private fun RootComponent.alerts() = ((childStack.value.active.instance as Child.Main).component.childStack.value
        .active.instance as MainComponent.Child.NotificationsTab).component.alerts

    private fun ComposeUiTest.open() {
        onNodeWithContentDescription("Notifications").performClick()
        onNodeWithTag("alerts-types").performClick()
        onNode(hasText("Favourites") and hasAnyAncestor(isPopup())).performScrollTo().performClick()
        val list = onNodeWithTag("alerts-feed")
        list.performScrollToIndex(3)
        onNodeWithTag("alerts-more").performScrollTo().performClick()
        list.performScrollToIndex(8)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        verifyReadingPosition()
    }

    private fun ComposeUiTest.verifyReadingPosition() {
        val first = onNodeWithTag("alerts-row-${event(90).key}").getUnclippedBoundsInRoot()
        val top = onNodeWithTag("alerts-feed").getUnclippedBoundsInRoot().top
        assertEquals(top - 17.dp, first.top)
        assertTrue(first.bottom > top)
        onNodeWithTag("alerts-types").assertTextEquals("Favourites")
        onNodeWithTag("alerts-unread").assertTextEquals("7")
    }

    private fun ComposeUiTest.enter(tag: String) {
        onNodeWithTag(tag).assertIsDisplayed().requestFocus().assertIsFocused().key(Key.Enter)
    }

    @Test
    fun groupedParticipantAndPostReturnToClippedPageTwoAfterResizeAndPageChanges() = roundTrip()

    @Test
    fun individualParticipantAndPostReturnWithoutGroupAccountRequests() {
        v2 = false
        roundTrip()
    }

    private fun roundTrip() = mounted(width = 840f, wrap = { content -> Box(Modifier.width(width.value)) { content() } }) { root ->
        open()
        val main = root.childStack.value.active.instance
        val alerts = root.alerts()
        enter("alerts-details-$key")
        if (v2) enter("alerts-more-accounts")
        onNodeWithTag("alerts-thread-$key").assertDoesNotExist()
        enter("alerts-preview-$key")
        onNodeWithTag("alerts-participant-2").assertIsDisplayed()
        verifyReadingPosition()
        enter("alerts-participant-2")
        runOnIdle {
            assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
            width.value = 840.dp
            alerts.onLoadMore()
            alerts.removeStatus("101")
        }
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle { assertTrue(systemBack.back()) }
        assertSame(main, root.childStack.value.active.instance)
        onNodeWithTag("alerts-participant-2").assertIsFocused()
        verifyReadingPosition()
        enter("alerts-details-$key")
        onNodeWithTag("alerts-participant-2").assertDoesNotExist()
        enter("alerts-thread-$key")
        runOnIdle {
            assertIs<Child.Thread>(root.childStack.value.active.instance)
            width.value = 320.dp
        }
        onNodeWithText("Selected post").assertIsDisplayed()
        onNodeWithContentDescription("Close screen").performClick()
        assertSame(main, root.childStack.value.active.instance)
        onNodeWithTag("alerts-thread-$key").assertIsFocused()
        verifyReadingPosition()
        val expected = buildList {
            addAll(listOf("feed null null", "feed favourite null", "feed favourite second", "details $key $v2"))
            if (v2) addAll(listOf("accounts $key null", "accounts $key next"))
            addAll(listOf("profile 2", "feed favourite third", "post 553", "context 553"))
        }
        assertEquals(expected, reads)
    }

    @Test
    fun repeatedActorRestoresOnlyTheChosenRowsAvatar() = mounted { root ->
        open()
        val avatar = onNode(hasTestTag("alerts-actor-2") and hasAnyAncestor(hasTestTag("alerts-row-group-88")))
        avatar.assertIsDisplayed().requestFocus().assertIsFocused().key(Key.Enter)
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle {
            assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
            assertTrue(systemBack.back())
        }
        avatar.assertIsFocused()
        verifyReadingPosition()
        assertEquals(listOf("profile 2"), reads.filter { it.startsWith("profile ") })
    }

    @Test
    fun postAuthorReturnsToTheExpandedByline() = mounted { root ->
        open()
        enter("alerts-preview-$key")
        enter("alerts-author-$key")
        onNodeWithContentDescription("Profile actions").assertIsDisplayed()
        runOnIdle {
            assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
            assertTrue(systemBack.back())
        }
        onNodeWithTag("alerts-author-$key").assertIsFocused()
        verifyReadingPosition()
        assertEquals(listOf("profile 2"), reads.filter { it.startsWith("profile ") })
    }

    @Test
    fun openingParticipantsAndExpandingThePostLeaveSpoilerTextConcealed() {
        val secret = "Answer behind the warning"
        target = target.copy(content = secret, contentAsPlainText = secret, text = secret, spoilerText = "Quiz result")
        mounted {
            open()
            onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            enter("alerts-details-$key")
            onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            enter("alerts-preview-$key")
            onNodeWithText("Quiz result", substring = true, useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            onNodeWithTag("alerts-participant-3").assertIsDisplayed()
            enter("alerts-collapse-post-$key")
            onNodeWithTag("alerts-participant-3").assertIsDisplayed()
            onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            assertTrue(reads.none { it.startsWith("context ") || it.startsWith("post ") })
        }
    }

    @Test
    fun expandedOwnPostRequiresSeparateConsentAndCancelDoesNotWrite() {
        target = own
        mounted { root ->
            open()
            enter("alerts-preview-$key")
            trigger().performScrollTo()
            confirmDialog()
            onNodeWithText("Cancel").assertIsFocused().key(Key.Escape)
            runOnIdle {
                assertIs<Child.Main>(root.childStack.value.active.instance)
                assertTrue(calls.isEmpty())
            }
        }
    }

    @Test
    fun collapseRetiresTheMenuWithoutReopeningOnExpansion() {
        target = own
        mounted {
            open()
            enter("alerts-preview-$key")
            val collapse = onNodeWithTag("alerts-collapse-post-$key").action()
            trigger().performScrollTo().performClick()
            val captured = onNodeWithText("Delete").action()
            runOnIdle { collapse() }
            onNodeWithText("Delete").assertDoesNotExist()
            enter("alerts-preview-$key")
            runOnIdle { captured() }
            onNodeWithText("Delete").assertDoesNotExist()
            onNodeWithText("Delete post?").assertDoesNotExist()
            assertTrue(calls.isEmpty())
        }
    }

    @Test
    fun collapsedAlertCannotReuseThePreviousDeletePrompt() {
        target = own
        mounted {
            open()
            enter("alerts-preview-$key")
            val collapse = onNodeWithTag("alerts-collapse-post-$key").action()
            trigger().performScrollTo()
            confirmDialog()
            val stale = onNodeWithText("Delete").action()
            runOnIdle { collapse() }
            onNodeWithText("Delete post?").assertDoesNotExist()
            enter("alerts-preview-$key")
            runOnIdle { stale() }
            onNodeWithText("Delete post?").assertDoesNotExist()
            assertTrue(calls.isEmpty())
        }
    }

    @Test
    fun readerMenuOpensReactionsForTheSelectedPost() = mounted { root ->
        open()
        enter("alerts-preview-$key")
        openReaderReactions(root, target.id)
        assertTrue(reads.none { it.startsWith("context ") })
    }

    @Test
    fun deletingStatusInvalidatesCapturedActionsEvenWhenActorAppearsElsewhere() = mounted { root ->
        open()
        enter("alerts-details-$key")
        if (v2) enter("alerts-more-accounts")
        enter("alerts-preview-$key")
        val profile = onNodeWithTag("alerts-participant-2").action()
        val thread = onNodeWithTag("alerts-thread-$key").action()
        val main = root.childStack.value.active.instance
        runOnIdle {
            root.alerts().removeStatus(target.id)
            profile()
            thread()
        }
        onNodeWithTag("alerts-row-$key").assertDoesNotExist()
        assertSame(main, root.childStack.value.active.instance)
        assertTrue(reads.none { it.startsWith("profile ") || it.startsWith("context ") })
    }

    @Test
    fun staleMoreCannotAdvanceNewPageOrReopenedParticipants() = mounted {
        thirdPage = true
        open()
        enter("alerts-details-$key")
        val old = onNodeWithTag("alerts-more-accounts").action()
        runOnIdle { old() }
        waitForIdle()
        runOnIdle { old() }
        waitForIdle()
        assertEquals(2, reads.count { it.startsWith("accounts ") })
        enter("alerts-details-$key")
        enter("alerts-details-$key")
        runOnIdle { old() }
        waitForIdle()
        assertEquals(3, reads.count { it.startsWith("accounts ") })
        enter("alerts-more-accounts")
        enter("alerts-more-accounts")
        assertEquals("accounts $key last", reads.last())
    }

    @Test
    fun spoilerCollapseImmediatelyRetiresQuotedPostAndBlockedQuoteHasNoAction() {
        val quoted = other.copy(id = "057", contentAsPlainText = "Restricted quote")
        for (state in listOf(QuoteState.ACCEPTED, QuoteState.BLOCKED_ACCOUNT)) {
            target = target.copy(spoilerText = "Quiz result", quote = StatusQuote(state, quoted))
            mounted { root ->
                open()
                enter("alerts-preview-$key")
                val warning = onNodeWithText("Quiz result")
                warning.performClick()
                val card = onNodeWithTag("alerts-quote-$key")
                if (state == QuoteState.ACCEPTED) {
                    val old = card.action()
                    val hide = warning.action()
                    runOnIdle { hide(); old() }
                    card.assertDoesNotExist()
                    runOnIdle { old() }
                } else {
                    card.assertHasNoClickAction()
                }
                for (unmerged in listOf(false, true)) {
                    onNodeWithText("Restricted quote", substring = true, useUnmergedTree = unmerged).assertDoesNotExist()
                }
                assertIs<Child.Main>(root.childStack.value.active.instance)
                assertTrue(reads.none { it.startsWith("post ") || it.startsWith("context ") })
            }
        }
    }

    @Test
    fun backFocusReturnsToSecondMentionAndCollapsedLinkCannotReopenProfile() {
        val text = "@sam and @alex"
        target = target.copy(
            content = text, contentAsPlainText = text, text = text,
            mentions = listOf(StatusMention("3", "sam", "", "sam"), StatusMention("2", "alex", "", "alex")),
        )
        mounted { root ->
            open()
            enter("alerts-preview-$key")
            onNodeWithTag("alerts-author-$key").requestFocus().key(Key.Tab)
            onNode(isFocused(), useUnmergedTree = true).key(Key.Tab)
            repeat(2) {
                val link = onNode(isFocused() and hasAnyAncestor(hasTestTag("alerts-text-$key")), useUnmergedTree = true)
                link.key(Key.Enter)
                onNodeWithContentDescription("Profile actions").assertIsDisplayed()
                runOnIdle { assertTrue(systemBack.back()) }
                verifyReadingPosition()
                link.assertIsFocused()
            }
            val body = onNodeWithTag("alerts-text-$key", useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.Text].single()
            val stale = body.getLinkAnnotations(0, body.length).last().item as LinkAnnotation.Clickable
            val hide = onNodeWithTag("alerts-collapse-post-$key").action()
            runOnIdle { hide(); stale.linkInteractionListener!!.onClick(stale) }
            onNodeWithTag("alerts-thread-$key").assertDoesNotExist()
            assertIs<Child.Main>(root.childStack.value.active.instance)
            assertEquals(listOf("profile 2", "profile 2"), reads.filter { it.startsWith("profile ") })
        }
    }

    @Test
    fun narrowGroupAndPostExpandIndependentlyInBothLocalesAndThemes() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH) {
                onNodeWithContentDescription(if (ru) "Уведомления" else "Notifications").performClick()
                onNodeWithTag("alerts-types").performClick()
                onNodeWithText(if (ru) "Избранное" else "Favourites").performScrollTo().performClick()
                val list = onNodeWithTag("alerts-feed")
                list.performScrollToIndex(3)
                onNodeWithTag("alerts-more").performScrollTo().performClick()
                list.performScrollToIndex(9)
                enter("alerts-details-$key")
                onNodeWithText(if (ru) "В избранном · 37" else "Favourites · 37").assertIsDisplayed()
                onNodeWithTag("alerts-thread-$key").assertDoesNotExist()
                onNodeWithTag("alerts-preview-$key").performScrollTo().performClick()
                val row = onNodeWithTag("alerts-author-$key").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue(row.left >= 0.dp && row.right <= 320.dp)
                onNodeWithTag("alerts-collapse-post-$key").performScrollTo().performClick()
                onNodeWithTag("alerts-participant-3").performScrollTo().assertIsDisplayed()
            }
        }
    }
}
