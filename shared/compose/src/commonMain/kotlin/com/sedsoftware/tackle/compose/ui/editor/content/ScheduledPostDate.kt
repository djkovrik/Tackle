package com.sedsoftware.tackle.compose.ui.editor.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick as semanticClick
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.editor.PostSchedule
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.schedule_edit
import tackle.shared.compose.generated.resources.schedule_reset

@Composable
internal fun ScheduledPostDate(
    schedule: PostSchedule,
    enabled: Boolean,
    focus: FocusRequester,
    edit: () -> Unit,
    reset: () -> Unit,
) {
    val local = schedule.instant.toLocalDateTime(schedule.zone)
    val offset = schedule.zone.offsetLabel(schedule.instant)
    val label = stringResource(Res.string.schedule_edit)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.quoteInset, vertical = TackleSpacing.step)
            .background(MaterialTheme.colorScheme.secondaryContainer, TackleShapes.media).clip(TackleShapes.media),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).focusRequester(focus).testTag("schedule:edit")
                .clickable(enabled, onClickLabel = label, role = Role.Button, onClick = edit)
                .tackleActionSize().padding(TackleSpacing.step),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AtlasGlyph(AtlasIcon.EDITOR_SCHEDULED)
            Text(
                "${local.date} · ${local.minuteText()} $offset", Modifier.padding(start = TackleSpacing.step),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        MulberryButton(
            stringResource(Res.string.schedule_reset), reset,
            Modifier.testTag("schedule:reset").semantics {
                semanticClick {
                    if (enabled) reset()
                    enabled
                }
            },
            ButtonSize.Compact, ButtonPriority.Text, enabled = enabled,
        )
    }
}
