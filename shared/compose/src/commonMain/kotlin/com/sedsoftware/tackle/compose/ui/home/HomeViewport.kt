package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.BeyondBoundsLayout
import androidx.compose.ui.layout.ModifierLocalBeyondBoundsLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.modifier.modifierLocalConsumer
import androidx.compose.ui.platform.LocalDensity
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.domain.model.Status

@Composable
internal fun HomeViewportEffect(reading: HomeReturn, items: List<Status>) {
    val density = LocalDensity.current
    LaunchedEffect(reading, items, density, LocalReadingPreferences.current) {
        // StatusContentWrapper always lays out the author and action targets.
        // Filtered posts may collapse to a warning or disappear altogether.
        val minimum = with(density) {
            2 * TackleSpacing.minimumTarget.roundToPx() +
                2 * TackleSpacing.postVertical.roundToPx() + TackleSpacing.postBlock.roundToPx()
        }
        reading.observeViewport(
            minimumHeightAt = { index ->
                val post = items.getOrNull(index)
                if (post != null && post.filtered.isEmpty() && post.reblog == null) minimum else 0
            },
            idAt = { items.getOrNull(it)?.id },
        )
    }
}

// On cold restore, measure just enough preceding rows to establish a screen of travel.
// The lazy layout bounds extra work and does not move the visible anchor.
internal class HomeViewport {
    private var owner: BeyondBoundsLayout? = null
    private val heights = mutableMapOf<String, Int>()

    fun track(id: String): Modifier = Modifier
        .modifierLocalConsumer { ModifierLocalBeyondBoundsLayout.current?.let { owner = it } }
        .onSizeChanged { heights[id] = it.height }

    fun threshold(
        layout: LazyListLayoutInfo,
        minimumHeightAt: (Int) -> Int,
        idAt: (Int) -> String?,
    ): Int {
        val height = layout.viewportSize.height
        val firstIndex = layout.visibleItemsInfo.firstOrNull()?.index ?: 0
        // A full screen of fixed row chrome proves the threshold even if every
        // offscreen post has shrunk. Only measure when the answer is ambiguous.
        var remaining = height
        for (row in 0 until firstIndex) {
            remaining -= minimumHeightAt(row)
            if (remaining <= 0) return 0
        }

        var distance = 0
        var index = firstIndex
        if (index == 0) return height
        owner?.layout(BeyondBoundsLayout.LayoutDirection.Before) {
            distance += heights[idAt(--index)] ?: 0
            if (distance >= height || index == 0) true else null
        }
        return height - distance
    }
}
