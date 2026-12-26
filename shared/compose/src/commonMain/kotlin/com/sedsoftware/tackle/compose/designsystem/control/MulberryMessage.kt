package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.onWarningContainer
import com.sedsoftware.tackle.compose.designsystem.theme.warningContainer

internal enum class MessageKind { Info, Success, Warning, Error }

internal class MessageAction(val label: String, val onClick: () -> Unit)

// D05.6. The host owns placement, lifetime and the operation behind an optional action.
@Composable
internal fun MulberryMessage(
    message: String,
    kind: MessageKind,
    modifier: Modifier = Modifier,
    action: MessageAction? = null,
) {
    val colors = MaterialTheme.colorScheme
    val (fill, tone) = when (kind) {
        MessageKind.Info, MessageKind.Success -> colors.surface to colors.primary
        MessageKind.Warning -> colors.warningContainer to colors.onWarningContainer
        MessageKind.Error -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        shape = TackleShapes.media,
        color = fill,
        contentColor = colors.onSurface,
        border = if (fill == colors.surface) BorderStroke(1.dp, colors.outlineVariant) else null,
        shadowElevation = 3.dp,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 14.dp, top = 4.dp, end = 6.dp, bottom = 4.dp)) {
            // Reserve twelve em for the message even with a long translated action.
            val minimumText = with(LocalDensity.current) { 168.sp.toDp() }
            if (action == null || action.label.isBlank()) {
                MessageBody(message, kind, tone, Modifier.fillMaxWidth())
            } else if (maxWidth < minimumText * 2) {
                Column(horizontalAlignment = Alignment.End) {
                    MessageBody(message, kind, tone, Modifier.fillMaxWidth())
                    MessageButton(action)
                }
            } else {
                val buttonWidth = maxWidth - minimumText
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MessageBody(message, kind, tone, Modifier.weight(1f))
                    MessageButton(action, Modifier.widthIn(max = buttonWidth))
                }
            }
        }
    }
}

@Composable
private fun MessageButton(action: MessageAction, modifier: Modifier = Modifier) {
    MulberryButton(action.label, action.onClick, modifier, size = ButtonSize.Compact, priority = ButtonPriority.Text)
}

@Composable
private fun MessageBody(message: String, kind: MessageKind, tone: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(top = 8.dp, bottom = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val icon = Modifier.size(20.dp)
        when (kind) {
            MessageKind.Info -> AtlasGlyph(AtlasIcon.STATUS_APP_INFO, icon, tone)
            MessageKind.Success -> AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, icon, tone)
            MessageKind.Warning -> AtlasGlyph(AtlasIcon.EDITOR_ALERT, icon, tone)
            MessageKind.Error -> Canvas(icon) { drawErrorIcon(tone) }
        }
        Text(message, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp))
    }
}

// Circular error glyph from feedback.html, distinct from the warning triangle.
@Suppress("MagicNumber") // Preserve the SVG path coordinates in the original viewBox.
internal fun DrawScope.drawErrorIcon(tone: Color) {
    val unit = size.width / 24f
    drawCircle(tone, 9.5f * unit, style = Stroke(1.5f * unit))
    drawLine(tone, Offset(12f, 7f) * unit, Offset(12f, 13f) * unit, 1.5f * unit, StrokeCap.Round)
    drawLine(tone, Offset(12f, 16f) * unit, Offset(12f, 16.3f) * unit, 1.5f * unit, StrokeCap.Round)
}
