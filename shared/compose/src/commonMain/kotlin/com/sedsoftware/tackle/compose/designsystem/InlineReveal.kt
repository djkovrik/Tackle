package com.sedsoftware.tackle.compose.designsystem

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment

private const val INLINE_MS = 170

@Composable
internal fun inlineReveal(): EnterTransition = if (reduceMotion()) {
    EnterTransition.None
} else {
    expandVertically(tween(INLINE_MS, easing = MotionEasing), expandFrom = Alignment.Top) +
        fadeIn(tween(INLINE_MS, easing = MotionEasing))
}
