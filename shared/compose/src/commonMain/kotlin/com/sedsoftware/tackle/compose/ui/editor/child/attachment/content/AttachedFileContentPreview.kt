package com.sedsoftware.tackle.compose.ui.editor.child.attachment.content

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.platform.toImageBitmap
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile.Status.PENDING
import com.sedsoftware.tackle.utils.extension.isAudio
import com.sedsoftware.tackle.utils.extension.isImage
import com.sedsoftware.tackle.utils.extension.isVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
internal fun AttachedFileImageThumbnail(
    file: PlatformFileWrapper,
    modifier: Modifier = Modifier,
) {
    var imageBitmap: ImageBitmap? by remember(file) { mutableStateOf(null) }

    LaunchedEffect(file) {
        imageBitmap = try {
            withContext(Dispatchers.IO) {
                val bytes = file.readBytes()
                if (bytes.isEmpty()) null else bytes.toImageBitmap()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Local files can disappear or fail to decode independently of upload.
            null
        }
    }

    imageBitmap?.let { bitmap ->
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } ?: AttachedFilePlaceholder(
        resource = AtlasIcon.EDITOR_FILE_IMAGE,
        modifier = modifier,
    )
}

@Composable
internal fun AttachedFileVideoThumbnail(
    media: MediaAttachment?,
    modifier: Modifier = Modifier,
) {
    if (media != null && media.previewUrl.isNotBlank()) {
        TackleImage(
            imageUrl = media.previewUrl,
            imageParams = TackleImageParams(media.blurhash, 1f),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun AttachedFileContentGeneric(
    attachment: AttachedFile,
    modifier: Modifier = Modifier,
) {
    AttachedFilePlaceholder(
        resource = when {
            attachment.file.isAudio -> AtlasIcon.EDITOR_FILE_AUDIO
            attachment.file.isImage -> AtlasIcon.EDITOR_FILE_IMAGE
            attachment.file.isVideo -> AtlasIcon.EDITOR_FILE_VIDEO
            else -> AtlasIcon.EDITOR_FILE_UNKNOWN
        },
        modifier = modifier,
    )
}

@Composable
internal fun AttachedFilePlaceholder(
    resource: AtlasIcon,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        AtlasGlyph(resource, Modifier.size(36.dp), MaterialTheme.colorScheme.primary)
    }
}

@Preview
@Composable
private fun AttachedFileContentPreview() {
    val platformFile = PlatformFileWrapper("", "", "", "", 0L, "") { ByteArray(0) }
    val previewHeight = 220.dp

    TackleScreenPreview {
        Column {
            Box(modifier = Modifier.height(height = previewHeight).padding(all = 8.dp)) {
                AttachedFileContentGeneric(
                    attachment = AttachedFile("id", platformFile.copy(mimeType = "audio"), PENDING)
                )
            }

            Box(modifier = Modifier.height(height = previewHeight).padding(all = 8.dp)) {
                AttachedFileContentGeneric(
                    attachment = AttachedFile("id", platformFile.copy(mimeType = "image"), PENDING)
                )
            }

            Box(modifier = Modifier.height(height = previewHeight).padding(all = 8.dp)) {
                AttachedFileContentGeneric(
                    attachment = AttachedFile("id", platformFile.copy(mimeType = "video"), PENDING)
                )
            }

            Box(modifier = Modifier.height(height = previewHeight).padding(all = 8.dp)) {
                AttachedFileContentGeneric(
                    attachment = AttachedFile("id", platformFile, PENDING)
                )
            }
        }
    }
}
