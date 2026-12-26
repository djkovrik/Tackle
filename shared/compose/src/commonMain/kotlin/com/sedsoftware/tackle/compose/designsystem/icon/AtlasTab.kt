package com.sedsoftware.tackle.compose.designsystem.icon

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.reduceMotion as systemReduceMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.main_tab_explore
import tackle.shared.compose.generated.resources.main_tab_home
import tackle.shared.compose.generated.resources.main_tab_notifications
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.main_tab_publications

internal enum class AtlasTab(val icon: AtlasIcon, val label: StringResource) {
    HOME(AtlasIcon.TAB_HOME, Res.string.main_tab_home),
    EXPLORE(AtlasIcon.MATERIAL_SEARCH, Res.string.main_tab_explore),
    PUBLICATIONS(AtlasIcon.TAB_PUBLICATIONS, Res.string.main_tab_publications),
    NOTIFICATIONS(AtlasIcon.TAB_NOTIFICATIONS, Res.string.main_tab_notifications),
    PROFILE(AtlasIcon.TAB_PROFILE, Res.string.main_tab_profile),
}

private val indicatorWidth = 44.dp
private val indicatorHeight = 36.dp
private val indicatorEasing = CubicBezierEasing(0.2f, 0f, 0.1f, 1f)

internal class AtlasTabFocus {
    private val requesters = AtlasTab.entries.associateWith { FocusRequester() }
    var current: AtlasTab? = null
        private set

    fun target(tab: AtlasTab): Modifier = Modifier.focusRequester(requesters.getValue(tab)).onFocusChanged {
        if (it.isFocused) current = tab else if (current == tab) current = null
    }

    fun request(tab: AtlasTab) {
        requesters.getValue(tab).requestFocus()
    }
}

@Composable
internal fun AtlasTabs(
    selected: AtlasTab,
    onSelect: (AtlasTab) -> Unit,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = systemReduceMotion(),
    focus: AtlasTabFocus = remember { AtlasTabFocus() },
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier.fillMaxWidth().selectableGroup()) {
        val width = maxOf(maxWidth, TackleSpacing.minimumTarget * AtlasTab.entries.size)
        Box(Modifier.horizontalScroll(rememberScrollState()).width(width), contentAlignment = Alignment.CenterStart) {
            TabIndicator(selected, width / AtlasTab.entries.size, reduceMotion)
            Row(Modifier.fillMaxWidth()) {
                AtlasTab.entries.forEach { tab ->
                    val label = stringResource(tab.label)
                    val ripple = rememberActionRipple()
                    Box(
                        modifier = Modifier.weight(1f).semantics { contentDescription = label }
                            .then(focus.target(tab))
                            .onPreviewKeyEvent { event ->
                                val next = tab.destination(event, rtl) ?: return@onPreviewKeyEvent false
                                focus.request(next)
                                onSelect(next)
                                true
                            }
                            .selectable(
                                selected = selected == tab, interactionSource = ripple.source, indication = null,
                                role = Role.Tab, onClick = { onSelect(tab) },
                            )
                            .tackleActionSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val colors = MaterialTheme.colorScheme
                        AtlasGlyph(tab.icon, tint = if (selected == tab) colors.primary else colors.onSurface)
                        Box(Modifier.size(indicatorWidth, indicatorHeight).then(ripple.indication(TackleShapes.quote)))
                    }
                }
            }
        }
    }
}

private fun AtlasTab.destination(event: KeyEvent, rtl: Boolean): AtlasTab? {
    if (event.type != KeyEventType.KeyDown) return null
    val tabs = AtlasTab.entries
    val step = if (rtl) -1 else 1
    return when (event.key) {
        Key.DirectionLeft -> tabs[(ordinal - step + tabs.size) % tabs.size]
        Key.DirectionRight -> tabs[(ordinal + step + tabs.size) % tabs.size]
        Key.MoveHome -> tabs.first()
        Key.MoveEnd -> tabs.last()
        else -> null
    }
}

@Composable
private fun TabIndicator(selected: AtlasTab, cell: Dp, reduceMotion: Boolean) {
    val target = cell * selected.ordinal + (cell - indicatorWidth) / 2
    val left = if (reduceMotion) target else animateDpAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 190, easing = indicatorEasing),
    ).value
    Box(
        Modifier.offset(x = left).size(indicatorWidth, indicatorHeight).testTag("AtlasTabIndicator")
            .background(MaterialTheme.colorScheme.tabIndicator, TackleShapes.quote),
    )
}
