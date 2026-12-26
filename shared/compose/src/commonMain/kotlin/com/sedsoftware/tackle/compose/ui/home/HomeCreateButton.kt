package com.sedsoftware.tackle.compose.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.home_compose

internal expect val homeCreateInToolbar: Boolean
internal val CreateClearance = 80.dp
private const val SLIDE_MS = 170
private const val FADE_MS = 150

// Observe only travel consumed by the list. Pull-to-refresh and edge overscroll do not count.
internal class HomeScroll(
    private val list: LazyListState,
    density: Density,
    private val onMovement: (upward: Boolean, input: Boolean) -> Unit = { _, _ -> },
) : NestedScrollConnection {
    private val top = with(density) { 24.dp.toPx() }
    private val threshold = with(density) { 16.dp.toPx() }
    private var travel = 0f
    var visible by mutableStateOf(true)
        private set

    val atTop: Boolean get() = list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset <= top

    private var flinging = false
    private var beforeIndex = 0
    private var beforeOffset = 0

    override suspend fun onPreFling(available: Velocity): Velocity {
        flinging = available.y != 0f
        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        flinging = false
        return Velocity.Zero
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        beforeIndex = list.firstVisibleItemIndex
        beforeOffset = list.firstVisibleItemScrollOffset
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput || flinging) {
            // The nested child may consume some or all of a gesture. Count only feed movement.
            val delta = if (beforeIndex == list.firstVisibleItemIndex) {
                (list.firstVisibleItemScrollOffset - beforeOffset).toFloat()
            } else {
                -consumed.y
            }
            if (consumed.y * delta < 0f) {
                update(delta, atTop)
                onMovement(delta < 0f, source == NestedScrollSource.UserInput)
            }
        }
        return Offset.Zero
    }

    internal fun update(delta: Float, nearTop: Boolean) {
        if (nearTop) {
            visible = true
            travel = 0f
        } else {
            if (delta * travel < 0f) travel = 0f
            travel += delta
            if (kotlin.math.abs(travel) >= threshold) {
                visible = travel < 0f
                travel = 0f
            }
        }
    }
}

@Composable
internal fun HomeCreateButton(
    visible: Boolean,
    onClick: () -> Unit,
    reduceMotion: Boolean = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f,
    size: Dp = 56.dp,
) {
    var focused by remember { mutableStateOf(false) }
    val distance = with(LocalDensity.current) { CreateClearance.roundToPx() }
    val label = stringResource(Res.string.home_compose)
    val shape = RoundedCornerShape(20.dp)
    // Keep the control in keyboard traversal while clipping its off-screen hit target.
    val target = if (visible || focused) 0f else 1f
    val slide by animateFloatAsState(target, tween(if (reduceMotion) 0 else SLIDE_MS))
    val fade by animateFloatAsState(target, tween(if (reduceMotion) 0 else FADE_MS))
    Box(Modifier.size(size).then(if (slide == 0f || focused) Modifier else Modifier.clipToBounds())) {
        FloatingActionButton(
            onClick = onClick,
            shape = shape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(size)
                .offset { IntOffset(0, (distance * if (reduceMotion || focused) target else slide).toInt()) }
                .graphicsLayer { alpha = 1f - if (reduceMotion || focused) target else fade }
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label }
                .then(if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.onPrimary, shape) else Modifier),
        ) {
            AtlasGlyph(AtlasIcon.EDITOR_EDIT)
        }
    }
}
