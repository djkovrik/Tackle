@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.statuslist.StatusWrappedListContent
import com.sedsoftware.tackle.compose.ui.statuslist.fitsListSubtitle
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ListTimelineLayoutTest {
    @Test
    fun exactHeightIncludesTheSubtitleButOneMorePixelOrLineSuppressesIt() {
        assertTrue(fitsListSubtitle(1, 1, 48, 48))
        assertFalse(fitsListSubtitle(1, 1, 49, 48))
        assertFalse(fitsListSubtitle(2, 1, 48, 48))
    }

    @Test
    fun fullTitleAndTypeSurviveWidthAndHeightFallbackInBothThemes() {
        val original = Locale.getDefault()
        try {
            for (ru in listOf(false, true)) {
                Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
                for (dark in listOf(false, true)) checkHeader(ru, dark)
            }
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun checkHeader(ru: Boolean, dark: Boolean) = runSkikoComposeUiTest(size = Size(320f, 760f)) {
        val short = if (ru) "Арт" else "Art"
        val long = if (ru) "Велопрогулки выходного дня по городу и области" else "Weekend rides in and around the city"
        val type = if (ru) "Список" else "List"
        val title = mutableStateOf(short)
        val scale = mutableFloatStateOf(1f)
        var backs = 0
        val preview = StatusListComponentPreview(timeline = Timeline.List("007"), emptyPlaceholderVisible = true)
        val component = object : StatusListComponent by preview {
            override fun onBack() { backs++ }
        }
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, scale.value)) {
                TackleScreenPreview(darkTheme = dark) { StatusWrappedListContent(component, title = title.value) }
            }
        }
        val subtitle = onNodeWithTag("list.subtitle")
        subtitle.assertIsDisplayed()
        assertEquals(1, fullTitle(type, short).lineCount)
        runOnIdle { scale.value = 1.6f }
        // Width still fits. Only the combined height rules out B.
        assertEquals(1, fullTitle(type, short).lineCount)
        subtitle.assertDoesNotExist()
        runOnIdle { title.value = long }
        assertTrue(fullTitle(type, long).lineCount > 1)
        subtitle.assertDoesNotExist()
        onNodeWithText(if (ru) "В этом списке пока нет публикаций." else "No posts in this list yet.").assertIsDisplayed()
        onNodeWithText(if (ru) "В ленте пока нет постов" else "No posts yet").assertDoesNotExist()
        val extended = long.repeat(12)
        runOnIdle { title.value = extended }
        fullTitle(type, extended)
        val area = onNode(hasScrollAction() and hasAnyDescendant(hasText(extended)), useUnmergedTree = true)
        val range = area.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue(range.maxValue() > 0)
        area.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, range.maxValue()) }
        waitForIdle()
        assertEquals(range.maxValue(), range.value())
        runOnIdle {
            title.value = long
            scale.value = 1f
        }
        assertTrue(fullTitle(type, long).lineCount > 1)
        subtitle.assertDoesNotExist()
        runOnIdle { title.value = short }
        subtitle.assertIsDisplayed()
        onNodeWithContentDescription(if (ru) "Закрыть экран" else "Close screen")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .requestFocus().performKeyInput { pressKey(Key.Enter) }
        runOnIdle { assertEquals(1, backs) }
    }

    private fun ComposeUiTest.fullTitle(type: String, title: String): TextLayoutResult {
        onNodeWithContentDescription("$type, $title").assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        onNodeWithText(title).assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single().also { layout ->
            assertFalse(
                layout.hasVisualOverflow, "$title ${layout.size} width=${layout.didOverflowWidth} height=${layout.didOverflowHeight}",
            )
            assertEquals(title.length, layout.getLineEnd(layout.lineCount - 1))
            repeat(layout.lineCount) { assertFalse(layout.isLineEllipsized(it)) }
        }
    }
}
