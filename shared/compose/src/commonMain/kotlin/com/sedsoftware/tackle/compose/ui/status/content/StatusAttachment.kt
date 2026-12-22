package com.sedsoftware.tackle.compose.ui.status.content

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentAudio
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentSingleImage
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentImageGallery
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentUnknownFiles
import com.sedsoftware.tackle.compose.ui.status.content.media.StatusAttachmentVideo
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
    onContentAltClick: (String) -> Unit,
    onSensitiveClick: () -> Unit,
    modifier: Modifier = Modifier,
    onGalleryAltClick: (() -> Unit)? = null,
    numbers: List<Int> = attachments.indices.map { it + 1 },
) {
    require(attachments.isNotEmpty()) { "Attachments list should not be empty" }

    if (attachments.any { it.type == MediaAttachmentType.UNKNOWN }) {
        Column(modifier = modifier) {
            if (hasSensitiveContent) {
                TextButton(onClick = onSensitiveClick) {
                    Text(stringResource(if (hideSensitiveContent) Res.string.status_sensitive_show else Res.string.status_sensitive_hide))
                }
            }
            if (!hideSensitiveContent) {
                val (files, media) = attachments.partition { it.type == MediaAttachmentType.UNKNOWN }
                if (media.isNotEmpty()) {
                    StatusAttachment(
                        media, false, false, onContentClick, onContentAltClick, onSensitiveClick,
                        onGalleryAltClick = onGalleryAltClick,
                        numbers = numbers.filterIndexed { index, _ -> attachments[index].type != MediaAttachmentType.UNKNOWN },
                    )
                }
                StatusAttachmentUnknownFiles(files, onContentClick)
            }
        }
        return
    }

    val attachmentsType = attachments.first().type
    var selectedIndex by remember(attachments) { mutableIntStateOf(0) }
    val displayedAttachment = attachments[selectedIndex]

    val imageAlt = displayedAttachment.description.takeIf { it.isNotBlank() }?.let { text -> { onContentAltClick(text) } }

    when {
        attachmentsType == MediaAttachmentType.AUDIO ->
            StatusAttachmentAudio(
                displayedAttachment = displayedAttachment,
                modifier = modifier,
            )

        attachmentsType == MediaAttachmentType.IMAGE && attachments.size != 1 ->
            StatusAttachmentImageGallery(
                attachments = attachments,
                numbers = numbers,
                displayedAttachment = displayedAttachment,
                hasSensitiveContent = hasSensitiveContent,
                hideSensitiveContent = hideSensitiveContent,
                onImageClick = { onContentClick.invoke(displayedAttachment) },
                onImageAltClick = onGalleryAltClick ?: imageAlt,
                onSensitiveClick = onSensitiveClick,
                onGalleryItemSelect = { selectedIndex = it },
                modifier = modifier,
            )

        attachmentsType == MediaAttachmentType.IMAGE && attachments.size == 1 ->
            StatusAttachmentSingleImage(
                displayedAttachment = displayedAttachment,
                hasSensitiveContent = hasSensitiveContent,
                hideSensitiveContent = hideSensitiveContent,
                onImageClick = { onContentClick.invoke(displayedAttachment) },
                onImageAltClick = imageAlt,
                onSensitiveClick = onSensitiveClick,
                modifier = modifier,
            )

        attachmentsType == MediaAttachmentType.GIF ||
                attachmentsType == MediaAttachmentType.GIFV ||
                attachmentsType == MediaAttachmentType.VIDEO ->
            StatusAttachmentVideo(
                displayedAttachment = displayedAttachment,
                hasSensitiveContent = hasSensitiveContent,
                hideSensitiveContent = hideSensitiveContent,
                onVideoClick  = { onContentClick.invoke(displayedAttachment) },
                onVideoAltClick = onContentAltClick,
                onSensitiveClick = onSensitiveClick,
                modifier = modifier,
            )
    }
}
