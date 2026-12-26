package com.sedsoftware.tackle.compose.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.EditComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.edit_media_summary
import tackle.shared.compose.generated.resources.edit_poll_summary
import tackle.shared.compose.generated.resources.editor_attachment_audio
import tackle.shared.compose.generated.resources.editor_attachment_image
import tackle.shared.compose.generated.resources.editor_attachment_unknown
import tackle.shared.compose.generated.resources.editor_attachment_video
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded

@Composable
internal fun EditSummary(model: EditComponent.Model, initiallyExpanded: Boolean) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
    Surface(shape = TackleShapes.media, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().testTag("edit:summary").semantics { stateDescription = state }
                .clickable(role = Role.Button) { expanded = !expanded }.tackleActionSize().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val title = if (model.media.isEmpty()) {
                AtlasGlyph(AtlasIcon.EDITOR_CHART)
                stringResource(Res.string.edit_poll_summary)
            } else {
                if (model.sensitive) {
                    AtlasGlyph(AtlasIcon.EDITOR_ATTACHMENT)
                } else {
                    model.media.take(2).forEach { MediaThumbnail(it, Modifier.size(36.dp)) }
                }
                stringResource(Res.string.edit_media_summary, model.media.size)
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            AtlasGlyph(if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE)
        }
    }
    if (expanded) {
        model.pollOptions.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        model.media.forEach { media ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MediaThumbnail(media, Modifier.size(88.dp))
                val type = when (media.type) {
                    MediaAttachmentType.IMAGE, MediaAttachmentType.GIF -> Res.string.editor_attachment_image
                    MediaAttachmentType.GIFV, MediaAttachmentType.VIDEO -> Res.string.editor_attachment_video
                    MediaAttachmentType.AUDIO -> Res.string.editor_attachment_audio
                    MediaAttachmentType.UNKNOWN -> Res.string.editor_attachment_unknown
                }
                val description = media.description.takeIf { it.isNotBlank() }
                Text(listOfNotNull(stringResource(type), description).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun MediaThumbnail(media: MediaAttachment, modifier: Modifier = Modifier) {
    if (media.previewUrl.isBlank()) {
        AtlasGlyph(AtlasIcon.EDITOR_ATTACHMENT)
    } else {
        TackleImage(
            imageUrl = media.previewUrl, imageParams = TackleImageParams(media.blurhash, 1f), contentDescription = null,
            modifier = modifier.clip(TackleShapes.control), contentScale = ContentScale.Crop,
        )
    }
}
