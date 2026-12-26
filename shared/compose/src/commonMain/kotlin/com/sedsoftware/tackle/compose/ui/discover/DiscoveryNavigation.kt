package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.discovery_directory
import tackle.shared.compose.generated.resources.discovery_links
import tackle.shared.compose.generated.resources.discovery_suggestions
import tackle.shared.compose.generated.resources.explore_people
import tackle.shared.compose.generated.resources.explore_posts
import tackle.shared.compose.generated.resources.explore_tags

@Composable
internal fun DiscoveryNavigation(component: DiscoveryComponent, model: Model) {
    val sections = listOf(Section.Tags, Section.Posts, Section.Links, model.people)
    val labels = listOf(Res.string.explore_tags, Res.string.explore_posts, Res.string.discovery_links, Res.string.explore_people)
    val index = sections.indexOf(model.section)
    if (index < 0) return
    val colors = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Column {
        ExploreTabs(labels, index) { component.onSection(sections[it]) }
        if (model.section == model.people) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val choices = listOf(Section.Suggestions, model.directory)
                val titles = listOf(Res.string.discovery_suggestions, Res.string.discovery_directory)
                val focus = remember { List(choices.size) { FocusRequester() } }
                Row(Modifier.weight(1f).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
                    choices.forEachIndexed { i, section ->
                        val selected = section == model.section
                        val tint = if (selected) Modifier.background(colors.secondaryContainer, TackleShapes.control) else Modifier
                        Box(
                            Modifier.weight(1f).then(tint).clip(TackleShapes.control).tab(i, focus, selected) {
                                component.onSection(choices[it])
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(titles[i]), Modifier.padding(4.dp), textAlign = TextAlign.Center,
                                color = if (selected) colors.primary else colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                if (model.section is Section.Directory) DirectoryFilters(component, model)
            }
        }
    }
}

@Composable
internal fun ExploreTabs(
    labels: List<StringResource>,
    index: Int,
    focus: List<FocusRequester> = remember(labels.size) { List(labels.size) { FocusRequester() } },
    select: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minimum = maxWidth / labels.size
        val widths = remember { mutableStateMapOf<Int, Int>() }
        val scroll = rememberScrollState(if (index == labels.lastIndex) Int.MAX_VALUE else 0)
        val start = (0 until index).sumOf { widths[it] ?: 0 }
        val end = start + (widths[index] ?: 0)
        val viewport = scroll.viewportSize
        LaunchedEffect(index, start, end, viewport) {
            if (viewport > 0 && end > start) {
                scroll.scrollTo(scroll.value.coerceIn((end - viewport).coerceIn(0, start), start))
            }
        }
        HorizontalDivider(Modifier.align(Alignment.BottomCenter))
        Row(Modifier.horizontalScroll(scroll).selectableGroup()) {
            labels.indices.forEach { i ->
                val selected = i == index
                Box(
                    Modifier.widthIn(min = minimum).onSizeChanged { widths[i] = it.width }
                        .tab(i, focus, selected) { select(it) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(labels[i]), Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                    )
                    if (selected) Box(Modifier.matchParentSize()) {
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(colors.primary))
                    }
                }
            }
        }
    }
}

@Composable
private fun Modifier.tab(index: Int, focus: List<FocusRequester>, selected: Boolean, select: (Int) -> Unit): Modifier {
    val step = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    return focusRequester(focus[index]).onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val next = when (event.key) {
            Key.DirectionLeft -> (index - step + focus.size) % focus.size
            Key.DirectionRight -> (index + step + focus.size) % focus.size
            Key.MoveHome -> 0
            Key.MoveEnd -> focus.lastIndex
            else -> return@onPreviewKeyEvent false
        }
        focus[next].requestFocus()
        select(next)
        true
    }.selectable(selected, role = Role.Tab) { select(index) }.tackleActionSize()
}

@Composable
internal fun ExploreLoading(label: String) {
    MulberryLoading(label, StatePlacement.Embedded, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
}
