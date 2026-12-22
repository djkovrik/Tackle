package com.sedsoftware.tackle.compose.ui.editor.child.attachment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.content.AttachedFileContent
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.content.AttachmentPreviewImageStub
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.utils.extension.isImage
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun EditorAttachmentsContent(
    model: EditorAttachmentsComponent.Model,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    detailsVisible: Boolean = false,
    onDelete: (String) -> Unit = {},
    onRetry: (String) -> Unit = {},
    onEdit: (MediaAttachment) -> Unit = {},
    previewImage: @Composable (() -> Unit)? = null,
) {
    val files = model.attachments
    val columns = if (files.size > 1 && files.all { it.file.isImage }) 2 else 1
    var nextRemove by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    FlowRow(
        maxItemsInEachRow = columns,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        files.forEachIndexed { index, attachment ->
            key(attachment.id) {
                val remove = remember { FocusRequester() }
                val alt = remember { FocusRequester() }
                AttachedFileContent(
                    attachment = attachment,
                    number = index + 1,
                    single = files.size == 1,
                    enabled = enabled && !detailsVisible,
                    onDelete = {
                        nextRemove = (files.getOrNull(index + 1) ?: files.getOrNull(index - 1))?.id
                        onDelete(attachment.id)
                    },
                    onRetry = {
                        nextRemove = attachment.id
                        onRetry(attachment.id)
                    },
                    onEdit = {
                        attachment.serverCopy?.let {
                            editing = attachment.id
                            onEdit(it)
                        }
                    },
                    removeFocus = remove,
                    altFocus = alt,
                    previewImage = previewImage,
                    modifier = Modifier.weight(1f),
                )
                LaunchedEffect(nextRemove, detailsVisible, enabled) {
                    if (enabled && !detailsVisible) {
                        if (nextRemove == attachment.id) {
                            remove.requestFocus()
                            nextRemove = null
                        }
                        if (
                            editing == attachment.id && attachment.status == AttachedFile.Status.LOADED &&
                            !attachment.serverCopy?.id.isNullOrBlank()
                        ) {
                            alt.requestFocus()
                            editing = null
                        }
                    }
                }
            }
        }
        if (files.size % columns != 0) Spacer(Modifier.weight(1f))
    }
}

@Preview
@Composable
private fun EditorAttachmentsContentPreviewSingleFile() {
    TackleScreenPreview {
        EditorAttachmentsContentPreviewContent(1)
    }
}

@Preview
@Composable
private fun EditorAttachmentsContentPreviewTwoFiles() {
    TackleScreenPreview {
        EditorAttachmentsContentPreviewContent(2)
    }
}

@Preview
@Composable
private fun EditorAttachmentsContentPreviewThreeFiles() {
    TackleScreenPreview {
        EditorAttachmentsContentPreviewContent(3)
    }
}

@Preview
@Composable
private fun EditorAttachmentsContentPreviewFourFiles() {
    TackleScreenPreview {
        EditorAttachmentsContentPreviewContent(4)
    }
}

@Preview
@Composable
private fun EditorAttachmentsContentPreviewFiveFiles() {
    TackleScreenPreview {
        EditorAttachmentsContentPreviewContent(5)
    }
}

@Preview
@Composable
private fun EditorAttachmentsContentPreviewSixFiles() {
    TackleScreenPreview {
        EditorAttachmentsContentPreviewContent(6)
    }
}

@Composable
private fun EditorAttachmentsContentPreviewContent(count: Int) {
    val loadingIndex = 3
    val attachedFiles = List(count) { index ->
        val file = PlatformFileWrapper("photo-$index.png", "png", "", "image/png", 12345L, "1Mb") { ByteArray(0) }
        val status = when (index) {
            2 -> AttachedFile.Status.ERROR
            loadingIndex -> AttachedFile.Status.LOADING
            else -> AttachedFile.Status.LOADED
        }
        val image = MediaAttachment("image-$index", MediaAttachmentType.IMAGE, "", "", "", "", "", null)
        AttachedFile("id$index", file, status, 0.75f, image.takeIf { status == AttachedFile.Status.LOADED })
    }

    Box(modifier = Modifier.background(color = MaterialTheme.colorScheme.secondaryContainer)) {
        EditorAttachmentsContent(
            model = EditorAttachmentsComponent.Model(
                attachments = attachedFiles,
                attachmentsButtonAvailable = true,
                attachmentsContentVisible = true,
            ),
            previewImage = { AttachmentPreviewImageStub() },
        )
    }
}
