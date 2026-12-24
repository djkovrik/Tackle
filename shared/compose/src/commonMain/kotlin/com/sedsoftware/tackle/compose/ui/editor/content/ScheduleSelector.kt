package com.sedsoftware.tackle.compose.ui.editor.content

import tackle.shared.compose.generated.resources.schedule_close
import tackle.shared.compose.generated.resources.schedule_today
import tackle.shared.compose.generated.resources.schedule_next_day
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftSheet
import com.sedsoftware.tackle.utils.ScheduledTime
import kotlinx.coroutines.delay
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_error_schedule_date
import tackle.shared.compose.generated.resources.schedule_collapse
import tackle.shared.compose.generated.resources.schedule_date
import tackle.shared.compose.generated.resources.schedule_expand
import tackle.shared.compose.generated.resources.schedule_format
import tackle.shared.compose.generated.resources.schedule_hour
import tackle.shared.compose.generated.resources.schedule_minimum
import tackle.shared.compose.generated.resources.schedule_time
import tackle.shared.compose.generated.resources.schedule_title
import tackle.shared.compose.generated.resources.schedule_tomorrow
import tackle.shared.compose.generated.resources.scheduled_local
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val initialDelay = 15.minutes
private val inputPattern = Regex("([01][0-9]|2[0-3]):?([0-5][0-9])")

internal fun LocalDateTime.minuteText(): String =
    hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')

internal fun TimeZone.offsetLabel(at: Instant): String = "UTC" + offsetAt(at).toString().removeSuffix("Z")

internal data class ScheduleFields(val date: LocalDate, val time: String) {
    constructor(local: LocalDateTime) : this(local.date, local.minuteText())

    fun local(): LocalDateTime? = inputPattern.matchEntire(time)?.destructured?.let { (hour, minute) ->
        LocalDateTime(date, LocalTime(hour.toInt(), minute.toInt()))
    }

    companion object {
        fun initial(opened: Instant, zone: TimeZone, saved: Instant?) =
            ScheduleFields((saved ?: (opened + initialDelay)).toLocalDateTime(zone))

        fun hour(now: Instant, zone: TimeZone) = ScheduleFields((now + 1.hours).toLocalDateTime(zone))

        fun tomorrow(now: Instant, zone: TimeZone) =
            ScheduleFields(now.toLocalDateTime(zone).date + DatePeriod(days = 1), "09:00")
    }
}

// The owner supplies the confirmation action and revalidates at the point of mutation.
// No editor, network or navigation state is needed to reuse this sheet.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleSelector(
    initial: ScheduleFields,
    zone: TimeZone,
    confirmLabel: String,
    dismiss: () -> Unit,
    confirm: (LocalDateTime) -> Unit,
    fixedNow: Instant? = null,
    calendarInitiallyOpen: Boolean = false,
    onInput: (Boolean) -> Unit = {},
    baseline: ScheduleFields = initial,
) {
    var fields by remember { mutableStateOf(initial) }
    var expanded by remember { mutableStateOf(calendarInitiallyOpen) }
    var now by remember { mutableStateOf(fixedNow ?: Clock.System.now()) }
    val dateFocus = remember { FocusRequester() }
    val local = fields.local()
    val resolved = local?.let { ScheduledTime.resolve(it, now, zone) }
    val error = when {
        local == null -> stringResource(Res.string.schedule_format)
        resolved == null -> stringResource(Res.string.common_error_schedule_date)
        else -> null
    }
    fun update(next: ScheduleFields) {
        fields = next
        onInput(next.local() == null || next.local() != baseline.local())
    }
    fun choose(next: ScheduleFields) {
        update(next)
        expanded = false
        dateFocus.requestFocus()
    }
    EditorDraftSheet(stringResource(Res.string.schedule_title), dismiss, stringResource(Res.string.schedule_close)) {
        val today = now.toLocalDateTime(zone).date
        val dateLabel = when (fields.date) {
            today -> stringResource(Res.string.schedule_today, fields.date.toString())
            today + DatePeriod(days = 1) -> stringResource(Res.string.schedule_next_day, fields.date.toString())
            else -> fields.date.toString()
        }
        val offset = zone.offsetLabel(resolved ?: now)
        Text("${stringResource(Res.string.scheduled_local)} · $offset", style = MaterialTheme.typography.bodyMedium)
        val state = stringResource(if (expanded) Res.string.schedule_collapse else Res.string.schedule_expand)
        Row(
            Modifier.fillMaxWidth().focusRequester(dateFocus).testTag("schedule:date")
                .semantics { stateDescription = state }
                .clickable(role = Role.Button) { expanded = !expanded }.tackleActionSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.schedule_date, dateLabel),
                Modifier.weight(1f).padding(end = TackleSpacing.step),
            )
            AtlasGlyph(if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE)
        }
        if (expanded) {
            ScheduleCalendar(fields.date, today) { choose(fields.copy(date = it)) }
        }
        MulberryTextField(
            fields.time, { update(fields.copy(time = it)) }, stringResource(Res.string.schedule_time),
            Modifier.testTag("schedule:time").semantics { liveRegion = LiveRegionMode.Polite },
            errorMessage = error, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step)) {
            MulberryButton(
                stringResource(Res.string.schedule_hour), { choose(ScheduleFields.hour(fixedNow ?: Clock.System.now(), zone)) },
                Modifier.testTag("schedule:hour"), ButtonSize.Compact, ButtonPriority.Secondary,
            )
            MulberryButton(
                stringResource(Res.string.schedule_tomorrow), { choose(ScheduleFields.tomorrow(fixedNow ?: Clock.System.now(), zone)) },
                Modifier.testTag("schedule:tomorrow"), ButtonSize.Compact, ButtonPriority.Secondary,
            )
        }
        if (error == null) Text(stringResource(Res.string.schedule_minimum), style = MaterialTheme.typography.bodySmall)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            MulberryButton(
                stringResource(Res.string.common_cancel), dismiss, Modifier.testTag("schedule:cancel"), priority = ButtonPriority.Text,
            )
            MulberryButton(
                confirmLabel, {
                    now = fixedNow ?: Clock.System.now()
                    if (local != null && ScheduledTime.resolve(local, now, zone) != null) confirm(local)
                },
                Modifier.testTag("schedule:apply"), enabled = resolved != null,
            )
        }
    }
    LaunchedEffect(Unit) {
        if (fixedNow == null) {
            dateFocus.requestFocus()
            while (true) {
                delay(1.seconds)
                now = Clock.System.now()
            }
        }
    }
}
