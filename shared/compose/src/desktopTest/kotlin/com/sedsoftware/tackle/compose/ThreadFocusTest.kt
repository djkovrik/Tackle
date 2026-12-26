@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.decompose.router.items.Items.ActiveLifecycleState
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.thread.ThreadComponent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThreadFocusTest : NavigationTestSession() {
    private val hidden = Filter("1", "Hidden", listOf(FilterContext.THREAD), null, FilterAction.HIDE, emptyList(), emptyList())
    private val matches = listOf(FilterResult(hidden, emptyList(), emptyList()))
    private var parents = (30..35).map { post(it) }
    private val selected = post(42)
    private var detail = selected
    private val first = post(44)
    private var replies = listOf(post(43).copy(filtered = matches), first) + (45..64).map { post(it) }
    private var loadContext = { StatusContext(parents, replies) }
    private val deleted = mutableListOf<String>()
    private var missing = false

    private fun post(number: Int): Status {
        val sample = StatusPreviewStubs.status
        val body = "Message $number"
        return sample.copy(
            id = number.toString(), content = body, contentAsPlainText = body,
            account = sample.account.copy(id = "2", displayName = "Writer $number", avatar = ""),
            repliesCount = 1240, reblogsCount = 1234567, favouritesCount = 12600,
        )
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getPreferences() = savedPreferences
        override suspend fun deleteStatus(id: String, deleteMedia: Boolean) {
            deleted.add(id)
        }
        override suspend fun getMarker(timeline: MarkerTimeline): Marker? = null
        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) = Marker(lastReadId, 1)
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?) =
            StatusPage(listOf(selected), null)

        override suspend fun getStatus(id: String): Status {
            if (missing) throw TackleException.RemoteServerException(null, 404, null)
            return (parents + detail + replies).single { it.id == id }
        }

        override suspend fun getStatusContext(id: String) =
            if (id == selected.id) loadContext() else StatusContext(parents + selected, replies.filter { it.id != id })
    }

    @Test
    fun selectedAnchorAndReplyLifecycleUseFilteredRows() = mounted { root ->
        val thread = root.thread()
        val list = onNode(hasScrollToIndexAction())
        val anchor = onNodeWithText("Selected post").assertHeading().getUnclippedBoundsInRoot().top
        runOnIdle {
            assertEquals(parents.size, thread.model.value.focusIndex)
            assertEquals(parents + selected + replies.drop(1), thread.items.value.items)
            thread.assertFirstActive(selected)
        }
        val body = layout("Message 42")
        assertEquals(18.sp, body.layoutInput.style.fontSize)
        assertEquals(25.sp, body.layoutInput.style.lineHeight)
        val metadata = onNodeWithText("02.01.2023 23:40 · Edited · Tackle").getUnclippedBoundsInRoot()
        assertTrue(metadata.top >= onNodeWithText("Message 42").getUnclippedBoundsInRoot().bottom)
        listOf("1240", "1234567", "12600").forEach {
            onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(1)
            assertTrue(onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot().top >= metadata.bottom)
        }
        onAllNodesWithText("Replies").assertCountEquals(1)
        val heading = onNodeWithText("Replies").assertHeading().getUnclippedBoundsInRoot()
        assertTrue(heading.top >= onNodeWithText("1240", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom)
        assertTrue(heading.bottom <= onNodeWithText("Writer 44", useUnmergedTree = true).getUnclippedBoundsInRoot().top)
        val reply = layout("Message 44")
        assertEquals(16.sp, reply.layoutInput.style.fontSize)
        assertEquals(22.sp, reply.layoutInput.style.lineHeight)
        listOf("1.2K", "1.2M", "12.6K").forEach {
            onAllNodesWithText(it, useUnmergedTree = true)[0].assertIsDisplayed()
        }
        list.performScrollToIndex(0)
        onNodeWithText("Message 30").assertIsDisplayed()
        list.performScrollToIndex(parents.size)
        assertEquals(anchor, onNodeWithText("Selected post").getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(parents.size + 1)
        onNodeWithText("Replies").assertHeading()
        runOnIdle { thread.assertFirstActive(first) }
        onNodeWithText("Message 44").enter()
        onNodeWithText("Selected post").assertHeading()
        runOnIdle {
            assertEquals(first.id, root.thread().model.value.statusId)
            root.thread().assertFirstActive(first)
        }
        assertEquals(18.sp, layout("Message 44").layoutInput.style.fontSize)
    }

    @Test
    fun removingAnOffscreenAncestorDoesNotReanchorOrRetargetDetail() = mounted { root ->
        val thread = root.thread()
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToIndex(parents.size + 7)
        val reader = onNodeWithText("Message 50", useUnmergedTree = true)
        val before = reader.assertIsDisplayed().getUnclippedBoundsInRoot().top
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
        val top = reader.assertIsDisplayed().getUnclippedBoundsInRoot().top
        assertTrue(top < before)
        runOnIdle { thread.removeStatus(parents.first().id) }
        assertEquals(top, reader.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        runOnIdle {
            assertEquals(parents.size - 1, thread.model.value.focusIndex)
            thread.updateStatus(parents.last().copy(filtered = matches))
            assertEquals(parents.size - 2, thread.model.value.focusIndex)
            assertTrue(thread.showReply(post(65).copy(inReplyToId = selected.id)))
        }
        assertEquals(top, reader.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(parents.size - 2)
        onNodeWithText("Selected post").assertHeading()
        assertEquals(18.sp, layout("Message 42").layoutInput.style.fontSize)
        assertEquals(16.sp, layout("Message 65").layoutInput.style.fontSize)
        assertTrue(
            onNodeWithText("Replies").assertHeading().getUnclippedBoundsInRoot().bottom <=
                onNodeWithText("Writer 65", useUnmergedTree = true).getUnclippedBoundsInRoot().top
        )
    }

    @Test
    fun hiddenRepliesKeepTheServerCountWithoutAnEmptySection() {
        replies = replies.map { it.copy(filtered = matches) }
        mounted { root ->
            runOnIdle { assertEquals(parents + selected, root.thread().items.value.items) }
            onNodeWithText("Selected post").assertHeading()
            onNodeWithText("Replies").assertDoesNotExist()
            onNodeWithText("1240", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun returningAfterAnotherThreadDeletesAnAncestorKeepsTheReaderAndOffset() {
        val ancestor = parents.first()
        parents = listOf(ancestor.copy(account = ancestor.account.copy(id = credentials.id))) + parents.drop(1)
        mounted { root ->
            val source = root.thread()
            val list = onNode(hasScrollToIndexAction())
            list.performScrollToIndex(parents.size + 7)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
            val reader = onNodeWithText("Message 50", useUnmergedTree = true)
            val top = reader.assertIsDisplayed().getUnclippedBoundsInRoot().top
            onNodeWithText("Message 50").performClick()
            waitForIdle()
            runOnIdle { assertEquals("50", root.thread().model.value.statusId) }
            list.performScrollToIndex(0)
            onNodeWithText("Message 30").assertIsDisplayed()
            onAllNodesWithContentDescription("Post actions")[0].performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Message 30").assertDoesNotExist()
            runOnIdle {
                assertEquals(listOf("30"), deleted)
                assertTrue(source.items.value.items.none { it.id == ancestor.id })
                root.onBack()
            }
            assertEquals(top, reader.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            runOnIdle {
                assertTrue(root.thread() === source)
                assertEquals("42", source.model.value.statusId)
                source.assertFirstActive(replies.single { it.id == "50" })
            }
        }
    }

    @Test
    fun returningAfterRemovalOfTheReadingAnchorUsesItsNextNeighbour() = mounted { root ->
        val source = root.thread()
        val list = onNode(hasScrollToIndexAction())
        list.performScrollToIndex(parents.size + 7)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
        onNodeWithText("Message 51").performClick()
        waitForIdle()
        runOnIdle {
            assertEquals("51", root.thread().model.value.statusId)
            source.removeStatus("50")
            root.onBack()
        }
        onNodeWithText("Message 51").assertIsDisplayed()
        runOnIdle {
            assertEquals("42", source.model.value.statusId)
            source.assertFirstActive(replies.single { it.id == "51" })
        }
    }

    @Test
    fun viewerBackKeepsTheVisibleReply() {
        val photos = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.take(2).mapIndexed { index, photo ->
            photo.copy(
                id = "image-$index", url = "https://example.org/$index",
                previewUrl = "https://example.org/thumb/$index", description = "",
            )
        }
        replies = replies.map { if (it.id == "50") it.copy(mediaAttachments = photos) else it }
        mounted { root ->
            val list = onNode(hasScrollToIndexAction()).performScrollToIndex(parents.size + 7)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 19f) }
            val reader = onNodeWithText("Message 50", useUnmergedTree = true)
            val top = reader.assertIsDisplayed().getUnclippedBoundsInRoot().top
            onNodeWithContentDescription("Photo 2 of 2.").performTouchInput { click() }
            runOnIdle {
                val viewer = (root.childStack.value.active.instance as RootComponent.Child.ViewImage).component
                assertEquals(1, viewer.model.value.selectedIndex)
                root.onBack()
            }
            assertEquals(top, reader.assertIsDisplayed().getUnclippedBoundsInRoot().top)
        }
    }

    @Test
    fun selectedHeadingDoesNotExposeFilterOrSpoilerContents() {
        val warning = hidden.copy(title = "Restricted", filterAction = FilterAction.WARN)
        detail = selected.copy(
            spoilerText = "Results", content = "Private message", contentAsPlainText = "Private message",
            filtered = listOf(FilterResult(warning, emptyList(), emptyList())),
        )
        mounted {
            fun assertHidden() {
                onNodeWithText("Selected post").assertHeading()
                onNodeWithText("Private message").assertDoesNotExist()
                onNodeWithText("Private message", useUnmergedTree = true).assertDoesNotExist()
            }
            assertHidden()
            onNodeWithText("Results", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Show").performClick()
            assertHidden()
            onNodeWithText("Results").performClick()
            assertEquals(18.sp, layout("Private message").layoutInput.style.fontSize)
            onNodeWithText("Results").performClick()
            assertHidden()
            onNodeWithText("Hide").performClick()
            assertHidden()
        }
    }

    @Test
    fun failedContextRetriesToAnIsolatedPost() {
        loadContext = { error("Offline") }
        mounted {
            onNodeWithText("Could not load the thread.").assertIsDisplayed()
            runOnIdle { loadContext = { StatusContext(emptyList(), emptyList()) } }
            onNodeWithText("Retry").enter()
            onNodeWithText("Selected post").assertHeading()
            onNodeWithText("Replies").assertDoesNotExist()
        }
    }

    @Test
    fun missingPostIsUnavailableWithoutRetry() {
        missing = true
        mounted {
            onNodeWithText("This post was deleted or is unavailable.").assertHeading()
            onNodeWithText("Retry").assertDoesNotExist()
        }
    }

    @Test
    fun largeTextWrapsInBothLanguagesAndThemes() {
        for (dark in listOf(false, true)) {
            for (ru in listOf(false, true)) {
                mounted(large = true, ru = ru, dark = dark) {
                    onNodeWithText(if (ru) "Выбранный пост" else "Selected post").assertHeading()
                    val edited = if (ru) "Отредактирован" else "Edited"
                    val meta = layout("02.01.2023 23:40 · $edited · Tackle")
                    assertFalse(meta.hasVisualOverflow)
                    assertTrue(meta.lineCount > 1)
                    assertFalse(layout("1234567").hasVisualOverflow)
                    onNodeWithText(if (ru) "Ответы" else "Replies").assertHeading()
                }
            }
        }
    }

    private fun RootComponent.thread() = (childStack.value.active.instance as RootComponent.Child.Thread).component

    private fun ThreadComponent.assertFirstActive(post: Status) {
        val rows = items.value
        assertEquals(post, rows.items.first { rows.activeItems[it]?.second == ActiveLifecycleState.RESUMED })
        assertEquals(post.id, rows.activeItems.getValue(post).first.model.value.status.id)
    }

    private fun SemanticsNodeInteraction.assertHeading() =
        assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

    private fun SemanticsNodeInteraction.enter() = requestFocus().performKeyInput { pressKey(Key.Enter) }

    private fun ComposeUiTest.layout(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test
    fun returnToHomeFinishesOnceAndReopeningKeepsTheFocusedPost() = mounted(motion = true) { root ->
        onNodeWithText("Selected post").assertHeading()
        mainClock.autoAdvance = false
        runOnUiThread { root.onBack() }
        mainClock.advanceTimeBy(64)
        onNodeWithText("Selected post").assertExists()
        mainClock.advanceTimeBy(240)
        onNodeWithText("Selected post").assertDoesNotExist()
        onNodeWithText("Message 42").performClick()
        mainClock.advanceTimeBy(280)
        onNodeWithText("Selected post").assertHeading()
        runOnIdle { root.thread().assertFirstActive(selected) }
    }

    private fun mounted(
        motion: Boolean = false,
        large: Boolean = false,
        ru: Boolean = false,
        dark: Boolean = false,
        block: ComposeUiTest.(RootComponent) -> Unit,
    ) {
        val previous = Locale.getDefault()
        val size = if (large) Size(320f, 1000f) else Size(480f, 900f)
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            runSkikoComposeUiTest(size = size, density = Density(1f, if (large) 1.6f else 1f)) {
                val lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle, version = 7).also { lifecycle.resume() } }
                val settings = FileKitDialogSettings.createDefault()
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalLifecycleOwner provides remember { TestAudioLifecycle() },
                            LocalInspectionMode provides true,
                            com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion provides !motion,
                            LocalFileKitDialogSettings provides settings,
                        ) { TackleTheme(systemIsDark = dark) { RootContent(root) } }
                    }
                    onNodeWithText("Message 42").performClick()
                    block(root)
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
