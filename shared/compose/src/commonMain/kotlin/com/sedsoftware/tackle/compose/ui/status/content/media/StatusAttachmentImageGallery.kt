package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.domain.model.MediaAttachment
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_photo_more
import tackle.shared.compose.generated.resources.status_photo_position

private const val MOSAIC_RATIO = 16f / 10f
private const val PREVIEW_COUNT = 4
private const val ASYMMETRIC_COUNT = 3

@Composable
internal fun StatusAttachmentImageGallery(
    photos: List<IndexedValue<MediaAttachment>>,
    attachmentCount: Int,
    onImageClick: (MediaAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val gap = Arrangement.spacedBy(TackleSpacing.step)
    val frame = modifier.fillMaxWidth().aspectRatio(MOSAIC_RATIO)
    val tile: @Composable (Int, Modifier) -> Unit = { index, bounds ->
        val (originalIndex, photo) = photos[index]
        val remaining = if (index == PREVIEW_COUNT - 1) photos.size - PREVIEW_COUNT else 0
        val position = stringResource(Res.string.status_photo_position, originalIndex + 1, attachmentCount)
        val more = if (remaining > 0) stringResource(Res.string.status_photo_more, remaining) else ""
        StatusAttachmentImageGalleryItem(
            photo = photo,
            name = listOf(position, more, photo.description).filter { it.isNotBlank() }.joinToString(" "),
            remaining = remaining,
            onClick = { onImageClick(photo) },
            modifier = bounds,
        )
    }

    if (photos.size == ASYMMETRIC_COUNT) {
        Row(frame, horizontalArrangement = gap) {
            tile(0, Modifier.weight(1f).fillMaxSize())
            Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = gap) {
                tile(1, Modifier.weight(1f).fillMaxSize())
                tile(2, Modifier.weight(1f).fillMaxSize())
            }
        }
    } else {
        Column(frame, verticalArrangement = gap) {
            repeat(minOf(photos.size, PREVIEW_COUNT) / 2) { row ->
                Row(Modifier.weight(1f).fillMaxSize(), horizontalArrangement = gap) {
                    tile(row * 2, Modifier.weight(1f).fillMaxSize())
                    tile(row * 2 + 1, Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}
