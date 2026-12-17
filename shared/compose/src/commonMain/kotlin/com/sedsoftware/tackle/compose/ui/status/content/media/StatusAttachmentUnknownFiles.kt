package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.utils.extension.openableUrl
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_file_unavailable
import tackle.shared.compose.generated.resources.status_open_file

@Composable
internal fun StatusAttachmentUnknownFiles(
    attachments: List<MediaAttachment>,
    onFileClick: (MediaAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        attachments.forEachIndexed { index, item ->
            if (item.openableUrl != null) {
                OutlinedButton(
                    onClick = { onFileClick(item) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(Res.string.status_open_file, index + 1))
                }
            } else {
                Text(
                    text = stringResource(Res.string.status_file_unavailable, index + 1),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
    }
}
