package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.preview.MulberryTypeSample
import org.jetbrains.compose.resources.Font
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.inter_regular
import tackle.shared.compose.generated.resources.inter_semibold
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class MulberrySampleTest {
    @Test
    fun largeTextUsesBundledFamilyAndKeepsActionsReachable() = runComposeUiTest {
        lateinit var expected: FontFamily
        setContent {
            expected = FontFamily(Font(Res.font.inter_regular), Font(Res.font.inter_semibold, FontWeight.SemiBold))
            Box(Modifier.size(320.dp, 300.dp)) { MulberryTypeSample(320.dp, LARGE_TEXT_SCALE) }
        }
        onNodeWithText("Открыть").assertIsNotDisplayed()
        for ((text, weight) in listOf("Алёна Соколова" to FontWeight.SemiBold, "Ещё один кадр" to FontWeight.Normal)) {
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(text, substring = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val style = layouts.single().layoutInput.style
            assertEquals(expected, style.fontFamily)
            assertEquals(weight, style.fontWeight)
        }
        for (label in listOf("Ответы 12", "Boost 3", "Открыть")) {
            onNodeWithText(label).performScrollTo().assertIsDisplayed().assertHasClickAction()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
    }
}

private const val LARGE_TEXT_SCALE = 1.6f
