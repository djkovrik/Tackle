package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryAboutField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberrySearchField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.search_clear

@OptIn(ExperimentalTestApi::class)
class MulberryControlsTest {
    @Test
    fun loadingPreservesWrappedButtonBoundsAndBlocksAnotherSubmission() = runComposeUiTest {
        var calls = 0
        var pending by mutableStateOf(false)
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column(Modifier.width(150.dp)) {
                        MulberryButton("Send follow request", { calls++; pending = true }, loading = pending)
                        MulberryButton("OK", { calls++ }, size = ButtonSize.Compact, enabled = false)
                    }
                }
            }
        }
        val button = onNodeWithText("Send follow request")
        val bounds = button.getUnclippedBoundsInRoot()
        button.requestFocus().assertIsFocused()
        assertEquals(bounds, button.getUnclippedBoundsInRoot())
        button.performKeyInput { pressKey(Key.Enter) }
        button.assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
            .performTouchInput { click() }
        button.performKeyInput { pressKey(Key.Enter) }
        assertEquals(bounds, button.getUnclippedBoundsInRoot())
        onNodeWithText("OK").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            .assertIsNotEnabled().performTouchInput { click() }
        runOnIdle {
            assertEquals(1, calls)
            pending = false
        }
        button.performClick()
        runOnIdle { assertEquals(2, calls) }
    }

    @Test
    fun tappingLabelTogglesOnceAndRadioSelectionIsExclusive() = runComposeUiTest {
        val calls = mutableListOf<String>()
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column(Modifier.width(320.dp)) {
                        var push by remember { mutableStateOf(false) }
                        var replies by remember { mutableStateOf(true) }
                        var light by remember { mutableStateOf(true) }
                        MulberryChoice("Push", ChoiceKind.Switch, push, { calls.add("Push"); push = it })
                        MulberryChoice("Replies", ChoiceKind.Checkbox, replies, { calls.add("Replies"); replies = it })
                        MulberryChoice("Locked", ChoiceKind.Checkbox, true, { calls.add("Locked") }, enabled = false)
                        Column(Modifier.selectableGroup()) {
                            MulberryChoice("Light", ChoiceKind.Radio, light, { calls.add("Light"); light = it })
                            MulberryChoice("Dark", ChoiceKind.Radio, !light, { calls.add("Dark"); light = !it })
                        }
                    }
                }
            }
        }
        listOf("Push", "Replies", "Light", "Dark", "Dark", "Locked").forEach { label ->
            onNodeWithText(label).assertHeightIsAtLeast(48.dp)
            onNodeWithText(label, useUnmergedTree = true).performTouchInput { click(center) }
        }
        runOnIdle { assertEquals(listOf("Push", "Replies", "Dark"), calls) }
        onNodeWithText("Push").assertIsOn()
        onNodeWithText("Replies").assertIsOff()
        onNodeWithText("Locked").assertIsNotEnabled().assertIsOn()
        onNodeWithText("Dark").assertIsSelected()
        onNodeWithText("Light").assertIsNotSelected()
    }

    @Test
    fun errorIsExplainedAndSearchRetainsItsNameAfterTypingAndClearing() = runComposeUiTest {
        lateinit var clear: String
        var query by mutableStateOf("")
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column(Modifier.width(320.dp)) {
                        clear = stringResource(Res.string.search_clear)
                        MulberryTextField("bad", {}, "Server", Modifier.testTag("server"), errorMessage = "Invalid domain")
                        MulberrySearchField(query, { query = it }, "Search")
                        MulberryAboutField("", {}, "About", Modifier.testTag("bio"))
                        MulberryTextField("", {}, "Name", Modifier.testTag("name"), enabled = false)
                    }
                }
            }
        }
        onNodeWithTag("server").requestFocus().assertIsFocused()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid domain"))
        onNodeWithText("Invalid domain", useUnmergedTree = true).assertExists()
        onNodeWithTag("name").assertIsNotEnabled()
        onNodeWithContentDescription("Search").performTextInput("photo")
        onNodeWithContentDescription("Search").assertIsFocused()
        runOnIdle { assertEquals("photo", query) }
        onNodeWithContentDescription("Search").performKeyInput { pressKey(Key.Tab) }
        onNodeWithContentDescription(clear).assertIsFocused().assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp).performKeyInput { pressKey(Key.Enter) }
        onNodeWithContentDescription("Search").assertIsFocused()
        onNodeWithContentDescription(clear).assertDoesNotExist()
        runOnIdle { assertEquals("", query) }
        onNodeWithTag("bio").requestFocus().assertIsFocused()
    }

    @Test
    fun correctingAddressClearsErrorAndAboutPreservesNewlines() = runComposeUiTest {
        var server by mutableStateOf("wrong")
        var description by mutableStateOf("")
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column(Modifier.width(320.dp)) {
                        MulberryTextField(
                            server, { server = it }, "Server", Modifier.testTag("server"),
                            errorMessage = if (server.contains('.')) null else "Invalid address",
                        )
                        MulberryAboutField(description, { description = it }, "About", Modifier.testTag("bio"))
                    }
                }
            }
        }
        val address = onNodeWithTag("server")
        address.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Invalid address"))
        address.performTextReplacement("example.org")
        address.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        onNodeWithText("Invalid address", useUnmergedTree = true).assertDoesNotExist()
        val lines = "Первая строка\nSecond line"
        onNodeWithTag("bio").performTextInput(lines)
        runOnIdle {
            assertEquals("example.org", server)
            assertEquals(lines, description)
        }
    }
}
