package com.sedsoftware.tackle.compose.ui.editor.content

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.schedule_next
import tackle.shared.compose.generated.resources.schedule_previous
import tackle.shared.compose.generated.resources.schedule_weekdays

private const val WEEK = 7
private const val YEARS_AHEAD = 3
private const val TURN = 180f

@Composable
internal fun ScheduleCalendar(choice: LocalDate, today: LocalDate, choose: (LocalDate) -> Unit) {
    var month by remember { mutableStateOf(LocalDate(choice.year, choice.month, 1)) }
    val next = month + DatePeriod(months = 1)
    val previousLabel = stringResource(Res.string.schedule_previous)
    val nextLabel = stringResource(Res.string.schedule_next)
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                { month += DatePeriod(months = -1) },
                Modifier.tackleActionSize().semantics { contentDescription = previousLabel },
                enabled = month > today,
            ) { AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT, Modifier.rotate(TURN)) }
            Text(month.toString().substringBeforeLast('-'), Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton(
                { month = next },
                Modifier.tackleActionSize().semantics { contentDescription = nextLabel },
                enabled = next.year <= today.year + YEARS_AHEAD,
            ) { AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT) }
        }
        // Keep seven aligned 48dp columns scrollable, including at 320dp and large font scales.
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            Row {
                stringResource(Res.string.schedule_weekdays).split(" ").forEach {
                    Text(
                        it, Modifier.width(TackleSpacing.minimumTarget), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            val start = month.dayOfWeek.ordinal
            val count = month.daysUntil(next)
            for (week in 0 until start + count step WEEK) {
                Row {
                    for (column in 0 until WEEK) {
                        val index = week + column - start
                        if (index in 0 until count) {
                            val date = month + DatePeriod(days = index)
                            CalendarDay(date, date == choice, date >= today) { choose(date) }
                        } else {
                            Spacer(Modifier.width(TackleSpacing.minimumTarget))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, chosen: Boolean, enabled: Boolean, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = if (chosen) Modifier.background(colors.primary, TackleShapes.control) else Modifier
    Box(
        Modifier.width(TackleSpacing.minimumTarget).then(background).clip(TackleShapes.control).testTag("schedule:$date")
            .semantics {
                selected = chosen
                contentDescription = date.toString()
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = choose).tackleActionSize(),
        contentAlignment = Alignment.Center,
    ) {
        val color = when {
            chosen -> colors.onPrimary
            enabled -> colors.onSurface
            else -> colors.outline
        }
        Text(date.dayOfMonth.toString(), color = color, style = MaterialTheme.typography.bodySmall)
    }
}
