package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MessageKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryAboutField
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryMessage
import com.sedsoftware.tackle.compose.designsystem.control.MulberryTextField
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.main_tab_profile
import tackle.shared.compose.generated.resources.profile_bio
import tackle.shared.compose.generated.resources.profile_close
import tackle.shared.compose.generated.resources.profile_collections_consent
import tackle.shared.compose.generated.resources.profile_discard
import tackle.shared.compose.generated.resources.profile_discard_action
import tackle.shared.compose.generated.resources.profile_discover
import tackle.shared.compose.generated.resources.profile_display
import tackle.shared.compose.generated.resources.profile_edit
import tackle.shared.compose.generated.resources.profile_failed
import tackle.shared.compose.generated.resources.profile_load_failed
import tackle.shared.compose.generated.resources.profile_loading
import tackle.shared.compose.generated.resources.profile_no
import tackle.shared.compose.generated.resources.profile_refresh
import tackle.shared.compose.generated.resources.profile_reload
import tackle.shared.compose.generated.resources.profile_saved
import tackle.shared.compose.generated.resources.profile_unconfirmed
import tackle.shared.compose.generated.resources.profile_unknown
import tackle.shared.compose.generated.resources.profile_yes

@Composable
internal fun ProfileEditorContent(editor: ProfileEditorComponent, model: Model, modifier: Modifier = Modifier) {
    val focus = remember(editor) { EditorFocus() }
    var active by remember(editor) { mutableStateOf(true) }
    DisposableEffect(editor) { onDispose { active = false } }
    fun current() = active && editor.model.value == model
    fun close() {
        if (current()) editor.onClose()
    }
    Column(
        modifier.fillMaxSize().imePadding().onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                close()
                true
            } else false
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            EditorBar(model, ::close) { if (current()) editor.onSave() }
            key(model.attempt) {
                ProfileFeedback(model) { if (current()) editor.onRetry() }
            }
            model.profile?.let { profile ->
                EditorForm(editor, model, profile, focus) { edit ->
                    val latest = editor.model.value
                    if (active && !model.readOnly && model.attempt == latest.attempt) {
                        latest.profile?.let { editor.onChange(edit(it)) }
                    }
                }
            }
        }
    }
    if (model.confirmDiscard) {
        ConfirmProfileAction(
            stringResource(Res.string.profile_edit),
            stringResource(Res.string.profile_discard),
            stringResource(Res.string.profile_discard_action),
            { if (current()) editor.onKeepEditing() },
            { if (current()) editor.onDiscard() },
        )
    }
    LaunchedEffect(model.confirmDiscard) {
        if (model.confirmDiscard) focus.restore = true
        else if (focus.restore) {
            focus.restore = false
            focus.last?.requestFocus()
        }
    }
}

internal class EditorFocus {
    var last: FocusRequester? = null
    var restore = false

    @Composable
    fun input(): Modifier {
        val requester = remember { FocusRequester() }
        DisposableEffect(requester) { onDispose { if (last === requester) last = null } }
        return Modifier.focusRequester(requester).onFocusChanged { if (it.isFocused) last = requester }
    }
}

@Composable
private fun EditorBar(model: Model, close: () -> Unit, save: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = close, enabled = !model.saving, modifier = Modifier.testTag("editor.close")) {
            Icon(Icons.Default.Close, stringResource(Res.string.profile_close))
        }
        Text(
            stringResource(Res.string.main_tab_profile),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (!model.busy && !model.failed) {
            MulberryButton(
                stringResource(Res.string.edit_save), save, Modifier.testTag("editor.save"),
                size = ButtonSize.Compact, enabled = model.canSave,
            )
        }
    }
    HorizontalDivider()
}

@Composable
private fun EditorForm(
    editor: ProfileEditorComponent,
    model: Model,
    profile: EditableProfile,
    focus: EditorFocus,
    change: ((EditableProfile) -> EditableProfile) -> Unit,
) {
    val fields = rememberProfileFields(editor, model)
    Column {
        Column(Modifier.weight(1f).fillMaxWidth().testTag("editor.scroll").verticalScroll(rememberScrollState())) {
            ProfileImages(editor, model, profile)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                MulberryTextField(
                    profile.displayName, { text -> change { it.copy(displayName = text) } },
                    stringResource(Res.string.profile_display),
                    modifier = focus.input().testTag("editor.name"), readOnly = model.readOnly,
                )
                MulberryAboutField(
                    value = profile.note,
                    onValueChange = { text -> change { it.copy(note = text) } },
                    label = stringResource(Res.string.profile_bio),
                    readOnly = model.readOnly,
                    modifier = focus.input().fillMaxWidth().testTag("editor.bio"),
                )
                ProfileFields(editor, model, focus, state = fields)
                Discovery(profile.discoverable, !model.readOnly, model.supportsCollections) { value ->
                    change { it.copy(discoverable = value) }
                }
            }
        }
        ProfileFieldUndo(editor, model, fields)
    }
}

@Composable
private fun ProfileFeedback(model: Model, onRetry: () -> Unit) {
    var showSaved by remember(model.saved) { mutableStateOf(model.saved) }
    if (showSaved && !LocalInspectionMode.current) {
        LaunchedEffect(Unit) {
            delay(SAVED_DURATION)
            showSaved = false
        }
    }
    val message = when {
        model.checkingReceipt && model.failed -> Res.string.profile_unconfirmed
        model.busy && (model.profile == null || model.refreshing) -> Res.string.profile_loading
        model.busy -> Res.string.edit_saving
        model.refreshFailed -> Res.string.profile_refresh
        model.failed && model.profile == null -> Res.string.profile_load_failed
        model.failed -> Res.string.profile_failed
        showSaved -> Res.string.profile_saved
        else -> return
    }
    val action = if (model.failed) {
        val label = if (model.refreshFailed || model.checkingReceipt) Res.string.profile_reload else Res.string.common_retry
        MessageAction(stringResource(label), onRetry)
    } else null
    val kind = when {
        model.failed -> MessageKind.Error
        showSaved -> MessageKind.Success
        else -> MessageKind.Info
    }
    MulberryMessage(stringResource(message), kind, Modifier.testTag("editor.feedback"), action)
}

private const val SAVED_DURATION = 3_000L

@Composable
private fun ConfirmProfileAction(title: String, message: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val cancel = remember { FocusRequester() }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }
    fun dismiss() {
        if (active) {
            active = false
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = ::dismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            MulberryButton(action, {
                if (active) {
                    active = false
                    onConfirm()
                }
            }, priority = ButtonPriority.DestructiveText)
        },
        dismissButton = {
            TextButton(onClick = ::dismiss, modifier = Modifier.focusRequester(cancel).onPreviewKeyEvent {
                if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                    dismiss()
                    true
                } else false
            }) { Text(stringResource(Res.string.common_cancel)) }
            LaunchedEffect(Unit) { cancel.requestFocus() }
        },
    )
}

@Composable
private fun Discovery(value: Boolean?, enabled: Boolean, supportsCollections: Boolean, onChange: (Boolean) -> Unit) {
    val title: @Composable () -> Unit = {
        Text(stringResource(Res.string.profile_discover))
        if (supportsCollections) {
            Text(
                stringResource(Res.string.profile_collections_consent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (value != null) {
        Row(
            Modifier.fillMaxWidth().testTag("editor.discovery").toggleable(value, enabled, Role.Switch, onChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) { title() }
            Switch(value, onCheckedChange = null, enabled = enabled)
        }
    } else {
        Column {
            title()
            Text(stringResource(Res.string.profile_unknown), style = MaterialTheme.typography.bodySmall)
            Row {
                TextButton(onClick = { onChange(true) }, enabled = enabled) { Text(stringResource(Res.string.profile_yes)) }
                TextButton(onClick = { onChange(false) }, enabled = enabled) { Text(stringResource(Res.string.profile_no)) }
            }
        }
    }
}
