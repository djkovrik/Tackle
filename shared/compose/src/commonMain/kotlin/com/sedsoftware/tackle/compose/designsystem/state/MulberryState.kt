package com.sedsoftware.tackle.compose.designsystem.state

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.drawErrorIcon
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tabIndicator

// D05.7. A null icon uses the posts illustration. The owner supplies a contextual action only when available.
@Composable
internal fun MulberryEmpty(
    title: String,
    description: String?,
    placement: StatePlacement,
    modifier: Modifier = Modifier,
    headingModifier: Modifier = Modifier,
    action: MessageAction? = null,
    icon: AtlasIcon? = null,
) = StateContent(
    title, description, placement, action, failure = false, icon = icon, modifier = modifier, headingModifier = headingModifier,
)

@Composable
internal fun MulberryFailure(
    title: String,
    reason: String,
    retry: MessageAction,
    placement: StatePlacement,
    modifier: Modifier = Modifier,
) {
    require(retry.label.isNotBlank()) { "Retry requires a non-blank label" }
    StateContent(title, reason, placement, retry, failure = true, icon = null, modifier = modifier)
}

@Composable
private fun StateContent(
    title: String,
    description: String?,
    placement: StatePlacement,
    action: MessageAction?,
    failure: Boolean,
    icon: AtlasIcon?,
    modifier: Modifier = Modifier,
    headingModifier: Modifier = Modifier,
) {
    val screen = placement == StatePlacement.Screen
    val colors = MaterialTheme.colorScheme
    val layout = if (screen) modifier.fillMaxSize().verticalScroll(rememberScrollState()) else modifier.fillMaxWidth()
    val align = if (screen) TextAlign.Center else TextAlign.Start
    Column(
        modifier = layout.padding(horizontal = TackleSpacing.screenEdge, vertical = 32.dp),
        horizontalAlignment = if (screen) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp, if (screen) Alignment.CenterVertically else Alignment.Top),
    ) {
        if (screen) {
            val background = if (failure) colors.errorContainer else colors.tabIndicator
            Box(Modifier.padding(bottom = 8.dp).size(72.dp).background(background, TackleShapes.avatar), Alignment.Center) {
                StateSymbol(failure, icon, Modifier.size(40.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!screen) StateSymbol(failure, icon, Modifier.padding(top = 2.dp).size(20.dp))
            Text(
                title,
                modifier = headingModifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                textAlign = align,
            )
        }
        if (description != null) Text(
            description,
            modifier = (if (screen) Modifier.widthIn(max = 280.dp) else Modifier)
                .semantics { if (failure) liveRegion = LiveRegionMode.Polite },
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = align,
        )
        if (action != null && action.label.isNotBlank()) {
            val priority = if (screen) ButtonPriority.Primary else ButtonPriority.Secondary
            MulberryButton(action.label, action.onClick, size = ButtonSize.Compact, priority = priority)
        }
    }
}

// Keep this footer in the owner's list so the existing items and reading position survive a retry.
@Composable
internal fun MulberryPageFailure(message: String, retry: MessageAction, modifier: Modifier = Modifier) {
    require(retry.label.isNotBlank()) { "Retry requires a non-blank label" }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp)) {
        val textWidth = with(LocalDensity.current) { 160.sp.toDp() }
        if (maxWidth < textWidth * 2) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PageReason(message, Modifier.fillMaxWidth())
                RetryButton(retry)
            }
        } else {
            val buttonWidth = maxWidth - textWidth
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PageReason(message, Modifier.weight(1f))
                RetryButton(retry, Modifier.widthIn(max = buttonWidth))
            }
        }
    }
}

@Composable
private fun RetryButton(retry: MessageAction, modifier: Modifier = Modifier) {
    MulberryButton(retry.label, retry.onClick, modifier, size = ButtonSize.Compact, priority = ButtonPriority.Secondary)
}

@Composable
private fun PageReason(message: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        StateSymbol(true, null, Modifier.size(20.dp))
        Text(
            message,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
        )
    }
}

@Composable
private fun StateSymbol(failure: Boolean, icon: AtlasIcon?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    when {
        failure -> Canvas(modifier) { drawErrorIcon(colors.error) }
        icon != null -> AtlasGlyph(icon, modifier, colors.primary)
        else -> Canvas(modifier) {
            scale(size.width / VIEW_BOX, pivot = Offset.Zero) {
                drawPath(postsPath, colors.primary, style = Stroke(STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

// feed-states.html#icon-posts, including the spark in the top right corner.
private const val VIEW_BOX = 24f
private const val STROKE = 1.5f
private val postsPath = PathParser().parsePathString(
    "M6 7h7q4 0 4 4v7q0 4-4 4H6q-4 0-4-4v-7q0-4 4-4Z" +
        "M5.15 11.9a1.65 1.65 0 1 0 3.3 0a1.65 1.65 0 1 0-3.3 0Z" +
        "M6 16h7M6 19h4M6 7q0-4 4-4h3M17 18q4 0 4-4v-4M19 1q.3 3.7 3.8 4Q19.3 5.3 19 9q-.3-3.7-3.8-4Q18.7 4.7 19 1Z",
).toPath()
