package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.editor.child.emoji.content.EditorEmoji
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class EditorEmojiTest {
    @Test
    fun shortcodeSelectsTheCorrespondingEmoji() = runComposeUiTest {
        var selected = ""
        setContent {
            Row {
                listOf("smile", "wave").forEach { code ->
                    EditorEmoji(
                        painter = ColorPainter(Color.Blue),
                        modifier = Modifier.size(44.dp),
                        shortcode = code,
                        onClick = { selected = code },
                    )
                }
            }
        }
        onNodeWithContentDescription("wave").performClick()
        runOnIdle { assertEquals("wave", selected) }
    }
}
