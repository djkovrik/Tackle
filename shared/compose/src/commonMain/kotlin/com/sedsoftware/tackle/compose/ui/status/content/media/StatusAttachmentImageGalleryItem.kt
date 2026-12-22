package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.brys.compose.blurhash.BlurHashImage
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.extension.displayRatio
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.attachment_done
import tackle.shared.compose.generated.resources.status_alt_photo

@Composable
internal fun StatusAttachmentImageGalleryItem(
    galleryItem: MediaAttachment,
    number: Int,
    selected: Boolean,
    sensitive: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val galleryItemParams: TackleImageParams = remember(galleryItem) {
        TackleImageParams(
            blurhash = galleryItem.blurhash,
            ratio = galleryItem.displayRatio,
        )
    }

    Box(
        modifier = modifier
            .clip(shape = MaterialTheme.shapes.extraSmall)
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.1f)
                },
                shape = MaterialTheme.shapes.extraSmall,
            )
            .clickableOnce(onClick = onSelect)
    ) {
        Crossfade(targetState = !sensitive) { showImage: Boolean ->
            if (showImage) {
                TackleImage(
                    imageUrl = galleryItem.previewUrl.ifBlank { galleryItem.url },
                    imageParams = galleryItemParams,
                    contentDescription = galleryItem.description.ifBlank { stringResource(Res.string.status_alt_photo, number) },
                    showProgress = true,
                    progressSize = 24.dp,
                    modifier = Modifier
                        .height(height = 64.dp)
                        .aspectRatio(ratio = galleryItemParams.ratio)
                )
            } else {
                BlurHashImage(
                    hash = galleryItemParams.blurhash,
                    contentDescription = "",
                    modifier = Modifier
                        .height(height = 64.dp)
                        .aspectRatio(ratio = galleryItemParams.ratio),
                )
            }
        }

        AnimatedVisibility(
            visible = selected,
            enter = scaleIn() + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier
                .padding(top = 6.dp, end = 8.dp)
                .align(Alignment.TopEnd)
        ) {
            Icon(
                painter = painterResource(resource = Res.drawable.attachment_done),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(size = 18.dp)
            )
        }
    }
}
