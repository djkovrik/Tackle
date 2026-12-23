package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.domain.model.MastodonList

// Save the viewport separately from the activated row. The two need not be the same.
internal class ListRows {
    private var anchor: String? = null
    private var offset = 0
    private var origin: String? = null
    private var index = 0

    val returning: Boolean get() = origin != null
    var fromMembers = false
        private set

    fun capture(state: LazyListState, id: String, members: Boolean = false) {
        fromMembers = members
        val visible = state.layoutInfo.visibleItemsInfo
        anchor = visible.firstOrNull()?.key as? String
        offset = state.firstVisibleItemScrollOffset
        origin = id
        index = visible.firstOrNull { it.key == id }?.index ?: state.firstVisibleItemIndex
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    fun Restore(
        state: LazyListState,
        lists: List<MastodonList>,
        headerCount: Int,
        fallback: FocusRequester,
        content: @Composable (@Composable (String) -> Modifier) -> Unit,
    ) {
        // Only restore on re-entry, never while the outgoing screen is still animating.
        var restoring by remember { mutableStateOf(origin != null) }
        val target = remember(lists) {
            if (!restoring) return@remember null
            lists.firstOrNull { it.id == origin } ?: lists.getOrNull(index - headerCount) ?: lists.lastOrNull()
        }
        var positioned by remember(lists) { mutableStateOf(false) }
        LaunchedEffect(lists) {
            if (!restoring) return@LaunchedEffect
            withFrameNanos { }
            val saved = lists.indexOfFirst { it.id == anchor }
            if (saved >= 0) state.scrollToItem(saved + headerCount, offset)
            if (target != null) {
                if (state.layoutInfo.visibleItemsInfo.none { it.key == target.id }) {
                    state.scrollToItem(lists.indexOf(target) + headerCount)
                }
                positioned = true
            } else {
                fallback.requestFocus()
                origin = null
                restoring = false
            }
        }
        CompositionLocalProvider(LocalBringIntoViewSpec provides if (restoring) PreserveRowOffset else LocalBringIntoViewSpec.current) {
            content { id ->
                val focus = remember { FocusRequester() }
                if (restoring && positioned && id == target?.id) {
                    LaunchedEffect(id) {
                        focus.requestFocus()
                        withFrameNanos { }
                        origin = null
                        restoring = false
                    }
                }
                Modifier.focusRequester(focus)
            }
        }
    }

    companion object {
        val saver = listSaver<ListRows, Any>(
            save = { rows ->
                rows.origin?.let { listOf(rows.anchor.orEmpty(), rows.offset, it, rows.index, rows.fromMembers) }.orEmpty()
            },
            restore = {
                ListRows().apply {
                    anchor = it[0] as? String
                    offset = it[1] as Int
                    origin = it[2] as? String
                    index = it[3] as Int
                    fromMembers = it.getOrNull(4) == true
                }
            },
        )
    }
}

@Composable
internal fun rememberListRows(): ListRows = rememberSaveable(saver = ListRows.saver) { ListRows() }
