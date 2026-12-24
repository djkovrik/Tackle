package com.sedsoftware.tackle.compose.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.contentColorFor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test
import kotlin.test.assertTrue

class MulberryThemeTest {
    @Test
    fun lightPaletteMatchesD01() {
        with(mulberryColorScheme(darkTheme = false)) {
            assertThat(background).isEqualTo(Color(0xFFFCFBFC))
            assertThat(onBackground).isEqualTo(Color(0xFF241D26))
            assertThat(primary).isEqualTo(Color(0xFF943569))
            assertThat(tabIndicator).isEqualTo(Color(0xFFFBE5F1))
            assertThat(onPrimary).isEqualTo(Color.White)
            assertThat(secondaryContainer).isEqualTo(Color(0xFFEDEBEF))
            assertThat(onSecondaryContainer).isEqualTo(Color(0xFF49444F))
            assertThat(quoteSurface).isEqualTo(Color(0xFFF4F3F5))
            assertThat(warningContainer).isEqualTo(Color(0xFFFFF1D6))
            assertThat(onWarningContainer).isEqualTo(Color(0xFF7E5009))
            assertThat(errorContainer).isEqualTo(Color(0xFFFFE8E5))
            assertThat(onErrorContainer).isEqualTo(Color(0xFFAA251F))
            checkPairs()
        }
    }

    @Test
    fun darkPaletteMatchesD01() {
        with(mulberryColorScheme(darkTheme = true)) {
            assertThat(background).isEqualTo(Color(0xFF19161D))
            assertThat(onBackground).isEqualTo(Color(0xFFF4EDF4))
            assertThat(primary).isEqualTo(Color(0xFFF39BCB))
            assertThat(tabIndicator).isEqualTo(Color(0xFF4D243E))
            assertThat(onPrimary).isEqualTo(Color(0xFF40142E))
            assertThat(secondaryContainer).isEqualTo(Color(0xFF353139))
            assertThat(onSecondaryContainer).isEqualTo(Color(0xFFE1DDE6))
            assertThat(quoteSurface).isEqualTo(Color(0xFF26232B))
            assertThat(warningContainer).isEqualTo(Color(0xFF40301A))
            assertThat(onWarningContainer).isEqualTo(Color(0xFFFFD38C))
            assertThat(errorContainer).isEqualTo(Color(0xFF482324))
            assertThat(onErrorContainer).isEqualTo(Color(0xFFFFB4AA))
            checkPairs()
        }
    }

    private fun ColorScheme.checkPairs() {
        assertThat(quoteDivider).isEqualTo(primary)
        assertThat(onSurface).isEqualTo(onBackground)
        assertThat(contentColorFor(quoteSurface)).isEqualTo(onSurface)
        assertThat(surface).isEqualTo(background)
        assertThat(surfaceTint).isEqualTo(background)
        assertThat(surfaceContainerLowest).isEqualTo(background)
        assertThat(surfaceContainerLow).isEqualTo(quoteSurface)
        assertThat(surfaceContainerHigh).isEqualTo(secondaryContainer)
        assertThat(surfaceContainerHighest).isEqualTo(secondaryContainer)
        checkContrast(background, onBackground)
        checkContrast(background, primary)
        checkContrast(tabIndicator, primary)
        checkContrast(primary, onPrimary)
        checkContrast(secondaryContainer, onSecondaryContainer)
        checkContrast(quoteSurface, onSurface)
        checkContrast(quoteSurface, quoteDivider)
        checkContrast(warningContainer, onWarningContainer)
        checkContrast(errorContainer, onErrorContainer)
        checkContrast(background, error)
        checkContrast(inverseSurface, inversePrimary)
    }

    private fun checkContrast(background: Color, foreground: Color) {
        val first = background.luminance()
        val second = foreground.luminance()
        val ratio = (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
        assertTrue(ratio >= 4.5f, "$foreground on $background has contrast $ratio")
    }
}
