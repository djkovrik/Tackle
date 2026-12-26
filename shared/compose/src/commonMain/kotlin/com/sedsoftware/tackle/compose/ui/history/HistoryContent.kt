package com.sedsoftware.tackle.compose.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.root.HistoryComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_attachment_audio
import tackle.shared.compose.generated.resources.editor_attachment_image
import tackle.shared.compose.generated.resources.editor_attachment_unknown
import tackle.shared.compose.generated.resources.editor_attachment_video
import tackle.shared.compose.generated.resources.history_close
import tackle.shared.compose.generated.resources.history_empty
import tackle.shared.compose.generated.resources.history_error
import tackle.shared.compose.generated.resources.history_latest
import tackle.shared.compose.generated.resources.history_loading
import tackle.shared.compose.generated.resources.history_original
import tackle.shared.compose.generated.resources.history_sensitive
import tackle.shared.compose.generated.resources.history_title
import tackle.shared.compose.generated.resources.status_sensitive_hide
import tackle.shared.compose.generated.resources.status_sensitive_show

@Composable
internal fun HistoryContent(component: HistoryComponent) = MulberryTheme {
    val model by component.model.subscribeAsState()
    val title = stringResource(Res.string.history_title)
    Column(
        modifier = Modifier.fillMaxWidth().semantics { paneTitle = title }.onPreviewKeyEvent {
            if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                component.onDismiss()
                true
            } else false
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier.padding(top = 12.dp, bottom = 4.dp).size(32.dp, 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        )
        HistoryHeader(title, component::onDismiss)
        when {
            model.loading -> MulberryLoading(
                stringResource(Res.string.history_loading),
                StatePlacement.Embedded,
                Modifier.padding(bottom = 24.dp),
            )
            model.failed || model.edits.isEmpty() -> Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(if (model.failed) Res.string.history_error else Res.string.history_empty))
                if (model.failed) MulberryButton(stringResource(Res.string.common_retry), component::onRetry)
            }
            else -> {
                // A new snapshot also discards previously composed images and lazy item slots.
                val snapshot = remember(component, model.edits) { Any() }
                key(snapshot) { HistoryTimeline(model.edits) }
            }
        }
    }
}

@Composable
private fun HistoryHeader(title: String, dismiss: () -> Unit) {
    val close = remember { FocusRequester() }
    LaunchedEffect(close) { close.requestFocus() }
    val stacked = LocalDensity.current.fontScale > 1.2f
    val action: @Composable () -> Unit = {
        MulberryButton(
            text = stringResource(Res.string.history_close),
            onClick = dismiss,
            modifier = Modifier.testTag("HistoryClose").focusRequester(close),
            priority = ButtonPriority.Text,
            size = ButtonSize.Compact,
        )
    }
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (!stacked) action()
        }
        if (stacked) Row(Modifier.align(Alignment.End)) { action() }
    }
}

@Composable
private fun HistoryTimeline(edits: List<StatusEdit>) {
    // StatusEdit has no ID. Ordinals are unique within this immutable response, even across DST.
    val revealed = remember { mutableStateMapOf<Int, Boolean>() }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("HistoryList"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
    ) {
        itemsIndexed(edits, key = { index, _ -> index }) { index, edit ->
            val last = index == edits.lastIndex
            Column(
                Modifier.fillMaxWidth().testTag("HistoryRevision-$index")
                    .timelineMarker(current = index == 0, last = last)
                    .padding(start = 24.dp, bottom = if (last) 0.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RevisionDate(edit.createdAtPretty, current = index == 0, last = last)
                RevisionContent(edit, index, revealed[index] == true) { revealed[index] = it }
            }
        }
    }
}

@Composable
private fun Modifier.timelineMarker(current: Boolean, last: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    return drawBehind {
        val radius = 11.dp.toPx() / 2
        val center = Offset(radius, 20.sp.toPx() / 2)
        val edge = Offset(0f, radius)
        if (!current) drawLine(colors.outlineVariant, Offset(radius, 0f), center - edge, 1.dp.toPx())
        if (!last) drawLine(colors.outlineVariant, center + edge, Offset(radius, size.height), 1.dp.toPx())
        if (current) {
            drawCircle(colors.primary, radius, center)
        } else {
            drawCircle(colors.onSurfaceVariant, radius - 1.dp.toPx(), center, style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun RevisionDate(date: String, current: Boolean, last: Boolean) {
    val style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, lineHeight = 20.sp)
    Column(Modifier.semantics { heading() }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (current || last) {
            Text(
                stringResource(if (current) Res.string.history_latest else Res.string.history_original),
                modifier = Modifier.fillMaxWidth().then(if (current) Modifier.testTag("HistoryCurrent") else Modifier),
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                style = style.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Text(date, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
    }
}

@Composable
private fun RevisionContent(edit: StatusEdit, index: Int, revealed: Boolean, onReveal: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val body = MaterialTheme.typography.bodyLarge
        if (edit.sensitive || edit.spoilerText.isNotBlank()) {
            Text(edit.spoilerText.ifBlank { stringResource(Res.string.history_sensitive) }, style = body)
            MulberryButton(
                text = stringResource(if (revealed) Res.string.status_sensitive_hide else Res.string.status_sensitive_show),
                onClick = { onReveal(!revealed) },
                modifier = Modifier.testTag("HistoryToggle-$index"),
                priority = ButtonPriority.Text,
                size = ButtonSize.Compact,
            )
            if (!revealed) return@Column
        }
        if (edit.contentAsPlainText.isNotBlank()) Text(edit.contentAsPlainText, Modifier.fillMaxWidth(), style = body)
        edit.pollOptions.forEach { Text("• $it", style = body) }
        edit.mediaAttachments.forEach { RevisionAttachment(it) }
    }
}

@Composable
private fun RevisionAttachment(media: MediaAttachment) {
    val title = when (media.type) {
        MediaAttachmentType.IMAGE, MediaAttachmentType.GIF -> Res.string.editor_attachment_image
        MediaAttachmentType.GIFV, MediaAttachmentType.VIDEO -> Res.string.editor_attachment_video
        MediaAttachmentType.AUDIO -> Res.string.editor_attachment_audio
        MediaAttachmentType.UNKNOWN -> Res.string.editor_attachment_unknown
    }
    val preview = media.previewUrl.ifBlank { if (media.type == MediaAttachmentType.IMAGE) media.url else "" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (preview.isNotBlank()) {
            TackleImage(
                imageUrl = preview,
                imageParams = TackleImageParams(media.blurhash, 1f),
                contentDescription = stringResource(title),
                modifier = Modifier.fillMaxWidth().height(160.dp),
            )
        } else {
            Text(stringResource(title))
        }
        if (media.description.isNotBlank()) Text(media.description, style = MaterialTheme.typography.bodyLarge)
    }
}
