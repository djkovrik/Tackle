@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.designsystem.LocalSkeletonShimmer
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.media.TestAudioLifecycle
import com.sedsoftware.tackle.compose.ui.reactions.AccountProfileContent
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.integration.AccountProfileComponentPreview
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SkeletonShimmerTest {
    private val loading = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate)

    @Test
    fun feedShimmersUntilPostsArrive() = bothThemes { dark ->
        val pending = StatusListComponentPreview(initialProgressVisible = true)
        val loaded = StatusListComponentPreview(listOf(syntheticPost("5", "Loaded post")))
        var current by mutableStateOf(pending)
        setContent {
            TackleScreenPreview(darkTheme = dark) {
                CompositionLocalProvider(
                    LocalSkeletonShimmer provides true,
                    LocalLifecycleOwner provides remember { TestAudioLifecycle() },
                ) {
                    StatusListContent(current)
                }
            }
        }
        assertAnimatedLoading()
        runOnIdle { current = loaded }
        mainClock.advanceTimeBy(1_200)
        onNode(loading).assertDoesNotExist()
        onNodeWithText("Loaded post", useUnmergedTree = true).assertIsDisplayed()
        val settled = pixels()
        mainClock.advanceTimeBy(560)
        assertContentEquals(settled, pixels())
    }

    @Test
    fun profileRespectsStaticDefaultInspectionAndMotionChanges() = bothThemes { dark ->
        val profile = AccountProfileComponentPreview(AccountProfileComponent.Model())
        var mode by mutableStateOf(Mode.DEFAULT)
        setContent {
            TackleScreenPreview(darkTheme = dark) {
                CompositionLocalProvider(
                    LocalSkeletonShimmer provides when (mode) {
                        Mode.DEFAULT -> LocalSkeletonShimmer.current
                        Mode.OFF -> false
                        else -> true
                    },
                    LocalInspectionMode provides (mode == Mode.INSPECTION),
                    LocalReduceMotion provides (mode == Mode.REDUCED),
                ) {
                    AccountProfileContent(profile)
                }
            }
        }
        mainClock.advanceTimeBy(240)
        val original = pixels()
        for (staticMode in listOf(Mode.DEFAULT, Mode.REDUCED, Mode.INSPECTION, Mode.OFF)) {
            runOnIdle { mode = staticMode }
            mainClock.advanceTimeBy(400)
            assertContentEquals(original, pixels(), staticMode.name)
            mainClock.advanceTimeBy(480)
            assertContentEquals(original, pixels(), staticMode.name)
            runOnIdle { mode = Mode.ON }
            assertAnimatedLoading()
        }
    }

    private fun ComposeUiTest.assertAnimatedLoading() {
        mainClock.advanceTimeBy(320)
        val progress = onNode(loading).assertIsDisplayed()
        assertTrue(progress.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single().isNotBlank())
        val first = pixels()
        mainClock.advanceTimeBy(400)
        assertFalse(first.contentEquals(pixels()))
        onNode(loading).assertIsDisplayed()
    }

    private fun ComposeUiTest.pixels() = onRoot().captureToImage().toPixelMap().buffer

    private fun bothThemes(test: ComposeUiTest.(Boolean) -> Unit) {
        for (dark in listOf(false, true)) {
            runSkikoComposeUiTest(size = Size(320f, 640f), density = Density(1f)) {
                mainClock.autoAdvance = false
                test(dark)
            }
        }
    }

    private enum class Mode { DEFAULT, ON, OFF, REDUCED, INSPECTION }
}
