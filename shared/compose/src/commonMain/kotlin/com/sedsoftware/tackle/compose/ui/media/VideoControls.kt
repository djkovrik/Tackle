package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalVideoBack
import com.sedsoftware.tackle.domain.model.MediaAttachment
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun MobileVideo(
    attachment: MediaAttachment,
    modifier: Modifier = Modifier,
    surface: @Composable (VideoPlayback) -> Unit,
) = VideoHost(attachment, modifier) { session, labels ->
    surface(session)
    VideoControls(session, session.state, labels)
}

@Composable
internal fun VideoControls(session: VideoPlayback, state: VideoState, labels: VideoLabels, modifier: Modifier = Modifier) {
    val back = LocalVideoBack.current
    Box(
        modifier.fillMaxSize()
            .onFocusChanged { session.keyboard(it.hasFocus) }
            .focusGroup()
            .onKeyEvent {
                if (it.key != Key.Escape) return@onKeyEvent false
                if (it.type == KeyEventType.KeyUp) back()
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!state.ready) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = labels.loading })
            return@Box
        }
        VideoFrame(session, state, labels)
        if (state.visible) {
            IconButton(
                onClick = session::togglePlay,
                modifier = Modifier.size(64.dp).background(Scrim, CircleShape),
            ) {
                Icon(
                    if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (state.playing) labels.pause else labels.play,
                    modifier = Modifier.size(32.dp),
                    tint = Color.White,
                )
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Scrim).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.time, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                val total = state.durationMs
                if (total != null) {
                    var pending by remember { mutableStateOf<Float?>(null) }
                    Slider(
                        value = pending ?: (state.positionMs.toFloat() / total),
                        onValueChange = {
                            session.interact()
                            pending = it
                        },
                        onValueChangeFinished = {
                            pending?.let { session.seek((it * total).toLong()) }
                            pending = null
                        },
                        modifier = Modifier.weight(1f).pointerInput(session) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                session.scrub(true)
                                try {
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Final)
                                    } while (event.changes.any { it.pressed })
                                } finally {
                                    session.scrub(false)
                                }
                            }
                        }.semantics {
                            contentDescription = labels.seek
                            stateDescription = state.time
                        },
                    )
                }
                if (state.hasAudio) {
                    IconButton(onClick = session::toggleMute) {
                        Icon(
                            if (state.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            if (state.muted) labels.unmute else labels.mute,
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoFrame(session: VideoPlayback, state: VideoState, labels: VideoLabels) {
    Box(
        Modifier.fillMaxSize()
            .semantics {
                role = Role.Button
                contentDescription = if (state.visible) labels.hide else labels.show
                onClick {
                    session.toggleControls()
                    true
                }
                if (state.durationMs != null) {
                    customActions = listOf(
                        CustomAccessibilityAction(labels.backward) { session.skip(false); true },
                        CustomAccessibilityAction(labels.forward) { session.skip(true); true },
                    )
                }
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionLeft -> session.skip(false)
                    Key.DirectionRight -> session.skip(true)
                    Key.Enter, Key.NumPadEnter -> session.toggleControls()
                    Key.Spacebar -> session.togglePlay()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .pointerInput(session) {
                coroutineScope {
                    val taps = VideoTaps()
                    var pending: Job? = null
                    var tapInteraction = session.interaction
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                        up.consume()
                        pending?.cancel()
                        if (session.interaction != tapInteraction) taps.flush()
                        when (val action = taps.tap(up.uptimeMillis, up.position.x >= size.width / 2f)) {
                            VideoTap.Forward -> session.skip(true)
                            VideoTap.Backward -> session.skip(false)
                            VideoTap.Single, null -> {
                                if (action == VideoTap.Single) session.toggleControls()
                                val interaction = session.interaction
                                tapInteraction = interaction
                                pending = launch {
                                    delay(DOUBLE_TAP_MS + 1L)
                                    if (taps.flush() != null && session.interaction == interaction) session.toggleControls()
                                }
                            }
                        }
                    }
                }
            }
    )
}

private val Scrim = Color.Black.copy(alpha = 0.72f)
