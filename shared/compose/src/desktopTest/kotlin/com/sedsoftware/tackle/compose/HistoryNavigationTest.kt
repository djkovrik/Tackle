@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImagePainter
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImageRequestObserver
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.history.HistoryContent
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.RootComponent
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_attachment_image
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistoryNavigationTest : NavigationTestSession() {
    private var post = StatusPreviewStubs.status.let {
        it.copy(id = "42", account = it.account.copy(avatar = "", displayName = "A"), content = "Post", contentAsPlainText = "Post")
    }
    private val boost get() = post.copy(id = "43", reblog = post, mediaAttachments = emptyList())
    private val requests = mutableListOf<String>()
    private val reads = mutableListOf<String>()
    private val current = warned("alpha", sensitive = false)
    private val previous = warned("beta", sensitive = true)
    private val original = revision("01:59", "Original text")
    private val history = listOf(current, previous) + (2..35).map { revision("01:57", "Version $it") } + original
    private var load: suspend () -> List<StatusEdit> = { history.reversed() }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getPreferences() = savedPreferences
        override suspend fun getMarker(timeline: MarkerTimeline): Marker? = null
        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) = Marker(lastReadId, 1)
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?) =
            StatusPage(listOf(post, boost), null)

        override suspend fun getStatusHistory(id: String): List<StatusEdit> {
            reads.add(id)
            return load()
        }
    }

    @Test
    fun alternateTextAndHistoryReturnToTheirOwnControlsOnTheBoost() {
        post = post.copy(sensitive = true, mediaAttachments = current.mediaAttachments)
        mounted { root ->
            val buttons = onAllNodesWithText("ALT").assertCountEquals(2)
            val top = buttons[1].getUnclippedBoundsInRoot().top
            repeat(4) { pass ->
                buttons[0].requestFocus()
                buttons[1].assertIsDisplayed().performTouchInput { click() }
                runOnIdle { assertTrue(root.alternateTextDialog.value.child != null, "ALT did not open on pass $pass") }
                val close = onNodeWithTag("AlternateClose").assertIsDisplayed().assertIsFocused()
                onNodeWithText("ALT alpha").assertIsDisplayed()
                when (pass) {
                    0 -> close.performKeyInput { pressKey(Key.Escape) }
                    1 -> close.performClick()
                    2 -> runOnIdle { root.onBack() }
                    else -> onNode(isRoot() and hasAnyDescendant(hasTestTag("AlternateDescriptions")), useUnmergedTree = true)
                        .performTouchInput { click(Offset(10f, 10f)) }
                }
                onNodeWithTag("AlternateSheet").assertDoesNotExist()
                buttons[0].assertIsNotFocused()
                assertEquals(top, buttons[1].assertIsFocused().getUnclippedBoundsInRoot().top)
                assertTrue(requests.isEmpty())
            }
            onAllNodesWithText("Edits")[1].performClick()
            onNodeWithTag("HistoryClose").assertIsFocused().performClick()
            onAllNodesWithText("Edits")[1].assertIsFocused()
            assertEquals(top, buttons[1].assertIsNotFocused().getUnclippedBoundsInRoot().top)
            assertHidden(current, previous)
        }
    }

    @Test
    fun closingFromTheBoostReturnsToTheExactControl() = mounted { root ->
        repeat(4) { pass ->
            val edits = onAllNodesWithText("Edits").assertCountEquals(2)
            edits[1].requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            val close = onNodeWithTag("HistoryClose").assertIsDisplayed().assertIsFocused()
            when (pass) {
                0 -> close.performKeyInput { pressKey(Key.Escape) }
                1 -> close.performClick()
                2 -> runOnIdle { root.onBack() }
                else -> onNode(isRoot() and hasAnyDescendant(hasTestTag("HistoryList")), useUnmergedTree = true)
                    .performTouchInput { click(Offset(10f, 10f)) }
            }
            onNodeWithTag("HistoryList").assertDoesNotExist()
            runOnIdle { assertNull(root.historyDialog.value.child) }
            edits[0].assertIsNotFocused()
            edits[1].assertIsFocused()
        }
        assertEquals(List(4) { post.id }, reads)
    }

    @Test
    fun removedBoostDoesNotTransferFocusToTheOriginal() = mounted { root ->
        onAllNodesWithText("Edits")[1].requestFocus().performClick()
        onNodeWithTag("HistoryClose").assertIsFocused()
        runOnIdle {
            (root.childStack.value.active.instance as RootComponent.Child.Main).component.removeStatus(boost.id)
        }
        waitForIdle()
        onNodeWithTag("HistoryClose").performClick()
        onNodeWithTag("HistoryList").assertDoesNotExist()
        onNodeWithText("Edits").assertIsDisplayed().assertIsNotFocused()
        onNode(isRoot()).performKeyInput { pressKey(Key.Tab) }
        onNode(isFocused()).assertIsDisplayed()
    }

    @Test
    fun repeatedClockLabelsNeverShareConsentOrLoadHiddenImages() = mounted { root ->
        onAllNodesWithText("Edits")[1].performClick()
        val list = onNodeWithTag("HistoryList").assertIsDisplayed()
        runOnIdle { assertEquals(history, root.historyDialog.value.child?.instance?.model?.value?.edits) }
        onAllNodesWithTag("HistoryCurrent").assertCountEquals(1)
        onAllNodesWithText("01:05", substring = true).assertCountEquals(2)
        val first = onNodeWithText("Route warning").assertIsDisplayed().getUnclippedBoundsInRoot()
        val next = onNodeWithText("Sensitive content").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(first.bottom < next.top)
        assertTrue(next.bottom < onNodeWithText("Version 2").getUnclippedBoundsInRoot().top)
        assertHidden(current, previous)
        assertTrue(requests.isEmpty())
        onNodeWithTag("HistoryToggle-0").performClick()
        assertVisible(current)
        assertHidden(previous)
        assertEquals(setOf(current.preview()), requests.toSet())
        onNodeWithTag("HistoryClose").requestFocus()
        list.performScrollToIndex(history.lastIndex)
        onNodeWithText("Original text").assertIsDisplayed()
        onNodeWithTag("HistoryToggle-0").assertDoesNotExist()
        list.performScrollToIndex(0)
        assertVisible(current)
        assertHidden(previous)
        assertEquals(setOf(current.preview()), requests.toSet())
        runOnIdle { requests.clear() }
        verifyFramesWithoutPayload("HistoryToggle-0")
        assertTrue(requests.isEmpty())
        onNodeWithTag("HistoryToggle-1").performClick()
        assertHidden(current)
        assertVisible(previous)
        assertEquals(setOf(previous.preview()), requests.toSet())
        runOnIdle { requests.clear() }
        verifyFramesWithoutPayload("HistoryClose")
        runOnIdle { requests.clear() }
        onAllNodesWithText("Edits")[1].performClick()
        onNodeWithTag("HistoryToggle-1").assertIsDisplayed()
        assertHidden(current, previous)
        assertTrue(requests.isEmpty())
        assertEquals(listOf(post.id, post.id), reads)
    }

    @Test
    fun replacingHistoryInPlaceClearsConsentAtTheSameOrdinal() = runSkikoComposeUiTest(size = Size(480f, 900f)) {
        val state = MutableValue(HistoryComponent.Model(listOf(current, original), loading = false))
        val component = object : HistoryComponent {
            override val model = state
            override fun onRetry() = Unit
            override fun onDismiss() = Unit
        }
        setContent {
            CompositionLocalProvider(
                LocalInspectionMode provides true,
                LocalImageRequestObserver provides { requests.add(it) },
                LocalImagePainter provides { ColorPainter(Color.White) },
            ) { TackleTheme { HistoryContent(component) } }
        }
        onNodeWithTag("HistoryToggle-0").performClick()
        assertVisible(current)
        runOnIdle {
            requests.clear()
            // Even an unchanged first row loses consent when a different response arrives.
            state.value = HistoryComponent.Model(listOf(current, previous), loading = false)
        }
        onNodeWithTag("HistoryToggle-1").assertIsDisplayed()
        assertHidden(current, previous)
        assertTrue(requests.isEmpty())
        onNodeWithTag("HistoryToggle-1").performClick()
        assertVisible(previous)
        assertHidden(current)
        assertEquals(setOf(previous.preview()), requests.toSet())
    }

    @Test
    fun retryReadsOnceAndSingleVersionIsCurrent() {
        val pending = CompletableDeferred<List<StatusEdit>>()
        load = { pending.await() }
        mounted { root ->
            onAllNodesWithText("Edits")[0].performClick()
            onNodeWithTag("HistoryClose").assertIsDisplayed()
            runOnIdle {
                val component = requireNotNull(root.historyDialog.value.child).instance
                assertTrue(component.model.value.loading)
                component.onRetry()
                assertEquals(listOf(post.id), reads)
                load = { listOf(original) }
                pending.completeExceptionally(IllegalStateException("offline"))
            }
            onNodeWithText("Could not load edit history.").assertIsDisplayed()
            onNodeWithText("Retry").performClick()
            onNodeWithText("Original text").assertIsDisplayed()
            onAllNodesWithTag("HistoryCurrent").assertCountEquals(1)
            onNodeWithText("Original").assertDoesNotExist()
            runOnIdle { requireNotNull(root.historyDialog.value.child).instance.onRetry() }
            assertEquals(listOf(post.id, post.id), reads)
        }
    }

    @Test
    fun narrowSheetKeepsHeaderVisibleAndTextUnclipped() {
        for (dark in listOf(false, true)) {
            for (ru in listOf(false, true)) {
                mounted(large = true, ru = ru, dark = dark) {
                    onAllNodesWithText(if (ru) "Правки" else "Edits")[0].performClick()
                    val close = onNodeWithTag("HistoryClose").assertIsDisplayed()
                    val top = close.getUnclippedBoundsInRoot().top
                    val sheet = onNodeWithTag("HistorySheet").getUnclippedBoundsInRoot()
                    assertTrue(sheet.bottom - sheet.top <= 900.dp)
                    assertFits(if (ru) "История правок" else "Edit history")
                    assertFits(if (ru) "Текущая версия" else "Current version")
                    onNodeWithTag("HistoryList").performScrollToIndex(history.lastIndex)
                    assertFits("Original text")
                    assertEquals(top, close.assertIsDisplayed().getUnclippedBoundsInRoot().top)
                }
            }
        }
    }

    private fun ComposeUiTest.verifyFramesWithoutPayload(tag: String) {
        mainClock.autoAdvance = false
        try {
            onNodeWithTag(tag).performClick()
            repeat(20) {
                mainClock.advanceTimeByFrame()
                assertHidden(current, previous)
                assertTrue(requests.isEmpty())
            }
        } finally {
            mainClock.autoAdvance = true
        }
    }

    private fun ComposeUiTest.assertFits(text: String) {
        val results = mutableListOf<TextLayoutResult>()
        onNodeWithText(text, substring = true, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertFalse(layout.hasVisualOverflow, "$text ${layout.size} width=${layout.didOverflowWidth} height=${layout.didOverflowHeight}")
    }

    private val imageLabel: String get() = runBlocking { getString(Res.string.editor_attachment_image) }

    private fun ComposeUiTest.assertHidden(vararg edits: StatusEdit) {
        for (raw in listOf(false, true)) {
            for (edit in edits) {
                (edit.payload() + edit.preview()).forEach {
                    onNodeWithText(it, substring = true, useUnmergedTree = raw).assertDoesNotExist()
                    onNodeWithContentDescription(it, substring = true, useUnmergedTree = raw).assertDoesNotExist()
                }
            }
            if (edits.size == 2) onNodeWithContentDescription(imageLabel, useUnmergedTree = raw).assertDoesNotExist()
        }
    }

    private fun ComposeUiTest.assertVisible(edit: StatusEdit) {
        edit.payload().forEach { onNodeWithText(it, substring = true, useUnmergedTree = true).assertIsDisplayed() }
        onNodeWithContentDescription(imageLabel, useUnmergedTree = true).assertIsDisplayed()
        assertTrue(edit.preview() in requests)
    }

    private fun StatusEdit.payload() = listOf(contentAsPlainText, pollOptions.single(), mediaAttachments.single().description)
    private fun StatusEdit.preview() = mediaAttachments.single().previewUrl

    private fun warned(id: String, sensitive: Boolean) = revision("01:05", "Body $id").copy(
        sensitive = sensitive,
        spoilerText = if (sensitive) "" else "Route warning",
        pollOptions = listOf("Choice $id"),
        mediaAttachments = listOf(
            StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.first().copy(
                id = id, description = "ALT $id", previewUrl = "https://history.invalid/$id.png", url = "", remoteUrl = "",
            )
        ),
    )

    private fun revision(time: String, body: String) = StatusEdit(
        createdAt = LocalDateTime.parse("2025-11-02T$time:00"), createdAtPretty = "02.11.2025 $time",
        content = body, contentAsPlainText = body,
    )

    private fun mounted(
        large: Boolean = false,
        ru: Boolean = false,
        dark: Boolean = false,
        block: ComposeUiTest.(RootComponent) -> Unit,
    ) {
        val previousLocale = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            val size = if (large) Size(320f, 1000f) else Size(480f, 900f)
            runSkikoComposeUiTest(size = size, density = Density(1f, if (large) 1.6f else 1f)) {
                val lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle, version = 7).also { lifecycle.resume() } }
                val settings = FileKitDialogSettings.createDefault()
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalLifecycleOwner provides remember { TestAudioLifecycle() },
                            LocalInspectionMode provides true,
                            LocalImageRequestObserver provides { if (it.startsWith("https://history.invalid/")) requests.add(it) },
                            LocalImagePainter provides { ColorPainter(Color.White) },
                            LocalFileKitDialogSettings provides settings,
                        ) { TackleTheme(systemIsDark = dark) { RootContent(root) } }
                    }
                    block(root)
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previousLocale)
        }
    }
}
