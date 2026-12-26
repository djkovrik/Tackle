package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.constrainHeight
import com.sedsoftware.tackle.compose.designsystem.MotionEasing
import com.sedsoftware.tackle.compose.designsystem.reduceMotion
import kotlin.math.roundToInt

private const val SPOILER_MS = 170

@Composable
internal fun SpoilerText(
    label: String,
    expanded: Boolean,
    toggle: (Boolean) -> Unit,
    text: @Composable () -> Unit,
) {
    val reduced = reduceMotion()
    val trigger = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var requested by remember { mutableStateOf<Boolean?>(null) }
    val onToggle = {
        if (expanded && focused) trigger.requestFocus()
        requested = if (reduced) null else !expanded
        toggle(!expanded)
    }

    val target = if (expanded) 1f else 0f
    val progress = remember { Animatable(target) }
    val moving = !reduced && requested == expanded
    LaunchedEffect(expanded, reduced, requested) {
        if (moving) progress.animateTo(target, tween(SPOILER_MS, easing = MotionEasing))
        else progress.snapTo(target)
        requested = null
    }
    Column {
        SpoilerWarning(label, expanded, onToggle, Modifier.focusRequester(trigger))
        if (!expanded && !moving) return@Column
        val layer = if (reduced) null else rememberGraphicsLayer()
        val viewport = LocalWindowInfo.current.containerSize.height
        val reveal = if (!moving) Modifier else Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = progress.value
            clip = true
        }.layout { measurable, constraints ->
            val child = measurable.measure(constraints)
            val limit = if (viewport > 0) minOf(viewport, child.height) else child.height
            // Keep the off-screen tail continuous at both ends, including a reversal.
            val fraction = progress.value
            val tail = (child.height - limit) * fraction * fraction * fraction * fraction
            val height = constraints.constrainHeight((limit * fraction + tail).roundToInt())
            layout(child.width, height) { child.place(0, 0) }
        }
        if (expanded) {
            val capture = if (layer == null) Modifier else Modifier.drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
            Box(reveal.onFocusChanged { focused = it.hasFocus }.focusGroup().then(capture)) {
                text()
            }
        } else if (layer != null) {
            // Only the previous drawing survives a user collapse. Links, focus targets and
            // semantics leave immediately, and a late translation cannot change the drawing.
            val height = with(LocalDensity.current) { layer.size.height.toDp() }
            Spacer(reveal.fillMaxWidth().height(height).drawBehind { drawLayer(layer) }.pointerInput(Unit) { detectTapGestures {} })
        }
    }
}
