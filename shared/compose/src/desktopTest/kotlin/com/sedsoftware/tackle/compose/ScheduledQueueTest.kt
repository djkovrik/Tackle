@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.NewStatusBundle
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.datetime.LocalDateTime

class ScheduledQueueTest : PostCommandsFixture() {
    private val writes = mutableListOf<NewStatusBundle>()
    private val reads = mutableListOf<String?>()
    private val page = CompletableDeferred<ScheduledStatusPage>()
    private val posts = (0..49).map {
        ScheduledStatus("$it", LocalDateTime(2090, 1, 1, 10, it), ScheduledStatusParams("Winter walk $it"))
    }
    private var first = ScheduledStatusPage(posts.take(20), "two")
    private var second = CompletableDeferred(ScheduledStatusPage(posts.drop(19).reversed(), "three"))
    private val removed = CompletableDeferred<Unit>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi {
        val base = super.authorizedApi(default)
        return object : AuthorizedApi by base {
            override suspend fun sendStatusScheduled(bundle: NewStatusBundle): ScheduledStatus {
                writes.add(bundle)
                return posts[20]
            }

            override suspend fun getScheduledStatuses(maxId: String?): ScheduledStatusPage {
                reads.add(maxId)
                return when (maxId) {
                    null -> first
                    "two" -> second.await()
                    "three" -> page.await()
                    else -> error("Unknown cursor")
                }
            }

            override suspend fun getScheduledStatus(id: String) = posts.single { it.id == id }
            override suspend fun deleteScheduledStatus(id: String) = removed.await()
        }
    }

    @Test
    fun scheduledEditorSubmissionOpensSeededQueueAndMergesOverlappingPage() = mounted { root ->
        onNodeWithContentDescription("Write a post").performClick()
        onNodeWithTag("editor:input").performTextInput("Winter walk 20")
        onNodeWithTag("editor:tool:SCHEDULE").performClick()
        onNodeWithTag("schedule:tomorrow").performClick()
        onNodeWithTag("schedule:apply").performScrollTo().performClick()
        onNodeWithContentDescription("Schedule").performClick()
        onNodeWithTag("queue.list").assertIsDisplayed()
        runOnIdle {
            val queue = (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component
            assertTrue(writes.single().scheduledAt != null)
            assertEquals(1, queue.model.value.items.count { it.id == "20" })
            queue.onLoadMore()
            assertEquals(50, queue.model.value.items.size)
            assertEquals(1, queue.model.value.items.count { it.id == "20" })
            assertEquals(listOf(null, "two"), reads)
        }
    }

    @Test
    fun pageTwoKeyboardBackPreservesClippedRowAndCursorInBothThemesAndLanguages() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            reads.clear()
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark) { root ->
                onNodeWithContentDescription(if (ru) "Меню главной ленты" else "Home menu").performClick()
                onNodeWithText(if (ru) "Запланированные" else "Scheduled").performScrollTo().performClick()
                val list = onNodeWithTag("queue.list").assertIsDisplayed()
                val queue = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component }
                list.performScrollToIndex(22)
                runOnIdle { assertEquals(50, queue.model.value.items.size) }
                list.performScrollToIndex(26)
                val row = onNodeWithTag("queue.row.24").assertHeightIsAtLeast(48.dp)
                val before = row.requestFocus().assertIsFocused().getUnclippedBoundsInRoot().top
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
                waitForIdle()
                val top = row.assertIsFocused().getUnclippedBoundsInRoot().top
                assertEquals(before - 17.dp, top)
                row.key(Key.Enter)
                list.assertDoesNotExist()
                runOnIdle {
                    assertEquals(posts[24], queue.details.value.child?.instance?.model?.value?.status)
                    root.onBack()
                }
                assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
                runOnIdle {
                    assertSame(queue, (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component)
                    assertEquals(50, queue.model.value.items.size)
                    assertTrue(queue.model.value.hasMore)
                    assertEquals(listOf(null, "two"), reads)
                    queue.onLoadMore()
                    assertEquals(listOf(null, "two", "three"), reads)
                }
            }
        }
    }

    @Test
    fun delayedReorderBehindDetailsRestoresByIdAndNotIndex() = mounted { root ->
        openHomeSection("Scheduled")
        val list = onNodeWithTag("queue.list")
        val queue = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component }
        runOnIdle {
            queue.onLoadMore()
            queue.onLoadMore()
        }
        list.performScrollToIndex(28)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
        waitForIdle()
        val row = onNodeWithTag("queue.row.26")
        val top = row.getUnclippedBoundsInRoot().top
        row.performMouseInput { moveTo(center) }
        row.performMouseInput { press() }
        row.performMouseInput { release() }
        onNodeWithText("Winter walk 26").assertIsDisplayed()
        runOnIdle {
            val earlier = posts.first().copy(id = "early", scheduledAt = LocalDateTime(2089, 12, 31, 23, 59))
            page.complete(ScheduledStatusPage(listOf(earlier, posts[26]), null))
        }
        onNodeWithContentDescription("Close screen").performClick()
        assertEquals(top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
        runOnIdle {
            assertEquals(51, queue.model.value.items.size)
            assertEquals(listOf(null, "two", "three"), reads)
        }
    }

    @Test
    fun hiddenPreviewNeverRequestsThePhotoUntilExplicitReveal() = hiddenPreview("Spoilers", true)

    @Test
    fun warningAloneProtectsPreview() = hiddenPreview("Spoilers", false)

    @Test
    fun sensitiveMediaAloneKeepsTextVisible() = hiddenPreview("", true)

    private fun hiddenPreview(warning: String, sensitive: Boolean) {
        val photo = MediaAttachment("p", MediaAttachmentType.IMAGE, "full", "preview", "", "Lake", "", null)
        val hidden = posts.first().copy(
            params = ScheduledStatusParams("Secret", spoilerText = warning, sensitive = sensitive),
            mediaAttachments = listOf(photo),
        )
        first = ScheduledStatusPage(listOf(hidden), null)
        val requests = mutableSetOf<String>()
        mounted(wrap = { content ->
            CompositionLocalProvider(LocalImageRequestObserver provides { requests.add(it) }) { content() }
        }) { root ->
            openHomeSection("Scheduled")
            val queue = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component }
            onNodeWithText(warning.ifEmpty { "Secret" }).assertIsDisplayed()
            if (warning.isNotEmpty()) onNodeWithText("Secret").assertDoesNotExist()
            onNodeWithContentDescription("Lake").assertDoesNotExist()
            assertFalse("preview" in requests || "full" in requests)
            val reveal = onNodeWithTag("queue.reveal.0").assertHeightIsAtLeast(48.dp)
            reveal.requestFocus().key(Key.Enter)
            onNodeWithText("Secret").assertIsDisplayed()
            onNodeWithContentDescription("Lake").assertIsDisplayed()
            assertTrue("preview" in requests && "full" !in requests)
            runOnIdle {
                first = ScheduledStatusPage(listOf(hidden.copy(params = hidden.params.copy(text = "Fresh"))), null)
                queue.onRefresh()
            }
            onNodeWithContentDescription("Lake").assertDoesNotExist()
            reveal.performClick()
            onNodeWithText("Fresh").assertIsDisplayed()
            onNodeWithContentDescription("Lake").assertIsDisplayed()
            reveal.performClick()
            if (warning.isNotEmpty()) onNodeWithText("Fresh").assertDoesNotExist()
            onNodeWithContentDescription("Lake").assertDoesNotExist()
        }
    }

    @Test
    fun failedAppendRetriesSameCursorAndDelayedDeleteDiscardsStalePage() = mounted { root ->
        second = CompletableDeferred()
        openHomeSection("Scheduled")
        val list = onNodeWithTag("queue.list")
        list.performScrollToIndex(22)
        runOnIdle {
            second.completeExceptionally(IllegalStateException("offline"))
            second = CompletableDeferred(ScheduledStatusPage(posts.drop(19), "three"))
        }
        onNodeWithTag("queue.row.19").assertIsDisplayed()
        onNodeWithText("Retry").performScrollTo().performClick()
        val queue = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Scheduled).component }
        list.performScrollToIndex(29)
        runOnIdle { queue.onLoadMore() }
        onNodeWithTag("queue.row.27").performClick()
        runOnIdle {
            val details = requireNotNull(queue.details.value.child).instance
            details.onMenu()
            details.onCancelPost(details.model.value.panel as Panel.Menu)
            details.onDelete(details.model.value.panel as Panel.Confirm)
            root.onBack()
            assertSame(details, queue.details.value.child?.instance)
            first = ScheduledStatusPage(posts, null)
            removed.complete(Unit)
            page.complete(ScheduledStatusPage(listOf(posts[27]), "stale"))
        }
        list.assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf(null, "two", "two", "three", null), reads)
            assertEquals(posts - posts[27], queue.model.value.items)
            assertFalse(queue.model.value.hasMore)
        }
    }
}
