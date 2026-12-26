@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.home.HomeReturn
import com.sedsoftware.tackle.compose.ui.home.HomeViewportEffect
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.UserPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HomeViewportTest {
    @Test
    fun coldRestoreMeasuresMixedRowsAtOneScreenAndAfterResize() = runComposeUiTest {
        val list = LazyListState(1, 20)
        val home = HomeReturn(list).apply { upward = true }
        var height by mutableIntStateOf(600)
        setContent {
            LaunchedEffect(home) { home.observeViewport { it.toString() } }
            LazyColumn(Modifier.height(height.dp), state = list) {
                items(4, key = { it.toString() }) {
                    Box(home.viewport.track(it.toString()).height(if (it == 0) 100.dp else 900.dp))
                }
            }
        }
        assertViewport(home, index = 1, offset = 20, pastScreen = false)
        for (offset in 499..501) {
            runOnIdle { list.requestScrollToItem(1, offset) }
            assertViewport(home, index = 1, offset = offset, pastScreen = offset >= 500)
        }
        runOnIdle { height = 602 }
        assertViewport(home, index = 1, offset = 501, pastScreen = false)
        runOnIdle { height = 601 }
        assertViewport(home, index = 1, offset = 501, pastScreen = true)
    }

    @Test
    fun fullScreenOfMinimumHeightsSkipsOffscreenLayoutUntilReturningToTheBoundary() = runComposeUiTest {
        val home = HomeReturn(LazyListState(5, 0)).apply { upward = true }
        val posts = List(16) { StatusPreviewStubs.status.copy(id = it.toString()) }
        val composed = mutableSetOf<Int>()
        setContent {
            HomeViewportEffect(home, posts)
            LazyColumn(Modifier.height(600.dp), state = home.list) {
                items(posts.size, key = { posts[it].id }) { index ->
                    composed += index
                    Box(home.viewport.track(posts[index].id).height(120.dp))
                }
            }
        }
        assertViewport(home, index = 5, offset = 0, pastScreen = true)
        assertTrue(composed.none { it < 5 }, "Unexpected offscreen composition: $composed")
        runOnIdle { home.list.requestScrollToItem(4, 119) }
        assertViewport(home, index = 4, offset = 119, pastScreen = false)
    }

    @Test
    fun collapsedBoostDoesNotCountAsAFullPostAtTheThreshold() = runComposeUiTest {
        val home = HomeReturn(LazyListState(5, 118)).apply { upward = true }
        val posts = List(16) { index ->
            StatusPreviewStubs.status.copy(id = index.toString(), reblog = StatusPreviewStubs.status.takeIf { index == 4 })
        }
        setContent {
            HomeViewportEffect(home, posts)
            LazyColumn(Modifier.height(600.dp), state = home.list) {
                items(posts.size, key = { posts[it].id }) { index ->
                    Box(home.viewport.track(posts[index].id).height(if (index == 4) 1.dp else 120.dp))
                }
            }
        }
        assertViewport(home, index = 5, offset = 118, pastScreen = false)
        runOnIdle { home.list.requestScrollToItem(5, 119) }
        assertViewport(home, index = 5, offset = 119, pastScreen = true)
    }

    @Test
    fun offscreenPostEditsAndReplacementsUpdateTheThresholdWithoutMovingTheAnchor() = runComposeUiTest {
        val home = HomeReturn(LazyListState(2, 300)).apply { upward = true }
        var posts by mutableStateOf(listOf("a" to 120, "b" to 180, "anchor" to 900, "last" to 900))
        setContent {
            LaunchedEffect(home, posts) {
                home.observeViewport(minimumHeightAt = { 100 }) { posts.getOrNull(it)?.first }
            }
            LazyColumn(Modifier.height(600.dp), state = home.list) {
                items(posts.size, key = { posts[it].first }) { index ->
                    val (id, height) = posts[index]
                    Box(home.viewport.track(id).height(height.dp))
                }
            }
        }
        assertViewport(home, index = 2, offset = 300, pastScreen = true)
        runOnIdle { posts = posts.toMutableList().apply { this[1] = "b" to 179 } }
        assertViewport(home, index = 2, offset = 300, pastScreen = false)
        runOnIdle { posts = posts.toMutableList().apply { this[1] = "replacement" to 180 } }
        assertViewport(home, index = 2, offset = 300, pastScreen = true)
    }

    @Test
    fun changedReadingPreferencesRecomputeOffscreenHeightForTheSamePosts() = runComposeUiTest {
        val home = HomeReturn(LazyListState(1, 400)).apply { upward = true }
        val posts = List(4) { StatusPreviewStubs.status.copy(id = it.toString()) }
        var expand by mutableStateOf(false)
        setContent {
            CompositionLocalProvider(LocalReadingPreferences provides UserPreferences(expandSpoilers = expand)) {
                HomeViewportEffect(home, posts)
                LazyColumn(Modifier.height(600.dp), state = home.list) {
                    items(posts.size, key = { posts[it].id }) { index ->
                        val short = index == 0 && !LocalReadingPreferences.current.expandSpoilers
                        Box(home.viewport.track(posts[index].id).height(if (short) 199.dp else 900.dp))
                    }
                }
            }
        }
        assertViewport(home, index = 1, offset = 400, pastScreen = false)
        runOnIdle { expand = true }
        assertViewport(home, index = 1, offset = 400, pastScreen = true)
        runOnIdle { expand = false }
        assertViewport(home, index = 1, offset = 400, pastScreen = false)
    }

    @Test
    fun coldRestoreAndWidthChangesMeasureOffscreenMediaAtTheCurrentWidth() = runComposeUiTest {
        val home = HomeReturn(LazyListState(1, 400)).apply { upward = true }
        var width by mutableIntStateOf(398)
        setContent {
            LaunchedEffect(home) { home.observeViewport { it.toString() } }
            LazyColumn(Modifier.width(width.dp).height(600.dp), state = home.list) {
                items(4, key = { it.toString() }) { index ->
                    val row = home.viewport.track(index.toString())
                    Box(if (index == 0) row.aspectRatio(2f) else row.height(900.dp))
                }
            }
        }
        assertViewport(home, index = 1, offset = 400, pastScreen = false)
        runOnIdle { width = 400 }
        assertViewport(home, index = 1, offset = 400, pastScreen = true)
        runOnIdle { width = 398 }
        assertViewport(home, index = 1, offset = 400, pastScreen = false)
    }

    private fun ComposeUiTest.assertViewport(home: HomeReturn, index: Int, offset: Int, pastScreen: Boolean) {
        waitForIdle()
        assertEquals(index, home.list.firstVisibleItemIndex)
        assertEquals(offset, home.list.firstVisibleItemScrollOffset)
        assertEquals(pastScreen, home.pastScreen, "index $index, offset $offset")
    }
}
