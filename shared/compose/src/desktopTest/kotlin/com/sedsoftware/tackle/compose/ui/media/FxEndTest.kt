package com.sedsoftware.tackle.compose.ui.media

import kotlin.test.Test
import kotlin.test.assertEquals

// Literal milliseconds describe the sampled traces under test.
@Suppress("MagicNumber")
class FxEndTest {
    private val infinite = Double.POSITIVE_INFINITY

    private fun moving() = FxEnd(2).apply {
        sample(0, 0.0)
        sample(250, 240.0)
        sample(500, 490.0)
    }

    private fun FxEnd.finish(
        now: Long = 550, ms: Double = infinite, total: Double = infinite, known: Double? = null,
        latest: Long = 2, active: Boolean = true, error: Boolean = false,
        seeking: Boolean = false, playing: Boolean = true,
    ) = end(latest, active, error, seeking, playing, now, ms, total, known)

    @Test
    fun shortClipAndFinalFragmentCanReachKnownEnd() {
        fun clip(start: Double) = FxEnd(2).apply { sample(0, start) }
        assertEquals(FxVerdict.FINITE_END, clip(0.0).finish(300, 300.0, 300.0, 300.0))
        assertEquals(FxVerdict.FINITE_END, clip(11842.0).finish(200, 12042.0, 12042.0, 12042.0))
        assertEquals(FxVerdict.ERROR, clip(0.0).finish(300, 300.0, 300.0, 300.0, error = true))
        assertEquals(FxVerdict.INCONCLUSIVE, clip(0.0).finish(300))
        assertEquals(FxVerdict.INCONCLUSIVE, clip(0.0).finish(5, 0.0, 300.0, 300.0))
    }

    @Test
    fun explicitUnknownEndOnce() {
        val history = moving()
        assertEquals(FxVerdict.UNKNOWN_END, history.finish())
        assertEquals(FxVerdict.IGNORE, history.finish())
        assertEquals(FxVerdict.INCONCLUSIVE, moving().finish(ms = Double.NaN))
        assertEquals(FxVerdict.INCONCLUSIVE, moving().finish(total = Double.NaN))
        assertEquals(FxVerdict.INCONCLUSIVE, moving().finish(known = 12042.0))
    }

    @Test
    fun staleCancelledPausedOrSeeking() {
        assertEquals(FxVerdict.IGNORE, moving().finish(latest = 3))
        assertEquals(FxVerdict.IGNORE, moving().finish(active = false))
        assertEquals(FxVerdict.IGNORE, moving().finish(playing = false))
        assertEquals(FxVerdict.SEEK_PENDING, moving().finish(seeking = true, playing = false))
        assertEquals(FxVerdict.ERROR, moving().finish(error = true, seeking = true))
    }

    @Test
    fun discontinuitiesSurviveLaterSamples() {
        assertEquals(FxVerdict.STALL, moving().finish(now = 4200))
        val stuck = moving()
        stuck.sample(2200, 490.0)
        stuck.sample(2400, 650.0)
        assertEquals(FxVerdict.STALL, stuck.finish(now = 2450))
        val jump = moving()
        jump.sample(600, 11970.0)
        assertEquals(FxVerdict.JUMP, jump.finish(now = 700))
        assertEquals(FxVerdict.JUMP, moving().finish(ms = 12042.0, total = 12042.0))
    }

    @Test
    fun finiteOrInsufficientEvidence() {
        assertEquals(FxVerdict.FINITE_END, moving().finish(ms = 540.0, total = 550.0))
        assertEquals(FxVerdict.INCONCLUSIVE, moving().finish(ms = 540.0, total = 12042.0))
        assertEquals(FxVerdict.INCONCLUSIVE, FxEnd(2).finish())
        val short = FxEnd(2)
        short.sample(0, 0.0)
        short.sample(49, 49.0)
        assertEquals(FxVerdict.INCONCLUSIVE, short.finish(now = 49))
    }

    @Test
    fun unexpectedNativeStatusIsTerminal() {
        val h = moving()
        assertEquals(FxVerdict.INCONCLUSIVE, h.end(2, true, false, false, false,
            550, infinite, infinite, null, expectsPlayback = true))
        assertEquals(FxVerdict.IGNORE, h.finish())
    }

    @Test
    fun jumpAfterPlateauOrAtFiniteEnd() {
        val h = moving()
        h.sample(1700, 490.0)
        h.sample(1750, 1740.0)
        assertEquals(FxVerdict.JUMP, h.finish(now = 1800))
        val backwards = moving()
        backwards.sample(550, 560.0)
        backwards.sample(600, 470.0)
        assertEquals(FxVerdict.JUMP, backwards.finish(now = 650))
        val fast = FxEnd(2)
        fast.sample(0, 0.0)
        fast.sample(250, 500.0)
        fast.sample(500, 840.0)
        assertEquals(FxVerdict.JUMP, fast.finish(550, 1200.0, 1200.0))
        assertEquals(FxVerdict.INCONCLUSIVE, moving().finish(550, 540.0, 550.0, 12042.0))
    }

    @Test
    fun recheckOnSwingAfterReplacementOrRelease() {
        val deliveries = mutableListOf<Int>()
        java.awt.EventQueue.invokeAndWait {
            var latest = 2L
            var active = true
            deliverEnd(2, { latest }, { true }) { deliveries.add(1) }
            latest++
            deliverEnd(3, { latest }, { active }) { deliveries.add(2) }
            active = false
            deliverEnd(3, { latest }, { true }) { deliveries.add(3) }
        }
        java.awt.EventQueue.invokeAndWait {}
        assertEquals(listOf(3), deliveries)
    }
}
