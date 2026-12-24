package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section.Directory
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.discovery_active
import tackle.shared.compose.generated.resources.discovery_local
import tackle.shared.compose.generated.resources.discovery_recent
import tackle.shared.compose.generated.resources.explore_all
import tackle.shared.compose.generated.resources.explore_apply
import tackle.shared.compose.generated.resources.explore_filters
import tackle.shared.compose.generated.resources.explore_order
import tackle.shared.compose.generated.resources.explore_reset
import tackle.shared.compose.generated.resources.explore_servers
import tackle.shared.compose.generated.resources.explore_summary

@Composable
internal fun DirectoryFilters(component: DiscoveryComponent, model: Model) {
    val editor by component.editor.collectAsState()
    val trigger = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    val summary = stringResource(
        Res.string.explore_summary,
        stringResource(if (model.directory.local) Res.string.discovery_local else Res.string.explore_all),
        stringResource(if (model.directory.active) Res.string.discovery_active else Res.string.discovery_recent),
        model.filterCount,
    )
    IconButton(
        onClick = component::onOpenFilters,
        modifier = Modifier.testTag("directory.filters").focusRequester(trigger).semantics { contentDescription = summary },
    ) {
        FilterIcon(model.filterCount)
    }
    val session = editor
    if (session != null) key(session) {
        val draft by session.draft.subscribeAsState()
        val first = remember { FocusRequester() }
        LaunchedEffect(session) { restore = true }
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(),
            onDismissRequest = session::cancel,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = TackleShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            LaunchedEffect(session) {
                withFrameNanos { }
                first.requestFocus()
            }
            DirectoryForm(draft, session::local, session::active, session::reset, session::cancel, session::applyFilters, first)
        }
    } else if (restore) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            trigger.requestFocus()
            restore = false
        }
    }
}

// D08.17 B, icon-tune in discover-people.html.
@Suppress("MagicNumber")
@Composable
private fun FilterIcon(count: Int) {
    val colors = MaterialTheme.colorScheme
    val tint = if (count > 0) colors.primary else colors.onSurfaceVariant
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val unit = size.width / 24f
            fun slider(x: Float, y: Float) {
                val stroke = 1.8f * unit
                val center = Offset(x * unit, y * unit)
                drawLine(tint, Offset(3 * unit, center.y), Offset((x - 3) * unit, center.y), stroke, StrokeCap.Round)
                drawLine(tint, Offset((x + 3) * unit, center.y), Offset(21 * unit, center.y), stroke, StrokeCap.Round)
                drawCircle(tint, 3 * unit, center, style = Stroke(stroke))
            }
            slider(10f, 7f)
            slider(15f, 17f)
        }
        if (count > 0) Text(
            count.toString(),
            Modifier.align(Alignment.TopEnd).clearAndSetSemantics {}.background(colors.primary, TackleShapes.avatar)
                .padding(horizontal = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onPrimary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DirectoryForm(
    draft: Directory,
    local: (Boolean) -> Unit,
    active: (Boolean) -> Unit,
    reset: () -> Unit,
    cancel: () -> Unit,
    apply: () -> Unit,
    first: FocusRequester = remember { FocusRequester() },
) {
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                cancel()
                true
            } else false
        }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(Res.string.explore_filters), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup()) {
            Text(stringResource(Res.string.explore_servers), style = MaterialTheme.typography.titleMedium)
            MulberryChoice(
                stringResource(Res.string.explore_all), ChoiceKind.Radio, !draft.local, { local(false) },
                if (!draft.local) Modifier.focusRequester(first) else Modifier,
            )
            MulberryChoice(
                stringResource(Res.string.discovery_local), ChoiceKind.Radio, draft.local, { local(true) },
                if (draft.local) Modifier.focusRequester(first) else Modifier,
            )
        }
        Column(Modifier.selectableGroup()) {
            Text(stringResource(Res.string.explore_order), style = MaterialTheme.typography.titleMedium)
            MulberryChoice(stringResource(Res.string.discovery_active), ChoiceKind.Radio, draft.active, { active(true) })
            MulberryChoice(stringResource(Res.string.discovery_recent), ChoiceKind.Radio, !draft.active, { active(false) })
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MulberryButton(stringResource(Res.string.explore_reset), reset, priority = ButtonPriority.Text)
            MulberryButton(stringResource(Res.string.common_cancel), cancel, priority = ButtonPriority.Text)
            MulberryButton(stringResource(Res.string.explore_apply), apply)
        }
    }
}
