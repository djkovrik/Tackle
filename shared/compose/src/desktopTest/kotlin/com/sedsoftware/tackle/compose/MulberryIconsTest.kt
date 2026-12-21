package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTab
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabs
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggle
import com.sedsoftware.tackle.compose.designsystem.icon.PostToggleIcon
import com.sedsoftware.tackle.compose.designsystem.icon.SparkIllustration
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalTestApi::class)
class MulberryIconsTest {
    @Test
    fun actionsChangeShapeAndLabelWithoutDuplicateDescriptions() = runComposeUiTest {
        val labels = mutableMapOf<PostToggle, Pair<String, String>>()
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    Column {
                        AtlasGlyph(AtlasIcon.TAB_HOME)
                        SparkIllustration()
                        PostToggle.entries.forEach { action ->
                            val add = stringResource(action.add)
                            val remove = stringResource(action.remove)
                            labels[action] = add to remove
                            var checked by remember { mutableStateOf(false) }
                            PostToggleIcon(action, checked, onCheckedChange = { checked = it })
                        }
                    }
                }
            }
        }
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true)
            .assertCountEquals(PostToggle.entries.size)
        PostToggle.entries.forEach { action ->
            assertNotEquals(action.normal.resource, action.active.resource)
            val (add, remove) = labels.getValue(action)
            onNodeWithContentDescription(add).assertHasClickAction().assertIsOff()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
            onNodeWithContentDescription(remove).assertIsOn().performClick()
            onNodeWithContentDescription(add).assertIsOff()
        }
    }

    @Test
    fun tabsExposeSelectionAndKeepTheSameTargetSize() = runComposeUiTest {
        lateinit var home: String
        lateinit var profile: String
        setContent {
            TackleScreenPreview(darkTheme = true) {
                MulberryTheme {
                    home = stringResource(AtlasTab.HOME.label)
                    profile = stringResource(AtlasTab.PROFILE.label)
                    var selected by remember { mutableStateOf(AtlasTab.HOME) }
                    AtlasTabs(selected, onSelect = { selected = it }, modifier = Modifier.width(240.dp), reduceMotion = true)
                }
            }
        }
        onNodeWithContentDescription(home).assertIsSelected()
        onNodeWithContentDescription(profile).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        onNodeWithContentDescription(profile).assertIsSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        val indicator = onNodeWithTag("AtlasTabIndicator")
        indicator.assertLeftPositionInRootIsEqualTo(194.dp)
        onNodeWithContentDescription(profile).requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
        onNodeWithContentDescription(home).assertIsFocused().assertIsSelected().performKeyInput { pressKey(Key.DirectionLeft) }
        onNodeWithContentDescription(profile).assertIsFocused().assertIsSelected().performKeyInput { pressKey(Key.MoveHome) }
        onNodeWithContentDescription(home).assertIsFocused().assertIsSelected().performKeyInput { pressKey(Key.MoveEnd) }
        onNodeWithContentDescription(profile).assertIsFocused().assertIsSelected()
    }

    @Test
    fun narrowBarScrollsInsteadOfShrinkingTargets() = runComposeUiTest {
        lateinit var profile: String
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    profile = stringResource(AtlasTab.PROFILE.label)
                    AtlasTabs(AtlasTab.HOME, onSelect = {}, modifier = Modifier.width(200.dp))
                }
            }
        }
        onNodeWithContentDescription(profile).performScrollTo().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun indicatorTracksTheLatestSelection() = runComposeUiTest {
        val selected = mutableStateOf(AtlasTab.HOME)
        val reduced = mutableStateOf(false)
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    AtlasTabs(selected.value, onSelect = {}, modifier = Modifier.width(240.dp), reduceMotion = reduced.value)
                }
            }
        }
        val indicator = onNodeWithTag("AtlasTabIndicator")
        indicator.assertLeftPositionInRootIsEqualTo(2.dp)
        mainClock.autoAdvance = false
        selected.value = AtlasTab.PROFILE
        mainClock.advanceTimeBy(PARTIAL_MOTION)
        val moving = indicator.getUnclippedBoundsInRoot().left
        assertTrue(moving > 2.dp && moving < 194.dp)
        selected.value = AtlasTab.EXPLORE
        mainClock.advanceTimeBy(FULL_MOTION)
        indicator.assertLeftPositionInRootIsEqualTo(50.dp)
        reduced.value = true
        selected.value = AtlasTab.PROFILE
        mainClock.advanceTimeByFrame()
        indicator.assertLeftPositionInRootIsEqualTo(194.dp)
    }
}

private const val PARTIAL_MOTION = 80L
private const val FULL_MOTION = 250L
