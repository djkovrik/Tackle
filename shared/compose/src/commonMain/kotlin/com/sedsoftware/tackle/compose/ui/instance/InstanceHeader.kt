package com.sedsoftware.tackle.compose.ui.instance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.instance_about
import tackle.shared.compose.generated.resources.instance_announcements
import tackle.shared.compose.generated.resources.instance_title
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun InstanceHeader(
    component: InstanceComponent,
    model: Model,
    announcements: Boolean,
    visit: InstanceVisit,
    select: (Boolean) -> Unit,
) {
    val back = stringResource(Res.string.status_content_description_back)
    val refresh = stringResource(Res.string.scheduled_refresh)
    val focus = remember { listOf(FocusRequester(), FocusRequester()) }
    Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = component::onBackClick,
                modifier = visit.control.semantics { contentDescription = back },
            ) {
                AtlasGlyph(AtlasIcon.EDITOR_BACK)
            }
            Text(
                stringResource(Res.string.instance_title),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                onClick = { if (visit.active) component.ifCurrent(model) { component.refresh() } },
                modifier = visit.control.semantics { contentDescription = refresh },
                enabled = model.loading.isEmpty() && model.busyId == null,
            ) { AtlasGlyph(AtlasIcon.SCHEDULED_REFRESH) }
        }
        InstanceTabs(focus, announcements, visit, select)
        HorizontalDivider()
    }
}

@Composable
private fun InstanceTabs(
    focus: List<FocusRequester>,
    announcements: Boolean,
    visit: InstanceVisit,
    select: (Boolean) -> Unit,
) {
    val labels = listOf(stringResource(Res.string.instance_about), stringResource(Res.string.instance_announcements))
    val measure = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val padding = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.roundToPx() }
    BoxWithConstraints(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
        val widths = labels.map { measure.measure(it, style, softWrap = false).size.width + padding }
        val split = widths.max() * labels.size > constraints.maxWidth && widths.sum() <= constraints.maxWidth
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()) {
            labels.forEachIndexed { index, label ->
                val notices = index == 1
                val selected = announcements == notices
                Box(
                    visit.control.weight(if (split) widths[index].toFloat() else 1f)
                        .fillMaxHeight().testTag(if (notices) "instance-announcements" else "instance-about")
                        .focusRequester(focus[index])
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val next = when (event.key) {
                                Key.DirectionLeft, Key.DirectionRight -> 1 - index
                                Key.MoveHome -> 0
                                Key.MoveEnd -> 1
                                else -> return@onPreviewKeyEvent false
                            }
                            focus[next].requestFocus()
                            select(next == 1)
                            true
                        }
                        .selectable(selected, role = Role.Tab) { select(notices) }
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = style,
                        textAlign = TextAlign.Center,
                    )
                    if (selected) Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}
