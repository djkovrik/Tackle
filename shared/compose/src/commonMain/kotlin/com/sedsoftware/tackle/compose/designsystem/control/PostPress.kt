package com.sedsoftware.tackle.compose.designsystem.control

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import com.sedsoftware.tackle.compose.designsystem.MotionEasing
import com.sedsoftware.tackle.compose.designsystem.reduceMotion
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val PRESSED_SCALE = 0.9f
private const val PRESS_MS = 70
private const val RELEASE_MS = 120

@Composable
internal fun rememberPostPress(enabled: Boolean): MutableInteractionSource? =
    if (enabled && !reduceMotion()) remember { MutableInteractionSource() } else null

@Composable
internal fun Modifier.postPress(source: MutableInteractionSource?): Modifier {
    if (source == null) return this
    var factor by remember(source) { mutableStateOf<Animatable<Float, AnimationVector1D>?>(null) }
    LaunchedEffect(source) {
        var animation: Job? = null
        source.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> {
                    animation?.cancel()
                    val scale = factor ?: Animatable(1f).also { factor = it }
                    animation = launch { scale.animateTo(PRESSED_SCALE, tween(PRESS_MS, easing = MotionEasing)) }
                }
                is PressInteraction.Release -> {
                    // Scrollable parents may deliver both events in one frame. Only the drawing waits.
                    val press = animation
                    animation = launch {
                        press?.join()
                        factor?.animateTo(1f, tween(RELEASE_MS, easing = MotionEasing))
                    }
                }
                is PressInteraction.Cancel -> {
                    animation?.cancel()
                    factor?.snapTo(1f)
                }
            }
        }
    }
    return drawWithContent {
        val amount = factor?.value ?: 1f
        if (amount == 1f) drawContent()
        else scale(amount) { this@drawWithContent.drawContent() }
    }
}
