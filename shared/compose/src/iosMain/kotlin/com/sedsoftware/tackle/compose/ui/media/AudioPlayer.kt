package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.utils.extension.toVideoDuration
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.rate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.media_pause
import tackle.shared.compose.generated.resources.media_play
import tackle.shared.compose.generated.resources.media_unavailable

@Composable
@OptIn(ExperimentalForeignApi::class)
internal fun AudioPlayer(url: NSURL, modifier: Modifier = Modifier) {
    var player by remember { mutableStateOf<AVPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(Float.NaN) }
    var failed by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }

    player?.let { active ->
        DisposableEffect(active) {
            val center = NSNotificationCenter.defaultCenter
            val observer = center.addObserverForName(
                AVPlayerItemDidPlayToEndTimeNotification,
                active.currentItem,
                NSOperationQueue.mainQueue,
            ) {
                ended = true
                playing = false
                if (duration.isFinite()) position = duration
            }
            active.play()
            onDispose {
                center.removeObserver(observer)
                active.pause()
                active.replaceCurrentItemWithPlayerItem(null)
            }
        }
        LaunchedEffect(active, playing) {
            while (playing) {
                val item = active.currentItem
                failed = item == null || item.status == AVPlayerItemStatusFailed
                duration = item?.let { CMTimeGetSeconds(it.duration).toFloat() } ?: Float.NaN
                position = CMTimeGetSeconds(active.currentTime()).toFloat().takeIf { it.isFinite() } ?: 0f
                playing = !failed && active.rate > 0f
                delay(POSITION_INTERVAL_MS)
            }
        }
    }

    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            val active = player
            if (active == null || failed) {
                player = AVPlayer.playerWithURL(url)
                failed = false
            } else if (playing) {
                active.pause()
            } else {
                if (ended) active.seekToTime(kCMTimeZero.readValue())
                ended = false
                active.play()
            }
            playing = !playing
        }) {
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (playing) Res.string.media_pause else Res.string.media_play),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        if (failed) {
            Text(stringResource(Res.string.media_unavailable))
        } else if (player != null) {
            val total = if (duration.isFinite()) duration.toVideoDuration() else "--"
            Text("${position.toVideoDuration()} / $total")
        }
    }
}

private const val POSITION_INTERVAL_MS = 250L
