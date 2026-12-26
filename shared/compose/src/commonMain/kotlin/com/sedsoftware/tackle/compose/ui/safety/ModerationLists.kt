package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.moderation_blocked
import tackle.shared.compose.generated.resources.moderation_domains
import tackle.shared.compose.generated.resources.moderation_loading
import tackle.shared.compose.generated.resources.moderation_muted
import tackle.shared.compose.generated.resources.moderation_none_blocked
import tackle.shared.compose.generated.resources.moderation_none_domains
import tackle.shared.compose.generated.resources.moderation_none_muted
import tackle.shared.compose.generated.resources.moderation_tab_blocked
import tackle.shared.compose.generated.resources.moderation_tab_domains
import tackle.shared.compose.generated.resources.moderation_tab_muted
import tackle.shared.compose.generated.resources.moderation_undo_label
import tackle.shared.compose.generated.resources.reactions_load_more

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ModerationLists(events: ModerationEvents) {
    val model = events.model
    SectionPicker(events)
    HorizontalDivider()
    key(model.section) {
        val list = rememberLazyListState()
        var origin by remember { mutableStateOf<Int?>(null) }
        var anchor by remember { mutableStateOf<Pair<String, Int>?>(null) }
        var restored by remember { mutableStateOf<String?>(null) }
        val pending = model.uncertain
        val restore = origin?.takeIf { events.enabled }?.coerceAtMost(model.entries.lastIndex)
        val spec = if (origin != null || restored != null) PreserveRowOffset else LocalBringIntoViewSpec.current
        CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
            LazyColumn(Modifier.fillMaxSize().testTag("moderation-list"), state = list) {
                itemsIndexed(model.entries, key = { _, entry -> entry.id }) { index, entry ->
                    val focus = remember { FocusRequester() }
                    if (restore == index) LaunchedEffect(entry.id) {
                        // Wait until the dialog window is gone. Keep even a partially clipped first row in place.
                        withFrameNanos { }
                        restored = entry.id
                        focus.requestFocus()
                        withFrameNanos { }
                        anchor?.let { (id, offset) ->
                            val first = model.entries.indexOfFirst { it.id == id }
                            if (first >= 0) list.scrollToItem(first, offset)
                        }
                        anchor = null
                        withFrameNanos { }
                        origin = null
                    }
                    val trigger = Modifier.focusRequester(focus).onFocusChanged {
                        if (!it.isFocused && restored == entry.id) restored = null
                    }
                    RestrictionRow(model.section, entry, events.enabled, { trigger }) {
                        events.perform {
                            anchor = model.entries.getOrNull(list.firstVisibleItemIndex)?.id?.let {
                                it to list.firstVisibleItemScrollOffset
                            }
                            origin = index
                            onUndo(entry)
                        }
                    }
                    if (pending?.entry?.id == entry.id) ModerationRetry(events)
                    HorizontalDivider(Modifier.padding(horizontal = TackleSpacing.screenEdge))
                }
                item {
                    val fallback = remember { FocusRequester() }
                    if (restore == -1) LaunchedEffect(Unit) {
                        withFrameNanos { }
                        fallback.requestFocus()
                        origin = null
                    }
                    when {
                        model.busy -> MulberryLoading(stringResource(Res.string.moderation_loading), StatePlacement.Embedded)
                        pending != null -> Unit
                        model.feedback == Feedback.LOAD_FAILED -> ModerationRetry(events)
                        model.hasMore -> ModerationButton(
                            stringResource(Res.string.reactions_load_more),
                            Modifier.focusRequester(fallback).padding(horizontal = TackleSpacing.screenEdge).testTag("moderation-more"),
                            enabled = events.enabled,
                        ) { events.perform { onLoadMore() } }
                        model.entries.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(model.section.emptyLabel()),
                                Modifier.focusRequester(fallback).focusable().semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestrictionRow(section: Section, entry: Entry, enabled: Boolean, trigger: () -> Modifier, undo: () -> Unit) {
    val action = when (section) {
        Section.MUTED -> Action.UNMUTE
        Section.BLOCKED -> Action.UNBLOCK
        Section.DOMAINS -> Action.UNBLOCK_DOMAIN
    }
    val label = stringResource(action.label())
    val description = stringResource(Res.string.moderation_undo_label, label, entry.label)
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            entry.label, Modifier.align(Alignment.CenterVertically).padding(end = 8.dp, top = 8.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleSmall,
        )
        ModerationButton(
            label, trigger().align(Alignment.CenterVertically).testTag("moderation-undo-${entry.id}")
                .semantics { contentDescription = description },
            enabled, click = undo,
        )
    }
}

@Composable
private fun SectionPicker(events: ModerationEvents) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val style = MaterialTheme.typography.labelLarge
    val measurer = rememberTextMeasurer()
    val labels = Section.entries.map { stringResource(it.tabLabel()) }
    val density = LocalDensity.current
    val inset = with(density) { 6.dp.roundToPx() }
    val widths = labels.map { measurer.measure(it, style, softWrap = false).size.width + 2 * inset }
    if (widths.sum() > constraints.maxWidth) {
        SectionMenu(events)
    } else {
        val color = MaterialTheme.colorScheme.primary
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Section.entries.forEachIndexed { index, section ->
                val selected = events.model.section == section
                val fullLabel = stringResource(section.fullLabel())
                Box(
                    Modifier.weight(widths[index].toFloat()).testTag("moderation-$section")
                        .semantics { contentDescription = fullLabel }
                        .selectable(selected, events.enabled, Role.Tab) { events.perform { onSection(section) } }
                        .tackleActionSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        labels[index], style = style,
                        color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (selected) HorizontalDivider(Modifier.align(Alignment.BottomCenter), thickness = 3.dp, color = color)
                }
            }
        }
    }
}

@Composable
private fun SectionMenu(events: ModerationEvents) = androidx.compose.foundation.layout.Box {
    val section = events.model.section
    val trigger = remember { FocusRequester() }
    var expanded by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
    Row(
        Modifier.fillMaxWidth().testTag("moderation-menu").focusRequester(trigger).semantics { stateDescription = state }
            .clickable(enabled = events.enabled, role = Role.Button) { events.perform { expanded = true } }
            .tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(section.fullLabel()), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
        AtlasGlyph(if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE)
    }
    if (expanded) {
        val close = {
            expanded = false
            restore = true
        }
        DisposableEffect(Unit) { onDispose { expanded = false } }
        DropdownMenu(true, close, modifier = Modifier.widthIn(max = 320.dp)) {
            Section.entries.forEach { item ->
                val selected = item == section
                Row(
                    Modifier.fillMaxWidth().testTag("moderation-$item")
                        .selectable(selected, events.enabled, Role.RadioButton) {
                            if (expanded) events.perform {
                                close()
                                onSection(item)
                            }
                        }.tackleActionSize().padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(item.fullLabel()), Modifier.weight(1f))
                    if (selected) AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    } else if (restore && events.enabled) LaunchedEffect(Unit) {
        trigger.requestFocus()
        restore = false
    }
}

private fun Section.tabLabel() = when (this) {
    Section.MUTED -> Res.string.moderation_tab_muted
    Section.BLOCKED -> Res.string.moderation_tab_blocked
    Section.DOMAINS -> Res.string.moderation_tab_domains
}

private fun Section.fullLabel() = when (this) {
    Section.MUTED -> Res.string.moderation_muted
    Section.BLOCKED -> Res.string.moderation_blocked
    Section.DOMAINS -> Res.string.moderation_domains
}

private fun Section.emptyLabel() = when (this) {
    Section.MUTED -> Res.string.moderation_none_muted
    Section.BLOCKED -> Res.string.moderation_none_blocked
    Section.DOMAINS -> Res.string.moderation_none_domains
}
