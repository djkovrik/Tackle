package com.sedsoftware.tackle.compose.ui.status.content.media

import androidx.compose.animation.EnterExitState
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.sedsoftware.tackle.compose.ui.alternatetext.LocalMediaList
import com.sedsoftware.tackle.compose.ui.alternatetext.MediaAnchor
import com.sedsoftware.tackle.compose.ui.alternatetext.MediaViewport
import com.sedsoftware.tackle.compose.ui.alternatetext.captureAnchor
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
            .viewerOrigin(photo.id, onClick)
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

internal class ViewerFocus(val viewport: MediaViewport) {
    var anchor: MediaAnchor? = null
    var row: String? = null
    var photoId: String? = null
}

@Suppress("CompositionLocalAllowlist")
internal val LocalViewerFocus = staticCompositionLocalOf<ViewerFocus?> { null }
@Suppress("CompositionLocalAllowlist")
internal val LocalViewerRow = staticCompositionLocalOf<String?> { null }

@Composable
internal fun Modifier.viewerOrigin(id: String, onClick: () -> Unit): Modifier {
    val origin = remember { FocusRequester() }
    val target = LocalViewerFocus.current
    val list = LocalMediaList.current
    val row = LocalViewerRow.current
    val transition = LocalNavAnimatedVisibilityScope.current?.transition
    // A lazy row can leave composition while the viewer owns the screen.
    LaunchedEffect(transition?.targetState, row, id) {
        if (transition?.targetState == EnterExitState.Visible && target != null && row != null) {
            androidx.compose.runtime.withFrameNanos { }
            if (target.row == row && target.photoId == id) {
                target.row = null
                target.photoId = null
                val point = target.anchor
                target.anchor = null
                target.viewport.restore(origin, list, point)
            }
        }
    }
    return focusRequester(origin).focusProperties { canFocus = true }.then(Modifier.clickableOnce {
        target?.anchor = list?.captureAnchor()
        target?.row = row
        target?.photoId = id
        onClick()
    })
}

@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun Modifier.mediaTransition(id: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val animated = LocalNavAnimatedVisibilityScope.current ?: return this
    val source = LocalViewerRow.current
    val origin = LocalViewerFocus.current
    val row = remember(source, origin) { source ?: origin?.row }
    return with(shared) {
        this@mediaTransition.sharedBounds(
            rememberSharedContentState(key = row to id),
            animatedVisibilityScope = animated,
            enter = fadeIn(),
            exit = fadeOut(),
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(),
        )
    }
}
