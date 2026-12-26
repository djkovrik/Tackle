package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.compactButtonStyle
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.auth_checking
import tackle.shared.compose.generated.resources.auth_connection_hint
import tackle.shared.compose.generated.resources.common_retry

@Composable
internal fun ScreenFailedToConnect(
    isRetrying: Boolean,
    modifier: Modifier = Modifier,
    onRetryClick: () -> Unit = {},
) = StartupContent(modifier) {
    val colors = MaterialTheme.colorScheme
    Text(
        stringResource(Res.string.auth_connection_hint),
        Modifier.padding(top = 8.dp, bottom = 24.dp),
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
    key(isRetrying) { RetryButton(isRetrying, onRetryClick) }
}

@Composable
private fun RetryButton(isRetrying: Boolean, onRetryClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val target = remember { FocusRequester() }
    var attached by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { attached = false } }
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, colors.onPrimary, TackleShapes.control) else Modifier
    Button(
        onClick = { if (attached && !isRetrying) onRetryClick() },
        enabled = !isRetrying,
        modifier = Modifier.testTag("auth-retry").tackleActionSize().focusRequester(target)
            .onFocusChanged { focused = it.isFocused }.then(ring).semantics {
                liveRegion = LiveRegionMode.Polite
                if (isRetrying) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = colors.secondaryContainer,
            disabledContentColor = colors.onSecondaryContainer,
        ),
        shape = TackleShapes.control,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        RetryIcon(isRetrying)
        val retry = stringResource(Res.string.common_retry)
        val checking = stringResource(Res.string.auth_checking)
        // Measure both translations, exposing only the current action to accessibility.
        Box(Modifier.padding(start = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                if (isRetrying) retry else checking,
                Modifier.alpha(0f).clearAndSetSemantics {},
                style = compactButtonStyle(),
            )
            Text(if (isRetrying) checking else retry, style = compactButtonStyle())
        }
    }
    if (!isRetrying) {
        LaunchedEffect(target) { target.requestFocus() }
    }
}

@Composable
private fun RetryIcon(pending: Boolean) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val rotation = if (pending && !reduced && !LocalInspectionMode.current) {
        val degrees by rememberInfiniteTransition().animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(ROTATION_MS, easing = LinearEasing)),
        )
        Modifier.graphicsLayer { rotationZ = degrees }
    } else Modifier
    AtlasGlyph(AtlasIcon.AUTH_RETRY, Modifier.size(20.dp).then(rotation))
}

private const val ROTATION_MS = 1_200
