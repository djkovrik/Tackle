package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded

internal enum class MenuPresentation { Dropdown, Sheet }
internal expect val platformMenu: MenuPresentation

// Mobile bottom sheets span the window, including in landscape. Keep Desktop's adaptive cap.
internal fun sheetMaxWidth(
    presentation: MenuPresentation = platformMenu,
    desktopMax: Dp = BottomSheetDefaults.SheetMaxWidth,
): Dp = if (presentation == MenuPresentation.Sheet) Dp.Unspecified else desktopMax

internal class MenuCommand(
    val label: String,
    val icon: AtlasIcon,
    val destructive: Boolean = false,
    val checked: Boolean? = null,
    val accentIcon: Boolean = false,
    val onClick: () -> Unit,
)

// D05.4. The feature supplies localized commands in display order, including any confirmation step.
@Composable
internal fun MulberryMenu(
    label: String,
    groups: List<List<MenuCommand>>,
    modifier: Modifier = Modifier,
    presentation: MenuPresentation = platformMenu,
) {
    if (groups.none { it.isNotEmpty() }) return
    val trigger = remember { FocusRequester() }
    var expanded by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    val dismiss = {
        expanded = false
        restore = true
    }
    Box(modifier) {
        MenuTrigger(
            label, presentation, onClick = { expanded = true },
            modifier = Modifier.focusRequester(trigger), expanded = expanded,
        )
        if (expanded) {
            val choose: (MenuCommand) -> Unit = { command ->
                if (expanded) {
                    dismiss()
                    command.onClick()
                }
            }
            MenuPopup(label, groups, presentation, dismiss, choose)
        } else if (restore) {
            // Request focus only after removing the modal window, never on initial composition.
            LaunchedEffect(Unit) {
                trigger.requestFocus()
                restore = false
            }
        }
    }
}

@Composable
internal fun MenuPopup(
    label: String,
    groups: List<List<MenuCommand>>,
    presentation: MenuPresentation,
    dismiss: () -> Unit,
    choose: (MenuCommand) -> Unit,
    divideGroups: Boolean = false,
) {
    when (presentation) {
        MenuPresentation.Dropdown -> DropdownMenu(
            expanded = true,
            onDismissRequest = dismiss,
            modifier = Modifier.width(MenuWidth).heightIn(max = 341.dp),
            shape = TackleShapes.media,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            MenuRows(label, groups, presentation, dismiss, choose, divideGroups = divideGroups)
        }
        MenuPresentation.Sheet -> ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(presentation),
            onDismissRequest = dismiss,
            // Apply before Material calculates its anchors, using the modal window constraints.
            modifier = Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top).union(WindowInsets(top = 56.dp))
            ),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = TackleShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface,
            dragHandle = { MenuHandle() },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                MenuRows(label, groups, presentation, dismiss, choose, divideGroups = divideGroups)
            }
        }
    }
}

internal val MenuWidth = 224.dp

@Composable
internal fun MenuHandle(modifier: Modifier = Modifier) {
    Box(
        modifier.padding(vertical = 12.dp).size(32.dp, 4.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant, TackleShapes.control)
    )
}

@Composable
internal fun MenuTrigger(
    label: String,
    presentation: MenuPresentation,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    toolbar: Boolean = false,
    postAction: Boolean = false,
    badge: @Composable BoxScope.() -> Unit = {},
) {
    val interactions = rememberPostPress(postAction)
    val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
    Box(
        modifier.semantics {
            contentDescription = label
            stateDescription = state
        }.clickable(interactions, LocalIndication.current, role = Role.Button, onClick = onClick).tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        val icon = Modifier.size(if (toolbar) 24.dp else 20.dp).postPress(interactions)
        if (presentation == MenuPresentation.Dropdown) {
            AtlasGlyph(AtlasIcon.STATUS_MORE, if (toolbar) icon.rotate(degrees = 90f) else icon)
        } else {
            val tint = MaterialTheme.colorScheme.onSurface
            Canvas(icon) { drawSheetIcon(tint) }
        }
        badge()
    }
}

@Composable
internal fun MenuRows(
    label: String,
    groups: List<List<MenuCommand>>,
    presentation: MenuPresentation,
    dismiss: () -> Unit,
    choose: (MenuCommand) -> Unit,
    modifier: Modifier = Modifier,
    focusFirst: Boolean = true,
    toolbar: Boolean = false,
    divideGroups: Boolean = false,
    trailing: @Composable (MenuCommand) -> Unit = {},
) {
    val inset = if (toolbar) TackleSpacing.quoteInset else TackleSpacing.screenEdge
    val count = groups.sumOf { it.size }
    val focus = remember(count) { List(count) { FocusRequester() } }
    if (focusFirst) LaunchedEffect(count) { focus.firstOrNull()?.requestFocus() }
    Column(modifier.semantics(mergeDescendants = false) {
        paneTitle = label
        isTraversalGroup = true
    }) {
        var start = 0
        groups.filter { it.isNotEmpty() }.forEach { group ->
            val divider = divideGroups || toolbar || presentation == MenuPresentation.Sheet || group.size == 1
            if (start > 0 && divider) {
                HorizontalDivider(Modifier.padding(horizontal = inset, vertical = if (toolbar) 6.dp else TackleSpacing.step))
            }
            group.forEachIndexed { offset, command ->
                val index = start + offset
                var focused by remember { mutableStateOf(false) }
                val colors = MaterialTheme.colorScheme
                val color = if (command.destructive) colors.error else colors.onSurface
                Row(
                    modifier = Modifier.fillMaxWidth().clip(TackleShapes.control).focusRequester(focus[index])
                        .onFocusChanged { focused = it.isFocused }
                        .then(if (command.checked == null) Modifier else Modifier.semantics { selected = command.checked })
                        .onPreviewKeyEvent { event -> handleMenuKey(event, focus, index, dismiss) }
                        .clickable(role = Role.Button) { choose(command) }.tackleActionSize()
                        .then(if (focused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier)
                        .padding(horizontal = inset, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (toolbar || presentation == MenuPresentation.Sheet) {
                        val tint = if (command.accentIcon) MaterialTheme.colorScheme.primary else color
                        AtlasGlyph(command.icon, Modifier.size(if (toolbar) 24.dp else 20.dp), tint)
                    }
                    Text(
                        command.label, color = color, style = MaterialTheme.typography.bodyLarge,
                        modifier = if (toolbar || command.checked != null) Modifier.weight(1f) else Modifier,
                    )
                    if (command.checked == true) {
                        AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                    }
                    trailing(command)
                }
            }
            start += group.size
        }
    }
}

private fun handleMenuKey(event: KeyEvent, focus: List<FocusRequester>, index: Int, dismiss: () -> Unit): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    when (event.key) {
        Key.DirectionUp -> focus[(index + focus.size - 1) % focus.size].requestFocus()
        Key.DirectionDown -> focus[(index + 1) % focus.size].requestFocus()
        Key.MoveHome -> focus.first().requestFocus()
        Key.MoveEnd -> focus.last().requestFocus()
        Key.Escape, Key.Back -> dismiss()
        else -> return false
    }
    return true
}

// D05.5 B, 24-unit viewBox from sheet-icons.html.
@Suppress("MagicNumber") // Preserve the SVG path coordinates in the original viewBox.
private fun DrawScope.drawSheetIcon(tint: Color) {
    val unit = size.width / 24f
    fun stroke(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(tint, Offset(x1, y1) * unit, Offset(x2, y2) * unit, 1.5f * unit, StrokeCap.Round)
    }
    for (y in listOf(8.5f, 15.5f)) {
        stroke(3.5f, y - 0.1f, 3.5f, y + 0.1f)
        stroke(8f, y, 21f, y)
    }
}
