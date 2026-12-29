package com.sedsoftware.tackle.compose.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalInspectionMode

// App hosts opt in. Standalone components and test hosts are still by default.
@Suppress("CompositionLocalAllowlist")
internal val LocalSkeletonShimmer = compositionLocalOf { false }

private const val SWEEP_MS = 1_600
private const val LIGHT_HIGHLIGHT = 0.8f
private const val DARK_HIGHLIGHT = 0.12f

internal class SkeletonFill(val base: Color, val highlight: Color, val phase: State<Float>?)

@Composable
internal fun skeletonFill(reduced: Boolean = reduceMotion()): SkeletonFill {
    val colors = MaterialTheme.colorScheme
    val highlight = if (colors.surface.luminance() > colors.onSurface.luminance()) {
        colors.surface.copy(alpha = LIGHT_HIGHLIGHT)
    } else {
        colors.onSurface.copy(alpha = DARK_HIGHLIGHT)
    }
    val phase = if (LocalSkeletonShimmer.current && !reduced && !LocalInspectionMode.current) {
        rememberInfiniteTransition(label = "Loading skeleton").animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(SWEEP_MS, easing = LinearEasing)),
            label = "Highlight position",
        )
    } else null
    return SkeletonFill(colors.secondaryContainer, highlight, phase)
}

internal fun Modifier.skeleton(fill: SkeletonFill, shape: Shape = RectangleShape): Modifier {
    val base = background(fill.base, shape)
    val phase = fill.phase ?: return base
    // Cache the outline and gradient. Read the shared clock only at draw time.
    return base.drawWithCache {
        val mask = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val edge = fill.highlight.copy(alpha = 0f)
        val band = Brush.horizontalGradient(listOf(edge, fill.highlight, edge))
        onDrawBehind {
            clipPath(mask) {
                translate(left = size.width * phase.value) { drawRect(band) }
            }
        }
    }
}
