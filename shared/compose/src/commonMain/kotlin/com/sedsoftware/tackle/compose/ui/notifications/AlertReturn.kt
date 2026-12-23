package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.domain.model.Alert

// A page can change while Main is off the Root stack's visible surface.
internal fun alertPosition(rows: List<Alert>) = listSaver<LazyListState, Any>(
    save = {
        val index = it.firstVisibleItemIndex
        val key = it.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
        listOf(key ?: rows.getOrNull(index)?.key.orEmpty(), index, it.firstVisibleItemScrollOffset)
    },
    restore = { saved ->
        val index = rows.indexOfFirst { it.key == saved[0] }
        LazyListState(if (index >= 0) index else saved[1] as Int, saved[2] as Int)
    },
)

internal class AlertReturn(private var target: List<String>?) {
    val returning = !target.isNullOrEmpty()
    var origin: List<String>? = null
    private val focus = FocusRequester()
    private var placed: LayoutCoordinates? = null

    fun control(key: String, tag: String): Modifier {
        val tagged = Modifier.testTag(tag)
        return if (target?.take(2) == listOf(key, tag)) {
            tagged.focusRequester(focus).onPlaced { if (target != null) placed = it }
        } else tagged
    }

    suspend fun restore(manager: FocusManager) {
        withFrameNanos { }
        if (placed?.isAttached == true && focus.requestFocus(FocusDirection.Enter)) {
            // BasicText owns its link nodes. Enter at the first link and follow their native order.
            repeat(target?.getOrNull(2)?.toIntOrNull() ?: 0) { manager.moveFocus(FocusDirection.Next) }
        }
        placed = null
        target = null
        withFrameNanos { }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlertReturnScope(
    afterFocus: suspend () -> Unit = {},
    content: @Composable (AlertReturn) -> Unit,
) {
    val navigation = rememberSaveable(
        saver = listSaver<AlertReturn, String>(
            save = { it.origin.orEmpty() },
            restore = { AlertReturn(it) },
        ),
    ) { AlertReturn(null) }
    val restorePosition by rememberUpdatedState(afterFocus)
    var restoring by remember { mutableStateOf(navigation.returning) }
    val policy = if (restoring) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides policy) { content(navigation) }
    val focus = LocalFocusManager.current
    LaunchedEffect(navigation) {
        if (restoring) {
            navigation.restore(focus)
            restorePosition()
            restoring = false
        }
    }
}
