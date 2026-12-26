package com.sedsoftware.tackle.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMenu
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.control.platformMenu
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded

@OptIn(ExperimentalTestApi::class)
class MulberryMenuTest {
    @Test
    fun lightMenuShowsKeyboardFocusIndependentlyOfSelection() = checkMenuFocus(dark = false)

    @Test
    fun darkMenuShowsKeyboardFocusIndependentlyOfSelection() = checkMenuFocus(dark = true)

    private fun checkMenuFocus(dark: Boolean) = runComposeUiTest {
        val commands = listOf(
            MenuCommand("All", AtlasIcon.TAB_NOTIFICATIONS, checked = true) {},
            MenuCommand("Mentions", AtlasIcon.TAB_NOTIFICATIONS, checked = false) {},
        )
        var primary = 0
        setContent {
            TackleScreenPreview(darkTheme = dark) {
                MulberryTheme {
                    primary = MaterialTheme.colorScheme.primary.toArgb()
                    MenuRows(
                        "Filter", listOf(commands), MenuPresentation.Dropdown, {}, {},
                        modifier = Modifier.width(224.dp).background(MaterialTheme.colorScheme.surface),
                    )
                }
            }
        }
        val all = onNodeWithText("All")
        val mentions = onNodeWithText("Mentions")
        all.assertIsSelected().assertIsFocused()
        assertTrue(all.hasFocusRing(primary))
        assertFalse(mentions.hasFocusRing(primary))
        all.performKeyInput { pressKey(Key.DirectionDown) }
        all.assertIsSelected()
        mentions.assertIsNotSelected().assertIsFocused()
        assertFalse(all.hasFocusRing(primary))
        assertTrue(mentions.hasFocusRing(primary))
    }

    private fun SemanticsNodeInteraction.hasFocusRing(primary: Int): Boolean {
        val pixels = captureToImage().toPixelMap()
        val middle = pixels.height / 2
        return pixels[0, middle].toArgb() == primary && pixels[pixels.width - 1, middle].toArgb() == primary
    }

    @Test
    fun keyboardWrapsAcrossGroupsAndReturnsToTriggerAfterEscapeAndSelection() = runComposeUiTest {
        assertEquals(MenuPresentation.Dropdown, platformMenu)
        lateinit var expanded: String
        lateinit var collapsed: String
        val calls = mutableListOf<String>()
        val commands = listOf(
            listOf(MenuCommand("Edit", AtlasIcon.EDITOR_EDIT) { calls.add("edit") }),
            emptyList(),
            listOf(MenuCommand("Delete", AtlasIcon.EDITOR_DELETE, destructive = true) { calls.add("delete") }),
        )
        setContent {
            TackleScreenPreview {
                expanded = stringResource(Res.string.menu_expanded)
                collapsed = stringResource(Res.string.menu_collapsed)
                MulberryTheme { MulberryMenu("Actions", commands) }
            }
        }
        val trigger = onNodeWithContentDescription("Actions")
        val edit = onNodeWithText("Edit")
        val delete = onNodeWithText("Delete")
        trigger.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
        trigger.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).requestFocus().performKeyInput { pressKey(Key.Enter) }
        trigger.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded))
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Actions")).assertExists()
        edit.assertIsFocused().assertHeightIsAtLeast(48.dp).performKeyInput { pressKey(Key.DirectionUp) }
        delete.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        edit.assertIsFocused().performKeyInput { pressKey(Key.MoveEnd) }
        delete.assertIsFocused().performKeyInput { pressKey(Key.MoveHome) }
        edit.assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        edit.assertDoesNotExist()
        trigger.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
        runOnIdle { assertEquals(emptyList(), calls) }
        trigger.assertIsFocused().performClick()
        edit.assertIsFocused().performKeyInput { pressKey(Key.DirectionDown) }
        delete.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        delete.assertDoesNotExist()
        trigger.assertIsFocused()
        runOnIdle { assertEquals(listOf("delete"), calls) }
    }

    @Test
    fun sheetTriggerDisappearsWhenTheOwnerWithdrawsAllCommands() = runComposeUiTest {
        var available by mutableStateOf(true)
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    val commands = if (available) listOf(MenuCommand("Share", AtlasIcon.STATUS_SHARE) {}) else emptyList()
                    MulberryMenu("Actions", listOf(commands), presentation = MenuPresentation.Sheet)
                }
            }
        }
        onNodeWithContentDescription("Actions").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        onNodeWithContentDescription("Actions").performClick()
        onNodeWithText("Share").assertIsDisplayed()
        runOnIdle { available = false }
        onNodeWithText("Share").assertDoesNotExist()
        onNodeWithContentDescription("Actions").assertDoesNotExist()
    }

    @Test
    fun onlyAnExplicitMessageActionCanRetryAndItCanBeWithdrawn() = runComposeUiTest {
        var calls = 0
        var retry by mutableStateOf<MessageAction?>(null)
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column(Modifier.width(280.dp)) {
                        MulberryMessage("Saved", MessageKind.Success)
                        MulberryMessage("Refresh failed", MessageKind.Error, action = retry)
                    }
                }
            }
        }
        onAllNodes(hasClickAction()).assertCountEquals(0)
        runOnIdle { retry = MessageAction("Retry") { calls++; retry = null } }
        onNodeWithText("Retry").assertHeightIsAtLeast(48.dp).requestFocus().performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("Refresh failed").assertExists()
        onAllNodes(hasClickAction()).assertCountEquals(0)
        runOnIdle { assertEquals(1, calls) }
    }

    @Test
    fun sheetSelectsOnlyTheChosenCommandAndDismissesWithoutRepeatingIt() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val groups = listOf(
            listOf(MenuCommand("Share", AtlasIcon.STATUS_SHARE) { calls.add("share") }),
            emptyList(),
            listOf(MenuCommand("Edit", AtlasIcon.EDITOR_EDIT) { calls.add("edit") }),
        )
        setContent {
            TackleScreenPreview {
                MulberryTheme { MulberryMenu("Actions", groups, presentation = MenuPresentation.Sheet) }
            }
        }
        val trigger = onNodeWithContentDescription("Actions")
        trigger.performClick()
        onNodeWithText("Share").assertIsFocused().assertHeightIsAtLeast(48.dp)
        onNodeWithText("Edit").assertHeightIsAtLeast(48.dp).performClick()
        onNodeWithText("Share").assertDoesNotExist()
        trigger.assertIsFocused().performClick()
        onNodeWithText("Share").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
        onNodeWithText("Edit").assertDoesNotExist()
        trigger.assertIsFocused()
        runOnIdle { assertEquals(listOf("edit"), calls) }
    }

    @Test
    fun longSheetReservesTopSpaceAndScrollsToLastAction() = checkSheet(width = MENU_WINDOW_WIDTH, dark = false)

    @Test
    fun wideMobileSheetFillsWindowBeyondMaterialDefault() = checkSheet(width = WIDE_MENU_WINDOW_WIDTH, dark = true)

    private fun checkSheet(width: Float, dark: Boolean) = runSkikoComposeUiTest(
        size = Size(width, MENU_WINDOW_HEIGHT),
        density = Density(1f, LARGE_MENU_SCALE),
    ) {
        val commands = List(LONG_MENU_COUNT) { index ->
            MenuCommand("Command $index", AtlasIcon.EDITOR_EDIT) {}
        }
        setContent {
            TackleScreenPreview(darkTheme = dark) {
                MulberryTheme { MulberryMenu("Actions", listOf(commands), presentation = MenuPresentation.Sheet) }
            }
        }
        onNodeWithContentDescription("Actions").performClick()
        val first = onNodeWithText("Command 0")
        first.assertIsDisplayed().assertIsFocused()
        val bounds = first.getUnclippedBoundsInRoot()
        assertEquals(0.dp, bounds.left)
        assertEquals(width.dp, bounds.right)
        val handleHeight = 12.dp + 4.dp + 12.dp
        val topSpace = bounds.top - handleHeight
        assertTrue(topSpace >= 56.dp, "Space above expanded sheet: $topSpace")
        onNodeWithText("Command ${commands.lastIndex}").performScrollTo().assertIsDisplayed().performClick()
        onNodeWithContentDescription("Actions").assertIsFocused()
    }
}

private const val LONG_MENU_COUNT = 32
private const val LARGE_MENU_SCALE = 1.6f
private const val MENU_WINDOW_WIDTH = 320f
private const val WIDE_MENU_WINDOW_WIDTH = 840f
private const val MENU_WINDOW_HEIGHT = 640f
