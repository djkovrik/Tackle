@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.root.RootComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ServerAnnouncementsTest : PostCommandsFixture() {
    private val revisions = MutableStateFlow(0L)
    private val log = mutableListOf<String>()
    private val custom = AnnouncementReaction("sea_star", 12, false)
    private val news = Announcement("007", "<p>Maintenance</p>", false, listOf(custom, AnnouncementReaction("❤️", 7, true)))
    private val sibling = news.copy(id = "7", content = "Other", reactionsAllowed = false)
    private var notices = listOf(news, sibling)
    private var delayedRead: CompletableDeferred<Unit>? = null
    private var stale: List<Announcement>? = null
    private var failRead = false
    private var loseReply = false
    private var pending: CompletableDeferred<Unit>? = null
    private val chip = "instance-reaction-007-sea_star"
    private val mark = "instance-read-007"
    private val tab = "instance-announcements"

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = revisions
            override var token = base.token
                set(value) {
                    field = value
                    revisions.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getServerInfo() = Instance(rules = (1..24).map { Rule("$it", "Rule $it", "") })
        override suspend fun getInstanceDocument(document: InstanceDocument) = "Published"
        override suspend fun getAnnouncements(): List<Announcement> {
            record("GET")
            check(!failRead)
            delayedRead?.await()
            return stale ?: notices
        }

        override suspend fun dismissAnnouncement(id: String) {
            record("POST $id")
            notices = notices.map { if (it.id == id) it.copy(read = true) else it }
            check(!loseReply)
        }

        override suspend fun addAnnouncementReaction(id: String, name: String) = react(id, name, true)
        override suspend fun removeAnnouncementReaction(id: String, name: String) = react(id, name, false)

        private suspend fun react(id: String, name: String, add: Boolean) {
            val method = if (add) "PUT" else "DELETE"
            record("$method $id $name")
            pending?.await()
            notices = notices.map { row ->
                if (row.id != id) row else row.copy(
                    reactions = row.reactions.map {
                        if (it.name != name) it else it.copy(count = it.count + if (add) 1 else -1, me = add)
                    },
                )
            }
            check(!loseReply)
        }

        private suspend fun record(action: String) {
            val session = requireNotNull(coroutineContext[PostRequest])
            check(session.current() && session.host == "https://example.org" && session.token == credentials.token)
            log.add(action)
        }
    }

    private fun visit(
        narrow: Boolean = false,
        russian: Boolean = false,
        dark: Boolean = false,
        block: ComposeUiTest.(InstanceComponent) -> Unit,
    ) = mounted(sheet = narrow, locale = if (russian) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark) { root ->
        onNodeWithContentDescription(if (russian) "Меню главной ленты" else "Home menu").performClick()
        onNodeWithText(if (russian) "О сервере" else "About this server").performScrollTo().performClick()
        val screen = runOnIdle { assertIs<RootComponent.Child.Instance>(root.childStack.value.active.instance).component }
        onNodeWithTag(tab).performClick()
        block(screen)
    }

    @Test
    fun acknowledgedWritesSurviveStaleReadsUntilEachExactChangeIsEchoed() = visit { screen ->
        val reaction = onNodeWithTag(chip)
        stale = notices
        reaction.performClick()
        reaction.assertIsSelected()
        val selected = news.copy(reactions = listOf(custom.copy(me = true), news.reactions.last()))
        assertEquals(listOf(selected, sibling), screen.model.value.announcements)
        runOnIdle {
            stale = null
            screen.refresh()
        }
        reaction.assertIsSelected()
        assertEquals(notices, screen.model.value.announcements)
        stale = notices
        reaction.performClick()
        reaction.assertIsNotSelected()
        assertEquals(custom.copy(count = 13), screen.model.value.announcements.first().reactions.first())
        runOnIdle {
            stale = null
            screen.refresh()
        }
        reaction.assertIsNotSelected()
        assertEquals(listOf(news, sibling), screen.model.value.announcements)
        stale = notices
        onNodeWithTag(mark).performClick()
        onNodeWithTag(mark).assertDoesNotExist()
        runOnIdle {
            screen.onReadClick("007")
            stale = null
            screen.refresh()
        }
        onNodeWithTag(mark).assertDoesNotExist()
        assertEquals(listOf(news.copy(read = true), sibling), screen.model.value.announcements)
        assertEquals(listOf("PUT 007 sea_star", "DELETE 007 sea_star", "POST 007"), log.filterNot { it == "GET" })
        assertEquals(7, log.count { it == "GET" })
    }

    @Test
    fun lateHiddenRefreshFollowsTheCurrentClippedRowAfterReturning() {
        for (scrollAgain in listOf(false, true)) {
            delayedRead = null
            notices = (1..24).map { news.copy(id = "id-$it") }
            visit { screen ->
                val list = onNodeWithTag("instance-announcements-list")
                list.performScrollToIndex(6)
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
                onNodeWithTag(tab).requestFocus().key(Key.DirectionLeft)
                val gate = CompletableDeferred<Unit>()
                runOnIdle {
                    delayedRead = gate
                    screen.refresh()
                }
                onNodeWithTag("instance-about").assertIsFocused().key(Key.DirectionRight)
                onNodeWithTag(tab).assertIsFocused()
                if (scrollAgain) {
                    list.performScrollToIndex(11)
                    list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 23f) }
                    onNodeWithTag("instance-status-id-13").requestFocus()
                }
                val focus = onNodeWithTag(if (scrollAgain) "instance-status-id-13" else tab)
                focus.assertIsFocused()
                val row = onNodeWithTag(if (scrollAgain) "instance-announcement-id-12" else "instance-announcement-id-7")
                fun offset() = row.getUnclippedBoundsInRoot().top - list.getUnclippedBoundsInRoot().top
                val clipped = offset()
                assertTrue(clipped.value < 0)
                runOnIdle {
                    notices = (1..48).map { news.copy(id = "inserted-$it") } + notices
                    gate.complete(Unit)
                }
                focus.assertIsFocused()
                assertEquals(clipped, offset())
                assertEquals(72, screen.model.value.announcements.size)
            }
        }
    }

    @Test
    fun keyboardTargetsOnlyTheExactRowAndRestoresFocusAfterMarkingRead() = visit { screen ->
        val reaction = onNodeWithTag(chip)
        val obsolete = reaction.action()
        reaction.requestFocus().key(Key.Enter)
        reaction.assertIsSelected().assertIsFocused()
        runOnIdle { obsolete() }
        onNodeWithText("sea_star 13").assertIsDisplayed()
        val added = news.copy(reactions = listOf(custom.copy(count = 13, me = true), news.reactions.last()))
        assertEquals(listOf(added, sibling), screen.model.value.announcements)
        reaction.key(Key.Enter)
        reaction.assertIsNotSelected().assertIsFocused()
        assertEquals(listOf(news, sibling), screen.model.value.announcements)
        onNodeWithTag(mark).requestFocus().key(Key.Enter)
        onNodeWithTag("instance-status-007").assertIsFocused()
        onNodeWithTag(mark).assertDoesNotExist()
        assertEquals(listOf(news.copy(read = true), sibling), screen.model.value.announcements)
        assertEquals(listOf("GET", "PUT 007 sea_star", "GET", "DELETE 007 sea_star", "GET", "POST 007", "GET"), log)
    }

    @Test
    fun returningFromHomeReadsTheExactServerRowsWithoutCreatingReactions() = mounted { root ->
        openHomeSection("About this server")
        onNodeWithTag(tab).performClick()
        onNodeWithTag(chip).performClick()
        onNodeWithTag("instance-read-7").performClick()
        val saved = listOf(
            news.copy(reactions = listOf(custom.copy(count = 13, me = true), news.reactions.last())),
            sibling.copy(read = true),
        )
        assertEquals(saved, notices)
        runOnIdle { assertTrue(systemBack.back()) }
        onNodeWithContentDescription("Home menu").assertIsFocused()
        openHomeSection("About this server")
        onNodeWithTag(tab).performClick()
        onNodeWithTag(chip).assertIsSelected()
        onNodeWithTag(mark).assertIsDisplayed()
        onNodeWithTag("instance-read-7").assertDoesNotExist()
        val current = runOnIdle { assertIs<RootComponent.Child.Instance>(root.childStack.value.active.instance).component }
        assertEquals(saved, current.model.value.announcements)
        assertEquals(listOf("GET", "PUT 007 sea_star", "GET", "POST 7", "GET", "GET"), log)
    }

    @Test
    fun disabledReactionsPreserveTheServerChoiceAndAllowManualReading() = visit { screen ->
        onNodeWithTag("instance-reaction-7-❤️").assertIsNotEnabled().assertIsSelected()
        onNodeWithTag("instance-reaction-7-👍").assertDoesNotExist()
        onNodeWithText("Reactions are disabled.").assertIsDisplayed()
        runOnIdle { screen.onReactionClick("7", "sea_star") }
        onNodeWithTag("instance-read-7").performClick()
        assertEquals(listOf(news, sibling.copy(read = true)), screen.model.value.announcements)
        assertEquals(listOf("GET", "POST 7", "GET"), log)
    }

    @Test
    fun ambiguousReactionAndFailedCheckNeverReplayTheWrite() = visit { screen ->
        loseReply = true
        onNodeWithTag(chip).requestFocus().key(Key.Enter)
        val retry = onNodeWithTag("instance-retry-write").assertIsFocused()
        val stale = retry.action()
        failRead = true
        retry.key(Key.Enter)
        assertEquals(listOf(news, sibling), screen.model.value.announcements)
        failRead = false
        onNodeWithTag("instance-retry-ANNOUNCEMENTS").assertIsFocused().key(Key.Enter)
        onNodeWithTag(chip).assertIsSelected()
        runOnIdle { stale() }
        assertEquals(listOf("GET", "PUT 007 sea_star", "GET", "GET"), log)
        assertEquals(notices, screen.model.value.announcements)
    }

    @Test
    fun staleCallbacksCannotWriteFromHiddenOrReopenedTabsOrAfterBack() = visit {
        val oldRead = onNodeWithTag(mark).action()
        val oldReaction = onNodeWithTag(chip).action()
        val about = onNodeWithTag("instance-about").action()
        runOnIdle {
            about()
            oldRead()
            oldReaction()
        }
        onNodeWithTag("instance-about").assertIsSelected()
        runOnIdle { oldRead() }
        onNodeWithTag(tab).performClick()
        runOnIdle { oldReaction() }
        val current = onNodeWithTag(mark).action()
        onNodeWithTag(tab).requestFocus().key(Key.Escape)
        onNodeWithContentDescription("Home menu").assertIsFocused()
        runOnIdle { current() }
        assertEquals(listOf("GET"), log)
    }

    @Test
    fun hiddenFailureRetryExpiresAndLateSuccessCannotStealTabFocus() = visit { screen ->
        loseReply = true
        onNodeWithTag(mark).performClick()
        val old = onNodeWithTag("instance-retry-write").action()
        onNodeWithTag("instance-about").performClick()
        runOnIdle { old() }
        onNodeWithTag(tab).performClick()
        runOnIdle { old() }
        assertEquals(listOf("GET", "POST 007"), log)
        onNodeWithTag("instance-retry-write").performClick()
        onNodeWithTag(mark).assertDoesNotExist()
        loseReply = false
        pending = CompletableDeferred()
        onNodeWithTag(chip).requestFocus().key(Key.Enter)
        onNodeWithContentDescription("Refresh").assertIsNotEnabled()
        onNodeWithTag("instance-read-7").assertIsNotEnabled()
        onNodeWithTag(tab).requestFocus()
        runOnIdle { pending?.complete(Unit) }
        onNodeWithTag(tab).assertIsFocused()
        assertEquals(notices, screen.model.value.announcements)
        assertEquals(listOf("GET", "POST 007", "GET", "PUT 007 sea_star", "GET"), log)
    }

    @Test
    fun originChangeOrAccountRoundTripExpiresOldRowsAndInFlightResults() {
        for (host in listOf(true, false)) {
            pending = CompletableDeferred()
            log.clear()
            notices = listOf(news)
            visit { screen ->
                val stale = onNodeWithTag(mark).action()
                onNodeWithTag(chip).performClick()
                runOnIdle {
                    if (host) account.domainNormalized = "https://example.org:8443" else {
                        account.token = "replacement"
                        account.token = credentials.token
                    }
                    stale()
                    pending?.complete(Unit)
                }
                assertTrue(screen.model.value.announcements.isEmpty())
                assertEquals(listOf("GET", "PUT 007 sea_star"), log)
            }
        }
    }

    @Test
    fun confirmedReadSurvivesFailedRefreshAndOnlyTheGetIsRetried() = visit { screen ->
        failRead = true
        onNodeWithTag(mark).requestFocus().key(Key.Enter)
        onNodeWithTag(mark).assertDoesNotExist()
        assertEquals(listOf(news.copy(read = true), sibling), screen.model.value.announcements)
        failRead = false
        onNodeWithTag("instance-retry-ANNOUNCEMENTS").assertIsFocused().key(Key.Enter)
        assertEquals(listOf("GET", "POST 007", "GET", "GET"), log)
        assertEquals(notices, screen.model.value.announcements)
    }

    @Test
    fun emptyAppearsOnlyAfterSuccessfulRead() {
        failRead = true
        notices = emptyList()
        visit {
            onNodeWithText("No announcements yet.").assertDoesNotExist()
            failRead = false
            onNodeWithTag("instance-retry-ANNOUNCEMENTS").performClick()
            onNodeWithText("No announcements yet.").assertIsDisplayed()
            assertEquals(listOf("GET", "GET"), log)
        }
    }

    @Test
    fun narrowTabsRetainClippedRowsAndKeyboardFocusAcrossRefresh() {
        for (russian in listOf(false, true)) for (dark in listOf(false, true)) {
            notices = (1..24).map { news.copy(id = "id-$it") }
            log.clear()
            visit(narrow = true, russian = russian, dark = dark) { screen ->
                val list = onNodeWithTag("instance-announcements-list")
                list.performScrollToIndex(6)
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
                val row = onNodeWithTag("instance-announcement-id-7")
                val top = row.getUnclippedBoundsInRoot().top
                assertTrue(top < list.getUnclippedBoundsInRoot().top)
                onNodeWithTag(tab).requestFocus().key(Key.DirectionLeft)
                val about = onNodeWithTag("instance-about").assertIsFocused()
                onNodeWithTag("instance-overview-list").performScrollToIndex(5)
                onNodeWithTag("instance-rules-toggle").performScrollTo().performClick()
                val overview = onNodeWithTag("instance-overview-list")
                overview.performScrollToIndex(10)
                overview.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
                val rule = onNodeWithText("Rule 9")
                val position = rule.getUnclippedBoundsInRoot().top
                runOnIdle {
                    notices = (1..48).map { news.copy(id = "inserted-$it") } + notices
                    screen.refresh()
                }
                about.requestFocus().key(Key.DirectionRight)
                onNodeWithTag(tab).assertIsFocused()
                assertEquals(top, row.getUnclippedBoundsInRoot().top)
                val button = onNodeWithTag("instance-read-id-7").performScrollTo().assertIsDisplayed()
                val bounds = button.getUnclippedBoundsInRoot()
                assertTrue(bounds.bottom.value - bounds.top.value >= 48f && bounds.left.value >= 0f && bounds.right.value <= 320f)
                onNodeWithTag(tab).requestFocus().key(Key.DirectionLeft)
                assertEquals(position, rule.getUnclippedBoundsInRoot().top)
                runOnIdle { assertTrue(systemBack.back()) }
                onNodeWithContentDescription(if (russian) "Меню главной ленты" else "Home menu").assertIsFocused()
                assertEquals(listOf("GET", "GET"), log)
                assertTrue(notices.none { it.read })
            }
        }
    }
}
