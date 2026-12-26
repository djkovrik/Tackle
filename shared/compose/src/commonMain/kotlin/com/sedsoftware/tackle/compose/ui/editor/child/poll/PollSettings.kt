package com.sedsoftware.tackle.compose.ui.editor.child.poll

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftDialog
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftSheet
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.EditorPollComponent.Model
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.editor_poll_done
import tackle.shared.compose.generated.resources.editor_poll_duration
import tackle.shared.compose.generated.resources.editor_poll_hide_totals
import tackle.shared.compose.generated.resources.editor_poll_multiple
import tackle.shared.compose.generated.resources.editor_poll_new_duration
import tackle.shared.compose.generated.resources.editor_poll_settings
import tackle.shared.compose.generated.resources.editor_poll_unavailable

@Composable
internal fun PollSettingsDialog(component: EditorPollComponent, model: Model) {
    var active by remember(component) { mutableStateOf(true) }
    DisposableEffect(component) { onDispose { active = false } }
    val dismiss: () -> Unit = { if (active) component.onDurationPickerRequest(false) }
    EditorDraftDialog(dismiss) {
        PollSettings(model, dismiss) { duration, multiple, hidden ->
            val current = component.model.value
            if (active && current.durationPickerVisible && duration in current.availableDurations) {
                component.onDurationSelect(duration)
                component.onMultiselectEnable(multiple)
                component.onHideTotalsEnable(hidden)
                dismiss()
            }
        }
    }
}

@Composable
internal fun PollSettings(
    model: Model,
    dismiss: () -> Unit = {},
    applySettings: (PollDuration, Boolean, Boolean) -> Unit = { _, _, _ -> },
) {
    val focus = remember { FocusRequester() }
    var duration by remember { mutableStateOf(model.duration) }
    var multiple by remember { mutableStateOf(model.multiselectEnabled) }
    var hidden by remember { mutableStateOf(model.hideTotalsEnabled) }
    var expanded by remember { mutableStateOf(duration !in model.availableDurations) }
    LaunchedEffect(model.availableDurations) {
        if (duration !in model.availableDurations) duration = model.duration
    }
    EditorDraftSheet(stringResource(Res.string.editor_poll_settings), dismiss) {
        MulberryButton(
            "${stringResource(Res.string.editor_poll_duration)} · ${stringResource(duration.getTitle())}",
            { expanded = !expanded }, Modifier.fillMaxWidth().focusRequester(focus).testTag("poll:duration"),
            priority = ButtonPriority.Secondary,
        )
        if (duration !in model.availableDurations) {
            val message = if (model.availableDurations.isEmpty()) {
                Res.string.editor_poll_unavailable
            } else Res.string.editor_poll_new_duration
            Text(stringResource(message), color = MaterialTheme.colorScheme.error)
        }
        if (expanded) Column(Modifier.selectableGroup()) {
            model.availableDurations.forEach { option ->
                MulberryChoice(
                    stringResource(option.getTitle()), ChoiceKind.Radio, option == duration,
                    {
                        duration = option
                        expanded = false
                        focus.requestFocus()
                    },
                    Modifier.testTag("poll:duration:${option.name}"),
                )
            }
        }
        MulberryChoice(
            stringResource(Res.string.editor_poll_multiple), ChoiceKind.Switch, multiple, { multiple = it },
            Modifier.testTag("poll:multiple"),
        )
        MulberryChoice(
            stringResource(Res.string.editor_poll_hide_totals), ChoiceKind.Switch, hidden, { hidden = it },
            Modifier.testTag("poll:hidden"),
        )
        MulberryButton(
            stringResource(Res.string.editor_poll_done), { applySettings(duration, multiple, hidden) },
            Modifier.fillMaxWidth().testTag("poll:done"), enabled = duration in model.availableDurations,
        )
        MulberryButton(
            stringResource(Res.string.common_cancel), dismiss,
            Modifier.fillMaxWidth().testTag("poll:cancel"), priority = ButtonPriority.Text,
        )
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
