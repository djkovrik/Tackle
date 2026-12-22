package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.currentItem
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVKit.AVPlayerViewController
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL

private val audioPlayback = AudioPlayback(::IosAudio)

internal actual val requiresVideoInsets: Boolean = true

@Composable
@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
internal actual fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier) {
    if (attachment.type == MediaAttachmentType.AUDIO) {
        AudioControls(attachment, audioPlayback, modifier)
    } else {
        key(attachment.id, attachment.url, attachment.type) {
            val url = remember { NSURL.URLWithString(attachment.url) }
            if (url != null) {
                VideoPlayer(url, attachment.type == MediaAttachmentType.GIFV, modifier)
            }
        }
    }
}

@Composable
@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class)
private fun VideoPlayer(url: NSURL, loop: Boolean, modifier: Modifier = Modifier) {
    val player = remember { AVPlayer.playerWithURL(url) }

    UIKitViewController(
        modifier = modifier,
        factory = {
            AVPlayerViewController().apply {
                this.player = player
                showsPlaybackControls = !loop
                allowsPictureInPicturePlayback = false
            }
        },
        onRelease = { it.player = null },
        properties = UIKitInteropProperties(isNativeAccessibilityEnabled = true),
    )

    DisposableEffect(player) {
        val center = NSNotificationCenter.defaultCenter
        val observer = if (loop) {
            center.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, player.currentItem, NSOperationQueue.mainQueue) {
                player.seekToTime(kCMTimeZero.readValue())
                player.play()
            }
        } else {
            null
        }
        player.play()
        onDispose {
            observer?.let { center.removeObserver(it) }
            player.pause()
            player.replaceCurrentItemWithPlayerItem(null)
        }
    }
}
