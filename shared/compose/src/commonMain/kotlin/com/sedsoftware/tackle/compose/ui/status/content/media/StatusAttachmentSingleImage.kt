package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.brys.compose.blurhash.BlurHashImage
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.extension.displayRatio
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.compose.ui.status.StatusContentLabel
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.reading_hide_media
import tackle.shared.compose.generated.resources.reading_show_media
import tackle.shared.compose.generated.resources.status_image_alt
import tackle.shared.compose.generated.resources.status_read_alt
import tackle.shared.compose.generated.resources.status_open_image
import tackle.shared.compose.generated.resources.status_sensitive_content
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun StatusAttachmentSingleImage(
    displayedAttachment: MediaAttachment,
    hasSensitiveContent: Boolean,
    hideSensitiveContent: Boolean,
    onImageClick: () -> Unit,
    onImageAltClick: (() -> Unit)?,
    onSensitiveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedAttachmentParams: TackleImageParams = remember(displayedAttachment) {
        TackleImageParams(
            blurhash = displayedAttachment.blurhash,
            ratio = displayedAttachment.displayRatio,
        )
    }

    val sharedTransitionScope: SharedTransitionScope =
        LocalSharedTransitionScope.current ?: error("No SharedElementScope found")

    val animatedVisibilityScope: AnimatedVisibilityScope =
        LocalNavAnimatedVisibilityScope.current ?: error("No AnimatedVisibility found")

    with(sharedTransitionScope) {
        Box(
            modifier = modifier
                .sharedBounds(
                    rememberSharedContentState(key = displayedAttachment.id),
                    animatedVisibilityScope = animatedVisibilityScope,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(),
                )
                .clip(shape = MaterialTheme.shapes.extraSmall)
        ) {
            Crossfade(targetState = !hideSensitiveContent) { showImage: Boolean ->
                if (showImage) {
                    TackleImage(
                        imageUrl = displayedAttachment.previewUrl.ifBlank { displayedAttachment.url },
                        imageParams = displayedAttachmentParams,
                        contentDescription = displayedAttachment.description.ifBlank { stringResource(Res.string.status_open_image) },
                        showProgress = true,
                        progressSize = 32.dp,
                        modifier = Modifier
                            .clickableOnce(onClick = onImageClick)
                            .fillMaxWidth(),
                    )
                } else {
                    BlurHashImage(
                        hash = displayedAttachmentParams.blurhash,
                        contentDescription = "",
                        modifier = Modifier
                            .aspectRatio(ratio = displayedAttachmentParams.ratio)
                            .fillMaxWidth(),
                    )
                }
            }

            if (onImageAltClick != null) {
                val label = stringResource(Res.string.status_read_alt)
                Box(
                    modifier = Modifier.align(Alignment.BottomStart)
                        .clickable(role = Role.Button, onClick = onImageAltClick)
                        .semantics { contentDescription = label }
                        .tackleActionSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    StatusContentLabel(text = stringResource(Res.string.status_image_alt))
                }
            }

            if (hasSensitiveContent) {
                val label = stringResource(if (hideSensitiveContent) Res.string.reading_show_media else Res.string.reading_hide_media)
                Box(
                    modifier = Modifier.align(Alignment.TopEnd)
                        .clickable(role = Role.Button, onClick = onSensitiveClick)
                        .semantics { contentDescription = label }
                        .tackleActionSize().padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    StatusContentLabel(
                        text = stringResource(
                            if (hideSensitiveContent) Res.string.status_sensitive_show else Res.string.status_sensitive_hide,
                        ),
                    )
                }
            }

            if (hideSensitiveContent) {
                StatusContentLabel(
                    text = stringResource(resource = Res.string.status_sensitive_content),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(all = 8.dp),
                )
            }
        }
    }
}
