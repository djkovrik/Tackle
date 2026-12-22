package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.sedsoftware.tackle.compose.extension.clickableOnce
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment

private val overflowScrim = Color(0x8C08060C)

@Composable
internal fun StatusAttachmentImageGalleryItem(
    photo: MediaAttachment,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    remaining: Int = 0,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    Box(
        modifier = modifier
            .mediaTransition(photo.id)
            .then(Modifier.clickableOnce(onClick))
            .semantics {
                role = Role.Button
                contentDescription = name
            },
    ) {
        TackleImage(
            imageUrl = photo.previewUrl.ifBlank { photo.url },
            imageParams = TackleImageParams(blurhash = photo.blurhash, ratio = 1f),
            contentDescription = null,
            alignment = alignment,
            contentScale = contentScale,
            showProgress = true,
            modifier = Modifier.fillMaxSize(),
        )
        if (remaining > 0) {
            Box(
                modifier = Modifier.fillMaxSize().background(overflowScrim).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+$remaining",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun Modifier.mediaTransition(id: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@mediaTransition.sharedBounds(
            rememberSharedContentState(key = id),
            animatedVisibilityScope = animated,
            enter = fadeIn(),
            exit = fadeOut(),
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(),
        )
    }
}
