@file:OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.statuslist.StatusListComponent
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.home_back_to_reading
import tackle.shared.compose.generated.resources.home_to_top

private const val RETURN_MS = 7_000L
private const val UP_ROTATION = 90f

internal class ReadingPlace(val id: String, val offset: Int)

internal class HomeReturn(val list: LazyListState, initiallyPastScreen: Boolean = false) {
    var upward by mutableStateOf(false)
    var place by mutableStateOf<ReadingPlace?>(null)
    var pastScreen by mutableStateOf(initiallyPastScreen)
        private set

    val viewport = HomeViewport()
    var feedFocused by mutableStateOf(false)
    var jumping = false
        private set

    private data class Boundary(val key: Any, val index: Int, val size: IntSize)

    private var lastWidth = 0

    // Keep the next visible post's top stable when the clipped media above it shrinks.
    // The bottom bar can clip its end on the return trip, so only the top matters.
    fun retainPostOnResize(width: Int, idAt: (Int) -> String?) {
        val resized = lastWidth != 0 && lastWidth != width
        lastWidth = width
        if (!resized || jumping || list.isScrollInProgress) return

        val layout = list.layoutInfo
        val visible = layout.visibleItemsInfo
        if (visible.size < 2) return
        val first = visible.first()
        val next = visible[1]
        if (first.offset >= layout.viewportStartOffset || next.offset >= layout.viewportEndOffset) return
        if (idAt(first.index) == first.key && idAt(next.index) == next.key) {
            list.requestScrollToItem(next.index, -next.offset)
        }
    }

    suspend fun observeViewport(
        minimumHeightAt: (Int) -> Int = { 0 },
        idAt: (Int) -> String?,
    ) {
        var previous: Boundary? = null
        var threshold = 0
        snapshotFlow { position(list.layoutInfo) }.collect { observed ->
            var current = observed
            if (observed != null && observed.first != previous) {
                // Waiting avoids reentrant measurement during resize. Scrolling can
                // change the anchor in the meantime, so refresh the offset too.
                withFrameNanos { }
                val layout = list.layoutInfo
                current = position(layout)
                if (current != null) threshold = viewport.threshold(layout, minimumHeightAt, idAt)
            }
            previous = current?.first
            pastScreen = current != null && current.second >= threshold
        }
    }

    private fun position(layout: LazyListLayoutInfo): Pair<Boundary, Int>? {
        val first = layout.visibleItemsInfo.firstOrNull() ?: return null
        return if (upward) Boundary(first.key, first.index, layout.viewportSize) to -first.offset else null
    }

    // UserInput wheel animations outrank a Default scroll. Stop the old mutation before
    // capturing the anchor, and keep repeated commands out until remeasurement is complete.
    suspend fun jump(timeline: StatusListComponent, saved: ReadingPlace?, protect: () -> Unit) {
        if (jumping || (saved == null && !list.canScrollBackward)) return
        jumping = true
        try {
            list.stopScroll(MutatePriority.PreventUserInput)
            if (saved == null) {
                toTop(timeline, protect)
            } else if (place === saved) {
                val index = consume(timeline, saved)
                if (index < 0) return
                protect()
                upward = true
                list.scrollToItem(index, saved.offset)
            }
        } finally {
            jumping = false
        }
    }

    private suspend fun toTop(timeline: StatusListComponent, protect: () -> Unit) {
        if (!list.canScrollBackward) return
        val id = list.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String ?: return
        if (timeline.items.value.items.getOrNull(list.firstVisibleItemIndex)?.id == id) {
            protect()
            place = ReadingPlace(id, list.firstVisibleItemScrollOffset)
            upward = false
            list.scrollToItem(0)
        }
    }

    internal fun consume(timeline: StatusListComponent, saved: ReadingPlace): Int {
        if (place !== saved) return -1
        place = null
        return timeline.items.value.items.indexOfFirst { it.id == saved.id }
    }
}

@Composable
internal fun BoxScope.HomeReturnActions(
    state: HomeReturn,
    onTop: () -> Unit,
    onRestore: () -> Unit,
) {
    if (state.upward && state.pastScreen && !state.feedFocused) {
        ReturnButton(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
            onClick = onTop,
        )
    }
    val saved = state.place
    if (saved != null) {
        ReturnButton(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 16.dp, end = 84.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            onClick = onRestore,
            saved = saved,
            expire = { if (state.place === saved) state.place = null },
        )
    }
}

@Composable
private fun ReturnButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    saved: ReadingPlace? = null,
    expire: () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val undo = saved != null
    if (undo) {
        val onExpire by rememberUpdatedState(expire)
        val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
            RETURN_MS, containsIcons = false, containsText = true, containsControls = true,
        ) ?: RETURN_MS
        LaunchedEffect(saved, focused, hovered, timeout) {
            if (!focused && !hovered) {
                delay(timeout)
                onExpire()
            }
        }
    }
    val fill = when {
        undo && hovered -> colors.surfaceContainer
        undo -> colors.surface
        hovered -> Color.Black.copy(alpha = 0.05f).compositeOver(colors.tabIndicator)
        else -> colors.tabIndicator
    }
    val outline = when {
        focused -> Modifier.border(2.dp, colors.primary, shape)
        undo -> Modifier.border(1.dp, colors.outlineVariant, shape)
        else -> Modifier
    }
    Row(
        modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .padding(vertical = if (undo) 0.dp else 5.dp)
            .shadow(if (undo) 6.dp else 4.dp, shape)
            .background(fill, shape)
            .then(outline)
            .padding(horizontal = if (undo) 12.dp else 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!undo) AtlasGlyph(AtlasIcon.EDITOR_BACK, Modifier.size(18.dp).rotate(UP_ROTATION), colors.primary)
        Text(
            stringResource(if (undo) Res.string.home_back_to_reading else Res.string.home_to_top),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary,
        )
    }
}
