package com.sedsoftware.tackle.compose.custom.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasTabFocus
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.main.model.MainScreenTab

internal val iconRailWidth = 72.dp
internal val labelledRailWidth = 208.dp
private val gutter = TackleSpacing.step * 2
private val labelSpacing = 10.dp
private val glyphSize = 24.dp

@Composable
internal fun railLabelsFit(labels: List<String>, style: TextStyle): Boolean {
    val measurer = rememberTextMeasurer()
    // Round each padding and gap just as Row does at fractional display densities.
    val available = with(LocalDensity.current) {
        labelledRailWidth.roundToPx() - 2 * gutter.roundToPx() - 3 * labelSpacing.roundToPx() - glyphSize.roundToPx()
    }
    return labels.all {
        val result = measurer.measure(it, style, softWrap = false, maxLines = 1)
        !result.hasVisualOverflow && result.size.width <= available
    }
}

@Composable
internal fun MainRail(
    activeTab: MainScreenTab,
    onTabClick: (MainScreenTab) -> Unit,
    labels: List<String>,
    style: TextStyle,
    expanded: Boolean,
    focus: AtlasTabFocus,
) {
    val tabs = MainScreenTab.entries
    Column(
        Modifier.width(if (expanded) labelledRailWidth else iconRailWidth).fillMaxHeight().testTag("MainRail")
            .statusBarsPadding().verticalScroll(rememberScrollState()).selectableGroup()
            .padding(horizontal = gutter, vertical = TackleSpacing.step),
        verticalArrangement = Arrangement.spacedBy(gutter),
    ) {
        tabs.forEachIndexed { index, tab ->
            val modifier = focus.target(tab.atlas).onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val next = when (event.key) {
                    Key.DirectionUp -> (index + tabs.lastIndex) % tabs.size
                    Key.DirectionDown -> (index + 1) % tabs.size
                    Key.MoveHome -> 0
                    Key.MoveEnd -> tabs.lastIndex
                    else -> return@onPreviewKeyEvent false
                }
                focus.request(tabs[next].atlas)
                onTabClick(tabs[next])
                true
            }
            RailItem(tab, labels[index], activeTab == tab, style, expanded, { onTabClick(tab) }, modifier)
        }
    }
}

@Composable
private fun RailItem(
    tab: MainScreenTab,
    label: String,
    selected: Boolean,
    style: TextStyle,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSurfaceVariant
    val indicator = if (selected) Modifier.background(colors.tabIndicator, TackleShapes.quote) else Modifier
    Box(
        modifier.fillMaxWidth().semantics { contentDescription = label }
            .selectable(selected, interactionSource = interactions, indication = ripple(), role = Role.Tab, onClick = onClick)
            .tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (expanded) {
            Row(
                indicator.fillMaxWidth().tackleActionSize().padding(horizontal = labelSpacing),
                horizontalArrangement = Arrangement.spacedBy(labelSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AtlasGlyph(tab.atlas.icon, Modifier.size(glyphSize), tint)
                Text(label, Modifier.clearAndSetSemantics {}, color = tint, style = style, maxLines = 1, softWrap = false)
            }
        } else {
            Box(indicator.size(44.dp, 36.dp), contentAlignment = Alignment.Center) {
                AtlasGlyph(tab.atlas.icon, tint = tint)
            }
            val focused by interactions.collectIsFocusedAsState()
            val hovered by interactions.collectIsHoveredAsState()
            if (focused || hovered) {
                val offset = with(LocalDensity.current) { iconRailWidth.roundToPx() }
                Popup(alignment = Alignment.CenterStart, offset = IntOffset(offset, 0)) {
                    Text(
                        label,
                        Modifier.clearAndSetSemantics {}.background(colors.inverseSurface, TackleShapes.control).padding(gutter),
                        color = colors.inverseOnSurface,
                        style = style,
                    )
                }
            }
        }
    }
}
