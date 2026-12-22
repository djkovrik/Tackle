package com.sedsoftware.tackle.compose.ui.editor.child.details.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.model.TackleImageParams
import com.sedsoftware.tackle.compose.widget.TackleImage
import com.sedsoftware.tackle.editor.details.EditorAttachmentDetailsComponent.Model
import com.sedsoftware.tackle.utils.extension.focusToOffset
import com.sedsoftware.tackle.utils.extension.offsetToFocus
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.details_down
import tackle.shared.compose.generated.resources.details_focus_hint
import tackle.shared.compose.generated.resources.details_left
import tackle.shared.compose.generated.resources.details_position
import tackle.shared.compose.generated.resources.details_right
import tackle.shared.compose.generated.resources.details_up
import kotlin.math.roundToInt

private const val STEP = 0.02f
private const val HALF_PERCENT_RANGE = 50

internal val Model.frameRatio: Float get() = params.ratio.takeIf { it.isFinite() && it > 0f } ?: 1f

@Composable
internal fun AttachmentFrame(model: Model, previewImage: @Composable (() -> Unit)?) {
    if (previewImage != null) {
        previewImage()
    } else {
        TackleImage(
            imageUrl = model.url,
            imageParams = TackleImageParams(blurhash = model.params.blurhash, ratio = model.frameRatio),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun AttachedImageFocusSelector(
    model: Model,
    onFocusChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    previewImage: @Composable (() -> Unit)? = null,
) {
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val (x, y) = model.focus
    val hint = stringResource(Res.string.details_focus_hint)
    val position = stringResource(Res.string.details_position, percent(x), percent(-y))
    fun move(dx: Float, dy: Float): Boolean {
        if (model.saving) return false
        onFocusChange((x + dx).coerceIn(-1f, 1f), (y + dy).coerceIn(-1f, 1f))
        return true
    }
    val actions = listOf(
        CustomAccessibilityAction(stringResource(Res.string.details_left)) { move(-STEP, 0f) },
        CustomAccessibilityAction(stringResource(Res.string.details_right)) { move(STEP, 0f) },
        CustomAccessibilityAction(stringResource(Res.string.details_up)) { move(0f, STEP) },
        CustomAccessibilityAction(stringResource(Res.string.details_down)) { move(0f, -STEP) },
    )
    val update by rememberUpdatedState(onFocusChange)
    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier.aspectRatio(model.frameRatio)
            .testTag("details:point")
            .focusRequester(requester)
            .semantics {
                contentDescription = hint
                stateDescription = position
                if (!model.saving) customActions = actions
            }
            .onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (it.key) {
                    Key.DirectionLeft -> move(-STEP, 0f)
                    Key.DirectionRight -> move(STEP, 0f)
                    Key.DirectionUp -> move(0f, STEP)
                    Key.DirectionDown -> move(0f, -STEP)
                    else -> false
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled = !model.saving)
            .pointerInput(model.saving) {
                if (!model.saving) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val halfWidth = (size.width / 2f).coerceAtLeast(1f)
                        val halfHeight = (size.height / 2f).coerceAtLeast(1f)
                        var pointer = down
                        while (pointer.pressed) {
                            pointer.consume()
                            val offset = (pointer.position.x - halfWidth) to (pointer.position.y - halfHeight)
                            val (fx, fy) = offset.offsetToFocus(halfWidth, halfHeight)
                            update(fx.coerceIn(-1f, 1f), fy.coerceIn(-1f, 1f))
                            pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        }
                    }
                }
            }
    ) {
        val offset = model.focus.focusToOffset(constraints.maxWidth / 2f, constraints.maxHeight / 2f)
        val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, TackleShapes.media) else Modifier
        Box(Modifier.fillMaxSize().clip(TackleShapes.media).then(ring)) { AttachmentFrame(model, previewImage) }
        Box(
            Modifier.offset { IntOffset(offset.first.roundToInt(), offset.second.roundToInt()) }
                .size(28.dp).border(2.dp, Color.Black, CircleShape)
                .background(Color.White.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
    LaunchedEffect(model.saving) { if (!model.saving) requester.requestFocus() }
}

private fun percent(value: Float) = "${((1f + value) * HALF_PERCENT_RANGE).roundToInt()}%"
