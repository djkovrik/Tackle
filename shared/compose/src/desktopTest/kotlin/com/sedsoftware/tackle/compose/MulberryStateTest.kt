package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalTestApi::class)
class MulberryStateTest {
    @Test
    fun firstFailureKeepsRetryReachableAndReplacesItWithOneNamedProgressNode() = runSkikoComposeUiTest(
        size = Size(SCREEN_WIDTH, SCREEN_HEIGHT),
        density = Density(1f, LARGE_SCALE),
    ) {
        var loading by mutableStateOf(false)
        var reason by mutableStateOf("Check the network connection.")
        val updated = "The server did not respond within the expected time. Check your network connection and try again."
        var calls = 0
        val retry = MessageAction("Retry") {
            calls++
            loading = true
        }
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    if (loading) {
                        MulberryLoading("Loading posts", StatePlacement.Screen)
                    } else {
                        MulberryFailure("Unable to load posts", reason, retry, StatePlacement.Screen)
                    }
                }
            }
        }
        onNodeWithText("Unable to load posts").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        onNodeWithText(reason).assert(announced)
        runOnIdle { reason = updated }
        onNodeWithText(updated).assert(announced)
        onAllNodes(announced, useUnmergedTree = true).assertCountEquals(1)
        onNodeWithText("Retry").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp).requestFocus().performKeyInput { pressKey(Key.Enter) }
        onAllNodes(hasClickAction()).assertCountEquals(0)
        onNodeWithContentDescription("Loading posts").assert(indeterminate)
        onAllNodes(indeterminate, useUnmergedTree = true).assertCountEquals(1)
        runOnIdle { assertEquals(1, calls) }
    }

    @Test
    fun emptyActionBelongsToTheCallerAndTheSectionHasNoImplicitSearchOrIconLabel() = runComposeUiTest {
        var searched by mutableStateOf(false)
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    if (searched) {
                        MulberryEmpty("No results", "Try a different query.", StatePlacement.Embedded)
                    } else {
                        MulberryEmpty(
                            "No posts", "Posts from people you follow appear here.", StatePlacement.Screen,
                            action = MessageAction("Find people") { searched = true },
                        )
                    }
                }
            }
        }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true).assertCountEquals(0)
        onNodeWithText("Find people").performClick()
        onNodeWithText("No results").assertIsDisplayed()
        onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun pageRetryLeavesExistingContentAndExposesOnlySectionProgress() = runComposeUiTest {
        var loading by mutableStateOf(false)
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column {
                        Text("Existing post")
                        if (loading) {
                            MulberryLoading("Loading next page", StatePlacement.Embedded, reduceMotion = true)
                        } else {
                            MulberryPageFailure("Next page failed", MessageAction("Retry page") { loading = true })
                        }
                    }
                }
            }
        }
        onNodeWithText("Next page failed").assert(announced)
        onNodeWithText("Retry page").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        onNodeWithText("Existing post").assertIsDisplayed()
        onNodeWithText("Next page failed").assertDoesNotExist()
        onNodeWithContentDescription("Loading next page").assert(indeterminate)
        onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun requiredLabelsRejectWhitespace() {
        val blank = MessageAction("  ") {}
        assertFailsWith<IllegalArgumentException> {
            runComposeUiTest { setContent { MulberryLoading(" ", StatePlacement.Screen) } }
        }
        assertFailsWith<IllegalArgumentException> {
            runComposeUiTest { setContent { MulberryFailure("Error", "Offline", blank, StatePlacement.Embedded) } }
        }
        assertFailsWith<IllegalArgumentException> {
            runComposeUiTest { setContent { MulberryPageFailure("Offline", blank) } }
        }
    }

    private val announced = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
    private val indeterminate = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate)
}

private const val SCREEN_WIDTH = 320f
private const val SCREEN_HEIGHT = 240f
private const val LARGE_SCALE = 1.6f
