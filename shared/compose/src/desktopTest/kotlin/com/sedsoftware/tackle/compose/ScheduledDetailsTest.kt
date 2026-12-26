@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.domain.model.ScheduledStatusPoll
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import java.util.Locale
import java.util.TimeZone as JavaZone
import com.sedsoftware.tackle.root.WindowClose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone

class ScheduledDetailsTest : PostCommandsFixture() {
    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val settings = super.testSettings(instance, own)
        account = object : TackleSettings by settings {
            override var token = settings.token
        }
        return account
    }

    private val original = ScheduledStatus(
        "lake", LocalDateTime.parse("2090-01-01T23:40"), ScheduledStatusParams("Winter walk"),
        scheduledInstant = Instant.parse("2090-01-01T20:40:00Z"),
    )
    private val updated = original.copy(
        scheduledAt = LocalDateTime.parse("2090-01-02T00:20"), scheduledInstant = Instant.parse("2090-01-01T21:20:00Z"),
    )
    private var post = original
    private val puts = mutableListOf<Pair<String, String>>()
    private val deletes = mutableListOf<String>()
    private val put = CompletableDeferred<ScheduledStatus>()
    private var deletion = CompletableDeferred<Unit>()
    private var reads = 0

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getScheduledStatuses(maxId: String?): ScheduledStatusPage {
            reads++
            // Even the reconciliation page is stale.
            return ScheduledStatusPage(listOf(post), null)
        }

        override suspend fun getScheduledStatus(id: String) = post.also { check(id == post.id) }

        override suspend fun updateScheduledStatus(id: String, scheduledAt: String): ScheduledStatus {
            puts += id to scheduledAt
            if (puts.size == 1) error("Offline")
            return put.await()
        }

        override suspend fun deleteScheduledStatus(id: String) {
            deletes += id
            deletion.await()
        }
    }

    private fun ComposeUiTest.openDetails(root: RootComponent, ru: Boolean = false) = run {
        onNodeWithContentDescription(if (ru) "Меню главной ленты" else "Home menu").performClick()
        onNodeWithText(if (ru) "Запланированные" else "Scheduled").performScrollTo().performClick()
        onNodeWithTag("queue.row.lake").performClick()
        runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component }
    }

    @Test
    fun staleRevealAfterTokenReplacementCannotExposeContentOrOpenPanels() {
        post = original.copy(
            params = ScheduledStatusParams(
                "Secret", spoilerText = "Spoiler", sensitive = true,
                poll = ScheduledStatusPoll(false, false, options = listOf("Hidden choice", "Other")),
            ),
            mediaAttachments = listOf(MediaAttachment("p", MediaAttachmentType.IMAGE, "full", "preview", "", "Lake", "", null)),
        )
        val requests = mutableSetOf<String>()
        mounted(wrap = { content ->
            CompositionLocalProvider(LocalImageRequestObserver provides { requests.add(it) }) { content() }
        }) { root ->
            val queue = openDetails(root)
            val reveal = onNodeWithTag("details.reveal").action()
            runOnIdle {
                val details = requireNotNull(queue.details.value.child).instance
                account.token = "replacement"
                reveal()
                details.onEdit()
                details.onMenu()
                assertTrue(details.model.value.gone)
                assertNull(details.model.value.panel)
                assertNull(details.model.value.status)
            }
            onNodeWithTag("details.reveal").assertDoesNotExist()
            for (unmerged in listOf(false, true)) {
                onNodeWithText("Secret", useUnmergedTree = unmerged).assertDoesNotExist()
                onNodeWithText("Hidden choice", substring = true, useUnmergedTree = unmerged).assertDoesNotExist()
                onNodeWithContentDescription("Lake", useUnmergedTree = unmerged).assertDoesNotExist()
            }
            assertTrue("preview" !in requests && "full" !in requests)
        }
    }

    @Test
    fun tokenChangeInvalidatesEvenAnUnchangedWindowDecision() = mounted { root ->
        openDetails(root)
        onNodeWithTag("details.edit").performClick()
        onNodeWithTag("schedule:time").performTextReplacement("25:99")
        runOnIdle {
            val close = root.windowClose
            close.request { error("expired consent") }
            val decision = close.prompt.value as WindowClose.Prompt.Confirm
            account.token = "new-session"
            decision.discard()
            assertEquals(WindowClose.Prompt.Idle, close.prompt.value)
            assertTrue(puts.isEmpty() && deletes.isEmpty())
        }
    }

    @Test
    fun incompleteTimeInvalidatesOldConsentAndStayPreservesThePicker() = mounted { root ->
        openDetails(root)
        onNodeWithTag("details.edit").performClick()
        val time = onNodeWithTag("schedule:time")
        time.performTextReplacement("2:")
        val close = root.windowClose
        val first = runOnIdle {
            close.request { error("incomplete time") }
            close.prompt.value as WindowClose.Prompt.Confirm
        }
        onNodeWithText("Changes to the scheduled time will be lost.").assertIsDisplayed()
        onNodeWithText("Stay").assertIsFocused().performClick()
        time.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("2:")))
        time.performTextReplacement("25:99")
        runOnIdle {
            close.request { error("invalid time") }
            first.discard()
            val next = close.prompt.value as WindowClose.Prompt.Confirm
            assertEquals(setOf(WindowClose.Form.Scheduled), next.forms)
            next.stay()
        }
        onNodeWithTag("schedule:cancel").performScrollTo().performClick()
        var exits = 0
        runOnIdle {
            close.request { exits++ }
            assertEquals(1, exits)
            assertTrue(puts.isEmpty() && deletes.isEmpty())
        }
    }

    @Test
    fun failedMidnightMoveRestoresBothFieldsUntilExplicitRetry() {
        val previous = JavaZone.getDefault()
        try {
            JavaZone.setDefault(JavaZone.getTimeZone("GMT+03:00"))
            mounted { root ->
                val queue = openDetails(root)
                val details = runOnIdle { requireNotNull(queue.details.value.child).instance }
                onNodeWithTag("details.edit").performClick()
                val date = onNodeWithTag("schedule:date")
                val time = onNodeWithTag("schedule:time")
                val apply = onNodeWithTag("schedule:apply")
                time.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("23:40")))
                date.performClick()
                onNodeWithTag("schedule:2090-01-02").performScrollTo().performClick()
                time.performTextReplacement("00:20")
                val old = runOnIdle { details.model.value.panel as Panel.Picker }
                val staleApply = apply.action()
                apply.performScrollTo().performClick()
                val expected = original.id to "2090-01-01T21:20:00Z"
                onNodeWithTag("details.retry").assertIsFocused().performClick()
                onNodeWithText("2090-01-02", substring = true).assertIsDisplayed()
                time.assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("00:20")))
                runOnIdle {
                    root.windowClose.request { error("lost retry draft") }
                    (root.windowClose.prompt.value as WindowClose.Prompt.Confirm).stay()
                    staleApply()
                    details.onReschedule(old, original.scheduledAt)
                    details.onDismiss(old)
                    assertEquals(listOf(expected), puts)
                    assertEquals(original, details.model.value.status)
                    assertEquals(listOf(original), queue.model.value.items)
                    assertEquals(1, reads)
                }
                val retry = runOnIdle { details.model.value.panel as Panel.Picker }
                apply.performScrollTo().performClick()
                runOnIdle {
                    details.onReschedule(retry, updated.scheduledAt)
                    details.onMenu()
                    root.onBack()
                    assertSame(details, queue.details.value.child?.instance)
                    assertEquals(listOf(original), queue.model.value.items)
                    assertEquals(listOf(expected, expected), puts)
                    root.windowClose.request { error("pending write") }
                    assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
                    put.complete(updated)
                }
                onNodeWithTag("queue.row.lake").assertIsFocused()
                onNodeWithText("00:20").assertIsDisplayed()
                runOnIdle {
                    assertEquals(WindowClose.Prompt.Idle, root.windowClose.prompt.value)
                    details.onReschedule(retry, original.scheduledAt)
                    assertEquals(2, puts.size)
                    assertEquals(2, reads)
                    assertTrue(deletes.isEmpty())
                    assertNull(queue.details.value.child)
                    assertEquals(mapOf(updated.scheduledAt.date to listOf(updated)), queue.model.value.days(TimeZone.of("+03:00")))
                }
            }
        } finally {
            JavaZone.setDefault(previous)
        }
    }

    @Test
    fun physicalDoubleClickOnCancelNeverDeletesAtNarrowWidth() = mounted(sheet = true) { root ->
        val queue = openDetails(root)
        onNodeWithTag("details.more").performClick()
        val cancel = onNodeWithText("Cancel publication").assertIsDisplayed()
        val point = cancel.fetchSemanticsNode().boundsInWindow.center
        mainClock.autoAdvance = false
        try {
            cancel.performMouseInput {
                moveTo(center)
                press()
                release()
            }
            mainClock.advanceTimeBy(80)
            val keep = onNodeWithTag("details.keep").assertIsFocused()
            onNodeWithTag("details.confirm").assertIsNotEnabled()
            val originalPoint = point - keep.fetchSemanticsNode().boundsInWindow.topLeft
            keep.performMouseInput {
                moveTo(originalPoint)
                press()
                release()
            }
        } finally {
            mainClock.autoAdvance = true
        }
        mainClock.advanceTimeBy(600)
        runOnIdle {
            assertTrue(deletes.isEmpty())
            assertEquals(original, queue.details.value.child?.instance?.model?.value?.status)
            assertEquals(1, reads)
        }
    }

    @Test
    fun keepThenDistinctConfirmationAndLateCallbacks() = mounted(sheet = true) { root ->
        val queue = openDetails(root)
        val details = runOnIdle { requireNotNull(queue.details.value.child).instance }
        val more = onNodeWithTag("details.more")
        val cancel = onNodeWithText("Cancel publication")
        val confirm = onNodeWithTag("details.confirm")
        more.performClick()
        cancel.performClick()
        val obsolete = runOnIdle { details.model.value.panel as Panel.Confirm }
        mainClock.advanceTimeBy(600)
        val staleDelete = confirm.assertIsEnabled().action()
        onNodeWithText("Keep post").assertIsFocused().performClick()
        more.assertIsFocused().key(Key.Enter)
        cancel.assertIsFocused().key(Key.Enter)
        runOnIdle {
            staleDelete()
            details.onDelete(obsolete)
            assertTrue(deletes.isEmpty())
        }
        mainClock.advanceTimeBy(600)
        val active = runOnIdle { details.model.value.panel as Panel.Confirm }
        confirm.performScrollTo().assertIsEnabled().performClick()
        runOnIdle {
            root.windowClose.request { error("pending cancellation") }
            assertEquals(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
            details.onDelete(active)
            details.onDelete(obsolete)
            root.onBack()
            assertSame(details, queue.details.value.child?.instance)
            assertEquals(listOf(original.id), deletes)
            assertEquals(listOf(original), queue.model.value.items)
            deletion.complete(Unit)
        }
        onNodeWithTag("queue.list").assertDoesNotExist()
        runOnIdle {
            details.onDelete(active)
            assertNull(queue.details.value.child)
            assertTrue(queue.model.value.items.isEmpty())
            assertEquals(listOf(original.id), deletes)
            assertEquals(2, reads)
        }
    }

    @Test
    fun deleteRetryRequiresAnotherConfirmation() = mounted { root ->
        val queue = openDetails(root)
        onNodeWithTag("details.more").performClick()
        onNodeWithText("Cancel publication").performClick()
        val confirm = onNodeWithTag("details.confirm")
        mainClock.advanceTimeBy(600)
        confirm.performClick()
        runOnIdle {
            deletion.completeExceptionally(IllegalStateException("Offline"))
            deletion = CompletableDeferred()
        }
        onNodeWithTag("details.retry").assertIsFocused().performClick()
        onNodeWithTag("details.keep").assertIsFocused()
        runOnIdle { assertEquals(listOf(original.id), deletes) }
        mainClock.advanceTimeBy(600)
        confirm.performClick()
        runOnIdle {
            assertEquals(listOf(original.id, original.id), deletes)
            deletion.complete(Unit)
        }
        runOnIdle { assertTrue(queue.model.value.items.isEmpty()) }
    }

    @Test
    fun narrowKeyboardBackAndPrivacyAcrossLanguagesAndThemes() {
        post = original.copy(
            params = ScheduledStatusParams(
                "Secret", spoilerText = "Spoiler", sensitive = true,
                poll = ScheduledStatusPoll(false, false, options = listOf("Hidden choice", "Other")),
            ),
            mediaAttachments = listOf(MediaAttachment("p", MediaAttachmentType.IMAGE, "full", "preview", "", "Lake", "", null)),
        )
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            val requests = mutableSetOf<String>()
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark, wrap = { content ->
                CompositionLocalProvider(LocalImageRequestObserver provides { requests.add(it) }) { content() }
            }) { root ->
                openDetails(root, ru)
                val edit = onNodeWithTag("details.edit").assertHeightIsAtLeast(48.dp)
                    .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                edit.requestFocus().key(Key.Enter)
                onNodeWithTag("schedule:date").assertIsFocused().key(Key.Escape)
                edit.assertIsFocused().key(Key.Enter)
                runOnIdle { root.onBack() }
                edit.assertIsFocused()
                val more = onNodeWithTag("details.more").assertHeightIsAtLeast(48.dp)
                more.requestFocus().key(Key.Enter)
                onNodeWithText(if (ru) "Отменить публикацию" else "Cancel publication").assertIsFocused().key(Key.Enter)
                onNodeWithTag("details.keep").assertIsFocused().key(Key.Escape)
                more.assertIsFocused()
                onNodeWithText("Secret").assertDoesNotExist()
                onNodeWithText("Hidden choice", substring = true).assertDoesNotExist()
                onNodeWithContentDescription("Lake").assertDoesNotExist()
                assertTrue("preview" !in requests && "full" !in requests)
                val reveal = onNodeWithTag("details.reveal")
                reveal.performScrollTo().performClick()
                onNodeWithText("Secret").assertExists()
                onNodeWithText("Hidden choice", substring = true).assertExists()
                onNodeWithContentDescription("Lake").assertExists()
                assertTrue("preview" in requests && "full" !in requests)
                reveal.performClick()
                onNodeWithText("Secret").assertDoesNotExist()
                runOnIdle { root.onBack() }
                onNodeWithTag("queue.row.lake").assertIsFocused()
                assertTrue(puts.isEmpty() && deletes.isEmpty())
            }
        }
    }
}
