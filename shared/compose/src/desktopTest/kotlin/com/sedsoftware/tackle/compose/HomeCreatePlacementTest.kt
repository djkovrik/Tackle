@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import kotlin.test.Test

class HomeCreatePlacementTest : PostCommandsFixture() {
    @Test
    fun shortWindowKeepsFirstPostMenuClickableWithoutScrolling() {
        rows = listOf(own.copy(mediaAttachments = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.take(1)), other)
        var height by mutableStateOf(900.dp)
        mounted(width = 320f, wrap = { content -> Box(Modifier.height(height)) { content() } }) {
            val menu = trigger().assertIsDisplayed().getUnclippedBoundsInRoot()
            val tabs = onNodeWithTag("MainBottom").getUnclippedBoundsInRoot()
            // Reproduce the collision at the centre of the old 56 dp FAB, 16 dp above the tabs.
            runOnIdle { height = (menu.top + menu.bottom) / 2 + 44.dp + (tabs.bottom - tabs.top) }
            trigger().assertIsDisplayed().performMouseInput { click() }
            onNodeWithText("Edit").assertIsDisplayed().key(Key.Escape)
        }
    }
}
