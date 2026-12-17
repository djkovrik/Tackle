package com.sedsoftware.tackle.compose.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.root.HistoryComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_attachment_audio
import tackle.shared.compose.generated.resources.editor_attachment_image
import tackle.shared.compose.generated.resources.editor_attachment_unknown
import tackle.shared.compose.generated.resources.editor_attachment_video
import tackle.shared.compose.generated.resources.history_close
import tackle.shared.compose.generated.resources.history_empty
import tackle.shared.compose.generated.resources.history_error
import tackle.shared.compose.generated.resources.history_latest
import tackle.shared.compose.generated.resources.history_original
import tackle.shared.compose.generated.resources.history_sensitive
import tackle.shared.compose.generated.resources.history_title
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show

@Composable
internal fun HistoryContent(component: HistoryComponent) {
    val model by component.model.subscribeAsState()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.history_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(onClick = component::onDismiss) {
                Text(stringResource(Res.string.history_close))
            }
        }
        when {
            model.loading -> CircularProgressIndicator()
            model.failed -> {
                Text(stringResource(Res.string.history_error))
                TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
            }
            model.edits.isEmpty() -> Text(stringResource(Res.string.history_empty))
            else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                itemsIndexed(model.edits) { index, edit ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
                    val date = when (index) {
                        0 -> "${stringResource(Res.string.history_latest)} · ${edit.createdAtPretty}"
                        model.edits.lastIndex -> "${stringResource(Res.string.history_original)} · ${edit.createdAtPretty}"
                        else -> edit.createdAtPretty
                    }
                    Revision(edit, date)
                }
            }
        }
    }
}

@Composable
private fun Revision(edit: StatusEdit, date: String) {
    val warned = edit.sensitive || edit.spoilerText.isNotBlank()
    var expanded by rememberSaveable(edit) { mutableStateOf(!warned) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = date,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.semantics { heading() },
        )
        if (warned) {
            Text(edit.spoilerText.ifBlank { stringResource(Res.string.history_sensitive) })
            TextButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) Res.string.status_sensitive_hide else Res.string.status_sensitive_show))
            }
        }
        if (expanded) {
            if (edit.contentAsPlainText.isNotBlank()) Text(edit.contentAsPlainText)
            edit.pollOptions.forEach { Text("• $it") }
            edit.mediaAttachments.forEach { RevisionAttachment(it) }
        }
    }
}

@Composable
private fun RevisionAttachment(media: MediaAttachment) {
    val title = when (media.type) {
        MediaAttachmentType.IMAGE, MediaAttachmentType.GIF -> Res.string.editor_attachment_image
        MediaAttachmentType.GIFV, MediaAttachmentType.VIDEO -> Res.string.editor_attachment_video
        MediaAttachmentType.AUDIO -> Res.string.editor_attachment_audio
        MediaAttachmentType.UNKNOWN -> Res.string.editor_attachment_unknown
    }
    val preview = media.previewUrl.ifBlank { if (media.type == MediaAttachmentType.IMAGE) media.url else "" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (preview.isNotBlank()) {
            TackleImage(
                imageUrl = preview,
                imageParams = null,
                contentDescription = stringResource(title),
                modifier = Modifier.fillMaxWidth().height(160.dp),
            )
        } else {
            Text(stringResource(title))
        }
        if (media.description.isNotBlank()) Text(media.description, style = MaterialTheme.typography.bodySmall)
    }
}
