package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.utils.extension.toVideoDuration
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
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val row = remember(playback, lifecycle, attachment.id, attachment.url, attachment.type) {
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

    val state = row.reading
    val playing = state.phase == AudioPhase.Playing
    val ready = playing || state.phase == AudioPhase.Paused
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            when {
                playback.blocked -> Text(stringResource(Res.string.media_unavailable))
                state.phase == AudioPhase.Failed -> {
                    IconButton(onClick = row::play) {
                        Icon(Icons.Rounded.Refresh, stringResource(Res.string.common_retry))
                    }
                    Text(stringResource(Res.string.media_unavailable))
                }
                else -> {
                    if (ready || state.phase == AudioPhase.Idle) {
                        IconButton(onClick = if (playing) row::pause else row::play) {
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                stringResource(if (playing) Res.string.media_pause else Res.string.media_play),
                            )
                        }
                    } else {
                        CircularProgressIndicator()
                    }
                    if (state.phase != AudioPhase.Idle) {
                        IconButton(onClick = row::stop) {
                            Icon(Icons.Rounded.Stop, stringResource(Res.string.media_stop))
                        }
                        Text("${state.positionMs.timeLabel()} / ${state.durationMs?.timeLabel() ?: "--"}")
                    }
                }
            }
        }
        val duration = state.durationMs
        if (ready && state.canSeek && duration != null) {
            val label = stringResource(Res.string.media_seek)
            var pending by remember(row) { mutableStateOf<Float?>(null) }
            Slider(
                value = pending ?: (state.positionMs.toFloat() / duration),
                onValueChange = { pending = it },
                onValueChangeFinished = {
                    pending?.let { row.seek((it * duration).toLong()) }
                    pending = null
                },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

private const val MILLIS_PER_SECOND = 1000f

private fun Long.timeLabel(): String = (this / MILLIS_PER_SECOND).toVideoDuration()
