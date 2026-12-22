package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.BeyondBoundsLayout
import androidx.compose.ui.layout.ModifierLocalBeyondBoundsLayout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.modifier.modifierLocalConsumer

// On cold restore, measure just enough preceding rows to establish a screen of travel.
// The lazy layout bounds extra work and does not move the visible anchor.
internal class HomeViewport {
    private var owner: BeyondBoundsLayout? = null
    private val heights = mutableMapOf<String, Int>()

    fun track(id: String): Modifier = Modifier
        .modifierLocalConsumer { ModifierLocalBeyondBoundsLayout.current?.let { owner = it } }
        .onSizeChanged { heights[id] = it.height }

    fun threshold(layout: LazyListLayoutInfo, idAt: (Int) -> String?): Int {
        val first = layout.visibleItemsInfo.firstOrNull() ?: return Int.MAX_VALUE
        val height = layout.viewportSize.height
        var distance = 0
        var index = first.index
        if (index == 0) return height
        owner?.layout(BeyondBoundsLayout.LayoutDirection.Before) {
            distance += heights[idAt(--index)] ?: 0
            if (distance >= height || index == 0) true else null
        }
        return height - distance
    }
}
