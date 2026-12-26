package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.utils.extension.toVideoDuration
import kotlin.math.abs

internal interface VideoDriver {
    fun play()
    fun pause()
    fun mute(muted: Boolean)
    fun seek(ms: Long)
}

internal data class VideoState(
    val ready: Boolean = false,
    val failed: Boolean = false,
    // Intent drives the transport button. Only observed clock progress permits auto-hide.
    val playing: Boolean = false,
    val advancing: Boolean = false,
    val muted: Boolean = true,
    val hasAudio: Boolean = false,
    val visible: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long? = null,
) {
    val time: String
        get() = "${positionMs.label()} / ${durationMs?.label() ?: "--"}"

    private fun Long.label(): String = (this / MILLIS_PER_SECOND).toVideoDuration().let {
        if (':' in it) it else "0:$it"
    }
}

// One opening, serialized on the UI thread. Only native samples advance the clock.
internal class VideoPlayback(val item: MediaAttachment) {
    var state by mutableStateOf(VideoState())
        private set
    var interaction by mutableLongStateOf(0L)
        private set
    var keyboardActive by mutableStateOf(false)
        private set
    var scrubbing by mutableStateOf(false)
        private set
    var viewerBusy by mutableStateOf(false)
    val canAutoHide get() = !viewerBusy && state.playing && state.advancing && !keyboardActive && !scrubbing
    private var pendingTarget: Long? = null
    private var pendingSamples = 0
    var closed by mutableStateOf(false)
        private set
    var command = 0L
        private set
    private var pausedSample = false
    private var driver: VideoDriver? = null
    private var autoplay = true
    private var foreground = true
    private var finished = false

    fun ready(driver: VideoDriver) {
        if (closed || state.ready) return
        this.driver = driver
        state = state.copy(ready = true)
        driver.mute(true)
        if (autoplay && foreground && !closed) togglePlay()
    }

    fun report(
        positionMs: Double,
        durationMs: Double,
        hasAudio: Boolean,
        nativePaused: Boolean = false,
        sampleCommand: Long = command,
        buffering: Boolean = false,
    ) {
        if (closed || sampleCommand != command) return
        reconcilePause(nativePaused)
        if (closed) return
        pausedSample = state.playing && nativePaused
        val total = durationMs.takeIf { it.isFinite() && it >= 1 && it < Long.MAX_VALUE.toDouble() }?.toLong()
        val position = positionMs.takeIf { it.isFinite() }?.toLong() ?: state.positionMs
        val measured = position.coerceIn(0L, total ?: Long.MAX_VALUE)
        val target = pendingTarget
        if (target != null && (abs(measured - target) <= SEEK_TOLERANCE_MS || ++pendingSamples >= SEEK_SAMPLES)) {
            pendingTarget = null
        }
        val moving = state.playing && !nativePaused && !buffering && target == null &&
            (measured > state.positionMs || (item.type == MediaAttachmentType.GIFV && measured < state.positionMs))
        state = state.copy(
            advancing = moving,
            visible = state.visible || (state.advancing && !moving),
            positionMs = measured,
            durationMs = total,
            hasAudio = hasAudio && item.type != MediaAttachmentType.GIFV,
        )
    }

    private fun reconcilePause(nativePaused: Boolean) {
        // A single poll can catch a transition. Confirm an independent native pause
        // on the next sample of the same command, never across a seek or restart.
        val independentPause = nativePaused && pausedSample && pendingTarget == null
        if (state.playing && independentPause) togglePlay()
    }

    fun setForeground(active: Boolean) {
        foreground = active
        if (active) return
        autoplay = false
        if (state.playing) togglePlay()
    }

    fun togglePlay() {
        val current = driver ?: return
        if (!foreground && !state.playing) return
        transportChanged()
        interact()
        if (state.playing) {
            state = state.copy(playing = false)
            current.pause()
        } else {
            if (finished) current.seek(0)
            finished = false
            if (closed) return
            state = state.copy(playing = true)
            current.play()
        }
    }

    private fun transportChanged(looping: Boolean = false) {
        command++
        pausedSample = false
        if (!looping) state = state.copy(advancing = false)
    }

    fun ended(at: Double, duration: Double, generation: Long = command) {
        val current = driver ?: return
        if (generation != command || !state.playing) return
        val end = duration.takeIf { it.isFinite() && it > 0 } ?: state.durationMs?.toDouble()
        val target = pendingTarget
        val matches = if (end == null) {
            target == null
        } else {
            val atEnd = at.isFinite() && at + END_TOLERANCE_MS >= end
            atEnd && (target == null || target + END_TOLERANCE_MS >= end)
        }
        if (!matches) return
        pendingTarget = null
        val looping = item.type == MediaAttachmentType.GIFV
        // Natural wrap advances the callback generation without restarting the hide timer.
        transportChanged(looping)
        if (looping) {
            current.seek(0)
            if (!closed) current.play()
        } else {
            interaction++
            finished = true
            current.pause()
            state = state.copy(playing = false, visible = true)
        }
    }

    fun toggleMute() {
        val current = driver ?: return
        if (!state.hasAudio) return
        interact()
        state = state.copy(muted = !state.muted)
        current.mute(state.muted)
    }

    fun skip(forward: Boolean) {
        val from = pendingTarget ?: state.positionMs
        val target = if (forward) from.coerceAtMost(Long.MAX_VALUE - SKIP_MS) + SKIP_MS else from - SKIP_MS
        seek(target, reveal = state.visible)
    }

    fun scrub(active: Boolean) {
        if (!closed && scrubbing != active) {
            scrubbing = active
            interact()
        }
    }

    fun seek(ms: Long, reveal: Boolean = true) {
        val current = driver ?: return
        val total = state.durationMs ?: return
        if (reveal) interact() else interaction++
        transportChanged()
        finished = false
        val target = ms.coerceIn(0L, total)
        pendingSamples = 0
        pendingTarget = target
        current.seek(target)
    }

    fun toggleControls() {
        if (closed) return
        state = state.copy(visible = !state.visible)
        interaction++
    }

    fun keyboard(active: Boolean) {
        if (closed) return
        keyboardActive = active
        if (active) interact()
    }

    fun interact() {
        if (closed) return
        state = state.copy(visible = true)
        interaction++
    }

    fun fail() {
        if (closed) return
        state = VideoState(failed = true)
        close()
    }

    fun close() {
        closed = true
        driver = null
    }
}

internal enum class VideoTap { Single, Backward, Forward }

// Use completed tap times without a minimum gap. Very fast iOS taps can
// arrive closer together than the framework double-tap minimum.
internal class VideoTaps {
    private var last: Long? = null
    private var right = false

    fun tap(atMs: Long, forward: Boolean): VideoTap? {
        val previous = last
        if (previous != null && right == forward && atMs - previous in 0..DOUBLE_TAP_MS) {
            last = null
            return if (forward) VideoTap.Forward else VideoTap.Backward
        }
        last = atMs
        right = forward
        return if (previous == null) null else VideoTap.Single
    }

    fun flush(): VideoTap? {
        if (last == null) return null
        last = null
        return VideoTap.Single
    }
}

internal const val DOUBLE_TAP_MS = 350L
private const val SEEK_TOLERANCE_MS = 600L
private const val END_TOLERANCE_MS = 250L
private const val SEEK_SAMPLES = 8
private const val SKIP_MS = 10_000L
private const val MILLIS_PER_SECOND = 1000f
