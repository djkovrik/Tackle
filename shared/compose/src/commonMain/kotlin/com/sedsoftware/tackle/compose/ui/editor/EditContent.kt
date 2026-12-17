package com.sedsoftware.tackle.compose.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.EditComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_title
import tackle.shared.compose.generated.resources.edit_save
import tackle.shared.compose.generated.resources.edit_body
import tackle.shared.compose.generated.resources.edit_sensitive
import tackle.shared.compose.generated.resources.edit_load_failed
import tackle.shared.compose.generated.resources.edit_save_failed
import tackle.shared.compose.generated.resources.edit_attachments
import tackle.shared.compose.generated.resources.edit_poll
import tackle.shared.compose.generated.resources.edit_poll_locked
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.editor_attachment_audio
import tackle.shared.compose.generated.resources.editor_attachment_image
import tackle.shared.compose.generated.resources.editor_attachment_unknown
import tackle.shared.compose.generated.resources.editor_attachment_video
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.editor_warning_hint
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun EditContent(component: EditComponent) {
    val model by component.model.subscribeAsState()
    TackleScreenTemplate(
        titleResource = Res.string.edit_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
        actions = {
            if (!model.loading && !model.loadFailed) {
                TackleButton(
                    text = stringResource(if (model.saving) Res.string.edit_saving else Res.string.edit_save),
                    enabled = model.canSave && !model.saving,
                    onClick = component::onSave,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.Center) {
            when {
                model.loading -> CircularProgressIndicator()
                model.loadFailed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(16.dp),
                ) {
                    Text(stringResource(Res.string.edit_load_failed))
                    TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
                }
                else -> EditForm(component, model)
            }
        }
    }
}

@Composable
private fun EditForm(component: EditComponent, model: EditComponent.Model) {
    val readOnly = model.saving || model.pollLocked
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (model.pollLocked || model.saveFailed) {
            Text(
                text = stringResource(if (model.pollLocked) Res.string.edit_poll_locked else Res.string.edit_save_failed),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TackleTextField(
                value = model.spoilerText,
                onValueChange = component::onSpoilerChanged,
                label = { Text(stringResource(Res.string.editor_warning_hint)) },
                readOnly = readOnly,
                modifier = Modifier.fillMaxWidth(),
            )
            TackleTextField(
                value = model.text,
                onValueChange = component::onTextChanged,
                label = { Text(stringResource(Res.string.edit_body)) },
                readOnly = readOnly,
                minLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().toggleable(
                    value = model.sensitive,
                    enabled = !readOnly,
                    role = Role.Switch,
                    onValueChange = component::onSensitiveChanged,
                ),
            ) {
                Text(stringResource(Res.string.edit_sensitive), modifier = Modifier.weight(1f))
                Switch(checked = model.sensitive, onCheckedChange = null, enabled = !readOnly)
            }
            if (model.media.isNotEmpty() || model.pollOptions.isNotEmpty()) RetainedContent(model)
        }
    }
}

@Composable
private fun RetainedContent(model: EditComponent.Model) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider()
        val title = if (model.media.isNotEmpty()) Res.string.edit_attachments else Res.string.edit_poll
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        model.media.forEach { media ->
            val type = when (media.type) {
                MediaAttachmentType.IMAGE, MediaAttachmentType.GIF -> Res.string.editor_attachment_image
                MediaAttachmentType.GIFV, MediaAttachmentType.VIDEO -> Res.string.editor_attachment_video
                MediaAttachmentType.AUDIO -> Res.string.editor_attachment_audio
                MediaAttachmentType.UNKNOWN -> Res.string.editor_attachment_unknown
            }
            val description = media.description.takeIf { it.isNotBlank() }
            Text(listOfNotNull(stringResource(type), description).joinToString(" · "))
        }
        model.pollOptions.forEach { option -> Text("• $option") }
    }
}
