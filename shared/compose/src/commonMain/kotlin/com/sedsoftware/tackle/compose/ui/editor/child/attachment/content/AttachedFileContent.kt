package com.sedsoftware.tackle.compose.ui.editor.child.attachment.content

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.extension.getTypeTitle
import com.sedsoftware.tackle.compose.extension.hasError
import com.sedsoftware.tackle.compose.extension.hasVideoThumbnail
import com.sedsoftware.tackle.compose.extension.isProcessing
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile.Status
import com.sedsoftware.tackle.utils.extension.isImage
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_attachment_failed
import tackle.shared.compose.generated.resources.editor_attachment_processing
import tackle.shared.compose.generated.resources.editor_file_add_alt
import tackle.shared.compose.generated.resources.editor_file_edit_alt
import tackle.shared.compose.generated.resources.editor_file_ready
import tackle.shared.compose.generated.resources.editor_file_remove
import tackle.shared.compose.generated.resources.editor_file_retry
import tackle.shared.compose.generated.resources.editor_file_waiting
import tackle.shared.compose.generated.resources.preview_sample
import kotlin.math.roundToInt

private val overlay = Color.Black.copy(alpha = 0.84f)

@Composable
internal fun AttachedFileContent(
    attachment: AttachedFile,
    number: Int,
    single: Boolean,
    enabled: Boolean,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    removeFocus: FocusRequester,
    altFocus: FocusRequester,
    modifier: Modifier = Modifier,
    previewImage: @Composable (() -> Unit)? = null,
) {
    val photo = attachment.file.isImage
    val colors = MaterialTheme.colorScheme
    val removeLabel = stringResource(Res.string.editor_file_remove, number, attachment.file.name)
    val remove: @Composable () -> Unit = {
        val ripple = rememberActionRipple()
        Box(
            Modifier.focusRequester(removeFocus).testTag("attachment:remove:${attachment.id}")
                .semantics { contentDescription = removeLabel }
                .clickable(
                    interactionSource = ripple.source, indication = null, enabled = enabled, role = Role.Button, onClick = onDelete,
                ).size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            AtlasGlyph(
                AtlasIcon.ATTACHMENT_CANCEL,
                Modifier.background(if (photo) overlay else Color.Transparent, CircleShape)
                    .then(ripple.indication(CircleShape)).padding(6.dp).size(20.dp),
                tint = if (photo) Color.White else colors.onSurfaceVariant,
            )
        }
    }
    val action: @Composable () -> Unit = {
        when (attachment.status) {
            Status.LOADED -> if (!attachment.serverCopy?.id.isNullOrBlank()) {
                AttachmentAction(attachment, number, enabled, onEdit, Modifier.focusRequester(altFocus))
            }
            Status.ERROR -> AttachmentAction(attachment, number, enabled, onRetry)
            Status.PENDING, Status.LOADING -> if (photo) UploadStatus(attachment)
        }
    }
    if (photo) {
        val description = attachment.serverCopy?.description.orEmpty()
        Box(modifier.clip(TackleShapes.media)) {
            Box(Modifier.matchParentSize().semantics {
                contentDescription = description.ifBlank { attachment.file.name }
            }) {
                if (previewImage != null) previewImage() else AttachedFileImageThumbnail(attachment.file, Modifier.fillMaxSize())
            }
            Column(
                Modifier.fillMaxWidth().heightIn(min = if (single) 204.dp else 124.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.align(Alignment.End)) { remove() }
                action()
            }
        }
    } else {
        Row(
            modifier.heightIn(min = 92.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(64.dp, 72.dp).clip(TackleShapes.media)) {
                if (attachment.hasVideoThumbnail) {
                    AttachedFileVideoThumbnail(attachment.serverCopy)
                } else {
                    AttachedFileContentGeneric(attachment)
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(attachment.file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                UploadStatus(attachment)
            }
            action()
            remove()
        }
    }
}

@Composable
private fun AttachmentAction(
    attachment: AttachedFile,
    number: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retry = attachment.hasError
    val photo = attachment.file.isImage
    val hasAlt = !attachment.serverCopy?.description.isNullOrBlank()
    val label = stringResource(
        when {
            retry -> Res.string.editor_file_retry
            hasAlt -> Res.string.editor_file_edit_alt
            else -> Res.string.editor_file_add_alt
        },
        number, attachment.file.name,
    )
    val colors = MaterialTheme.colorScheme
    val tint = when {
        retry && photo -> colors.onError
        retry -> colors.error
        photo -> Color.White
        else -> colors.primary
    }
    val background = when {
        !photo -> Color.Transparent
        retry -> colors.error
        else -> overlay
    }
    val action = if (retry) "retry" else "alt"
    val ripple = rememberActionRipple()
    Box(
        modifier.testTag("attachment:$action:${attachment.id}").semantics { contentDescription = label }
            .clickable(
                interactionSource = ripple.source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick,
            ).tackleActionSize().padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.background(background, TackleShapes.media).then(ripple.indication(TackleShapes.media))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (retry) {
                if (photo) {
                    Text(stringResource(Res.string.common_retry), color = tint, style = MaterialTheme.typography.labelLarge)
                } else {
                    AtlasGlyph(AtlasIcon.AUTH_RETRY, tint = tint)
                }
            } else {
                AtlasGlyph(if (hasAlt) AtlasIcon.ATTACHMENT_DONE else AtlasIcon.EDITOR_ADD, Modifier.size(20.dp), tint)
                Text("ALT", color = tint, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun UploadStatus(attachment: AttachedFile) {
    val photo = attachment.file.isImage
    val progress = attachment.uploadProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val percent = 100
    val status = when {
        attachment.isProcessing -> stringResource(Res.string.editor_attachment_processing)
        attachment.hasError -> stringResource(Res.string.editor_attachment_failed)
        attachment.status == Status.LOADED -> stringResource(Res.string.editor_file_ready)
        attachment.status == Status.PENDING -> stringResource(Res.string.editor_file_waiting)
        else -> "${(progress * percent).roundToInt()}%"
    }
    val colors = MaterialTheme.colorScheme
    val tint = when {
        photo -> Color.White
        attachment.hasError -> colors.error
        else -> colors.onSurfaceVariant
    }
    Column(if (photo) Modifier.padding(8.dp).background(overlay, TackleShapes.media).padding(6.dp) else Modifier) {
        Text(
            if (photo) status else "${stringResource(attachment.getTypeTitle())} · $status",
            style = MaterialTheme.typography.bodySmall,
            color = tint,
        )
        if (attachment.status == Status.LOADING && !attachment.isProcessing) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = tint)
        }
    }
}

@Composable
internal fun AttachmentPreviewImageStub() {
    Image(
        painter = painterResource(Res.drawable.preview_sample),
        contentScale = ContentScale.Crop,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
    )
}
