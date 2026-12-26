package com.sedsoftware.tackle.compose.ui.publications

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.publications.model.PublicationsScreenTab
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.main_tab_publications
import tackle.shared.compose.generated.resources.publications_tab_all
import tackle.shared.compose.generated.resources.publications_tab_local
import tackle.shared.compose.generated.resources.publications_tab_remote

@Composable
internal fun PublicationsTabs(selected: PublicationsScreenTab, component: PublicationsTabComponent) {
    val title = stringResource(Res.string.main_tab_publications)
    val tabs = PublicationsScreenTab.entries
    val focus = remember { tabs.associateWith { FocusRequester() } }
    // Start at the trailing edge for an initially selected Remote, before the first layout effect.
    val scroll = rememberScrollState(initial = if (selected == PublicationsScreenTab.REMOTE) Int.MAX_VALUE else 0)
    val widths = remember { mutableStateMapOf<PublicationsScreenTab, Int>() }
    val viewport = scroll.viewportSize
    // Use the measured hit areas, including translated labels and font scaling.
    val start = tabs.take(selected.index).sumOf { widths[it] ?: 0 }
    val end = start + (widths[selected] ?: 0)
    LaunchedEffect(selected, start, end, viewport) {
        if (viewport > 0 && end > start) {
            val first = (end - viewport).coerceIn(0, start)
            scroll.scrollTo(scroll.value.coerceIn(first, start))
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding().semantics {
        heading()
        text = AnnotatedString(title)
    }) {
        val minimum = maxWidth / tabs.size
        HorizontalDivider(Modifier.align(Alignment.BottomCenter))
        Row(Modifier.horizontalScroll(scroll).selectableGroup()) {
            tabs.forEach { tab ->
                PublicationTab(
                    tab, selected == tab, component,
                    Modifier.widthIn(min = minimum).onSizeChanged { widths[tab] = it.width }
                        .focusRequester(focus.getValue(tab)),
                ) { next ->
                    focus.getValue(next).requestFocus()
                    component.select(next)
                }
            }
        }
    }
}

@Composable
private fun PublicationTab(
    tab: PublicationsScreenTab,
    selected: Boolean,
    component: PublicationsTabComponent,
    modifier: Modifier = Modifier,
    move: (PublicationsScreenTab) -> Unit,
) {
    val step = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val tabs = PublicationsScreenTab.entries
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val next = when (event.key) {
                Key.DirectionRight -> tabs[(tab.index + step + tabs.size) % tabs.size]
                Key.DirectionLeft -> tabs[(tab.index - step + tabs.size) % tabs.size]
                Key.MoveHome -> tabs.first()
                Key.MoveEnd -> tabs.last()
                else -> return@onPreviewKeyEvent false
            }
            move(next)
            true
        }.selectable(selected = selected, role = Role.Tab, onClick = { component.select(tab) })
            .tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(
                when (tab) {
                    PublicationsScreenTab.ALL -> Res.string.publications_tab_all
                    PublicationsScreenTab.LOCAL -> Res.string.publications_tab_local
                    PublicationsScreenTab.REMOTE -> Res.string.publications_tab_remote
                }
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
        )
        if (selected) {
            Box(Modifier.matchParentSize().padding(horizontal = 12.dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(colors.primary, RoundedCornerShape(3.dp)))
            }
        }
    }
}

private fun PublicationsTabComponent.select(tab: PublicationsScreenTab) = when (tab) {
    PublicationsScreenTab.ALL -> onAllTabClick()
    PublicationsScreenTab.LOCAL -> onLocalTabClick()
    PublicationsScreenTab.REMOTE -> onRemoteTabClick()
}
