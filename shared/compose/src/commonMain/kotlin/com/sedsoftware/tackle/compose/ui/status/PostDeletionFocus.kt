package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.sedsoftware.tackle.domain.model.Status

// A row and its boosted copies can disappear together. Prefer the next row on a tie.
internal class PostDeletionFocus(initialDeletion: String?) {
    private var consumed = initialDeletion
    private var previous = emptyList<Status>()
    private var priorIds = emptyList<String>()
    private var target by mutableStateOf<Destination?>(null)

    private class Destination(val id: String?) {
        var requested = false
    }

    @Composable
    fun Track(rows: List<Status>, deletedId: String?, state: LazyListState? = null, headerCount: Int = 0) {
        SideEffect {
            // The model can precede Decompose's new child list.
            if (deletedId != null && deletedId != consumed && rows.none { it.id == deletedId }) {
                consumed = deletedId
                val ids = if (previous.any { it.id == deletedId }) previous.map { it.id } else priorIds
                val index = ids.indexOf(deletedId)
                if (index >= 0) {
                    val remaining = rows.mapTo(mutableSetOf()) { it.id }
                    val nearest = ids.indices.filter { ids[it] in remaining }
                        .minWithOrNull(compareBy<Int> { kotlin.math.abs(it - index) }.thenByDescending { it })
                    target = Destination(nearest?.let { ids[it] } ?: rows.firstOrNull()?.id)
                }
            }
            if (rows.isNotEmpty() && target?.let { !it.requested && it.id == null } == true) {
                // An empty intermediate page can be followed by more posts.
                target = Destination(rows.first().id)
            }
            // The child list can also arrive a frame before its model.
            if (previous.size > rows.size) priorIds = previous.map { it.id }
            previous = rows
        }
        val destination = target ?: return
        LaunchedEffect(destination, rows) {
            if (state == null || destination.requested) return@LaunchedEffect
            val index = rows.indexOfFirst { it.id == destination.id }
            if (index >= 0 && state.layoutInfo.visibleItemsInfo.none { it.key == destination.id }) {
                state.scrollToItem(index + headerCount)
            }
        }
    }

    @Composable
    fun modifier(id: String? = null, focusable: Boolean = false): Modifier {
        val destination = target ?: return Modifier
        if (destination.id != id) return Modifier
        val requester = remember { FocusRequester() }
        LaunchedEffect(destination) {
            if (!destination.requested) destination.requested = requester.requestFocus()
        }
        val modifier = Modifier.focusRequester(requester)
        return if (focusable) modifier.focusable() else modifier
    }
}
