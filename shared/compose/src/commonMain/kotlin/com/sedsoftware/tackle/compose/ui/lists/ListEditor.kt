package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.control.sheetMaxWidth
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.params.ParamsList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Editor
import com.sedsoftware.tackle.root.ListsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.list_editor_checking
import tackle.shared.compose.generated.resources.list_editor_collapsed
import tackle.shared.compose.generated.resources.list_editor_create
import tackle.shared.compose.generated.resources.list_editor_delete_failed
import tackle.shared.compose.generated.resources.list_editor_deleting
import tackle.shared.compose.generated.resources.list_editor_discard
import tackle.shared.compose.generated.resources.list_editor_discard_note
import tackle.shared.compose.generated.resources.list_editor_discard_title
import tackle.shared.compose.generated.resources.list_editor_exclusive
import tackle.shared.compose.generated.resources.list_editor_expanded
import tackle.shared.compose.generated.resources.list_editor_failed
import tackle.shared.compose.generated.resources.list_editor_name
import tackle.shared.compose.generated.resources.list_editor_replies
import tackle.shared.compose.generated.resources.list_editor_required
import tackle.shared.compose.generated.resources.list_editor_saving
import tackle.shared.compose.generated.resources.list_editor_uncertain
import tackle.shared.compose.generated.resources.list_editor_verify
import tackle.shared.compose.generated.resources.lists_confirm_delete
import tackle.shared.compose.generated.resources.lists_delete
import tackle.shared.compose.generated.resources.lists_edit
import tackle.shared.compose.generated.resources.lists_new
import tackle.shared.compose.generated.resources.lists_policy
import tackle.shared.compose.generated.resources.lists_reply_followed
import tackle.shared.compose.generated.resources.lists_reply_list
import tackle.shared.compose.generated.resources.lists_reply_none
import tackle.shared.compose.generated.resources.status_alt_close

private val Model.editable get() = !busy && !uncertain

// Multiple input events can arrive between frames. Merge only within the same form.
private fun ListsComponent.update(editor: Editor, change: (ParamsList) -> ParamsList) {
    val current = model.value.editor ?: return
    if (current.instance === editor.instance) onDraft(current, change(current.draft))
}

private fun ListsComponent.dismiss(editor: Editor) {
    val current = model.value.editor ?: return
    if (current.instance === editor.instance && !current.deleting && !current.discard) onEditorClose(current)
}

@Composable
internal fun ListEditorSheet(component: ListsComponent, model: Model, editor: Editor) {
    val dismiss = { component.dismiss(editor) }
    if (LocalPostMenuPresentation.current == MenuPresentation.Sheet) {
        ModalBottomSheet(
            sheetMaxWidth = sheetMaxWidth(LocalPostMenuPresentation.current),
            onDismissRequest = dismiss,
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { value ->
                    // Keep the form mounted under a discard prompt, including a drag or scrim tap.
                    val current = component.model.value
                    val dirty = current.editor?.dirty == true || current.uncertain
                    if (value == SheetValue.Hidden && dirty && !current.busy) component.dismiss(editor)
                    value != SheetValue.Hidden || (!dirty && !current.busy)
                },
            ),
            shape = TackleShapes.sheet,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ListEditor(component, model, editor)
        }
    } else {
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.padding(12.dp).widthIn(max = 420.dp), shape = MaterialTheme.shapes.extraLarge) {
                ListEditor(component, model, editor)
            }
        }
    }
}

private fun Modifier.onDismissKey(dismiss: () -> Unit) = onPreviewKeyEvent {
    if (it.key == Key.Escape || it.key == Key.Back) {
        if (it.type == KeyEventType.KeyUp) dismiss()
        true
    } else false
}

@Composable
internal fun ListEditor(
    component: ListsComponent,
    model: Model,
    editor: Editor,
    showOptions: Boolean = false,
    interactive: Boolean = true,
) {
    val title = stringResource(if (editor.original == null) Res.string.lists_new else Res.string.lists_edit)
    val name = remember { FocusRequester() }
    val replies = remember { FocusRequester() }
    val exclusive = remember { FocusRequester() }
    var returnTo by remember { mutableStateOf(name) }
    val delete = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var wasDeleting by remember { mutableStateOf(false) }
    if (interactive) {
        LaunchedEffect(editor.discard, editor.deleting) {
            if (!editor.discard && !editor.deleting && !model.busy) {
                withFrameNanos { }
                if (wasDeleting && !model.changeFailed) delete.requestFocus() else returnTo.requestFocus()
            }
            wasDeleting = editor.deleting
        }
        LaunchedEffect(model.busy, model.failureId) {
            if (model.busy || model.changeFailed || model.uncertain) scroll.scrollTo(0)
        }
    }
    Column(Modifier.fillMaxWidth().imePadding().semantics { paneTitle = title }.onDismissKey { component.dismiss(editor) }) {
        EditorHeader(component, model, editor, title)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            key(model.failureId) { EditorNotice(component, model) }
            ListName(component, editor, model.editable, name) { returnTo = name }
            if (editor.initial.repliesPolicy != null) {
                var expanded by rememberSaveable { mutableStateOf(showOptions) }
                var top by remember { androidx.compose.runtime.mutableIntStateOf(0) }
                if (expanded && interactive) LaunchedEffect(Unit) {
                    withFrameNanos { }
                    scroll.scrollTo(top)
                }
                val control = Modifier.focusRequester(replies).onFocusChanged { if (it.isFocused) returnTo = replies }
                    .onPlaced { top = it.positionInParent().y.toInt() }
                PolicyChoice(component, editor, model.editable, expanded, control) {
                    expanded = !expanded
                }
            }
            if (editor.initial.exclusive != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MulberryChoice(
                    stringResource(Res.string.list_editor_exclusive), ChoiceKind.Switch, editor.draft.exclusive == true,
                    { checked -> component.update(editor) { it.copy(exclusive = checked) } },
                    Modifier.focusRequester(exclusive).onFocusChanged { if (it.isFocused) returnTo = exclusive }
                        .testTag("list-exclusive"), model.editable,
                )
            }
            if (editor.original != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                MulberryButton(
                    stringResource(Res.string.lists_delete), { component.onDeleteRequest(editor) },
                    Modifier.align(Alignment.CenterHorizontally).focusRequester(delete).testTag("list-delete"),
                    ButtonSize.Compact, ButtonPriority.DestructiveText, enabled = model.editable, icon = AtlasIcon.EDITOR_DELETE,
                )
            }
        }
    }
    if (!model.busy && (editor.discard || editor.deleting)) {
        val cancel = { component.onEditorCancel(editor) }
        Dialog(onDismissRequest = cancel) {
            ListEditorDecision(editor, cancel) {
                if (editor.deleting) component.onConfirmDelete(editor) else component.onDiscard(editor)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorHeader(component: ListsComponent, model: Model, editor: Editor, title: String) {
    val close = stringResource(Res.string.status_alt_close)
    FlowRow(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                { component.dismiss(editor) },
                Modifier.tackleActionSize().testTag("list-close").semantics { contentDescription = close },
                enabled = !model.busy,
            ) { AtlasGlyph(AtlasIcon.ATTACHMENT_CANCEL) }
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        key(model.failureId) {
            MulberryButton(
                stringResource(if (editor.original == null) Res.string.list_editor_create else Res.string.edit_save),
                { component.onSubmit(editor) }, Modifier.testTag("list-save"), ButtonSize.Compact, ButtonPriority.Text,
                enabled = model.editable && !editor.deleting && !editor.discard && editor.draft.title.isNotBlank(),
            )
        }
    }
}

@Composable
private fun ListName(component: ListsComponent, editor: Editor, enabled: Boolean, focus: FocusRequester, onFocus: () -> Unit) {
    var touched by rememberSaveable { mutableStateOf(false) }
    val name = editor.draft.title
    val invalid = name.isBlank() && (touched || name.isNotEmpty())
    MulberryTextField(
        name,
        { value ->
            touched = true
            component.update(editor) { it.copy(title = value) }
        },
        stringResource(Res.string.list_editor_name),
        Modifier.focusRequester(focus).onFocusChanged { if (it.hasFocus) onFocus() }.testTag("list-name"),
        readOnly = !enabled,
        errorMessage = if (invalid) stringResource(Res.string.list_editor_required) else null,
    )
}

@Composable
private fun EditorNotice(component: ListsComponent, model: Model) {
    val message = when {
        model.busy && model.uncertain -> Res.string.list_editor_checking
        model.busy && model.editor?.deleting == true -> Res.string.list_editor_deleting
        model.busy -> Res.string.list_editor_saving
        model.uncertain -> Res.string.list_editor_uncertain
        model.deletionFailed -> Res.string.list_editor_delete_failed
        model.changeFailed -> Res.string.list_editor_failed
        else -> return
    }
    Column(horizontalAlignment = Alignment.End) {
        MulberryMessage(stringResource(message), if (model.busy) MessageKind.Info else MessageKind.Error)
        if (!model.busy) MulberryButton(
            stringResource(if (model.uncertain) Res.string.list_editor_verify else Res.string.common_retry),
            { component.onRetryChange(model.failureId) }, Modifier.testTag("list-retry"), ButtonSize.Compact, ButtonPriority.Text,
        )
    }
}

@Composable
private fun PolicyChoice(
    component: ListsComponent,
    editor: Editor,
    enabled: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    toggle: () -> Unit,
) {
    val policy = editor.draft.repliesPolicy ?: return
    val state = stringResource(if (expanded) Res.string.list_editor_expanded else Res.string.list_editor_collapsed)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth().testTag("list-policy").semantics { stateDescription = state }
                .clickable(enabled, role = Role.Button, onClick = toggle).tackleActionSize().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.list_editor_replies), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(policy.label), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AtlasGlyph(if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE)
        }
        if (expanded) Column(Modifier.selectableGroup()) {
            Text(
                stringResource(Res.string.lists_policy), Modifier.semantics { heading() },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
            )
            ListRepliesPolicy.entries.forEach { option ->
                MulberryChoice(
                    stringResource(option.label), ChoiceKind.Radio, policy == option,
                    { component.update(editor) { it.copy(repliesPolicy = option) } },
                    Modifier.testTag("list-policy-${option.name}"), enabled,
                )
            }
        }
    }
}

private val ListRepliesPolicy.label
    get() = when (this) {
        ListRepliesPolicy.LIST -> Res.string.lists_reply_list
        ListRepliesPolicy.FOLLOWED -> Res.string.lists_reply_followed
        ListRepliesPolicy.NONE -> Res.string.lists_reply_none
    }

@Composable
internal fun ListEditorDecision(editor: Editor, cancel: () -> Unit, interactive: Boolean = true, confirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    val title = if (editor.deleting) {
        stringResource(Res.string.lists_confirm_delete, editor.original?.title.orEmpty())
    } else stringResource(Res.string.list_editor_discard_title)
    Surface(Modifier.widthIn(max = 380.dp).fillMaxWidth().onDismissKey(cancel), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (!editor.deleting) Text(stringResource(Res.string.list_editor_discard_note))
            MulberryButton(
                stringResource(Res.string.common_cancel), cancel,
                Modifier.fillMaxWidth().focusRequester(focus).testTag("list-cancel"),
            )
            MulberryButton(
                stringResource(if (editor.deleting) Res.string.common_delete else Res.string.list_editor_discard), confirm,
                Modifier.fillMaxWidth().testTag(if (editor.deleting) "list-confirm-delete" else "list-discard"),
                priority = ButtonPriority.DestructiveText,
            )
        }
    }
    if (interactive) LaunchedEffect(Unit) { focus.requestFocus() }
}
