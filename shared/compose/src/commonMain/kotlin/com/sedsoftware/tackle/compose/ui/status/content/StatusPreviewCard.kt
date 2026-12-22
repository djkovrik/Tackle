package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.main.model.previewDestination

@Composable
internal fun StatusPreviewCard(
    card: PreviewCard,
    onUrlClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    showImage: Boolean = true,
    cover: @Composable (PreviewCard, Modifier) -> Unit = { preview, imageModifier ->
        TackleImage(
            imageUrl = preview.image,
            imageParams = TackleImageParams(blurhash = preview.blurhash, ratio = 1f),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = imageModifier,
        )
    },
) {
    val destination = remember(card.url) { previewDestination(card.url) } ?: return
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(top = TackleSpacing.postBlock)
            .fillMaxWidth()
            .clip(TackleShapes.media)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(Modifier.clickableOnce { onUrlClick(card.url) })
            .tackleActionSize()
            .padding(start = 8.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
    ) {
        if (showImage && card.image.isNotBlank()) {
            cover(card, Modifier.size(80.dp).clip(TackleShapes.control))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TackleSpacing.step)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(TackleSpacing.step),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = destination.host,
                    modifier = Modifier.weight(1f, fill = false),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
                AtlasGlyph(AtlasIcon.MATERIAL_OPEN_IN_NEW, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = card.title.ifBlank { destination.path },
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
