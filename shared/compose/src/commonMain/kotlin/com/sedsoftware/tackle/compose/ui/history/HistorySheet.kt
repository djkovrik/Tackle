package com.sedsoftware.tackle.compose.ui.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.root.HistoryComponent

@Suppress("CompositionLocalAllowlist")
internal val LocalHistoryFocus = staticCompositionLocalOf<HistoryFocus?> { null }

// Several cards can represent the same post. Only the clicked button may claim focus.
internal class HistoryFocus {
    var origin: FocusRequester? = null
    var wasOpen = false
}

internal val HistorySheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

// Limit content only. Material needs full window constraints to anchor the surface at the bottom.
internal fun Modifier.historySheetHeight(): Modifier = layout { measurable, constraints ->
    val limit = if (constraints.hasBoundedHeight) {
        (constraints.maxHeight * 0.9f).toInt().coerceAtLeast(constraints.minHeight)
    } else {
        constraints.maxHeight
    }
    val sheet = measurable.measure(constraints.copy(maxHeight = limit))
    layout(sheet.width, sheet.height) { sheet.placeRelative(0, 0) }
}

@Composable
internal fun HistorySheet(history: HistoryComponent?, focus: HistoryFocus) {
    LaunchedEffect(focus, history) {
        if (history != null) {
            focus.wasOpen = true
        } else if (focus.wasOpen) {
            focus.wasOpen = false
            // The modal focus owner must be gone before the underlying card can receive focus.
            withFrameNanos { }
            // If the trigger was disposed, keep the list’s deletion target or the screen root.
            focus.origin?.requestFocus()
            focus.origin = null
        }
    }
    if (history != null) key(history) {
        MulberryTheme {
            ModalBottomSheet(
                sheetMaxWidth = sheetMaxWidth(),
                modifier = Modifier.testTag("HistorySheet"),
                shape = HistorySheetShape,
                containerColor = MaterialTheme.colorScheme.surface,
                onDismissRequest = history::onDismiss,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                dragHandle = null,
            ) {
                Box(Modifier.historySheetHeight()) { HistoryContent(history) }
            }
        }
    }
}
