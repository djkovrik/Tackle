package com.sedsoftware.tackle.compose.ui.editor.child.details.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.editor.details.model.AttachmentParams
import com.sedsoftware.tackle.utils.extension.focusToOffset
import com.sedsoftware.tackle.utils.extension.offsetToFocus
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

@Composable
internal fun AttachedImageFocusSelector(
    url: String,
    focus: Pair<Float, Float>,
    imageParams: AttachmentParams,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onFocusChange: (Float, Float) -> Unit = { _, _ -> },
) {
    val indicatorSize: Dp = 48.dp

    val ratio = imageParams.ratio.takeIf { it.isFinite() && it > 0f } ?: 1f
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
    ) {
        val middlePointX = (constraints.maxWidth / 2f).coerceAtLeast(1f)
        val middlePointY = (constraints.maxHeight / 2f).coerceAtLeast(1f)
        val focusOffset by rememberUpdatedState(focus.focusToOffset(middlePointX, middlePointY))

        TackleImage(
            imageUrl = url,
            imageParams = TackleImageParams(
                blurhash = imageParams.blurhash,
                ratio = ratio,
            ),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape = MaterialTheme.shapes.extraSmall),
        )

        FocusPointerIndicator(
            size = indicatorSize,
            modifier = Modifier
                .offset { IntOffset(x = focusOffset.first.roundToInt(), y = focusOffset.second.roundToInt()) }
                .pointerInput(enabled, middlePointX, middlePointY) {
                    if (!enabled) return@pointerInput
                    var offsetX = 0f
                    var offsetY = 0f
                    detectDragGestures(
                        onDragStart = {
                            offsetX = focusOffset.first
                            offsetY = focusOffset.second
                        }
                    ) { change: PointerInputChange, dragAmount: Offset ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(-middlePointX, middlePointX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(-middlePointY, middlePointY)
                        val newFocus = (offsetX to offsetY).offsetToFocus(middlePointX, middlePointY)
                        onFocusChange.invoke(newFocus.first, newFocus.second)
                    }
                }
        )
    }
}

@Composable
internal fun FocusPointerIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    color: Color = MaterialTheme.colorScheme.surfaceBright,
) {
    Box(
        modifier = modifier
            .size(size = size)
            .background(
                color = color.copy(
                    alpha = 0.5f,
                ),
                shape = CircleShape,
            )
            .clip(shape = CircleShape)
            .border(
                width = 1.dp,
                color = color.copy(
                    alpha = 0.75f
                ),
                shape = CircleShape
            ),
    )
}

@Preview
@Composable
private fun FocusPointerIndicatorPreview() {
    TackleScreenPreview {
        Surface(color = MaterialTheme.colorScheme.inverseSurface) {
            FocusPointerIndicator(modifier = Modifier.padding(all = 4.dp))
        }
    }
}
