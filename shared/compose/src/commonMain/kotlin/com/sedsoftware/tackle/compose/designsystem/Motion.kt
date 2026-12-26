package com.sedsoftware.tackle.compose.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode

internal val MotionEasing = CubicBezierEasing(0.2f, 0f, 0.1f, 1f)
private const val READY_MS = 150

// A host override also makes previews and clock-driven tests independent of device settings.
@Suppress("CompositionLocalAllowlist")
val LocalReduceMotion = compositionLocalOf<Boolean?> { null }

@Composable
internal fun reduceMotion(): Boolean = LocalReduceMotion.current ?: (
    LocalInspectionMode.current || rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
)

private class FirstLoad(var pending: Boolean)

@Composable
internal fun Modifier.readyFade(waiting: Boolean, ready: Boolean): Modifier {
    val reduced = reduceMotion()
    val first = remember { FirstLoad(waiting && !ready && !reduced) }
    if (!ready) {
        if (!waiting || reduced) SideEffect { first.pending = false }
        return this
    }
    val opacity = remember { Animatable(if (first.pending && !reduced) 0f else 1f) }
    SideEffect { first.pending = false }
    LaunchedEffect(reduced) {
        if (reduced) opacity.snapTo(1f)
        else if (opacity.value < 1f) opacity.animateTo(1f, tween(READY_MS, easing = MotionEasing))
    }
    return if (reduced || opacity.value == 1f) this else graphicsLayer { alpha = opacity.value }
}
