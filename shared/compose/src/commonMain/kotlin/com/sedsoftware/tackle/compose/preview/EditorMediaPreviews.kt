package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.EditorAttachmentsContent
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.content.AttachmentPreviewImageStub
import com.sedsoftware.tackle.compose.ui.editor.child.details.EditorAttachmentDetailsContent
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile.Status
import com.sedsoftware.tackle.editor.details.integration.EditorAttachmentDetailsComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val PREVIEW_PROGRESS = 0.65f
private const val NARROW_WIDTH = 320
private const val LARGE_TEXT = 1.6f

@Preview
@Composable
private fun PreviewCandidatePhotos411() = AttachmentGridPreview(width = 411)

@Preview
@Composable
private fun PreviewCandidatePhotos402() = AttachmentGridPreview(width = 402)

@Preview
@Composable
private fun PreviewCandidatePhotosRu160() = AttachmentGridPreview(width = 320)

@Preview
@Composable
private fun PreviewCandidatePhotosEn160() = AttachmentGridPreview(width = 320)

@Preview
@Composable
private fun PreviewCandidatePhotoSingle() = AttachmentGridPreview(listOf(Status.LOADED))

@Preview
@Composable
private fun PreviewCandidatePhotosSix() = AttachmentGridPreview(List(6) { Status.LOADED })

@Preview
@Composable
private fun PreviewCandidateAudioReady() = AttachmentGridPreview(listOf(Status.LOADED), width = 320, audio = true)

@Composable
internal fun AttachmentGridPreview(
    states: List<Status> = listOf(Status.LOADED, Status.LOADED),
    width: Int = 360,
    audio: Boolean = false,
) = MediaPreview(width) {
    val limit = 6
    val files = states.mapIndexed { index, status ->
        val name = if (audio) "Field recording at the harbour.mp3" else "IMG_204$index.jpg"
        val mime = if (audio) "audio/mpeg" else "image/jpeg"
        val type = if (audio) MediaAttachmentType.AUDIO else MediaAttachmentType.IMAGE
        val file = PlatformFileWrapper(name, name.substringAfterLast('.'), "", mime, size = 1024L, sizeLabel = "1 KB") { ByteArray(0) }
        val alt = if (!audio && index == 0) "Lake at sunset" else ""
        val media = if (status == Status.LOADED) MediaAttachment(name, type, "", "", "", alt, "", null) else null
        AttachedFile(name, file, status, if (media != null) 1f else PREVIEW_PROGRESS, media)
    }
    EditorAttachmentsContent(
        model = EditorAttachmentsComponent.Model(files, !audio && files.size < limit, true),
        modifier = Modifier.padding(16.dp),
        previewImage = { AttachmentPreviewImageStub() },
    )
}

@Preview
@Composable
private fun PreviewCandidateAttachmentFocus() = MediaPreview(402) {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(focus = -0.25f to 0.5f),
        initialFocusMode = true,
        previewImage = { AttachmentPreviewImageStub() },
    )
}

@Preview
@Composable
private fun PreviewCandidateAttachmentRetryRu160() = MediaPreview(320) {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(description = "Вечерний свет над озером", saveFailed = true),
        previewImage = { AttachmentPreviewImageStub() },
    )
}

@Preview
@Composable
private fun PreviewCandidateAttachmentAudioEn160() = MediaPreview(320) {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(type = MediaAttachmentType.AUDIO, description = "Waves and gulls."),
    )
}

@Preview
@Composable
private fun PreviewCandidateAttachmentSaving() = MediaPreview(411) {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(description = "Sunset", saving = true),
        previewImage = { AttachmentPreviewImageStub() },
    )
}

@Preview
@Composable
private fun PreviewCandidateAttachmentLoading() = MediaPreview(411) {
    EditorAttachmentDetailsContent(EditorAttachmentDetailsComponentPreview(sending = true))
}

@Composable
private fun MediaPreview(width: Int, content: @Composable () -> Unit) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / width, if (width == NARROW_WIDTH) LARGE_TEXT else 1f)
        CompositionLocalProvider(LocalDensity provides density) {
            MulberryTheme {
                Surface(Modifier.fillMaxSize()) {
                    Box { content() }
                }
            }
        }
    }
}
