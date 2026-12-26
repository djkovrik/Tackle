package com.sedsoftware.tackle.compose.ui.editor.child.poll

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.inlineReveal
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.getTitle
import com.sedsoftware.tackle.compose.ui.editor.DraftFocus
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.EditorPollComponent.Model
import com.sedsoftware.tackle.editor.poll.model.MIN_OPTIONS
import com.sedsoftware.tackle.editor.poll.model.pollLength
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_content_description_poll
import tackle.shared.compose.generated.resources.editor_poll_add
import tackle.shared.compose.generated.resources.editor_poll_count_error
import tackle.shared.compose.generated.resources.editor_poll_hidden
import tackle.shared.compose.generated.resources.editor_poll_length
import tackle.shared.compose.generated.resources.editor_poll_missing
import tackle.shared.compose.generated.resources.editor_poll_multi
import tackle.shared.compose.generated.resources.editor_poll_new_duration
import tackle.shared.compose.generated.resources.editor_poll_option
import tackle.shared.compose.generated.resources.editor_poll_remove
import tackle.shared.compose.generated.resources.editor_poll_settings
import tackle.shared.compose.generated.resources.editor_poll_single
import tackle.shared.compose.generated.resources.editor_poll_unavailable
import tackle.shared.compose.generated.resources.editor_poll_visible

@Composable
internal fun EditorPollContent(
    component: EditorPollComponent,
    model: Model,
    draftFocus: DraftFocus,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var nextFocus by remember(component) { mutableStateOf<Int?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(Res.string.editor_content_description_poll), style = MaterialTheme.typography.titleSmall)
            Text("${model.options.size} / ${model.maxOptions}", Modifier.testTag("poll:count"), style = MaterialTheme.typography.labelLarge)
        }
        model.options.forEachIndexed { i, option ->
            key(option.id) {
                val focus = remember { FocusRequester() }
                val remove = stringResource(Res.string.editor_poll_remove, i + 1)
                val overLimit = option.text.pollLength() > model.maxLength
                // Only a just-added key is new and has a pending focus request. On removal,
                // the surviving key keeps its transition and only receives focus.
                val entry = remember { MutableTransitionState(nextFocus != i).apply { targetState = true } }
                AnimatedVisibility(visibleState = entry, enter = inlineReveal(), exit = ExitTransition.None) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MulberryTextField(
                            value = option.text, onValueChange = { component.onTextInput(option.id, it) },
                            label = "${stringResource(Res.string.editor_poll_option)} ${i + 1}",
                            modifier = Modifier.weight(1f).then(draftFocus.track(focus)).testTag("poll:option:$i"),
                            enabled = enabled,
                            errorMessage = if (overLimit) stringResource(Res.string.editor_poll_length, model.maxLength) else null,
                        )
                        if (model.deletionAvailable) {
                            IconButton(
                                enabled = enabled,
                                modifier = Modifier.tackleActionSize().testTag("poll:remove:$i").semantics { contentDescription = remove },
                                onClick = {
                                    component.onDeletePollOptionClick(option.id)
                                    nextFocus = minOf(i, model.options.lastIndex - 1)
                                },
                            ) { AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL) }
                        }
                    }
                    if (nextFocus == i) LaunchedEffect(option.id) {
                        focus.requestFocus()
                        nextFocus = null
                    }
                }
            }
        }
        MulberryButton(
            stringResource(Res.string.editor_poll_add), {
                component.onAddPollOptionClick()
                if (component.model.value.options.size > model.options.size) nextFocus = model.options.size
            },
            Modifier.testTag("poll:add"), enabled = enabled && model.insertionAvailable,
            priority = ButtonPriority.Text, icon = AtlasIcon.EDITOR_ADD,
        )
        PollIssue(model)
        HorizontalDivider()
        PollSummary(model, enabled) { component.onDurationPickerRequest(true) }
    }
}

@Composable
private fun PollIssue(model: Model) {
    val issue = when {
        model.maxOptions < MIN_OPTIONS || model.maxLength <= 0 || model.availableDurations.isEmpty() -> Res.string.editor_poll_unavailable
        model.options.size > model.maxOptions -> Res.string.editor_poll_count_error
        model.duration !in model.availableDurations -> Res.string.editor_poll_new_duration
        model.options.any { it.text.isBlank() } -> Res.string.editor_poll_missing
        else -> return
    }
    Text(
        stringResource(issue), Modifier.testTag("poll:issue").semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun PollSummary(model: Model, enabled: Boolean, open: () -> Unit) {
    val focus = remember { FocusRequester() }
    var returning by remember { mutableStateOf(false) }
    val multiple = stringResource(if (model.multiselectEnabled) Res.string.editor_poll_multi else Res.string.editor_poll_single)
    val totals = stringResource(if (model.hideTotalsEnabled) Res.string.editor_poll_hidden else Res.string.editor_poll_visible)
    val settings = stringResource(Res.string.editor_poll_settings)
    Row(
        Modifier.fillMaxWidth().testTag("poll:summary").focusRequester(focus)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = settings, onClick = open)
            .tackleActionSize().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${stringResource(model.duration.getTitle())} · $multiple · $totals",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
        )
        AtlasGlyph(AtlasIcon.MATERIAL_KEYBOARD_ARROW_RIGHT)
    }
    LaunchedEffect(model.durationPickerVisible) {
        if (returning && !model.durationPickerVisible) focus.requestFocus()
        returning = model.durationPickerVisible
    }
}
