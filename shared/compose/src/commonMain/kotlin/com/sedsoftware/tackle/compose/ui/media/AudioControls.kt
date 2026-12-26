package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalAudioPermission
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.domain.model.MediaAttachment
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.media_pause
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_seek
import tackle.shared.compose.generated.resources.media_stop
import tackle.shared.compose.generated.resources.media_unavailable

@Composable
internal fun AudioControls(attachment: MediaAttachment, playback: AudioPlayback, modifier: Modifier = Modifier) {
    val allowed = rememberUpdatedState(LocalAudioPermission.current)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val row = remember(playback, lifecycle, attachment) {
        playback.bind(attachment)
    } ?: return
    DisposableEffect(row) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) row.stop()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            row.dispose()
        }
    }

    AudioPanel(
        state = row.reading,
        blocked = playback.blocked,
        onPlay = { if (allowed.value(attachment)) row.play() },
        onPause = row::pause,
        onStop = row::stop,
        onSeek = row::seek,
        modifier = modifier,
    )
}

@Composable
internal fun AudioPanel(
    state: AudioReading,
    blocked: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh, TackleShapes.media)
            .padding(TackleSpacing.step),
    ) {
        if (blocked || state.phase == AudioPhase.Failed) {
            Row(Modifier.heightIn(min = TackleSpacing.minimumTarget), verticalAlignment = Alignment.CenterVertically) {
                if (!blocked) {
                    IconButton(onClick = onPlay, modifier = Modifier.tackleActionSize()) {
                        Icon(Icons.Rounded.Refresh, stringResource(Res.string.common_retry))
                    }
                }
                Text(stringResource(Res.string.media_unavailable), Modifier.padding(8.dp), style = MaterialTheme.typography.bodyMedium)
            }
            return@BoxWithConstraints
        }

        val time = "${state.positionMs.timeLabel()} / ${state.durationMs?.timeLabel() ?: "--"}"
        val style = MaterialTheme.typography.labelMedium
        val clockWidth = rememberTextMeasurer().measure(time, style).size.width
        val active = state.phase != AudioPhase.Idle
        val ready = state.phase == AudioPhase.Playing || state.phase == AudioPhase.Paused
        val duration = state.durationMs?.takeIf { it > 0 && ready && (state.canSeek || state.seeking) }
        val buttons = if (active) TackleSpacing.minimumTarget * 2 else TackleSpacing.minimumTarget
        val track = if (duration != null) 80.dp else 0.dp
        val wrap = with(LocalDensity.current) { clockWidth.toDp() } + buttons + track + 16.dp > maxWidth
        val clock: @Composable () -> Unit = { Text(time, Modifier.padding(horizontal = 8.dp), style = style) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (ready || !active) {
                    val playing = state.phase == AudioPhase.Playing
                    FilledIconButton(onClick = if (playing) onPause else onPlay, modifier = Modifier.tackleActionSize()) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(if (playing) Res.string.media_pause else Res.string.media_play),
                        )
                    }
                } else {
                    CircularProgressIndicator(Modifier.size(TackleSpacing.minimumTarget).padding(12.dp))
                }
                if (active) {
                    IconButton(onClick = onStop, modifier = Modifier.tackleActionSize()) {
                        Icon(Icons.Rounded.Stop, stringResource(Res.string.media_stop))
                    }
                }
                if (duration != null) {
                    AudioSeek(state.positionMs, duration, state.canSeek, onSeek, Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (!wrap) clock()
            }
            if (wrap) clock()
        }
    }
}

private const val KEY_STEPS = 20

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun AudioSeek(position: Long, duration: Long, canSeek: Boolean, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val label = stringResource(Res.string.media_seek)
    var pending by remember(duration, onSeek) { mutableStateOf<Float?>(null) }
    val interaction = remember { MutableInteractionSource() }
    val value = pending ?: (position.toFloat() / duration)
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val ring = if (focused) Modifier.border(2.dp, colors.primary, TackleShapes.control) else Modifier
    Box(modifier.height(TackleSpacing.minimumTarget).then(ring)) {
        Slider(
            interactionSource = interaction,
            thumb = {
                Box(Modifier.height(TackleSpacing.minimumTarget), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(10.dp, 16.dp).background(colors.primary, CircleShape))
                }
            },
            track = {
                Box(Modifier.fillMaxWidth().height(4.dp).background(colors.onSurfaceVariant, CircleShape)) {
                    Box(Modifier.fillMaxWidth(value).height(4.dp).background(colors.primary, CircleShape))
                }
            },
            value = value,
            onValueChange = { if (canSeek) pending = it },
            onValueChangeFinished = {
                pending?.let { onSeek((it.toDouble() * duration).toLong()) }
                pending = null
            },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = label }.onPreviewKeyEvent { event ->
                if (event.key != Key.DirectionRight && event.key != Key.DirectionLeft) return@onPreviewKeyEvent false
                if (canSeek && event.type == KeyEventType.KeyDown) {
                    val forward = (event.key == Key.DirectionRight) != rtl
                    val step = (duration / KEY_STEPS).coerceAtLeast(1L)
                    onSeek(if (forward) position + minOf(duration - position, step) else (position - step).coerceAtLeast(0L))
                }
                true
            },
        )
    }
}

private const val MILLIS_PER_SECOND = 1000L
private const val CLOCK_BASE = 60

private fun Long.timeLabel(): String {
    val seconds = this / MILLIS_PER_SECOND
    val minutes = seconds / CLOCK_BASE
    val hours = minutes / CLOCK_BASE
    val prefix = if (hours > 0) "$hours:${(minutes % CLOCK_BASE).twoDigits()}" else minutes.toString()
    return "$prefix:${(seconds % CLOCK_BASE).twoDigits()}"
}

private fun Long.twoDigits() = toString().padStart(2, '0')
