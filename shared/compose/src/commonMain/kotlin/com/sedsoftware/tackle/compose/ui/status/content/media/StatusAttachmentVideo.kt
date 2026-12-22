package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.brys.compose.blurhash.BlurHashImage
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.extension.displayRatio
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.utils.extension.toVideoDuration
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.reading_hide_media
import tackle.shared.compose.generated.resources.status_image_alt
import tackle.shared.compose.generated.resources.status_image_gif
import tackle.shared.compose.generated.resources.status_play_video
import tackle.shared.compose.generated.resources.status_open_gif
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_video
import tackle.shared.compose.generated.resources.status_video_alt

private val markBackground = Color(0xCC101016)

@Composable
internal fun StatusAttachmentVideo(
    displayedAttachment: MediaAttachment,
    hasSensitiveContent: Boolean,
    onVideoClick: () -> Unit,
    onVideoAltClick: () -> Unit,
    onSensitiveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = displayedAttachment
    val action = when (item.type) {
        MediaAttachmentType.GIF, MediaAttachmentType.GIFV -> Res.string.status_open_gif
        else -> Res.string.status_play_video
    }
    val play = listOf(stringResource(action), item.description).filter(String::isNotBlank).joinToString(" · ")
    Box(modifier.mediaTransition(item.id).clip(TackleShapes.media)) {
        Box(
            Modifier.fillMaxWidth().heightIn(min = TackleSpacing.minimumTarget * 2)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(
                    if (item.type == MediaAttachmentType.GIF) Modifier.viewerOrigin(item.id, onVideoClick)
                    else Modifier.clickableOnce(onVideoClick)
                )
                .semantics {
                    role = Role.Button
                    contentDescription = play
                },
        ) {
            val frame = Modifier.fillMaxWidth().aspectRatio(item.displayRatio)
            when {
                item.previewUrl.isNotBlank() -> TackleImage(
                    imageUrl = item.previewUrl,
                    imageParams = TackleImageParams(blurhash = item.blurhash, ratio = item.displayRatio),
                    contentDescription = null,
                    modifier = frame,
                )
                item.blurhash.isNotBlank() -> BlurHashImage(hash = item.blurhash, contentDescription = "", modifier = frame)
                else -> Box(frame)
            }
            Row(
                Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    .background(markBackground, TackleShapes.control).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AtlasGlyph(AtlasIcon.STATUS_PLAY, Modifier.size(16.dp), tint = Color.White)
                Text(videoLabel(item), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
        if (item.description.isNotBlank()) {
            MediaAction(
                stringResource(Res.string.status_image_alt), stringResource(Res.string.status_video_alt),
                Alignment.BottomStart, onVideoAltClick,
            )
        }
        if (hasSensitiveContent) {
            MediaAction(
                stringResource(Res.string.status_sensitive_hide), stringResource(Res.string.reading_hide_media),
                Alignment.TopEnd, onSensitiveClick,
            )
        }
    }
}

@Composable
private fun videoLabel(item: MediaAttachment): String {
    if (item.type == MediaAttachmentType.GIF || item.type == MediaAttachmentType.GIFV) {
        return stringResource(Res.string.status_image_gif)
    }
    val seconds = listOfNotNull(item.meta?.original?.duration, item.meta?.duration).firstOrNull { it.isFinite() && it > 0f }
        ?: return stringResource(Res.string.status_video)
    return seconds.toVideoDuration().let { if (':' in it) it else "0:$it" }
}
