@file:OptIn(ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.profile_add
import tackle.shared.compose.generated.resources.profile_field_blank
import tackle.shared.compose.generated.resources.profile_field_collapse
import tackle.shared.compose.generated.resources.profile_field_count
import tackle.shared.compose.generated.resources.profile_field_empty
import tackle.shared.compose.generated.resources.profile_field_name
import tackle.shared.compose.generated.resources.profile_field_over
import tackle.shared.compose.generated.resources.profile_field_removed
import tackle.shared.compose.generated.resources.profile_field_undo
import tackle.shared.compose.generated.resources.profile_field_unnamed
import tackle.shared.compose.generated.resources.profile_field_value
import tackle.shared.compose.generated.resources.profile_fields
import tackle.shared.compose.generated.resources.profile_fields_limit
import tackle.shared.compose.generated.resources.profile_remove

// Only the draft contains editable values. Keys live for one authoritative snapshot.
internal class FieldKey
internal data class RemovedField(val key: FieldKey, val index: Int, val field: ProfileField)

internal class ProfileFieldState(model: Model, initiallyExpanded: Int?) {
    private val originalCount = model.profile?.fields.orEmpty().size
    var keys by mutableStateOf(List(originalCount) { FieldKey() })
        private set
    var expanded by mutableStateOf(initiallyExpanded?.let(keys::getOrNull))
        private set
    var removed by mutableStateOf<RemovedField?>(null)
        private set
    var focusTarget by mutableStateOf<FieldKey?>(null)
        private set
    var active = true
    var selection by mutableLongStateOf(0L)
        private set

    fun expand(key: FieldKey?) {
        selection++
        focusTarget = key ?: expanded
        expanded = key
    }

    fun remove(index: Int, field: ProfileField) {
        val key = keys[index]
        removed = RemovedField(key, index, field)
        keys = keys - key
        if (expanded === key) expanded = null
        focusTarget = null
    }

    fun add(limit: Int) {
        val key = FieldKey()
        keys = keys + key
        if (keys.size >= maxOf(limit, originalCount)) removed = null
        expand(key)
    }

    fun restore(row: RemovedField) {
        keys = keys.toMutableList().apply { add(row.index, row.key) }
        removed = null
        expand(row.key)
    }
}

@Composable
internal fun rememberProfileFields(
    editor: ProfileEditorComponent,
    model: Model,
    initiallyExpanded: Int? = null,
): ProfileFieldState {
    val state = remember(editor, model.snapshotId) { ProfileFieldState(model, initiallyExpanded) }
    DisposableEffect(state) { onDispose { state.active = false } }
    return state
}

// A callback belongs to the arrangement and expansion that produced it. Read text
// from the latest draft so two input events in one frame merge without losing edits.
private class FieldActions(
    private val editor: ProfileEditorComponent,
    private val model: Model,
    private val state: ProfileFieldState,
) {
    private val keys = state.keys
    private val selection = state.selection
    val enabled = !model.readOnly && !model.confirmDiscard

    fun update(change: MutableList<ProfileField>.() -> Unit) {
        val current = editor.model.value
        val draft = current.profile ?: return
        val available = enabled && state.active
        if (!available || current.readOnly || current.confirmDiscard) return
        if (model.attempt != current.attempt || model.fieldRevision != current.fieldRevision) return
        if (keys === state.keys && selection == state.selection && draft.fields.size == keys.size) {
            val fields = draft.fields.toMutableList().apply(change)
            if (fields != draft.fields) editor.onChange(draft.copy(fields = fields))
        }
    }
}

@Composable
internal fun ProfileFields(
    editor: ProfileEditorComponent,
    model: Model,
    focus: EditorFocus,
    initiallyExpanded: Int? = null,
    state: ProfileFieldState = rememberProfileFields(editor, model, initiallyExpanded),
) {
    val fields = model.profile?.fields.orEmpty()
    val actions = FieldActions(editor, model, state)
    val limit = model.maxFields
    Column(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(Res.string.profile_fields), style = MaterialTheme.typography.titleMedium)
            FieldHint(stringResource(Res.string.profile_field_count, fields.size, limit))
        }
        if (fields.isEmpty()) FieldHint(stringResource(Res.string.profile_field_empty), Modifier.padding(top = 12.dp))
        state.keys.forEachIndexed { index, id ->
            key(id) { ProfilePair(fields[index], id, index, state, actions, focus) }
        }
        if (fields.size < limit) {
            MulberryButton(
                stringResource(Res.string.profile_add),
                {
                    actions.update {
                        add(ProfileField())
                        state.add(limit)
                    }
                },
                Modifier.fillMaxWidth().padding(top = 16.dp).testTag("editor.field.add")
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, TackleShapes.control),
                ButtonSize.Compact, ButtonPriority.Text, enabled = actions.enabled, icon = AtlasIcon.EDITOR_ADD,
            )
        } else {
            val hint = if (fields.size > limit) Res.string.profile_field_over else Res.string.profile_fields_limit
            FieldHint(stringResource(hint, limit), Modifier.padding(top = 12.dp))
        }
    }
}

@Composable
private fun ProfilePair(
    field: ProfileField,
    id: FieldKey,
    index: Int,
    state: ProfileFieldState,
    actions: FieldActions,
    focus: EditorFocus,
) {
    val tag = "editor.field.$index"
    val expanded = state.expanded === id
    val requester = remember { FocusRequester() }
    LaunchedEffect(state.focusTarget, expanded) {
        if (state.focusTarget === id) requester.requestFocus()
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = if (expanded) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (expanded) {
            FieldInputs(
                field, tag, focus, requester, actions.enabled,
                onChange = { edit -> actions.update { set(index, edit(get(index))) } },
                modifier = Modifier.weight(1f),
                collapse = { actions.update { state.expand(null) } },
            )
        } else {
            FieldSummary(field, actions.enabled, Modifier.weight(1f).focusRequester(requester).testTag("$tag.edit")) {
                actions.update { state.expand(id) }
            }
        }
        val label = stringResource(Res.string.profile_remove, index + 1)
        IconButton(
            onClick = { actions.update { state.remove(index, removeAt(index)) } },
            modifier = Modifier.testTag("$tag.remove").semantics { contentDescription = label },
            enabled = actions.enabled,
        ) { AtlasGlyph(AtlasIcon.EDITOR_DELETE, Modifier.size(20.dp)) }
    }
    HorizontalDivider()
}

@Composable
private fun FieldHint(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun FieldSummary(field: ProfileField, enabled: Boolean, modifier: Modifier = Modifier, edit: () -> Unit) {
    Row(
        modifier.heightIn(min = 48.dp).clickable(enabled, role = Role.Button, onClick = edit).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            FieldHint(field.name.ifBlank { stringResource(Res.string.profile_field_unnamed) })
            Text(field.value.ifBlank { stringResource(Res.string.profile_field_blank) }, style = MaterialTheme.typography.bodyLarge)
        }
        AtlasGlyph(AtlasIcon.EDITOR_EDIT, Modifier.size(20.dp))
    }
}

@Composable
private fun FieldInputs(
    field: ProfileField,
    tag: String,
    focus: EditorFocus,
    requester: FocusRequester,
    enabled: Boolean,
    onChange: ((ProfileField) -> ProfileField) -> Unit,
    modifier: Modifier = Modifier,
    collapse: () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MulberryTextField(
            field.name, { text -> onChange { it.copy(name = text) } }, stringResource(Res.string.profile_field_name),
            focus.input().focusRequester(requester).testTag("$tag.name"), enabled = enabled, readOnly = !enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        MulberryTextField(
            field.value, { text -> onChange { it.copy(value = text) } }, stringResource(Res.string.profile_field_value),
            focus.input().testTag("$tag.value"), enabled = enabled, readOnly = !enabled,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        MulberryButton(
            stringResource(Res.string.profile_field_collapse), collapse, Modifier.align(Alignment.End).testTag("$tag.collapse"),
            ButtonSize.Compact, ButtonPriority.Text, enabled = enabled,
        )
    }
}

@Composable
internal fun ProfileFieldUndo(editor: ProfileEditorComponent, model: Model, state: ProfileFieldState) {
    val removed = state.removed ?: return
    if (model.readOnly) return
    val actions = FieldActions(editor, model, state)
    val undo = remember { FocusRequester() }
    LaunchedEffect(removed) { undo.requestFocus() }
    FlowRow(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = TackleSpacing.screenEdge, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FieldHint(
            stringResource(Res.string.profile_field_removed),
            Modifier.align(Alignment.CenterVertically).semantics { liveRegion = LiveRegionMode.Polite },
        )
        MulberryButton(
            stringResource(Res.string.profile_field_undo),
            {
                actions.update {
                    add(removed.index, removed.field)
                    state.restore(removed)
                }
            },
            Modifier.focusRequester(undo).testTag("editor.field.undo"),
            ButtonSize.Compact, ButtonPriority.Text, enabled = actions.enabled,
        )
    }
}
