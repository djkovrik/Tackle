package com.sedsoftware.tackle.compose.preview

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImagePainter
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalFileKitDialogSettings
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.compose.ui.alternatetext.AlternateTextContent
import com.sedsoftware.tackle.compose.ui.media.ImageViewerContent
import com.sedsoftware.tackle.compose.ui.media.VideoState
import com.sedsoftware.tackle.compose.ui.media.VideoViewerContent
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentPreview
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val DESCRIPTION = "A landscape photographed on a morning walk."

private fun attachment(type: MediaAttachmentType, name: String) = MediaAttachment(
    id = "preview",
    type = type,
    url = name,
    previewUrl = "",
    remoteUrl = "",
    description = DESCRIPTION,
    blurhash = "",
    meta = null,
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MediaPreview(content: @Composable () -> Unit) = ScreenPreview {
    SharedTransitionLayout {
        CompositionLocalProvider(
            LocalSharedTransitionScope provides this,
            LocalFileKitDialogSettings provides remember { FileKitDialogSettings.createDefault() },
        ) {
            AnimatedVisibility(visible = true) {
                CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) { content() }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewImageViewer() = MediaPreview {
    ImageViewerContent(ViewMediaComponentPreview(attachment(MediaAttachmentType.IMAGE, "landscape.webp"), progress = 0f))
}

@Preview
@Composable
private fun PreviewImageViewerWithoutCaption() = MediaPreview {
    val image = attachment(MediaAttachmentType.IMAGE, "landscape.webp").copy(description = "")
    ImageViewerContent(ViewMediaComponentPreview(image, progress = 0f))
}

@Preview
@Composable
private fun PreviewCandidateImageGallery() = GalleryPreview(2, true)

@Preview
@Composable
private fun PreviewCandidateImageGalleryMissingAlt() = GalleryPreview(1, true)

@Preview
@Composable
private fun PreviewCandidateImageGalleryHidden() = GalleryPreview(4, false)

@Preview
@Composable
private fun PreviewCandidateImageGalleryRu160() = NarrowGallery()

@Preview
@Composable
private fun PreviewCandidateImageGalleryEn160() = NarrowGallery()

@Suppress("MagicNumber")
@Composable
private fun NarrowGallery() = MediaPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) { GalleryFrames(4, true, downloading = true) }
    }
}

@Composable
private fun GalleryPreview(index: Int, visible: Boolean) = MediaPreview { GalleryFrames(index, visible) }

@Suppress("MagicNumber")
@Composable
private fun GalleryFrames(index: Int, visible: Boolean, downloading: Boolean = false) {
    val images = List(5) {
        attachment(MediaAttachmentType.IMAGE, "frame-$it.webp").copy(
            id = "frame-$it",
            description = if (it == 1) "" else DESCRIPTION,
        )
    }
    val sample = remember(index) { Seascape(if (index == 2) 400 else 1800, index + 1) }
    CompositionLocalProvider(LocalImagePainter provides { sample }) {
        ImageViewerContent(
            ViewMediaComponentPreview(images[index], progress = 0f, downloading = downloading, gallery = images, index = index),
            initiallyVisible = visible,
        )
    }
}

@Preview
@Composable
private fun PreviewVideoViewer() = MediaPreview {
    VideoViewerContent(ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "landscape.mp4"), progress = 0.5f))
}

@Preview
@Composable
private fun PreviewAlternateTextSheet() = SheetPreview {
    AlternateTextContent(text = DESCRIPTION)
}

@Composable
private fun StatusMediaPreview(vararg files: MediaAttachment) = MediaPreview {
    val status = StatusPreviewStubs.status
    StatusContent(
        StatusComponentPreview(
            status.copy(
                account = status.account.copy(avatar = "", avatarStatic = ""),
                mediaAttachments = files.toList(),
            )
        )
    )
}

@Preview
@Composable
private fun PreviewStatusUnknownFiles() = StatusMediaPreview(
    attachment(MediaAttachmentType.UNKNOWN, "https://example.org/field-notes.pdf"),
    attachment(MediaAttachmentType.UNKNOWN, "").copy(id = "second", remoteUrl = "https://example.org/map"),
    attachment(MediaAttachmentType.UNKNOWN, "").copy(id = "third"),
)

@Preview
@Composable
private fun PreviewStatusVideoWithoutPreview() = StatusMediaPreview(
    attachment(MediaAttachmentType.VIDEO, "https://example.org/landscape.mp4")
)

@Preview
@Composable
private fun PreviewStatusImageWithoutPreview() = StatusMediaPreview(
    attachment(MediaAttachmentType.IMAGE, "https://example.org/landscape.webp")
)

@Preview
@Composable
private fun PreviewStatusImageGallery() = StatusMediaPreview(
    attachment(MediaAttachmentType.IMAGE, "landscape.webp"),
    attachment(MediaAttachmentType.IMAGE, "lake.webp").copy(id = "lake"),
    attachment(MediaAttachmentType.IMAGE, "forest.webp").copy(id = "forest"),
)

@Preview
@Composable
private fun PreviewImageDownloading() = MediaPreview {
    ImageViewerContent(ViewMediaComponentPreview(attachment(MediaAttachmentType.IMAGE, "landscape.webp"), progress = 0.62f))
}

@Preview
@Composable
private fun PreviewImageDownloaded() = MediaPreview {
    ImageViewerContent(ViewMediaComponentPreview(attachment(MediaAttachmentType.IMAGE, "landscape.webp"), progress = 1f))
}

@Preview
@Composable
private fun PreviewImageDownloadUnknownSize() = MediaPreview {
    ImageViewerContent(ViewMediaComponentPreview(attachment(MediaAttachmentType.IMAGE, "landscape"), progress = 0f, downloading = true))
}

@Preview
@Composable
private fun PreviewVideoDownloadUnknownSize() = MediaPreview {
    VideoViewerContent(ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "view.mp4"), progress = 0f, downloading = true))
}

@Preview
@Composable
private fun PreviewCandidateVideoFailure() = MediaPreview {
    VideoViewerContent(
        ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "unavailable.mp4"), progress = 0f),
        preview = VideoState(failed = true),
    )
}

@Preview
@Composable
private fun PreviewCandidateVideoLoading() = MediaPreview {
    VideoViewerContent(
        ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "loading.mp4"), progress = 0f),
        preview = VideoState(),
    )
}

@Preview
@Composable
private fun PreviewCandidateVideoPaused() = MediaPreview {
    VideoViewerContent(
        ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "paused.mp4"), progress = 1f),
        preview = VideoState(ready = true, hasAudio = true, muted = false, positionMs = 18_000, durationMs = 42_000),
    )
}

@Preview
@Composable
private fun PreviewCandidateVideoGifv() = MediaPreview {
    VideoViewerContent(
        ViewMediaComponentPreview(attachment(MediaAttachmentType.GIFV, "loop.mp4").copy(description = ""), progress = 0f),
        preview = VideoState(ready = true, playing = true, positionMs = 2_000, durationMs = 6_000),
    )
}

@Preview
@Composable
private fun PreviewCandidateVideoHidden() = MediaPreview {
    VideoViewerContent(
        ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "silent.mp4"), progress = 0f),
        preview = VideoState(ready = true, playing = true, visible = false),
    )
}

@Preview
@Composable
private fun PreviewCandidateVideoRu160() = NarrowVideo()

@Preview
@Composable
private fun PreviewCandidateVideoEn160() = NarrowVideo()

@Suppress("MagicNumber")
@Composable
private fun NarrowVideo() = MediaPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            VideoViewerContent(
                ViewMediaComponentPreview(attachment(MediaAttachmentType.VIDEO, "stream"), progress = 0f),
                preview = VideoState(ready = true, playing = true, hasAudio = true, positionMs = 12_000),
            )
        }
    }
}
