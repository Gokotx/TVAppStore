package com.tvappstore.tv.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroAutoAdvanceTimingTest {
    @Test
    fun firstAdvanceWaitsForAutoIntervalWhenUserHasBeenIdle() {
        val now = 100_000L
        val delay = HeroAutoAdvanceTiming.nextDelayMs(
            nowMs = now,
            lastAdvanceAtMs = now,
            lastInteractionAtMs = 0L,
        )
        assertEquals(HeroAutoAdvanceTiming.AUTO_ADVANCE_INTERVAL_MS, delay)
    }

    @Test
    fun recentInteractionPausesAutoAdvanceUntilIdleTimeout() {
        val now = 100_000L
        val delay = HeroAutoAdvanceTiming.nextDelayMs(
            nowMs = now,
            lastAdvanceAtMs = now - HeroAutoAdvanceTiming.AUTO_ADVANCE_INTERVAL_MS,
            lastInteractionAtMs = now - 2_000L,
        )
        assertEquals(HeroAutoAdvanceTiming.IDLE_RESUME_DELAY_MS - 2_000L, delay)
    }

    @Test
    fun interactionJustBeforeIntervalAlsoDelaysAdvance() {
        val now = 100_000L
        val delay = HeroAutoAdvanceTiming.nextDelayMs(
            nowMs = now,
            lastAdvanceAtMs = now - HeroAutoAdvanceTiming.AUTO_ADVANCE_INTERVAL_MS + 100L,
            lastInteractionAtMs = now - 500L,
        )
        assertEquals(HeroAutoAdvanceTiming.IDLE_RESUME_DELAY_MS - 500L, delay)
    }

    @Test
    fun advanceIsDueOnceBothIntervalAndIdleTimeoutHaveElapsed() {
        val now = 100_000L
        val delay = HeroAutoAdvanceTiming.nextDelayMs(
            nowMs = now,
            lastAdvanceAtMs = now - HeroAutoAdvanceTiming.AUTO_ADVANCE_INTERVAL_MS,
            lastInteractionAtMs = now - HeroAutoAdvanceTiming.IDLE_RESUME_DELAY_MS,
        )
        assertTrue(delay <= 0L)
    }
}
