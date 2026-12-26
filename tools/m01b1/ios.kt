@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType.GIFV
import kotlinx.cinterop.readValue
import kotlinx.coroutines.*
import platform.AVFoundation.*
import platform.AVKit.AVPlayerViewController
import platform.CoreMedia.*
import platform.Foundation.*

@Composable
internal actual fun Candidate(session: VideoSession, revision: Int) {
    val player = remember { AVPlayer.playerWithURL(checkNotNull(NSURL.URLWithString(session.item.url))) }
    val item = remember { checkNotNull(player.currentItem) }
    var ended by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        UIKitViewController(
            modifier = Modifier.fillMaxSize(),
            factory = {
                AVPlayerViewController().apply {
                    this.player = player
                    showsPlaybackControls = false
                    allowsPictureInPicturePlayback = false
                }
            },
            properties = UIKitInteropProperties(interactionMode = null),
            update = { session.log("UIKit update=$revision rate=${player.rate}") },
            onRelease = { it.player = null; session.log("detached AVKit") },
        )
        ComposeInput(session)
    }
    DisposableEffect(player) {
        val center = NSNotificationCenter.defaultCenter
        var wantsPlay = true
        val end = center.addObserverForName(
            AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue,
        ) {
            if (!session.closed) {
                if (session.item.type == GIFV && wantsPlay) {
                    player.seekToTime(kCMTimeZero.readValue())
                    player.play()
                } else ended = true
            }
        }
        val failure = center.addObserverForName(
            AVPlayerItemFailedToPlayToEndTimeNotification, item, NSOperationQueue.mainQueue,
        ) { session.fail("failed to end") }
        session.transport = { play ->
            wantsPlay = play
            if (play) {
                if (ended) player.seekToTime(kCMTimeZero.readValue())
                ended = false
                player.play()
            } else player.pause()
        }
        session.seek = { ms ->
            ended = false
            val zero = kCMTimeZero.readValue()
            player.seekToTime(CMTimeMake(ms, 1000), zero, zero) { session.log("seek finished=$it late=${session.closed}") }
        }
        player.setMuted(true)
        player.play()
        onDispose {
            session.close()
            center.removeObserver(end)
            center.removeObserver(failure)
            player.pause()
            player.replaceCurrentItemWithPlayerItem(null)
            check(player.currentItem == null)
            session.log("released AVPlayer empty=true")
        }
    }
    LaunchedEffect(player) {
        while (isActive) {
            when {
                item.status == AVPlayerItemStatusFailed || player.status == AVPlayerStatusFailed ->
                    session.fail("AVPlayer ${item.error?.code}")
                item.status == AVPlayerItemStatusReadyToPlay -> {
                    val state = if (ended) "ended" else if (player.rate > 0f) "playing" else "paused"
                    session.report(state, CMTimeGetSeconds(player.currentTime()) * 1000, CMTimeGetSeconds(item.duration) * 1000)
                }
            }
            delay(250)
        }
    }
}
