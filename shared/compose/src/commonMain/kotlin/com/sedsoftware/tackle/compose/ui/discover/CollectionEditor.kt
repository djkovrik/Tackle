package com.sedsoftware.tackle.compose.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryAboutField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftDialog
import com.sedsoftware.tackle.compose.ui.editor.EditorDraftSheet
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Feedback
import com.sedsoftware.tackle.discover.collections.CollectionsComponent.Model
import com.sedsoftware.tackle.domain.model.CollectionDraft
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.collections_check
import tackle.shared.compose.generated.resources.collections_checking
import tackle.shared.compose.generated.resources.collections_count
import tackle.shared.compose.generated.resources.collections_description
import tackle.shared.compose.generated.resources.collections_discard
import tackle.shared.compose.generated.resources.collections_discard_note
import tackle.shared.compose.generated.resources.collections_discard_title
import tackle.shared.compose.generated.resources.collections_discoverable
import tackle.shared.compose.generated.resources.collections_excess
import tackle.shared.compose.generated.resources.collections_link
import tackle.shared.compose.generated.resources.collections_link_hint
import tackle.shared.compose.generated.resources.collections_name
import tackle.shared.compose.generated.resources.collections_paused
import tackle.shared.compose.generated.resources.collections_verify
import tackle.shared.compose.generated.resources.collections_possible
import tackle.shared.compose.generated.resources.collections_uncertain
import tackle.shared.compose.generated.resources.collections_required
import tackle.shared.compose.generated.resources.collections_resumed
import tackle.shared.compose.generated.resources.collections_save
import tackle.shared.compose.generated.resources.collections_saving
import tackle.shared.compose.generated.resources.collections_sensitive
import tackle.shared.compose.generated.resources.collections_sensitive_hint
import tackle.shared.compose.generated.resources.collections_stay
import tackle.shared.compose.generated.resources.collections_submit
import tackle.shared.compose.generated.resources.collections_visibility
import tackle.shared.compose.generated.resources.collections_write_failed
import tackle.shared.compose.generated.resources.common_retry

private typealias EditField = ((CollectionDraft) -> CollectionDraft) -> Unit

private fun CollectionsComponent.submit(model: Model) {
    val draft = model.draft ?: return
    if (model != this.model.value || !model.canEdit || !model.validDraft) return
    if (model.selected == null) onCreate(draft) else onUpdate(draft)
}

@Composable
internal fun SaveCollection(component: CollectionsComponent, model: Model) {
    MulberryButton(
        stringResource(if (model.selected == null) Res.string.collections_submit else Res.string.collections_save),
        { component.submit(model) }, Modifier.testTag("collection.save"), ButtonSize.Compact, ButtonPriority.Text,
        enabled = model.canEdit && model.validDraft,
    )
}

@Composable
internal fun Editor(component: CollectionsComponent, model: Model, draft: CollectionDraft, back: FocusRequester) {
    val scroll = rememberScrollState()
    val name = remember { FocusRequester() }
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(model.discardRequest) {
        if (confirming && model.discardRequest == null) back.requestFocus()
        confirming = model.discardRequest != null
    }
    LaunchedEffect(model.feedback, model.busy, model.inputPaused, model.unconfirmed) {
        if (model.feedback == Feedback.RESUMED) name.requestFocus()
        val interrupted = model.inputPaused || model.unconfirmed != null
        if (model.busy || model.feedback != null || interrupted) scroll.scrollTo(0)
    }
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        EditorNotice(component, model)
        val edit: EditField = { change ->
            val current = component.model.value
            if (current.editorInstance == model.editorInstance && current.detailId == model.detailId) {
                current.draft?.let { component.onEdit(change(it)) }
            }
        }
        DraftFields(model, draft, name, edit)
        Visibility(model.canEdit, draft, edit)
    }
    model.discardRequest?.let { request ->
        key(request) {
            val stay = { if (component.model.value.discardRequest === request) component.onKeepEditing() }
            EditorDraftDialog(stay) {
                CollectionDiscard(stay) {
                    if (component.model.value.discardRequest === request) component.onDiscard()
                }
            }
        }
    }
}

@Composable
internal fun CollectionDiscard(stay: () -> Unit, discard: () -> Unit) {
    val focus = remember { FocusRequester() }
    EditorDraftSheet(stringResource(Res.string.collections_discard_title), stay) {
        Text(stringResource(Res.string.collections_discard_note))
        MulberryButton(
            stringResource(Res.string.collections_stay), stay,
            Modifier.fillMaxWidth().focusRequester(focus).testTag("collection.stay"),
        )
        MulberryButton(
            stringResource(Res.string.collections_discard), discard, Modifier.fillMaxWidth().testTag("collection.discard"),
            priority = ButtonPriority.DestructiveText,
        )
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

@Composable
private fun EditorNotice(component: CollectionsComponent, model: Model) {
    when {
        model.busy -> MulberryMessage(
            stringResource(if (model.inputPaused) Res.string.collections_checking else Res.string.collections_saving), MessageKind.Info,
        )
        model.inputPaused -> MulberryMessage(
            stringResource(Res.string.collections_paused), MessageKind.Error,
            action = MessageAction(stringResource(Res.string.collections_check)) {
                if (component.model.value == model) component.onRetry()
            },
        )
        model.unconfirmed != null -> MulberryMessage(
            stringResource(if (model.possibleDuplicate) Res.string.collections_possible else Res.string.collections_uncertain),
            MessageKind.Error, action = MessageAction(stringResource(Res.string.collections_verify)) {
                if (component.model.value == model) component.onRetry()
            },
        )
        model.feedback == Feedback.SAVE_FAILED -> MulberryMessage(
            stringResource(Res.string.collections_write_failed), MessageKind.Error,
            action = MessageAction(stringResource(Res.string.common_retry)) { component.submit(model) },
        )
        model.feedback == Feedback.RESUMED -> MulberryMessage(stringResource(Res.string.collections_resumed), MessageKind.Info)
    }
}

@Composable
private fun DraftFields(model: Model, draft: CollectionDraft, name: FocusRequester, edit: EditField) =
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        var touched by remember { mutableStateOf(false) }
        val required = draft.name.isBlank()
        val excess = stringResource(Res.string.collections_excess)
        val hint = when {
            model.nameLength > CollectionsComponent.MAX_NAME -> excess
            required -> stringResource(Res.string.collections_required)
            else -> null
        }
        val invalid = hint != null && (touched || draft.name.isNotEmpty())
        Column {
            val count = stringResource(Res.string.collections_count, model.nameLength, CollectionsComponent.MAX_NAME)
            MulberryTextField(
                draft.name,
                {
                    touched = true
                    edit { current -> current.copy(name = it) }
                },
                stringResource(Res.string.collections_name),
                Modifier.focusRequester(name).testTag("collection.name").semantics { stateDescription = count },
                readOnly = !model.canEdit, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                errorMessage = if (invalid) hint else null, showErrorText = false,
            )
            Counter(count, hint, invalid)
        }
        Column {
            val count = stringResource(Res.string.collections_count, model.descriptionLength, CollectionsComponent.MAX_DESCRIPTION)
            val label = stringResource(Res.string.collections_description)
            val over = model.descriptionLength > CollectionsComponent.MAX_DESCRIPTION
            MulberryAboutField(
                draft.description, { edit { current -> current.copy(description = it) } }, label,
                Modifier.testTag("collection.description").semantics {
                    contentDescription = label
                    stateDescription = count
                    if (over) error(excess)
                },
                readOnly = !model.canEdit, invalid = over,
            )
            Counter(count, if (over) excess else null, over)
        }
    }

@Composable
private fun Counter(count: String, hint: String?, invalid: Boolean) {
    val colors = MaterialTheme.colorScheme
    val tone = if (invalid) colors.error else colors.onSurfaceVariant
    val style = MaterialTheme.typography.bodySmall
    Row(Modifier.fillMaxWidth().padding(4.dp), Arrangement.spacedBy(8.dp)) {
        Text(hint.orEmpty(), Modifier.weight(1f), style = style, color = tone)
        Text(count, style = style, color = tone)
    }
}

@Composable
private fun Visibility(enabled: Boolean, draft: CollectionDraft, edit: EditField) =
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.selectableGroup()) {
            Text(
                stringResource(Res.string.collections_visibility), Modifier.semantics { heading() },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MulberryChoice(
                stringResource(Res.string.collections_link), ChoiceKind.Radio, !draft.discoverable,
                { edit { current -> current.copy(discoverable = false) } }, Modifier.testTag("collection.link"), enabled,
                supportingText = stringResource(Res.string.collections_link_hint),
            )
            MulberryChoice(
                stringResource(Res.string.collections_discoverable), ChoiceKind.Radio, draft.discoverable,
                { edit { current -> current.copy(discoverable = true) } }, Modifier.testTag("collection.listed"), enabled,
            )
        }
        MulberryChoice(
            stringResource(Res.string.collections_sensitive), ChoiceKind.Switch, draft.sensitive,
            { edit { current -> current.copy(sensitive = it) } }, Modifier.testTag("collection.sensitive"), enabled,
            supportingText = stringResource(Res.string.collections_sensitive_hint),
        )
    }
