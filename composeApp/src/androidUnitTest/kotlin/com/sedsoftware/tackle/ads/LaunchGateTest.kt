package com.sedsoftware.tackle.ads

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LaunchGateTest {
    private val day = 86_400_000L
    private val now = 2 * day

    @Test
    fun firstThreeLaunchesAreSkippedAndFourthCanShow() {
        for (previous in 0..2) {
            val gate = LaunchGate()
            assertFalse(gate.start(true, previous, true, 0L, now))
            assertFalse(gate.canShow(neutral = true, resumed = true))
        }
        val fourth = LaunchGate()
        assertTrue(fourth.start(true, 3, true, 0L, now))
        assertTrue(fourth.canShow(neutral = true, resumed = true))
    }

    @Test
    fun externalLaunchOrMissingSessionCannotBecomeEligibleAfterNavigation() {
        for ((launcher, signedIn) in listOf(false to true, true to false)) {
            val gate = LaunchGate()
            assertFalse(gate.start(launcher, 5, signedIn, 0L, now))
            assertFalse(gate.start(true, 5, true, 0L, now))
            assertFalse(gate.canShow(neutral = true, resumed = true))
        }
    }

    @Test
    fun fullDayMustPassSinceActualDisplayEvenAfterClockRollback() {
        for (shown in listOf(now + 1, now, now - day + 1)) {
            assertFalse(LaunchGate().start(true, 4, true, shown, now))
        }
        assertTrue(LaunchGate().start(true, 4, true, now - day, now))
        assertTrue(LaunchGate().start(true, 4, true, now - day - 1, now))
    }

    @Test
    fun onlyResumedNeutralScreenCanShow() {
        val gate = LaunchGate()
        assertFalse(gate.canShow(neutral = true, resumed = true))
        assertTrue(gate.start(true, 3, true, 0L, now))
        assertFalse(gate.canShow(neutral = true, resumed = false))
        assertTrue(gate.canShow(neutral = true, resumed = true))
        assertFalse(gate.canShow(neutral = false, resumed = true))
    }

    @Test
    fun closingStartupWindowRejectsLateCallbacksAndRepeatedStarts() {
        val gate = LaunchGate()
        assertTrue(gate.start(true, 5, true, 0L, now))
        assertFalse(gate.start(true, 5, true, 0L, now))
        gate.close()
        assertFalse(gate.canShow(neutral = true, resumed = true))
        assertFalse(gate.start(true, 6, true, 0L, now + day))
    }
}
