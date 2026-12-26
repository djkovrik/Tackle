@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.TackleStatusButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class ButtonMotionTest {
    @Test
    fun quickResponseKeepsLabelAndSlowResponseFadesBothWays() = runComposeUiTest {
        var busy by mutableStateOf(false)
        val text = "Отправить запрос на подписку"
        setContent {
            TackleScreenPreview {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    MulberryTheme { MulberryButton(text, {}, Modifier.width(150.dp), loading = busy) }
                }
            }
        }
        val button = onNodeWithText(text)
        val bounds = button.getUnclippedBoundsInRoot()
        val label = button.pixels()
        mainClock.autoAdvance = false
        busy = true
        mainClock.advanceTimeBy(80)
        button.assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
        assertContentEquals(label, button.pixels())
        busy = false
        mainClock.advanceTimeBy(250)
        assertContentEquals(label, button.assertIsEnabled().pixels())

        busy = true
        mainClock.advanceTimeBy(240)
        val entering = button.pixels()
        assertFalse(label.contentEquals(entering))
        mainClock.advanceTimeBy(200)
        val spinner = button.pixels()
        assertFalse(entering.contentEquals(spinner))
        assertEquals(bounds, button.getUnclippedBoundsInRoot())
        busy = false
        mainClock.advanceTimeBy(120)
        val leaving = button.assertIsEnabled().pixels()
        assertFalse(label.contentEquals(leaving))
        assertFalse(spinner.contentEquals(leaving))
        mainClock.advanceTimeBy(160)
        assertContentEquals(label, button.pixels())
    }

    @Test
    fun switchingOperationRestartsGraceAndInterruptedFadeSettlesOnCurrentLabel() = runComposeUiTest {
        var busy by mutableStateOf(false)
        var text by mutableStateOf("Подписаться")
        setContent {
            TackleScreenPreview {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    MulberryTheme { MulberryButton(text, {}, Modifier.width(180.dp), size = ButtonSize.Compact, loading = busy) }
                }
            }
        }
        val initial = onNodeWithText(text).pixels()
        mainClock.autoAdvance = false
        busy = true
        mainClock.advanceTimeBy(112)
        text = "Отменить"
        mainClock.advanceTimeBy(32)
        val second = onNodeWithText(text).assertIsNotEnabled().pixels()
        mainClock.advanceTimeBy(80)
        assertContentEquals(second, onNodeWithText(text).pixels())
        mainClock.advanceTimeBy(112)
        assertFalse(second.contentEquals(onNodeWithText(text).pixels()))
        busy = false
        text = "Подписаться"
        mainClock.advanceTimeBy(280)
        assertContentEquals(initial, onNodeWithText(text).assertIsEnabled().pixels())
    }

    @Test
    fun reducedMotionInterruptsLoadingImmediatelyAndDoesNotSpin() = runComposeUiTest {
        var reduced by mutableStateOf(false)
        var busy by mutableStateOf(false)
        setContent {
            TackleScreenPreview {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    MulberryTheme { MulberryButton("Подписаться", {}, size = ButtonSize.Compact, loading = busy) }
                }
            }
        }
        val button = onNodeWithText("Подписаться")
        val label = button.pixels()
        mainClock.autoAdvance = false
        busy = true
        mainClock.advanceTimeBy(210)
        reduced = true
        mainClock.advanceTimeByFrame()
        val static = button.assertIsNotEnabled().pixels()
        assertFalse(label.contentEquals(static))
        mainClock.advanceTimeBy(500)
        assertContentEquals(static, button.pixels())
        busy = false
        mainClock.advanceTimeByFrame()
        assertContentEquals(label, button.assertIsEnabled().pixels())
    }

    @Test
    fun cancellingPressDoesNotDispatchOrStartDebounce() = runComposeUiTest {
        var clicks = 0
        setContent {
            TackleScreenPreview {
                CompositionLocalProvider(LocalReduceMotion provides false) {
                    MulberryTheme {
                        Column {
                            TackleStatusButton(AtlasIcon.STATUS_REPLY, "Reply", { clicks++ })
                            TackleStatusButton(AtlasIcon.STATUS_SHARE, "Share", { clicks++ }, enabled = false)
                        }
                    }
                }
            }
        }
        val reply = onNodeWithContentDescription("Reply")
        val bounds = reply.getUnclippedBoundsInRoot()
        mainClock.autoAdvance = false
        reply.performTouchInput { down(center) }
        mainClock.advanceTimeBy(120)
        assertEquals(bounds, reply.getUnclippedBoundsInRoot())
        reply.performTouchInput {
            moveTo(center.copy(x = -100f))
            up()
        }
        mainClock.advanceTimeByFrame()
        assertEquals(0, clicks)
        reply.performTouchInput { click() }
        mainClock.advanceTimeBy(120)
        reply.performTouchInput { click() }
        onNodeWithContentDescription("Share").assertIsNotEnabled().performTouchInput { click() }
        assertEquals(1, clicks)
        mainClock.advanceTimeBy(550)
        reply.performTouchInput { click() }
        assertEquals(2, clicks)
    }

    private fun SemanticsNodeInteraction.pixels(): IntArray {
        val image = captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }
}
