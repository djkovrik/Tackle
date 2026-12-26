package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.reduceMotion
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val compactButtonPadding = 12.dp

@Composable
internal fun compactButtonStyle() = MaterialTheme.typography.bodySmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)

internal enum class ButtonSize { Compact, Regular }
internal enum class ButtonPriority { Primary, Secondary, Text, DestructiveText }

// D05.1. The caller owns the pending operation and clears loading on completion or failure.
@Composable
internal fun MulberryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: ButtonSize = ButtonSize.Regular,
    priority: ButtonPriority = ButtonPriority.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: AtlasIcon? = null,
    trailingIcon: AtlasIcon? = null,
) {
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (priority) {
        ButtonPriority.Primary -> colors.primary to colors.onPrimary
        ButtonPriority.Secondary -> colors.secondaryContainer to colors.onSecondaryContainer
        ButtonPriority.Text -> Color.Transparent to colors.primary
        ButtonPriority.DestructiveText -> Color.Transparent to colors.error
    }
    val compact = size == ButtonSize.Compact
    val style = if (compact) compactButtonStyle() else MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
    val interactions = remember { MutableInteractionSource() }
    val focused = interactions.collectIsFocusedAsState().value
    val available = enabled && !loading
    // Draw both strokes inside the hit target without changing the measured label or bounds.
    val focusRing = if (focused) {
        Modifier.border(2.dp, colors.primary, TackleShapes.control)
            .border(4.dp, colors.surface, TackleShapes.control)
    } else Modifier
    val fill = Modifier
        .wrapContentHeight()
        .heightIn(min = if (compact) 36.dp else 40.dp)
        .alpha(if (enabled || loading) 1f else DISABLED_OPACITY)
        .background(background, TackleShapes.control)
    Box(
        modifier = modifier.clip(TackleShapes.control)
            .clickable(
                enabled = available,
                role = Role.Button,
                interactionSource = interactions,
                indication = LocalIndication.current,
            ) { if (available) onClick() }
            .semantics { if (loading) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
            .tackleActionSize()
            .then(focusRing)
            .then(fill),
        contentAlignment = Alignment.Center,
    ) {
        val reduced = reduceMotion()
        val fade = if (reduced) null else buttonFade(loading, text)
        // Keep the label measured, even when it wraps. The spinner never determines the size.
        Row(
            modifier = Modifier.labelVisibility(fade, reduced && loading)
                .padding(horizontal = if (compact) compactButtonPadding else 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) AtlasGlyph(icon, Modifier.padding(end = 8.dp).size(18.dp), foreground)
            val label = if (trailingIcon != null) Modifier.weight(1f, fill = false) else Modifier
            Text(text, label, color = foreground, textAlign = TextAlign.Center, style = style)
            if (trailingIcon != null) AtlasGlyph(trailingIcon, Modifier.padding(start = 4.dp).size(18.dp), foreground)
        }
        val indicator = Modifier.size(20.dp).clearAndSetSemantics {}
        if (fade != null) {
            CircularProgressIndicator(
                modifier = indicator.graphicsLayer { alpha = fade.spinner.value },
                color = foreground,
                strokeWidth = 2.dp,
                trackColor = Color.Transparent,
            )
        } else if (reduced && loading) {
            CircularProgressIndicator(
                progress = { STATIC_ARC_FRACTION },
                modifier = indicator,
                color = foreground,
                strokeWidth = 2.dp,
                trackColor = Color.Transparent,
            )
        }
    }
}

private fun Modifier.labelVisibility(fade: ButtonFade?, hidden: Boolean): Modifier = when {
    fade != null -> graphicsLayer { alpha = fade.label.value }
    hidden -> alpha(0f)
    else -> this
}

private const val DISABLED_OPACITY = 0.46f
private const val STATIC_ARC_FRACTION = 0.75f
private const val LOADING_GRACE_MS = 120L
private const val FADE_OUT_MS = 140
private const val FADE_IN_MS = 160
private const val FADE_IN_DELAY_MS = 60

// An already busy button can be restored, or re-enter the viewport. Start it at the final frame.
@Composable
private fun buttonFade(loading: Boolean, text: String): ButtonFade? {
    var fade by remember { mutableStateOf(if (loading) ButtonFade(true) else null) }
    if (loading || fade != null) {
        LaunchedEffect(loading, text) {
            if (loading && fade == null) {
                delay(LOADING_GRACE_MS)
                fade = ButtonFade(false)
            }
            fade?.transition(loading)
            if (!loading) fade = null
        }
    }
    return fade
}

private class ButtonFade(busy: Boolean) {
    val label = Animatable(if (busy) 0f else 1f)
    val spinner = Animatable(if (busy) 1f else 0f)

    suspend fun transition(loading: Boolean) = coroutineScope {
        val outgoing = if (loading) label else spinner
        val incoming = if (loading) spinner else label
        if (outgoing.value == 0f && incoming.value == 1f) return@coroutineScope
        launch { outgoing.animateTo(0f, tween(FADE_OUT_MS, easing = EaseInOut)) }
        incoming.animateTo(1f, tween(FADE_IN_MS, delayMillis = FADE_IN_DELAY_MS, easing = EaseInOut))
    }
}
