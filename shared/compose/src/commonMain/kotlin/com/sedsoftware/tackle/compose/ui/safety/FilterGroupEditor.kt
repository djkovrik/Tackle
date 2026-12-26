package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Expiry
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.filter_group_areas
import tackle.shared.compose.generated.resources.filter_group_done
import tackle.shared.compose.generated.resources.filter_group_hint
import tackle.shared.compose.generated.resources.filter_group_required
import tackle.shared.compose.generated.resources.filters_action
import tackle.shared.compose.generated.resources.filters_check
import tackle.shared.compose.generated.resources.filters_contexts
import tackle.shared.compose.generated.resources.filters_duration
import tackle.shared.compose.generated.resources.filters_edit
import tackle.shared.compose.generated.resources.filters_name
import tackle.shared.compose.generated.resources.filters_new
import tackle.shared.compose.generated.resources.filters_unsupported
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun GroupForm(model: Model, draft: Draft.Group, actions: EditorActions) {
    val title = remember { FocusRequester() }
    val duration = remember { FocusRequester() }
    var picker by remember { mutableStateOf<Any?>(null) }
    var restoreDuration by remember { mutableStateOf(false) }
    val available = !model.busy && !model.confirmDiscard && picker == null
    val editable = available && !model.needsCheck
    val back: () -> Unit = { if (picker == null) actions.back() }
    TackleScreenLayout(
        modifier = Modifier.featureBack(back),
        topBar = {
            GroupHeader(model, available, back) { if (picker == null) actions.save() }
        },
    ) {
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(TackleSpacing.screenEdge),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                var touched by remember { mutableStateOf(false) }
                val missing = draft.title.isBlank() && (touched || draft.title.isNotEmpty())
                MulberryTextField(
                    value = draft.title,
                    onValueChange = { value ->
                        if (picker == null) {
                            touched = true
                            actions.updateGroup { it.copy(title = value) }
                        }
                    },
                    label = stringResource(Res.string.filters_name),
                    modifier = Modifier.focusRequester(title).testTag("filter-title"),
                    enabled = editable,
                    errorMessage = if (missing) stringResource(Res.string.filter_group_required) else null,
                )
                GroupContexts(draft, editable) { if (picker == null) actions.edit(it) }
                GroupAction(draft, model.supportsBlur, editable) { if (picker == null) actions.edit(it) }
                DurationRow(draft.expiry, editable, duration) {
                    if (picker == null && actions.active()) picker = Any()
                }
                if (model.selected == null) Text(
                    stringResource(Res.string.filter_group_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    LaunchedEffect(picker, model.confirmDiscard, model.busy) {
        if (editable && (!model.failed || restoreDuration)) {
            withFrameNanos { }
            if (restoreDuration) duration.requestFocus() else title.requestFocus()
            restoreDuration = false
        }
    }
    // A retained Done callback must never apply a choice to a later opening of the picker.
    val opening = picker ?: return
    val close: (Expiry?) -> Unit = { result ->
        if (picker === opening && actions.active()) {
            restoreDuration = true
            picker = null
            if (result != null) actions.edit(draft.copy(expiry = result))
        }
    }
    Dialog(onDismissRequest = { close(null) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        FilterExpiryChoices(draft.expiry, model.selected?.expiresAt != null, close)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupHeader(model: Model, available: Boolean, back: () -> Unit, save: () -> Unit) {
    val description = stringResource(Res.string.status_content_description_back)
    val retry = remember { FocusRequester() }
    LaunchedEffect(model.requestNumber, available) {
        val retryable = model.failed || model.needsCheck
        if (available && retryable && model.canSave) retry.requestFocus()
    }
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        FlowRow(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, Modifier.tackleActionSize().semantics { contentDescription = description }, enabled = available) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                Text(
                    stringResource(if (model.selected == null) Res.string.filters_new else Res.string.filters_edit),
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                )
            }
            MulberryButton(
                stringResource(if (model.needsCheck) Res.string.filters_check else Res.string.edit_save),
                save, Modifier.focusRequester(retry).testTag("filter-save"), ButtonSize.Compact, ButtonPriority.Text,
                enabled = available && model.canSave,
            )
        }
        HorizontalDivider()
        EditorFeedback(model)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupContexts(draft: Draft.Group, enabled: Boolean, edit: (Draft.Group) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Text(stringResource(Res.string.filter_group_areas), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterContext.entries.filter { it != FilterContext.UNKNOWN }.forEach { context ->
                val checked = context in draft.contexts
                var focused by remember { mutableStateOf(false) }
                val shape = TackleShapes.control
                val ripple = rememberActionRipple()
                val tint = if (checked) colors.primary else colors.onSurfaceVariant
                val frame = when {
                    focused -> Modifier.border(2.dp, colors.primary, shape)
                    checked -> Modifier
                    else -> Modifier.border(1.dp, colors.outlineVariant, shape)
                }
                Row(
                    Modifier.testTag("filter-context-${context.name}").onFocusChanged { focused = it.isFocused }
                        .toggleable(
                            checked, interactionSource = ripple.source, indication = null, enabled = enabled, role = Role.Checkbox,
                        ) {
                            edit(draft.copy(contexts = if (it) draft.contexts + context else draft.contexts - context))
                        }.tackleActionSize().padding(vertical = 4.dp).then(frame)
                        .background(if (checked) colors.primary.copy(alpha = 0.12f) else colors.surface, shape)
                        .then(ripple.indication(shape)).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (checked) AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, Modifier.size(18.dp), tint)
                    Text(stringResource(context.label()), style = MaterialTheme.typography.labelLarge, color = tint)
                }
            }
        }
        if (draft.contexts.isEmpty()) GroupWarning(stringResource(Res.string.filters_contexts))
    }
}

@Composable
private fun GroupAction(draft: Draft.Group, supportsBlur: Boolean, enabled: Boolean, edit: (Draft.Group) -> Unit) {
    val supported = FilterAction.entries.filter { it != FilterAction.UNKNOWN && (it != FilterAction.BLUR || supportsBlur) }
    Column(Modifier.selectableGroup()) {
        Text(stringResource(Res.string.filters_action), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        supported.forEach { action ->
            MulberryChoice(
                stringResource(action.label()), ChoiceKind.Radio, draft.action == action, { edit(draft.copy(action = action)) },
                Modifier.testTag("filter-action-${action.name}"), enabled,
            )
        }
        if (draft.action !in supported || FilterContext.UNKNOWN in draft.contexts) {
            GroupWarning(stringResource(Res.string.filters_unsupported))
        }
    }
}

@Composable
private fun GroupWarning(message: String) {
    Text(
        message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun DurationRow(expiry: Expiry, enabled: Boolean, focus: FocusRequester, open: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().testTag("filter-duration").focusRequester(focus)
            .clickable(enabled, role = Role.Button, onClick = open).tackleActionSize().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.filters_duration), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(expiry.label()), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE)
    }
    HorizontalDivider()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterExpiryChoices(initial: Expiry, hasDeadline: Boolean, close: (Expiry?) -> Unit) {
    val available = if (!hasDeadline && initial == Expiry.KEEP) Expiry.NEVER else initial
    var selection by remember(available) { mutableStateOf(available) }
    val focus = remember { FocusRequester() }
    Surface(Modifier.padding(12.dp).widthIn(max = 420.dp).featureBack { close(null) }, shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(Res.string.filters_duration), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            Column(Modifier.selectableGroup()) {
                Expiry.entries.filter { it != Expiry.KEEP || hasDeadline }.forEach { option ->
                    val target = if (option == available) Modifier.focusRequester(focus) else Modifier
                    MulberryChoice(
                        stringResource(option.label()), ChoiceKind.Radio, option == selection,
                        { selection = option }, target.testTag("filter-expiry-${option.name}"),
                    )
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                MulberryButton(
                    stringResource(Res.string.common_cancel), { close(null) }, Modifier.testTag("filter-cancel"),
                    ButtonSize.Compact, ButtonPriority.Text,
                )
                MulberryButton(
                    stringResource(Res.string.filter_group_done), { close(selection) }, Modifier.testTag("filter-done"),
                    ButtonSize.Compact, ButtonPriority.Text,
                )
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
