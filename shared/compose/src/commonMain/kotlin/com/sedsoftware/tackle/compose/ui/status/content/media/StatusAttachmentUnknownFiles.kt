package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.utils.extension.openableUrl
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_file
import tackle.shared.compose.generated.resources.status_file_unavailable
import tackle.shared.compose.generated.resources.status_named_file_unavailable
import tackle.shared.compose.generated.resources.status_open_file

@Composable
internal fun StatusAttachmentUnknownFiles(
    attachments: List<IndexedValue<MediaAttachment>>,
    onFileClick: (MediaAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier.padding(top = TackleSpacing.postBlock).clip(TackleShapes.media)
            .border(1.dp, colors.outlineVariant, TackleShapes.media),
    ) {
        attachments.forEachIndexed { position, (index, item) ->
            if (position > 0) HorizontalDivider()
            val available = item.openableUrl != null
            val label = when {
                available -> item.description.ifBlank { stringResource(Res.string.status_file, index + 1) }
                item.description.isBlank() -> stringResource(Res.string.status_file_unavailable, index + 1)
                else -> stringResource(Res.string.status_named_file_unavailable, item.description)
            }
            val tint = if (available) colors.onSurface else colors.onSurfaceVariant
            Row(
                modifier = Modifier.fillMaxWidth().clickable(
                    enabled = available,
                    role = Role.Button,
                    onClickLabel = if (available) stringResource(Res.string.status_open_file, index + 1) else null,
                ) { if (available) onFileClick(item) }
                    .heightIn(min = TackleSpacing.minimumTarget).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AtlasGlyph(AtlasIcon.EDITOR_FILE_UNKNOWN, tint = tint)
                Text(label, Modifier.weight(1f), color = tint, style = MaterialTheme.typography.bodyMedium)
                if (available) AtlasGlyph(AtlasIcon.MATERIAL_OPEN_IN_NEW, Modifier.size(16.dp), tint = colors.primary)
            }
        }
    }
}
