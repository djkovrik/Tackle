@file:Suppress("WildcardImport")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlinx.cinterop.readValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import platform.AVFoundation.*
import platform.AVKit.*
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.*

private val audioPlayback = AudioPlayback(::IosAudio)
private const val VIDEO_SAMPLE_MS = 250L
private const val VIDEO_TIMESCALE = 1000

@Composable
internal actual fun AttachmentPlayer(attachment: MediaAttachment, modifier: Modifier) {
    if (attachment.type == MediaAttachmentType.AUDIO) {
        AudioControls(attachment, audioPlayback, modifier)
    } else {
        MobileVideo(attachment, modifier) { session -> VideoSurface(session) }
    }
}

@Composable
private fun VideoSurface(session: VideoPlayback) {
    val source = remember(session) {
        NSURL.URLWithString(session.item.url)?.takeIf { it.absoluteString == session.item.url }
    }
    if (source == null) {
        LaunchedEffect(session) { session.fail() }
        return
    }
    val video = remember(session) { IosVideo(AVPlayer.playerWithURL(source)) }
    val item = remember(video) { video.player.currentItem }
    if (item == null) {
        LaunchedEffect(session) { session.fail() }
        return
    }

    // AVKit renders the frame only. Recomposition and resizing must never issue Play.
    UIKitViewController(
        modifier = Modifier.fillMaxSize(),
        factory = {
            AVPlayerViewController().apply {
                showsPlaybackControls = false
                allowsPictureInPicturePlayback = false
                if (respondsToSelector(NSSelectorFromString("setAllowsVideoFrameAnalysis:"))) {
                    allowsVideoFrameAnalysis = false
                }
                player = video.player
            }
        },
        properties = UIKitInteropProperties(interactionMode = null),
        onRelease = { it.player = null },
    )
    DisposableEffect(video) {
        val center = NSNotificationCenter.defaultCenter
        val end = center.addObserverForName(
            AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue,
        ) {
            if (!session.closed) session.ended(
                CMTimeGetSeconds(video.player.currentTime()) * VIDEO_TIMESCALE,
                CMTimeGetSeconds(item.duration) * VIDEO_TIMESCALE,
            )
        }
        val failure = center.addObserverForName(
            AVPlayerItemFailedToPlayToEndTimeNotification, item, NSOperationQueue.mainQueue,
        ) { if (!session.closed) session.fail() }
        onDispose {
            center.removeObserver(end)
            center.removeObserver(failure)
            video.pause()
            item.cancelPendingSeeks()
            video.player.replaceCurrentItemWithPlayerItem(null)
        }
    }
    LaunchedEffect(video) {
        while (isActive && !session.closed) {
            when {
                item.status == AVPlayerItemStatusFailed || video.player.status == AVPlayerStatusFailed -> {
                    session.fail()
                    break
                }
                item.status == AVPlayerItemStatusReadyToPlay -> {
                    if (!session.state.ready) session.ready(video)
                    session.report(
                        CMTimeGetSeconds(video.player.currentTime()) * VIDEO_TIMESCALE,
                        CMTimeGetSeconds(item.duration) * VIDEO_TIMESCALE,
                        item.tracks.any { (it as? AVPlayerItemTrack)?.assetTrack?.mediaType == AVMediaTypeAudio },
                        nativePaused = video.player.timeControlStatus == AVPlayerTimeControlStatusPaused,
                        buffering = video.player.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate,
                    )
                }
            }
            delay(VIDEO_SAMPLE_MS)
        }
    }
}

private class IosVideo(val player: AVPlayer) : VideoDriver {
    init {
        player.setMuted(true)
    }

    override fun play() = player.play()
    override fun pause() = player.pause()
    override fun mute(muted: Boolean) = player.setMuted(muted)

    override fun seek(ms: Long) {
        val zero = kCMTimeZero.readValue()
        player.seekToTime(CMTimeMake(ms, VIDEO_TIMESCALE), zero, zero) {}
    }
}
