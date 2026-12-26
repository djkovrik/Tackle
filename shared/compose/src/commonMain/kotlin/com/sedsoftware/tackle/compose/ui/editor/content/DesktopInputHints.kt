package com.sedsoftware.tackle.compose.ui.editor.content

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import kotlin.math.roundToInt

@Composable
internal fun rememberInputHints(
    value: TextFieldValue,
    suggestions: List<EditorInputHintItem>,
    onSelect: (EditorInputHintItem) -> Unit,
    onDismiss: () -> Unit,
    domain: String = "",
): InputHints {
    val desktop = LocalPostMenuPresentation.current == MenuPresentation.Dropdown
    val items = if (desktop && value.acceptsHintKeys()) suggestions else emptyList()
    // Selection-only moves do not produce another text layout. Keep the anchor across requests.
    val anchor = remember { HintAnchor() }
    val active = remember(value, items) { mutableIntStateOf(0) }
    return InputHints(value, items, domain, anchor, active, onSelect, onDismiss)
}

internal fun TextFieldValue.acceptsHintKeys(): Boolean = selection.collapsed && composition == null

internal class HintAnchor {
    var layout by mutableStateOf<TextLayoutResult?>(null)
    var viewport by mutableStateOf(Rect.Zero)
}

internal class InputHints(
    private val value: TextFieldValue,
    val items: List<EditorInputHintItem>,
    val domain: String,
    private val anchor: HintAnchor,
    activeIndex: MutableIntState,
    val onSelect: (EditorInputHintItem) -> Unit,
    val onDismiss: () -> Unit,
) {
    var active by activeIndex
        private set

    fun onTextLayout(result: TextLayoutResult) {
        anchor.layout = result
    }

    fun onPositioned(coordinates: LayoutCoordinates) {
        anchor.viewport = coordinates.boundsInWindow().translate(-coordinates.positionInWindow())
    }

    fun caret(): Rect? {
        val layout = anchor.layout ?: return null
        if (items.isEmpty() || layout.layoutInput.text.text != value.text || anchor.viewport.isEmpty) return null
        val cursor = layout.getCursorRect(value.selection.end)
        return cursor.takeIf { it.bottom > anchor.viewport.top && it.top < anchor.viewport.bottom }
    }

    fun onKeyEvent(event: KeyEvent): Boolean {
        val modified = event.isAltPressed || event.isCtrlPressed || event.isMetaPressed || event.isShiftPressed
        if (modified || event.type != KeyEventType.KeyDown || caret() == null) return false
        when (event.key) {
            Key.DirectionDown -> active = (active + 1) % items.size
            Key.DirectionUp -> active = (active + items.lastIndex) % items.size
            Key.Enter, Key.NumPadEnter -> onSelect(items[active])
            Key.Escape -> onDismiss()
            else -> return false
        }
        return true
    }
}

@Composable
internal fun DesktopInputHints(hints: InputHints) {
    val caret = hints.caret() ?: return
    val gap = with(LocalDensity.current) { 2.dp.roundToPx() }
    Popup(
        popupPositionProvider = CaretPosition(caret, gap),
        properties = PopupProperties(focusable = false),
        onDismissRequest = hints.onDismiss,
    ) {
        DesktopHintMenu(
            hints.items, hints.active, hints.domain, hints.onSelect,
            Modifier.width(320.dp).heightIn(max = 146.dp),
        )
    }
}

internal data class CaretPosition(val caret: Rect, val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val left = anchorBounds.left + caret.left.roundToInt()
        val x = if (layoutDirection == LayoutDirection.Ltr) left else left - popupContentSize.width
        val below = anchorBounds.top + caret.bottom.roundToInt() + gap
        val above = anchorBounds.top + caret.top.roundToInt() - gap
        val room = windowSize.height - below
        val y = if (room >= popupContentSize.height || room >= above) below else above - popupContentSize.height
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}
