package com.sedsoftware.tackle.compose.ui.alternatetext

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent

internal val AlternateSheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
internal val AlternateScrim = Color(0x66100B18)

@Suppress("CompositionLocalAllowlist")
internal val LocalAlternateTextFocus = staticCompositionLocalOf<AlternateTextFocus?> { null }

// Identical posts and even identical attachments can coexist. Bind the actual control
// to the slot instance created by its click. Rejected actions must never claim a later sheet.
internal class AlternateTextFocus(
    private val slot: Value<ChildSlot<*, AlternateTextComponent>>,
    private val viewport: MediaViewport,
) {
    private var list: LazyListState? = null
    private var anchor: MediaAnchor? = null
    private var origin: FocusRequester? = null
    private var opened: AlternateTextComponent? = null

    fun invoke(button: FocusRequester, state: LazyListState?, action: () -> Unit) {
        val point = state?.captureAnchor()
        val before = slot.value.child?.instance
        action()
        val after = slot.value.child?.instance ?: return
        if (before !== after) {
            list = state
            anchor = point
            viewport.modal = true
            origin = button
            opened = after
        }
    }

    fun forget(button: FocusRequester) {
        if (origin === button) {
            list = null
            anchor = null
            viewport.modal = false
            origin = null
            opened = null
        }
    }

    suspend fun restoreAfter(sheet: AlternateTextComponent?) {
        if (sheet != null) {
            if (opened !== sheet) origin?.let(::forget)
            return
        }
        val button = origin ?: return
        withFrameNanos { }
        if (origin === button && slot.value.child == null) {
            val point = anchor
            val state = list
            forget(button)
            viewport.restore(button, state, point)
        }
    }
}

@Composable
internal fun Modifier.alternateTextAction(source: MutableInteractionSource, onClick: () -> Unit): Modifier {
    val focus = LocalAlternateTextFocus.current
    val state = LocalMediaList.current
    val button = remember { FocusRequester() }
    DisposableEffect(focus, button) { onDispose { focus?.forget(button) } }
    return focusRequester(button).focusProperties { canFocus = true }.clickable(source, null, role = Role.Button) {
        if (focus == null) onClick() else focus.invoke(button, state, onClick)
    }
}

// Limit the content, leaving the modal's full window available for its anchors and scrim.
internal fun Modifier.alternateSheetHeight(): Modifier = layout { measurable, constraints ->
    val limit = if (constraints.hasBoundedHeight) {
        (constraints.maxHeight * 0.9f).toInt().coerceAtLeast(constraints.minHeight)
    } else constraints.maxHeight
    val sheet = measurable.measure(constraints.copy(maxHeight = limit))
    layout(sheet.width, sheet.height) { sheet.placeRelative(0, 0) }
}

@Composable
internal fun AlternateTextSheet(sheet: AlternateTextComponent?, focus: AlternateTextFocus) {
    LaunchedEffect(focus, sheet) { focus.restoreAfter(sheet) }
    if (sheet == null) return
    key(sheet) {
        MulberryTheme {
            val model by sheet.model.subscribeAsState()
            ModalBottomSheet(
                sheetMaxWidth = sheetMaxWidth(),
                onDismissRequest = sheet::onDismiss,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                shape = AlternateSheetShape,
                containerColor = MaterialTheme.colorScheme.surface,
                scrimColor = AlternateScrim,
                dragHandle = null,
            ) {
                Box(Modifier.safeDrawingPadding()) { AlternateTextContent(model, sheet::onDismiss) }
            }
        }
    }
}

// Only suppress automatic reveal for the return frame of a previously visible control.
@OptIn(ExperimentalFoundationApi::class)
internal class MediaViewport(private val delegate: BringIntoViewSpec) : BringIntoViewSpec by delegate {
    var modal = false
    private var returns = 0

    suspend fun restore(origin: FocusRequester, list: LazyListState?, point: MediaAnchor?) {
        returns++
        try {
            origin.requestFocus()
            withFrameNanos { }
            withFrameNanos { }
            if (point != null && list != null) point.restore(list)
        } finally {
            returns--
        }
    }

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        if (modal || returns > 0) 0f else delegate.calculateScrollDistance(offset, size, containerSize)
}

@Suppress("CompositionLocalAllowlist")
internal val LocalMediaList = staticCompositionLocalOf<LazyListState?> { null }

internal class MediaAnchor(private val key: Any, private val offset: Int) {
    suspend fun restore(list: LazyListState) {
        // Do not transfer a saved offset to another post if the original disappeared.
        val index = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.index ?: return
        if (index != list.firstVisibleItemIndex || offset != list.firstVisibleItemScrollOffset) {
            list.scrollToItem(index, offset)
        }
    }
}

internal fun LazyListState.captureAnchor(): MediaAnchor? {
    val first = layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstVisibleItemIndex } ?: return null
    return MediaAnchor(first.key, firstVisibleItemScrollOffset)
}
