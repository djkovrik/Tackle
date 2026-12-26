package com.sedsoftware.tackle.compose.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.editor.child.warning.EditorWarningContent
import com.sedsoftware.tackle.editor.EditComponent
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_add_warning
import tackle.shared.compose.generated.resources.edit_body
import tackle.shared.compose.generated.resources.edit_discard
import tackle.shared.compose.generated.resources.edit_discard_note
import tackle.shared.compose.generated.resources.edit_discard_title
import tackle.shared.compose.generated.resources.edit_load_failed
import tackle.shared.compose.generated.resources.edit_loading
import tackle.shared.compose.generated.resources.edit_poll_locked
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.edit_save_failed
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.edit_sensitive
import tackle.shared.compose.generated.resources.edit_title
import tackle.shared.compose.generated.resources.edit_unavailable
import tackle.shared.compose.generated.resources.editor_remaining
import tackle.shared.compose.generated.resources.editor_remove
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.window_close_stay

@Composable
internal fun EditContent(component: EditComponent, initiallyExpanded: Boolean = false) = MulberryTheme {
    val model by component.model.subscribeAsState()
    key(component) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.systemBarsPadding().imePadding().onPreviewKeyEvent {
                    if (it.key == Key.Escape || it.key == Key.Back) {
                        if (it.type == KeyEventType.KeyUp) component.onBack()
                        true
                    } else false
                },
            ) {
                EditHeader(component, model)
                when {
                    model.loading -> MulberryLoading(stringResource(Res.string.edit_loading), StatePlacement.Embedded)
                    model.loadFailed && model.unavailable -> MulberryMessage(
                        stringResource(Res.string.edit_unavailable), MessageKind.Error,
                        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                    )
                    model.loadFailed -> MulberryFailure(
                        stringResource(Res.string.edit_load_failed), "",
                        MessageAction(stringResource(Res.string.common_retry), component::onRetry), StatePlacement.Screen,
                    )
                    else -> EditForm(component, model, initiallyExpanded)
                }
            }
        }
        if (model.confirmingDiscard) {
            val request = model.discardRequest
            key(request) {
                val stay = { if (component.model.value.discardRequest === request) component.onKeepEditing() }
                EditorDraftDialog(stay) {
                    EditDiscardDecision(stay) {
                        if (component.model.value.discardRequest === request) component.onDiscard()
                    }
                }
            }
        }
    }
}

@Composable
internal fun EditDiscardDecision(stay: () -> Unit, discard: () -> Unit) {
    val keep = remember { FocusRequester() }
    EditorDraftSheet(stringResource(Res.string.edit_discard_title), stay) {
        Text(stringResource(Res.string.edit_discard_note), style = MaterialTheme.typography.bodyMedium)
        MulberryButton(
            stringResource(Res.string.window_close_stay), stay,
            Modifier.fillMaxWidth().focusRequester(keep).testTag("edit:stay"),
        )
        MulberryButton(
            stringResource(Res.string.edit_discard), discard, Modifier.fillMaxWidth().testTag("edit:discard"),
            priority = ButtonPriority.DestructiveText,
        )
        LaunchedEffect(Unit) { keep.requestFocus() }
    }
}

@Composable
private fun EditHeader(component: EditComponent, model: EditComponent.Model) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val back = stringResource(Res.string.status_content_description_back)
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            component::onBack,
            Modifier.focusRequester(focus).tackleActionSize().testTag("edit:back").semantics { contentDescription = back },
            enabled = !model.saving,
        ) { AtlasGlyph(AtlasIcon.EDITOR_BACK) }
        Text(
            stringResource(Res.string.edit_title), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (!model.loading && !model.loadFailed) {
            MulberryButton(
                stringResource(if (model.saving) Res.string.edit_saving else Res.string.edit_save),
                component::onSave, Modifier.testTag("edit:save"), size = ButtonSize.Compact,
                enabled = model.canSave, loading = model.saving,
            )
        }
    }
}

@Composable
private fun EditForm(component: EditComponent, model: EditComponent.Model, initiallyExpanded: Boolean) {
    val readOnly = model.saving || model.pollLocked || model.unavailable
    val body = remember { FocusRequester() }
    val warning = remember { FocusRequester() }
    var warningVisible by remember { mutableStateOf(model.spoilerText.isNotEmpty()) }
    var focusWarning by remember { mutableStateOf(false) }
    val excess = model.remaining?.takeIf { it < 0 }?.let { pluralStringResource(Res.plurals.editor_remove, -it, -it) }
    val scroll = rememberScrollState()
    LaunchedEffect(model.saveFailed, model.pollLocked, model.unavailable) {
        if (model.saveFailed || model.pollLocked || model.unavailable) scroll.scrollTo(0)
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EditNotice(model)
        if (warningVisible) {
            EditorWarningContent(
                text = model.spoilerText, inputFocus = warning, readOnly = readOnly,
                onTextInput = component::onSpoilerChanged,
                onTextClear = {
                    component.onSpoilerChanged("")
                    warningVisible = false
                    body.requestFocus()
                },
            )
            LaunchedEffect(focusWarning) {
                if (focusWarning) warning.requestFocus()
                focusWarning = false
            }
        }
        val label = stringResource(Res.string.edit_body)
        BasicTextField(
            value = model.text,
            onValueChange = component::onTextChanged,
            readOnly = readOnly,
            minLines = 4,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth().focusRequester(body).testTag("edit:body").semantics {
                contentDescription = label
                if (excess != null) error(excess)
            }.padding(vertical = 8.dp),
            decorationBox = { input ->
                Box {
                    if (model.text.isEmpty()) Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    input()
                }
            },
        )
        model.remaining?.let { left ->
            val description = stringResource(Res.string.editor_remaining, left)
            Text(
                excess ?: left.toString(),
                Modifier.align(Alignment.End).testTag("edit:remaining").semantics { contentDescription = description },
                color = when {
                    excess != null -> MaterialTheme.colorScheme.error
                    left <= minOf(MAX_WARNING, (model.limit + TENTH - 1) / TENTH) -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (model.media.isNotEmpty() || model.pollOptions.isNotEmpty()) EditSummary(model, initiallyExpanded)
        if (!warningVisible && !readOnly) {
            MulberryButton(
                stringResource(Res.string.edit_add_warning), { warningVisible = true; focusWarning = true },
                Modifier.testTag("edit:add"), ButtonSize.Compact, ButtonPriority.Text, icon = AtlasIcon.EDITOR_ALERT,
            )
        }
        Row(
            Modifier.fillMaxWidth().testTag("edit:sensitive").toggleable(
                value = model.sensitive, enabled = !readOnly, role = Role.Switch, onValueChange = component::onSensitiveChanged,
            ).tackleActionSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.edit_sensitive), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(checked = model.sensitive, onCheckedChange = null, enabled = !readOnly)
        }
    }
}

@Composable
private fun EditNotice(model: EditComponent.Model) {
    val notice = when {
        model.unavailable -> Res.string.edit_unavailable
        model.pollLocked -> Res.string.edit_poll_locked
        model.saveFailed -> Res.string.edit_save_failed
        else -> null
    }
    if (notice != null) MulberryMessage(stringResource(notice), MessageKind.Error)
}

private const val MAX_WARNING = 50L
private const val TENTH = 10L
