package com.sedsoftware.tackle.compose.ui.media

private const val MAX_CLOCK_GAP_MS = 1500L
private const val CLOCK_TOLERANCE_MS = 350
private const val MIN_HISTORY_MS = 500L
private const val MIN_MOVEMENT_MS = 80

internal enum class FxVerdict {
    IGNORE, ERROR, SEEK_PENDING, INCONCLUSIVE, STALL, JUMP, FINITE_END, UNKNOWN_END
}

// One FX-thread history per command. Times are monotonic milliseconds, rate is 1x.
// Only the native onEndOfMedia callback may call end(). This observes no audio.
internal class FxEnd(private val command: Long) {
    private var terminal = false
    private var start: Long? = null
    private var origin = 0.0
    private var last = 0.0
    private var lastMove = 0L
    private var previousAt = 0L
    private var previousMs = 0.0
    private var moves = 0
    private var anomaly: FxVerdict? = null

    fun sample(now: Long, ms: Double) {
        if (terminal || anomaly != null) return
        val first = start
        if (first != null && now - lastMove > MAX_CLOCK_GAP_MS) {
            anomaly = FxVerdict.STALL
            return
        }
        if (!ms.isFinite() || ms < 0) return
        if (first == null) {
            start = now
            origin = ms
            last = ms
            lastMove = now
        } else if (jumped(ms, now, first)) {
            anomaly = FxVerdict.JUMP
        } else if (ms - last >= MIN_MOVEMENT_MS) {
            last = ms
            lastMove = now
            moves++
        }
        previousAt = now
        previousMs = ms
    }

    private fun jumped(ms: Double, now: Long, first: Long): Boolean =
        ms < maxOf(last, previousMs) - MIN_MOVEMENT_MS ||
            ms - previousMs > now - previousAt + CLOCK_TOLERANCE_MS ||
            ms - origin > now - first + CLOCK_TOLERANCE_MS

    // Classify only a native end event. Never stop a buffering stream on a timer.
    @Suppress("ReturnCount", "CyclomaticComplexMethod")
    fun end(
        latest: Long, active: Boolean, error: Boolean, seeking: Boolean, playing: Boolean,
        now: Long, ms: Double, total: Double, known: Double?, expectsPlayback: Boolean = playing,
    ): FxVerdict {
        if (terminal || !active || command != latest) return FxVerdict.IGNORE
        if (!error && !seeking && !expectsPlayback) return FxVerdict.IGNORE
        terminal = true
        if (error) return FxVerdict.ERROR
        if (seeking) return FxVerdict.SEEK_PENDING
        if (!playing) return FxVerdict.INCONCLUSIVE
        val first = start ?: return FxVerdict.INCONCLUSIVE
        anomaly?.let { return it }
        if (now - lastMove > MAX_CLOCK_GAP_MS || now - first - (last - origin) > MAX_CLOCK_GAP_MS) return FxVerdict.STALL
        if (ms.isFinite() && jumped(ms, now, first)) return FxVerdict.JUMP
        if (known != null && kotlin.math.abs(total - known) > CLOCK_TOLERANCE_MS) return FxVerdict.INCONCLUSIVE
        return when {
            total.isFinite() && total > 0 && kotlin.math.abs(total - ms) <= minOf(total / 2, CLOCK_TOLERANCE_MS.toDouble()) ->
                FxVerdict.FINITE_END
            moves < 2 || now - first < MIN_HISTORY_MS || last - origin < CLOCK_TOLERANCE_MS ->
                FxVerdict.INCONCLUSIVE
            known == null && total == Double.POSITIVE_INFINITY && ms == Double.POSITIVE_INFINITY ->
                FxVerdict.UNKNOWN_END
            else -> FxVerdict.INCONCLUSIVE
        }
    }
}

// Read the current generation and ownership on Swing, after all earlier UI commands.
internal fun deliverEnd(command: Long, current: () -> Long, active: () -> Boolean, deliver: () -> Unit) {
    java.awt.EventQueue.invokeLater {
        if (active() && current() == command) deliver()
    }
}
