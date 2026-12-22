package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentAudio
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentUnknownFiles
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentVideo
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusPhotos
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show

@Composable
internal fun StatusAttachment(
    attachments: List<MediaAttachment>,
    hasSensitiveContent: Boolean,
    hideSensitiveContent: Boolean,
    onContentClick: (MediaAttachment) -> Unit,
    onContentAltClick: (Int) -> Unit,
    onSensitiveClick: () -> Unit,
    modifier: Modifier = Modifier,
    onGalleryAltClick: (() -> Unit)? = null,
) {
    require(attachments.isNotEmpty()) { "Attachments list should not be empty" }

    val photos = attachments.withIndex().filter { it.value.type == MediaAttachmentType.IMAGE }
    val files = attachments.filter { it.type == MediaAttachmentType.UNKNOWN }
    val separateToggle = hasSensitiveContent && (files.isNotEmpty() || hideSensitiveContent)
    val inlineToggle = hasSensitiveContent && !separateToggle
    val firstVideo = attachments.indexOfFirst {
        it.type == MediaAttachmentType.VIDEO || it.type == MediaAttachmentType.GIFV || it.type == MediaAttachmentType.GIF
    }
    Column(modifier) {
        if (separateToggle) {
            TextButton(onClick = onSensitiveClick) {
                Text(stringResource(if (hideSensitiveContent) Res.string.status_sensitive_show else Res.string.status_sensitive_hide))
            }
        }
        if (hideSensitiveContent) return@Column

        for ((index, item) in attachments.withIndex()) {
            when (item.type) {
                MediaAttachmentType.IMAGE -> if (index == photos.first().index) {
                    StatusPhotos(
                        photos = photos,
                        attachmentCount = attachments.size,
                        onImageClick = onContentClick,
                        onRead = onGalleryAltClick.takeIf { photos.any { it.value.description.isNotBlank() } },
                        onHide = onSensitiveClick.takeIf { inlineToggle },
                    )
                }
                MediaAttachmentType.AUDIO -> StatusAttachmentAudio(item)
                MediaAttachmentType.GIF, MediaAttachmentType.GIFV, MediaAttachmentType.VIDEO -> StatusAttachmentVideo(
                    displayedAttachment = item,
                    hasSensitiveContent = inlineToggle && photos.isEmpty() && index == firstVideo,
                    hideSensitiveContent = false,
                    onVideoClick = { onContentClick(item) },
                    onVideoAltClick = { onContentAltClick(index) },
                    onSensitiveClick = onSensitiveClick,
                )
                MediaAttachmentType.UNKNOWN -> Unit
            }
        }
        if (files.isNotEmpty()) StatusAttachmentUnknownFiles(files, onContentClick)
    }
}
