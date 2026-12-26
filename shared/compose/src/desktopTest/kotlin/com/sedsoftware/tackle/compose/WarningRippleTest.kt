@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTab
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabs
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.status.MediaWarning
import com.sedsoftware.tackle.compose.ui.status.SpoilerWarning
import org.jetbrains.compose.resources.stringResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@OptIn(ExperimentalTestApi::class)
class WarningRippleTest {
    @Test
    fun spoilerRippleStaysInsideRoundedWarning() = runComposeUiTest {
        checkRipple { SpoilerWarning("Spoiler", expanded = false, onToggle = {}) }
    }

    @Test
    fun mediaRippleStaysInsideCompactButtonFill() = runComposeUiTest {
        checkRipple { MediaWarning(sensitive = true, photoCount = 1, onShow = {}, onRead = null) }
    }

    @Test
    fun wideTabRippleStartsInsideItsIndicatorAndLeavesTheGutterClear() = runComposeUiTest {
        lateinit var home: String
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    home = stringResource(AtlasTab.HOME.label)
                    AtlasTabs(AtlasTab.HOME, onSelect = {}, modifier = Modifier.width(600.dp))
                }
            }
        }
        val tab = onNodeWithContentDescription(home)
        val idle = tab.captureToImage().toPixelMap()
        val x = idle.width / 2
        val y = idle.height / 2
        mainClock.autoAdvance = false
        tab.performTouchInput { down(center) }
        mainClock.advanceTimeBy(96)
        val early = tab.captureToImage().toPixelMap()
        mainClock.advanceTimeBy(400)
        val held = tab.captureToImage().toPixelMap()
        tab.performTouchInput { up() }
        assertNotEquals(idle[x + 12, y], early[x + 12, y])
        assertEquals(idle[x + 24, y], held[x + 24, y])
        assertEquals(idle[x - 22, y - 18], held[x - 22, y - 18])
    }

    private fun ComposeUiTest.checkRipple(content: @Composable () -> Unit) {
        setContent {
            TackleScreenPreview {
                MulberryTheme { Box(Modifier.width(360.dp)) { content() } }
            }
        }
        val target = onNode(hasClickAction())
        val initial = target.captureToImage().toPixelMap()
        val middle = initial.width / 2
        // The compact button's touch target extends above and below its visible fill.
        val rows = 0 until initial.height
        val outside = initial[0, 0]
        val top = rows.first { initial[middle, it] != outside }
        val bottom = rows.last { initial[middle, it] != outside }

        mainClock.autoAdvance = false
        target.performTouchInput { down(center) }
        mainClock.advanceTimeBy(500)
        val pressed = target.captureToImage().toPixelMap()
        target.performTouchInput { up() }

        // Desktop adds a focus ring on touch. Compare with the same focused
        // control after release, once only the ripple has disappeared.
        mainClock.advanceTimeBy(500)
        val idle = target.captureToImage().toPixelMap()
        val centerY = (top + bottom) / 2
        assertNotEquals(idle[middle, centerY], pressed[middle, centerY], "Expected a visible ripple")
        assertNotEquals(idle[middle, top], pressed[middle, top], "Ripple should reach the straight edge")
        for (y in listOf(top, bottom)) {
            for (x in listOf(0, idle.width - 1)) {
                assertEquals(idle[x, y], pressed[x, y], "Ripple at rounded corner ($x, $y)")
            }
        }
        for (y in rows.filterNot { it in top..bottom }) {
            assertEquals(idle[middle, y], pressed[middle, y], "Ripple outside fill at row $y")
        }
    }
}
