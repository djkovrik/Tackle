@file:OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.LocalMulberryScheme
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.statuslist.StatusListContent
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.home_position_error
import tackle.shared.compose.generated.resources.home_to_top

@Composable
internal fun HomeTabContent(
    component: HomeTabComponent,
    modifier: Modifier = Modifier,
    reselections: Long = 0L,
    reading: HomeReturn = rememberHomeReturn(),
) {
    val list = reading.list
    val density = LocalDensity.current
    // Outlive Undo and retain the guard alongside LazyListState across tab and menu navigation.
    val localPosition = rememberSaveable { mutableStateOf(false) }
    val scroll = remember(reading, density) {
        HomeScroll(list, density) { upward, input ->
            if (!reading.jumping) {
                reading.upward = upward
                if (input) localPosition.value = false
            }
        }
    }
    val scope = rememberCoroutineScope()
    fun jump(saved: ReadingPlace?) {
        scope.launch {
            reading.jump(component.homeTimeline, saved) {
                localPosition.value = true
                scroll.update(0f, nearTop = true)
            }
        }
    }
    val toTop = { jump(null) }
    val topLabel = stringResource(Res.string.home_to_top)
    val initialRequest = remember(component) { reselections }
    val posts by component.homeTimeline.items.subscribeAsState()
    LaunchedEffect(reading, posts.items, density) {
        reading.observeViewport { posts.items.getOrNull(it)?.id }
    }
    LaunchedEffect(reselections) {
        if (reselections != initialRequest) toTop()
    }
    val showCreate by remember(scroll) { derivedStateOf { scroll.visible || scroll.atTop } }
    BoxWithConstraints(modifier.consumeWindowInsets(WindowInsets.navigationBars)) {
        val height = maxHeight
        val width = maxWidth
        val widthPx = constraints.maxWidth
        SideEffect {
            reading.retainPostOnResize(widthPx) { posts.items.getOrNull(it)?.id }
        }
        TackleScreenLayout(
            headerColor = LocalMulberryScheme.current.surface,
            bodyColor = LocalMulberryScheme.current.surface,
            topBar = {
                MulberryTheme {
                    HomeToolbar(component, width, height) {
                        // A resizable window can put a floating button directly over any post menu.
                        if (homeCreateInToolbar) HomeCreateButton(showCreate, component::onNewPostClick, size = 48.dp)
                    }
                }
            },
            floatingActionButton = {
                if (!homeCreateInToolbar) MulberryTheme { HomeCreateButton(showCreate, component::onNewPostClick) }
            },
        ) {
            val timeline = component.homeTimeline
            val model by timeline.model.subscribeAsState()
            Column {
                if (model.positionFailed) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(Res.string.home_position_error),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = timeline::onRetryPosition) { Text(stringResource(Res.string.common_retry)) }
                    }
                }
                Box {
                    StatusListContent(
                        component = timeline,
                        onFindPeople = component::onFindPeopleClick,
                        modifier = Modifier.padding(top = 16.dp),
                        lazyListState = list,
                        localPosition = localPosition,
                        homeViewport = reading.viewport,
                        listModifier = Modifier.onFocusChanged { reading.feedFocused = it.hasFocus && !it.isFocused }
                            .focusGroup().nestedScroll(scroll).semantics {
                                if (list.canScrollBackward) {
                                    customActions = listOf(CustomAccessibilityAction(topLabel) {
                                        toTop()
                                        true
                                    })
                                }
                            },
                        contentPadding = PaddingValues(bottom = if (homeCreateInToolbar) 16.dp else CreateClearance),
                    )
                    MulberryTheme {
                        HomeReturnActions(reading, toTop) {
                            reading.place?.let { jump(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberHomeReturn(): HomeReturn {
    val list = rememberLazyListState()
    return remember(list) { HomeReturn(list) }
}

@Preview
@Composable
private fun HomeTabContentPreviewLight() {
    TackleScreenPreview {
        HomeTabContent(
            component = HomeTabComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1"),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2", reblogged = true),
                    StatusPreviewStubs.statusWithPollVotedExpired.copy(id = "3"),
                )
            )
        )
    }
}

@Preview
@Composable
private fun HomeTabContentPreviewDark() {
    TackleScreenPreview(darkTheme = true) {
        HomeTabContent(
            component = HomeTabComponentPreview(
                statuses = listOf(
                    StatusPreviewStubs.status.copy(id = "1", favourited = true),
                    StatusPreviewStubs.statusWithLongTexts.copy(id = "2"),
                    StatusPreviewStubs.statusWithPollNotVoted.copy(id = "3"),
                )
            )
        )
    }
}
