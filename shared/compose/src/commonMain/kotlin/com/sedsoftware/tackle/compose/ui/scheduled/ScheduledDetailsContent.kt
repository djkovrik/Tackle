package com.sedsoftware.tackle.compose.ui.scheduled

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenDefaults
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleDatePickerDialog
import com.sedsoftware.tackle.compose.ui.editor.content.ScheduleTimePickerDialog
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.common_error_schedule_date
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.scheduled_confirm
import tackle.shared.compose.generated.resources.scheduled_delete
import tackle.shared.compose.generated.resources.scheduled_details
import tackle.shared.compose.generated.resources.scheduled_gone
import tackle.shared.compose.generated.resources.scheduled_keep
import tackle.shared.compose.generated.resources.scheduled_load_error
import tackle.shared.compose.generated.resources.scheduled_local
import tackle.shared.compose.generated.resources.scheduled_reschedule
import tackle.shared.compose.generated.resources.scheduled_save_error
import tackle.shared.compose.generated.resources.status_content_description_back
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

@Composable
internal fun ScheduledDetailsContent(
    component: ScheduledDetailsComponent,
    modifier: Modifier = Modifier,
    confirming: Boolean = false,
) {
    val model by component.model.subscribeAsState()
    var confirmDelete by remember(component) { mutableStateOf(confirming) }
    TackleScreenTemplate(
        titleResource = Res.string.scheduled_details,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
        colors = TackleScreenDefaults.colors(
            headerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            headerContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier,
    ) {
        val post = model.status
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = if (post == null) Arrangement.Center else Arrangement.Top,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when {
                model.gone -> Text(
                    stringResource(Res.string.scheduled_gone),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
                post != null -> {
                    Text(
                        stringResource(Res.string.scheduled_local),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 20.dp),
                    )
                    ScheduledRow(post)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        when {
                            model.saving -> CircularProgressIndicator()
                            confirmDelete -> ConfirmDelete(
                                onConfirm = {
                                    confirmDelete = false
                                    component.onDelete()
                                },
                                onDismiss = { confirmDelete = false },
                            )
                            else -> {
                                if (model.invalidTime || model.failed) {
                                    val message = if (model.invalidTime) Res.string.common_error_schedule_date
                                    else Res.string.scheduled_save_error
                                    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                                }
                                Reschedule(post.scheduledAt, component::onReschedule)
                                TextButton(onClick = { confirmDelete = true }) {
                                    Text(stringResource(Res.string.scheduled_delete), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
                model.failed -> {
                    Text(stringResource(Res.string.scheduled_load_error), modifier = Modifier.padding(20.dp))
                    TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
                }
                else -> CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun ConfirmDelete(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    // A previous error can shift the initial delete action onto the confirmation target.
    val opened = remember { TimeSource.Monotonic.markNow() }
    val doubleTapTimeout = LocalViewConfiguration.current.doubleTapTimeoutMillis.milliseconds
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(Res.string.scheduled_confirm), textAlign = TextAlign.Center)
        TackleButton(text = stringResource(Res.string.scheduled_keep), onClick = onDismiss)
        TextButton(onClick = { if (opened.elapsedNow() >= doubleTapTimeout) onConfirm() }) {
            Text(stringResource(Res.string.common_delete), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun Reschedule(current: LocalDateTime, onReschedule: (Long, Int, Int) -> Unit) {
    var picker by remember { mutableStateOf<Picker?>(null) }
    Box {
        TackleButton(
            text = stringResource(Res.string.scheduled_reschedule),
            onClick = { picker = Picker.DATE },
        )
        if (picker == null) return@Box
        val date = rememberDatePickerState(initialSelectedDateMillis = current.date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds())
        val time = rememberTimePickerState(initialHour = current.hour, initialMinute = current.minute, is24Hour = true)
        if (picker == Picker.DATE) {
            ScheduleDatePickerDialog(
                datePickerState = date,
                onDismissRequest = { picker = null },
                onConfirmation = { picker = Picker.TIME },
            )
        } else {
            ScheduleTimePickerDialog(
                timePickerState = time,
                onDismissRequest = { picker = null },
                onConfirmation = {
                    date.selectedDateMillis?.let { onReschedule(it, time.hour, time.minute) }
                    picker = null
                },
            )
        }
    }
}

private enum class Picker { DATE, TIME }
