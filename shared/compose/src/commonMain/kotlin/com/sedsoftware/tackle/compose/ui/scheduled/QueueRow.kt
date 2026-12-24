package com.sedsoftware.tackle.compose.ui.scheduled

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.ui.editor.content.minuteText
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_content_description_poll
import tackle.shared.compose.generated.resources.editor_status_visibility_direct
import tackle.shared.compose.generated.resources.editor_status_visibility_private
import tackle.shared.compose.generated.resources.editor_status_visibility_unlisted
import tackle.shared.compose.generated.resources.editor_warning_hint
import tackle.shared.compose.generated.resources.queue_files
import tackle.shared.compose.generated.resources.queue_hidden
import tackle.shared.compose.generated.resources.queue_hide
import tackle.shared.compose.generated.resources.queue_show
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.scheduled_open

private const val SUMMARY_LINES = 3

@Composable
internal fun QueueRow(post: ScheduledStatus, shown: Boolean, toggle: () -> Unit, modifier: Modifier = Modifier, open: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, TackleShapes.control) else Modifier
    val label = stringResource(Res.string.scheduled_open)
    BoxWithConstraints(
        modifier.fillMaxWidth().testTag("queue.row.${post.id}").onFocusChanged { focused = it.isFocused }
            .focusProperties { canFocus = true }.clickable(onClickLabel = label, role = Role.Button, onClick = open)
            .tackleActionSize().then(ring),
    ) {
        val density = LocalDensity.current
        if (maxWidth < 304.dp * density.fontScale) {
            Column(Modifier.padding(TackleSpacing.screenEdge), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                QueueTime(post)
                Summary(post, shown, toggle)
            }
        } else {
            Row(Modifier.padding(TackleSpacing.screenEdge), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                QueueTime(post, Modifier.width(52.dp * density.fontScale))
                Summary(post, shown, toggle)
            }
        }
    }
}

@Composable
private fun QueueTime(post: ScheduledStatus, modifier: Modifier = Modifier) {
    Text(
        post.scheduledAt.minuteText(), modifier,
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
    )
}

@Composable
private fun Summary(post: ScheduledStatus, shown: Boolean, toggle: () -> Unit) {
    val params = post.params
    val warning = params.spoilerText.isNotBlank()
    val count = maxOf(params.mediaIds.size, post.mediaAttachments.size)
    val sensitive = params.sensitive && count > 0
    val photo = post.mediaAttachments.firstOrNull { it.type == MediaAttachmentType.IMAGE && it.previewUrl.isNotBlank() }
    val text = if (warning && !shown) params.spoilerText else params.text
    Column(verticalArrangement = Arrangement.spacedBy(TackleSpacing.postBlock)) {
        Text(
            text.ifBlank { stringResource(Res.string.scheduled_media) }, style = MaterialTheme.typography.bodyLarge,
            maxLines = SUMMARY_LINES, overflow = TextOverflow.Ellipsis,
        )
        val restricted = params.visibility != StatusVisibility.PUBLIC && params.visibility != StatusVisibility.UNKNOWN
        val hasExtras = count > 0 || params.poll != null
        if (warning || hasExtras || restricted) {
            QueueMetadata(post, count, sensitive && !shown)
        }
        if (warning || (sensitive && photo != null)) {
            MulberryButton(
                stringResource(if (shown) Res.string.queue_hide else Res.string.queue_show), toggle,
                Modifier.testTag("queue.reveal.${post.id}"), ButtonSize.Compact, ButtonPriority.Text,
            )
            // Variant B normally uses attachment counts. Only an explicit reveal composes the private preview.
            if (shown && photo != null) {
                TackleImage(
                    photo.previewUrl, TackleImageParams(photo.blurhash, 1f), photo.description,
                    Modifier.size(64.dp).clip(TackleShapes.control),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QueueMetadata(post: ScheduledStatus, count: Int, hidden: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (post.params.spoilerText.isNotBlank()) Tag(AtlasIcon.EDITOR_ALERT, stringResource(Res.string.editor_warning_hint))
        if (count > 0) Tag(AtlasIcon.EDITOR_ATTACHMENT, stringResource(Res.string.queue_files, count))
        if (post.params.poll != null) Tag(AtlasIcon.EDITOR_CHART, stringResource(Res.string.editor_content_description_poll))
        when (post.params.visibility) {
            StatusVisibility.PRIVATE -> Tag(AtlasIcon.VISIBILITY_PRIVATE, stringResource(Res.string.editor_status_visibility_private))
            StatusVisibility.DIRECT -> Tag(AtlasIcon.VISIBILITY_DIRECT, stringResource(Res.string.editor_status_visibility_direct))
            StatusVisibility.UNLISTED -> Tag(AtlasIcon.VISIBILITY_UNLISTED, stringResource(Res.string.editor_status_visibility_unlisted))
            else -> Unit
        }
        if (hidden) Tag(AtlasIcon.EDITOR_ALERT, stringResource(Res.string.queue_hidden))
    }
}

@Composable
private fun Tag(icon: AtlasIcon, text: String) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        AtlasGlyph(icon, Modifier.size(18.dp), color)
        Text(text, color = color, style = MaterialTheme.typography.bodySmall)
    }
}
