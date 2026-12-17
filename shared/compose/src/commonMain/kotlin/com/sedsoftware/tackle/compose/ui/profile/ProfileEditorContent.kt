package com.sedsoftware.tackle.compose.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.ProfileEditorComponent.Model
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_delete
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.profile_add
import tackle.shared.compose.generated.resources.profile_avatar
import tackle.shared.compose.generated.resources.profile_bio
import tackle.shared.compose.generated.resources.profile_change
import tackle.shared.compose.generated.resources.profile_close
import tackle.shared.compose.generated.resources.profile_cover
import tackle.shared.compose.generated.resources.profile_delete
import tackle.shared.compose.generated.resources.profile_discard
import tackle.shared.compose.generated.resources.profile_discard_action
import tackle.shared.compose.generated.resources.profile_collections_consent
import tackle.shared.compose.generated.resources.profile_discover
import tackle.shared.compose.generated.resources.profile_display
import tackle.shared.compose.generated.resources.profile_edit
import tackle.shared.compose.generated.resources.profile_failed
import tackle.shared.compose.generated.resources.profile_fields
import tackle.shared.compose.generated.resources.profile_fields_limit
import tackle.shared.compose.generated.resources.profile_first
import tackle.shared.compose.generated.resources.profile_label
import tackle.shared.compose.generated.resources.profile_load_failed
import tackle.shared.compose.generated.resources.profile_loading
import tackle.shared.compose.generated.resources.profile_no
import tackle.shared.compose.generated.resources.profile_refresh
import tackle.shared.compose.generated.resources.profile_remove
import tackle.shared.compose.generated.resources.profile_replace
import tackle.shared.compose.generated.resources.profile_saved
import tackle.shared.compose.generated.resources.profile_unknown
import tackle.shared.compose.generated.resources.profile_unsupported
import tackle.shared.compose.generated.resources.profile_value
import tackle.shared.compose.generated.resources.profile_yes

@Composable
internal fun ProfileEditorContent(editor: ProfileEditorComponent, model: Model, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp)) form@{
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = editor::onClose, enabled = !model.busy || model.profile == null) {
                    Text(stringResource(Res.string.profile_close))
                }
                Text(
                    stringResource(Res.string.profile_edit),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
                Button(onClick = editor::onSave, enabled = model.dirty && !model.busy) {
                    Text(stringResource(Res.string.edit_save))
                }
            }
            ProfileFeedback(model, editor::onRetry)
            val profile = model.profile ?: return@form
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProfileImages(editor, model, profile)
                TackleTextField(
                    value = profile.displayName,
                    onValueChange = { editor.onChange(profile.copy(displayName = it)) },
                    label = { Text(stringResource(Res.string.profile_display)) },
                    singleLine = true,
                    enabled = !model.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                TackleTextField(
                    value = profile.note,
                    onValueChange = { editor.onChange(profile.copy(note = it)) },
                    label = { Text(stringResource(Res.string.profile_bio)) },
                    minLines = 2,
                    enabled = !model.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Discovery(profile.discoverable, !model.busy, model.supportsCollections) {
                    editor.onChange(profile.copy(discoverable = it))
                }
                ProfileFields(profile.fields, model.maxFields, !model.busy) { editor.onChange(profile.copy(fields = it)) }
            }
        }
    }
    if (model.confirmDiscard) {
        ConfirmProfileAction(
            stringResource(Res.string.profile_edit),
            stringResource(Res.string.profile_discard),
            stringResource(Res.string.profile_discard_action),
            editor::onKeepEditing,
            editor::onDiscard,
        )
    }
}

@Composable
private fun ProfileFeedback(model: Model, onRetry: () -> Unit) {
    val message = when {
        model.busy && model.profile == null -> Res.string.profile_loading
        model.busy -> Res.string.edit_saving
        model.refreshFailed -> Res.string.profile_refresh
        model.failed && model.profile == null -> Res.string.profile_load_failed
        model.failed -> Res.string.profile_failed
        model.saved -> Res.string.profile_saved
        else -> return
    }
    val error = model.failed || model.refreshFailed
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(message),
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (error && !model.busy) TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
    }
}

@Composable
private fun ProfileImages(editor: ProfileEditorComponent, model: Model, profile: EditableProfile) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val enabled = !model.busy && !model.dirty
        ProfilePicture(ProfileImage.AVATAR, profile.avatar, editor, enabled, model.canDelete)
        ProfilePicture(ProfileImage.HEADER, profile.header, editor, enabled, model.canDelete)
        val hint = when {
            model.dirty -> Res.string.profile_first
            !model.canDelete -> Res.string.profile_unsupported
            else -> return@Column
        }
        Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfilePicture(image: ProfileImage, url: String, editor: ProfileEditorComponent, enabled: Boolean, canDelete: Boolean) {
    val avatar = image == ProfileImage.AVATAR
    val title = stringResource(if (avatar) Res.string.profile_avatar else Res.string.profile_cover)
    val change = stringResource(Res.string.profile_change)
    val delete = stringResource(Res.string.common_delete)
    var upload by remember { mutableStateOf<PlatformFile?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val picker = if (LocalInspectionMode.current) null else rememberFilePickerLauncher(type = FileKitType.Image) { file: PlatformFile? ->
        upload = file
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val shape = Modifier.size(80.dp).clip(if (avatar) CircleShape else MaterialTheme.shapes.medium)
        if (url.isBlank()) {
            Box(shape.background(MaterialTheme.colorScheme.surfaceVariant))
        } else {
            TackleImage(
                imageUrl = url,
                imageParams = null,
                contentDescription = null,
                modifier = shape,
                contentScale = ContentScale.Crop,
            )
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Row {
                TextButton(
                    enabled = enabled,
                    onClick = { picker?.launch() },
                    modifier = Modifier.semantics { contentDescription = "$title, $change" },
                ) { Text(change) }
                if (canDelete && url.isNotBlank()) {
                    TextButton(
                        enabled = enabled,
                        onClick = { deleting = true },
                        modifier = Modifier.semantics { contentDescription = "$title, $delete" },
                    ) { Text(delete) }
                }
            }
        }
    }
    val file = upload
    if (file != null || deleting) {
        val dismiss = {
            deleting = false
            upload = null
        }
        ConfirmProfileAction(
            title,
            stringResource(if (file == null) Res.string.profile_delete else Res.string.profile_replace),
            stringResource(if (file == null) Res.string.common_delete else Res.string.profile_change),
            dismiss,
        ) {
            dismiss()
            if (file != null) editor.onUpload(image, file) else editor.onDelete(image)
        }
    }
}

@Composable
private fun ConfirmProfileAction(title: String, message: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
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
            Modifier.fillMaxWidth().toggleable(value, enabled, Role.Switch, onChange),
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

@Composable
private fun ProfileFields(fields: List<ProfileField>, maxFields: Int, enabled: Boolean, onChange: (List<ProfileField>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.profile_fields), style = MaterialTheme.typography.titleMedium)
        fields.forEachIndexed { index, field ->
            fun replace(updated: ProfileField) = onChange(fields.toMutableList().apply { set(index, updated) })
            Column {
                TackleTextField(
                    value = field.name,
                    onValueChange = { replace(field.copy(name = it)) },
                    label = { Text(stringResource(Res.string.profile_label, index + 1)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                TackleTextField(
                    value = field.value,
                    onValueChange = { replace(field.copy(value = it)) },
                    label = { Text(stringResource(Res.string.profile_value, index + 1)) },
                    singleLine = true,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                TextButton(onClick = { onChange(fields.toMutableList().apply { removeAt(index) }) }, enabled = enabled) {
                    Text(stringResource(Res.string.profile_remove, index + 1))
                }
            }
        }
        if (fields.size < maxFields) {
            OutlinedButton(onClick = { onChange(fields + ProfileField()) }, enabled = enabled) {
                Text(stringResource(Res.string.profile_add))
            }
        } else {
            Text(
                stringResource(Res.string.profile_fields_limit, maxFields),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
