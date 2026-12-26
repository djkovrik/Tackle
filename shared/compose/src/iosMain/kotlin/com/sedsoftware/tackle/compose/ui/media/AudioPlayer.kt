@file:Suppress("WildcardImport")
@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.sedsoftware.tackle.compose.ui.media

import kotlinx.cinterop.*
import platform.CoreMedia.CMTimeRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import platform.AVFoundation.*
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.*

private enum class Step { Preparing, Starting, Playing, Pausing, Paused, Seeking }

private const val COMMAND_TIMEOUT_SECONDS = 8.0
private const val PREPARE_TIMEOUT_SECONDS = 15.0
private const val POLL_INTERVAL_MS = 150L
private const val TIMESCALE = 1000
private const val END_TOLERANCE_SECONDS = 0.025

private fun now() = NSProcessInfo.processInfo.systemUptime

internal class IosAudio : AudioDriver {
    private val scope = CoroutineScope(Dispatchers.Main)
    private val center = NSNotificationCenter.defaultCenter
    private var player: AVPlayer? = null
    private var events: AudioDriver.Events? = null
    private var endObserver: Any? = null
    private var failureObserver: Any? = null
    private var step = Step.Preparing
    private var generation = 0L
    private var sample = 0L
    private var deadline = 0.0
    private var pauseBy = Double.POSITIVE_INFINITY
    private var progressBy = Double.POSITIVE_INFINITY
    private var previous: Long? = null
    private var released = false
    private var resumeAfterSeek = Step.Paused
    private var afterSeek: (() -> Unit)? = null

    override fun prepare(url: String, events: AudioDriver.Events) {
        check(!released)
        this.events = events
        deadline = now() + PREPARE_TIMEOUT_SECONDS
        val source = checkNotNull(NSURL.URLWithString(url))
        check(source.absoluteString == url)
        val p = AVPlayer.playerWithURL(source)
        player = p
        val item = checkNotNull(p.currentItem)
        failureObserver = center.addObserverForName(
            AVPlayerItemFailedToPlayToEndTimeNotification, item, NSOperationQueue.mainQueue,
        ) { fail() }
        scope.launch {
            while (isActive && !released) {
                guarded { poll(p, item) }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun guarded(action: () -> Unit) {
        if (released) return
        runCatching(action).onFailure { fail() }
    }

    private fun fail() {
        if (released) return
        events?.failed()
    }

    // A seek disables the slider until a new position is published. Only transport may queue.
    // After Pause/Resume is requested the model disables further requests.
    private fun issue(command: Long, next: Step, action: (AVPlayer) -> Unit) {
        if (released) return
        if (next == Step.Pausing && !pauseBy.isFinite()) pauseBy = now() + COMMAND_TIMEOUT_SECONDS
        if (now() >= pauseBy) return fail()
        if (step == Step.Seeking) {
            check(next != Step.Seeking)
            afterSeek = { issue(command, next, action) }
            return
        }
        val p = checkNotNull(player)
        val item = checkNotNull(p.currentItem)
        if (next == Step.Seeking) resumeAfterSeek = step
        generation = command
        sample = 0
        previous = null
        step = next
        deadline = now() + COMMAND_TIMEOUT_SECONDS
        endObserver?.let { center.removeObserver(it) }
        endObserver = center.addObserverForName(
            AVPlayerItemDidPlayToEndTimeNotification, item, NSOperationQueue.mainQueue,
        ) {
            val playing = step == Step.Playing || step == Step.Starting
            if (!released && generation == command && playing) {
                val length = CMTimeGetSeconds(item.duration)
                val position = CMTimeGetSeconds(p.currentTime())
                if (!length.isFinite() || position >= length - END_TOLERANCE_SECONDS) events?.ended(command)
            }
        }
        action(p)
    }

    override fun play(command: Long) = issue(command, Step.Starting) { it.play() }

    override fun pause(command: Long) = issue(command, Step.Pausing) { it.pause() }

    private fun covers(item: AVPlayerItem, ms: Long) = item.seekableTimeRanges.any { value ->
        memScoped {
            val range = alloc<CMTimeRange>()
            (value as NSValue).getValue(range.ptr, sizeOf<CMTimeRange>().toULong())
            val first = CMTimeGetSeconds(range.start.readValue()) * TIMESCALE
            val length = CMTimeGetSeconds(range.duration.readValue()) * TIMESCALE
            first.isFinite() && length.isFinite() && ms >= first && ms <= first + length
        }
    }

    override fun seek(milliseconds: Long, command: Long) {
        issue(command, Step.Seeking) { p ->
            if (!covers(checkNotNull(p.currentItem), milliseconds)) return@issue fail()
            val zero = kCMTimeZero.readValue()
            p.seekToTime(CMTimeMake(milliseconds, TIMESCALE), zero, zero) { finished ->
                scope.launch {
                    guarded {
                        if (generation == command && step == Step.Seeking) finishSeek(finished)
                    }
                }
            }
        }
    }

    private fun finishSeek(finished: Boolean) {
        if (!finished || now() >= deadline) return fail()
        progressBy = now() + COMMAND_TIMEOUT_SECONDS
        step = resumeAfterSeek
        deadline = progressBy
        val pending = afterSeek
        afterSeek = null
        if (pending != null) {
            pending()
        } else if (step == Step.Playing) {
            // A natural end racing a backward seek can already have set rate to zero.
            val p = checkNotNull(player)
            val length = CMTimeGetSeconds(checkNotNull(p.currentItem).duration)
            val position = CMTimeGetSeconds(p.currentTime())
            if (length.isFinite() && position >= length) {
                events?.ended(generation)
            } else if (p.rate == 0f) {
                p.play()
            }
        }
    }

    private fun expired(): Boolean = when (step) {
        Step.Playing -> now() >= progressBy
        Step.Paused -> false
        else -> now() >= deadline
    }

    private fun poll(p: AVPlayer, item: AVPlayerItem) {
        val sink = events ?: return
        val command = generation
        val index = sample++
        val failed = item.status == AVPlayerItemStatusFailed || p.status == AVPlayerStatusFailed
        if (failed || now() >= pauseBy || expired()) {
            return fail()
        }
        if (item.status != AVPlayerItemStatusReadyToPlay || step == Step.Seeking) return
        if (step == Step.Preparing) {
            sink.ready()
        } else {
            publish(p, item, sink, command, index)
        }
    }

    private fun publish(p: AVPlayer, item: AVPlayerItem, sink: AudioDriver.Events, command: Long, index: Long) {
        val time = CMTimeGetSeconds(p.currentTime()) * TIMESCALE
        if (!time.isFinite() || time < 0 || time >= Long.MAX_VALUE.toDouble()) return
        val position = time.toLong()
        val total = (CMTimeGetSeconds(item.duration) * TIMESCALE).takeIf { it.isFinite() && it >= 1 }
        val seekable = total != null && covers(item, 0) && covers(item, total.toLong() - 1)
        val rate = p.rate
        if (released || generation != command) return
        sink.timeline(command, index, position, total, seekable)
        val last = previous
        previous = position
        if (rate > 0f && last != null && position > last) {
            progressBy = now() + COMMAND_TIMEOUT_SECONDS
            if (step == Step.Starting) {
                step = Step.Playing
                sink.playing(command)
            }
        } else if (step == Step.Pausing && rate == 0f && last == position) {
            pauseBy = Double.POSITIVE_INFINITY
            step = Step.Paused
            sink.paused(command)
        }
    }

    override fun release(): Boolean {
        if (released) return true
        released = true
        events = null
        afterSeek = null
        val p = player
        var ok = true
        fun attempt(action: () -> Unit) {
            runCatching(action).onFailure { ok = false }
        }
        attempt { scope.cancel() }
        attempt { endObserver?.let { center.removeObserver(it) } }
        attempt { failureObserver?.let { center.removeObserver(it) } }
        endObserver = null
        failureObserver = null
        if (p != null) {
            attempt { p.pause() }
            attempt { p.currentItem?.cancelPendingSeeks() }
            attempt { p.replaceCurrentItemWithPlayerItem(null) }
            attempt { check(p.currentItem == null && p.rate == 0f) }
        }
        player = null
        return ok
    }
}
