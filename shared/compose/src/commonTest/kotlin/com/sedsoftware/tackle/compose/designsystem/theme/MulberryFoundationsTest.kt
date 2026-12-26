package com.sedsoftware.tackle.compose.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals

class MulberryFoundationsTest {
    @Test
    fun feedRolesUseScaleBAndTheProvidedFamily() {
        with(feedTypography(FontFamily.SansSerif)) {
            titleLarge.checkRole(19, 24, FontWeight.SemiBold)
            titleMedium.checkRole(16, 21, FontWeight.SemiBold)
            bodyLarge.checkRole(16, 22)
            bodyMedium.checkRole(15, 20)
            bodySmall.checkRole(13, 18)
            labelMedium.checkRole(13, 18)
        }
    }

    @Test
    fun postUsesHybridSpacingAndShapeSetB() {
        with(TackleSpacing) {
            assertEquals(4.dp, step)
            assertEquals(16.dp, screenEdge)
            assertEquals(8.dp, postVertical)
            assertEquals(8.dp, postBlock)
            assertEquals(12.dp, quoteInset)
            assertEquals(0.dp, beforeActions)
            assertEquals(48.dp, minimumTarget)
        }
        with(TackleShapes) {
            assertEquals(RoundedCornerShape(8.dp), control)
            assertEquals(RoundedCornerShape(12.dp), quote)
            assertEquals(quote, media)
            assertEquals(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), sheet)
        }
    }

    private fun TextStyle.checkRole(size: Int, height: Int, weight: FontWeight = FontWeight.Normal) {
        assertEquals(FontFamily.SansSerif, fontFamily)
        assertEquals(size.sp, fontSize)
        assertEquals(height.sp, lineHeight)
        assertEquals(weight, fontWeight)
    }
}
