package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.custom.navigation.AdaptiveNavigation
import com.sedsoftware.tackle.compose.ui.home.HomeReturn
import com.sedsoftware.tackle.compose.ui.home.HomeTabContent
import com.sedsoftware.tackle.compose.ui.home.ReadingPlace
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.main.model.MainScreenTab
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val ANCHOR = 12
private const val OFFSET = 17
private const val ROW_COUNT = 20
private const val LARGE_TEXT = 1.6f

@Preview
@Composable
private fun PreviewHomeToTop() = HomeReturnSample(undo = false)

@Preview
@Composable
private fun PreviewHomeBackToReading() = HomeReturnSample(undo = true)

@Preview
@Composable
private fun PreviewHomeBackToReading160() = HomeReturnSample(undo = true, scale = LARGE_TEXT)

@Composable
private fun HomeReturnSample(undo: Boolean, scale: Float = 1f) = ScreenPreview {
    val home = remember {
        val post = StatusPreviewStubs.status
        val account = post.account.copy(avatar = "", avatarStatic = "")
        HomeTabComponentPreview(List(ROW_COUNT) { post.copy(id = "post-$it", account = account) })
    }
    val reading = remember {
        val list = if (undo) LazyListState() else LazyListState(ANCHOR, OFFSET)
        HomeReturn(list, initiallyPastScreen = !undo).apply {
            if (undo) place = ReadingPlace("post-$ANCHOR", OFFSET) else upward = true
        }
    }
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
        AdaptiveNavigation(MainScreenTab.HOME, {}) {
            HomeTabContent(home, reading = reading)
        }
    }
}
