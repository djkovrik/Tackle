package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.MotionEasing
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.reduceMotion
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.auth_details
import tackle.shared.compose.generated.resources.auth_less
import kotlin.math.roundToInt

private const val SHORT_DESCRIPTION = 135
private const val REVEAL_MS = 190
private const val APPEAR_MS = 150
private const val HIDE_MS = 100

// One timeline. The first unit reveals the server, the second only its long description.
// A tap during entry retargets the same height, without multiplying two animated sizes.
internal class ServerDisclosure {
    var expanded by mutableStateOf(false)
    var loadingHeight by mutableIntStateOf(0)
}

@Composable
internal fun ServerDisclosure.progress(loaded: Boolean): State<Float> {
    val target = when {
        !loaded -> 0f
        expanded -> 2f
        else -> 1f
    }
    if (reduceMotion()) return rememberUpdatedState(target)
    val height = remember(this) { Animatable(target) }
    LaunchedEffect(height, target) {
        if (loaded) height.animateTo(target, tween(REVEAL_MS, easing = MotionEasing))
        else height.snapTo(0f)
    }
    return height.asState()
}

internal fun Modifier.revealHeight(fraction: () -> Float): Modifier = clipToBounds().layout { measurable, constraints ->
    val child = measurable.measure(constraints)
    layout(child.width, (child.height * fraction()).roundToInt()) { child.placeRelative(0, 0) }
}

internal fun Modifier.cancelMovedPress(progress: State<Float>) = pointerInput(progress) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = progress.value
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (progress.value != start) change.consume()
                break
            }
        }
    }
}

@Composable
internal fun serverAlpha(visible: Boolean, owner: ServerDisclosure): State<Float> {
    val target = if (visible) 1f else 0f
    if (reduceMotion()) return rememberUpdatedState(target)
    val opacity = remember(owner) { Animatable(target) }
    LaunchedEffect(opacity, target) {
        opacity.animateTo(target, tween(if (visible) APPEAR_MS else HIDE_MS, easing = MotionEasing))
    }
    return opacity.asState()
}

@Composable
internal fun ServerInfo(
    name: String,
    description: String,
    disclosure: ServerDisclosure = remember(name, description) { ServerDisclosure() },
    progress: State<Float> = disclosure.progress(true),
    title: String = "",
) {
    val expanded = disclosure.expanded
    val long = description.length > SHORT_DESCRIPTION || description.count { it == '\n' } > 2
    Column {
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (title.isNotBlank() && !title.equals(name, ignoreCase = true)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (long) {
            MulberryButton(
                stringResource(if (expanded) Res.string.auth_less else Res.string.auth_details),
                onClick = { disclosure.expanded = !expanded },
                modifier = Modifier.testTag("auth-description"),
                priority = ButtonPriority.Text,
                trailingIcon = if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE,
            )
        }
        val alpha = serverAlpha(!long || expanded, disclosure)
        val visible = !long || expanded || progress.value > 1f
        if (description.isNotBlank() && visible) {
            val accessible = if (long && !expanded) Modifier.clearAndSetSemantics {} else Modifier
            val visibility = if (long) accessible.revealHeight { (progress.value - 1f).coerceAtLeast(0f) } else Modifier
            Text(
                description, visibility.graphicsLayer { this.alpha = alpha.value }.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview
@Composable
private fun PreviewServerInfoLight() {
    TackleScreenPreview {
        ServerInfo(
            name = "Mastodon",
            description = "A general-purpose Mastodon server with a 500 character limit. All languages are welcome."
        )
    }
}

@Preview
@Composable
private fun PreviewServerInfoDark() {
    TackleScreenPreview(darkTheme = true) {
        ServerInfo(
            name = "Mastodon",
            description = "A general-purpose Mastodon server with a 500 character limit. All languages are welcome."
        )
    }
}
