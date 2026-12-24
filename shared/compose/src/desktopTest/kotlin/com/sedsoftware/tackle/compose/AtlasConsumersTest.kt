package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenTemplate
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.extension.audienceIcon
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.status.postCommands
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.main.model.StatusContextAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AtlasConsumersTest {
    @Test
    fun editorAndPostUseTheSameAudienceGlyphs() {
        assertEquals(AtlasIcon.VISIBILITY_PUBLIC, StatusVisibility.PUBLIC.audienceIcon())
        assertEquals(AtlasIcon.VISIBILITY_PUBLIC, StatusVisibility.UNKNOWN.audienceIcon())
        assertEquals(AtlasIcon.VISIBILITY_DIRECT, StatusVisibility.DIRECT.audienceIcon())
        assertEquals(AtlasIcon.VISIBILITY_PRIVATE, StatusVisibility.PRIVATE.audienceIcon())
        assertEquals(AtlasIcon.VISIBILITY_UNLISTED, StatusVisibility.UNLISTED.audienceIcon())
    }

    @Test
    fun activeBookmarkKeepsTheRemoveCommandAndAccent() = runComposeUiTest {
        val actions = listOf(StatusContextAction.BOOKMARK, StatusContextAction.UNBOOKMARK)
        val received = mutableListOf<StatusContextAction>()
        var accent = 0
        lateinit var commands: List<MenuCommand>
        setContent {
            TackleScreenPreview {
                MulberryTheme {
                    commands = postCommands(listOf(actions)) { received.add(it) }.single()
                    accent = MaterialTheme.colorScheme.primary.toArgb()
                    MenuRows("Actions", listOf(commands), MenuPresentation.Sheet, {}, { it.onClick() }, focusFirst = false)
                }
            }
        }
        runOnIdle {
            assertEquals(AtlasIcon.STATUS_BOOKMARK, commands.first().icon)
            assertFalse(commands.first().accentIcon)
            assertEquals(AtlasIcon.STATUS_BOOKMARKED, commands.last().icon)
            assertTrue(commands.last().accentIcon)
        }
        commands.forEachIndexed { index, command ->
            val row = onNodeWithText(command.label)
            val pixels = row.captureToImage().toPixelMap()
            val accented = (0 until pixels.height).any { y -> (0 until pixels.width).any { x -> pixels[x, y].toArgb() == accent } }
            assertEquals(index == 1, accented)
            row.performClick()
        }
        runOnIdle { assertEquals(actions, received) }
    }

    @Test
    fun backArrowMirrorsInRtl() = runComposeUiTest {
        setContent {
            TackleScreenPreview {
                Row {
                    LayoutDirection.entries.forEach { direction ->
                        CompositionLocalProvider(LocalLayoutDirection provides direction) {
                            Box(Modifier.testTag(direction.name)) { AtlasGlyph(AtlasIcon.EDITOR_BACK) }
                        }
                    }
                }
            }
        }
        val left = onNodeWithTag("Ltr").captureToImage().toPixelMap()
        val right = onNodeWithTag("Rtl").captureToImage().toPixelMap()
        var unchanged = 0
        var mirrored = 0
        for (y in 0 until left.height) {
            for (x in 0 until left.width) {
                if (left[x, y] == right[x, y]) unchanged++
                if (left[x, y] == right[left.width - 1 - x, y]) mirrored++
            }
        }
        assertTrue(mirrored > unchanged)
    }

    @Test
    fun templateBackHasOneLabelAndFullTargetInDarkTheme() = runComposeUiTest {
        var backs = 0
        setContent {
            TackleScreenPreview(darkTheme = true) {
                MulberryTheme {
                    TackleScreenTemplate(
                        titleString = "Bookmarks",
                        navigationIcon = AtlasIcon.EDITOR_BACK,
                        navigationDescription = "Back",
                        onNavigationClick = { backs++ },
                    )
                }
            }
        }
        onNodeWithText("Bookmarks").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        onNodeWithContentDescription("Back").assertHasClickAction()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        runOnIdle { assertEquals(1, backs) }
    }
}
