package com.sedsoftware.tackle.compose.ui.alternatetext

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.alternatetext.AlternateTextComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_alt_close
import tackle.shared.compose.generated.resources.status_alt_gallery_title
import tackle.shared.compose.generated.resources.status_alt_photo
import tackle.shared.compose.generated.resources.status_alt_photo_title
import tackle.shared.compose.generated.resources.status_alt_video_title
import tackle.shared.compose.generated.resources.status_image_alt_header

private const val PAGE_FRACTION = 0.9f

@Composable
internal fun AlternateTextContent(model: Model, dismiss: () -> Unit) {
    val mosaic = model.alternateText.source == AlternateText.Source.MOSAIC
    val title = stringResource(
        when {
            mosaic -> Res.string.status_alt_gallery_title
            model.mediaType == MediaAttachmentType.IMAGE -> Res.string.status_alt_photo_title
            model.mediaType == MediaAttachmentType.VIDEO || model.mediaType == MediaAttachmentType.GIFV -> Res.string.status_alt_video_title
            else -> Res.string.status_image_alt_header
        }
    )
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxWidth().alternateSheetHeight().testTag("AlternateSheet").semantics { paneTitle = title }.onPreviewKeyEvent {
            // Consume the full keystroke. The photo and video viewers close on Escape up.
            when (it.key) {
                Key.Escape -> if (it.type == KeyEventType.KeyUp) dismiss()
                Key.PageDown, Key.PageUp -> if (it.type == KeyEventType.KeyDown) {
                    val page = scroll.viewportSize * PAGE_FRACTION
                    scroll.dispatchRawDelta(if (it.key == Key.PageDown) page else -page)
                }
                else -> return@onPreviewKeyEvent false
            }
            true
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier.padding(top = 12.dp, bottom = 4.dp).size(32.dp, 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        )
        DescriptionHeader(title, dismiss)
        Column(
            Modifier.fillMaxWidth().testTag("AlternateDescriptions").verticalScroll(scroll).focusable()
                .padding(horizontal = 20.dp).padding(bottom = 24.dp),
        ) {
            model.alternateText.descriptions.forEachIndexed { index, description ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = 16.dp))
                val top = if (index == 0 && mosaic) 4.dp else 0.dp
                Row(
                    Modifier.fillMaxWidth().padding(top = top).semantics { isTraversalGroup = true },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (mosaic) description.number?.let { PhotoNumber(it) }
                    Text(description.text, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun PhotoNumber(number: Int) {
    val label = stringResource(Res.string.status_alt_photo, number)
    val accent = MaterialTheme.colorScheme.primary
    val diameter = with(LocalDensity.current) { 28.sp.toDp() }
    Box(
        Modifier.size(diameter).background(accent.copy(alpha = 0.07f), CircleShape)
            .clearAndSetSemantics {
                contentDescription = label
                heading()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            number.toString(), color = accent,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        )
    }
}

@Composable
private fun DescriptionHeader(title: String, dismiss: () -> Unit) {
    val close = remember { FocusRequester() }
    LaunchedEffect(close) { close.requestFocus() }
    Layout(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp),
        content = {
            Text(
                title, modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, letterSpacing = (-0.5).sp),
            )
            MulberryButton(
                text = stringResource(Res.string.status_alt_close),
                onClick = dismiss,
                modifier = Modifier.testTag("AlternateClose").focusRequester(close),
                priority = ButtonPriority.Text,
                size = ButtonSize.Compact,
            )
        },
    ) { children, constraints ->
        val (heading, button) = children.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val wrap = heading.width + 8.dp.roundToPx() + button.width > width
        val height = if (wrap) heading.height + button.height else maxOf(heading.height, button.height)
        layout(width, height) {
            heading.placeRelative(0, if (wrap) 0 else (height - heading.height) / 2)
            button.placeRelative(width - button.width, if (wrap) heading.height else (height - button.height) / 2)
        }
    }
}
