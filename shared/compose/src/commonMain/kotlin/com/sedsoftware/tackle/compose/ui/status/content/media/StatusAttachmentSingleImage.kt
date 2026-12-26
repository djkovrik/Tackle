package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.ui.alternatetext.alternateTextAction
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.displayRatio
import com.sedsoftware.tackle.compose.ui.status.StatusContentLabel
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachmentFocus
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.reading_hide_media
import tackle.shared.compose.generated.resources.status_image_alt
import tackle.shared.compose.generated.resources.status_open_image
import tackle.shared.compose.generated.resources.status_photo_position
import tackle.shared.compose.generated.resources.status_read_alt
import tackle.shared.compose.generated.resources.status_sensitive_hide
import kotlin.math.roundToInt

private const val MIN_RATIO = 4f / 5f

@Composable
internal fun StatusPhotos(
    photos: List<IndexedValue<MediaAttachment>>,
    attachmentCount: Int,
    onImageClick: (MediaAttachment) -> Unit,
    onRead: (() -> Unit)?,
    onHide: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(TackleShapes.media)) {
        if (photos.size == 1) {
            val (index, photo) = photos.single()
            val name = if (attachmentCount == 1) {
                photo.description.ifBlank { stringResource(Res.string.status_open_image) }
            } else {
                val position = stringResource(Res.string.status_photo_position, index + 1, attachmentCount)
                "$position ${photo.description}".trimEnd()
            }
            StatusAttachmentSingleImage(photo, name, onImageClick)
        } else {
            StatusAttachmentImageGallery(photos, attachmentCount, onImageClick)
        }
        if (onRead != null) {
            MediaAction(
                stringResource(Res.string.status_image_alt), stringResource(Res.string.status_read_alt),
                Alignment.BottomStart, onRead, description = true,
            )
        }
        if (onHide != null) {
            MediaAction(
                stringResource(Res.string.status_sensitive_hide), stringResource(Res.string.reading_hide_media),
                Alignment.TopEnd, onHide,
            )
        }
    }
}

@Composable
internal fun BoxScope.MediaAction(text: String, label: String, alignment: Alignment, onClick: () -> Unit, description: Boolean = false) {
    val ripple = rememberActionRipple()
    val action = if (description) {
        Modifier.alternateTextAction(ripple.source, onClick)
    } else {
        Modifier.clickable(ripple.source, null, role = Role.Button, onClick = onClick)
    }
    Box(
        modifier = Modifier.align(alignment)
            .then(action)
            .semantics { contentDescription = label }
            .tackleActionSize().padding(horizontal = TackleSpacing.step),
        contentAlignment = Alignment.Center,
    ) {
        Box {
            StatusContentLabel(text = text)
            Box(Modifier.matchParentSize().then(ripple.indication(MaterialTheme.shapes.extraSmall)))
        }
    }
}

@Composable
private fun StatusAttachmentSingleImage(photo: MediaAttachment, name: String, onImageClick: (MediaAttachment) -> Unit) {
    val meta = photo.meta
    val original = meta?.original
    val ratio = when {
        original != null && original.width > 0 && original.height > 0 -> original.width.toFloat() / original.height
        original != null && original.aspect.isFinite() && original.aspect > 0f -> original.aspect
        meta != null && meta.width > 0 && meta.height > 0 -> meta.width.toFloat() / meta.height
        meta != null && meta.aspect.isFinite() && meta.aspect > 0f -> meta.aspect
        else -> photo.displayRatio
    }
    val crop = ratio < MIN_RATIO
    StatusAttachmentImageGalleryItem(
        photo = photo,
        name = name,
        onClick = { onImageClick(photo) },
        contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
        alignment = if (crop) PhotoFocus(photo.meta?.focus) else Alignment.Center,
        modifier = Modifier.fillMaxWidth().layout { measurable, constraints ->
            val width = constraints.maxWidth
            val height = (width / ratio.coerceAtLeast(MIN_RATIO)).roundToInt()
                .coerceAtLeast(TackleSpacing.minimumTarget.roundToPx())
                .coerceIn(constraints.minHeight, constraints.maxHeight)
            val placeable = measurable.measure(Constraints.fixed(width, height))
            layout(width, height) { placeable.place(0, 0) }
        },
    )
}

// Mastodon uses Cartesian coordinates. Align the scaled image in physical pixels,
// centering the focus where possible without exposing space beyond either edge.
private data class PhotoFocus(val focus: MediaAttachmentFocus?) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset =
        IntOffset(
            offset(space.width, size.width, focus?.x ?: 0f),
            offset(space.height, size.height, -(focus?.y ?: 0f)),
        )

    private fun offset(frame: Int, image: Int, coordinate: Float): Int {
        if (image <= frame) return (frame - image) / 2
        val point = if (coordinate.isFinite()) coordinate.coerceIn(-1f, 1f) else 0f
        return ((frame - image * (1f + point)) / 2f).roundToInt().coerceIn(frame - image, 0)
    }
}
