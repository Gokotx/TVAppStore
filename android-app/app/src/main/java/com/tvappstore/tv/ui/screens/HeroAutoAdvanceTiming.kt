package com.tvappstore.tv.ui.screens

/**
 * Timing policy for the Home Hero auto-carousel.
 *
 * Pure timing logic is kept separate so interaction pause/resume behavior is
 * unit-testable and the composable only schedules one wake-up per deadline.
 */
internal object HeroAutoAdvanceTiming {
    const val AUTO_ADVANCE_INTERVAL_MS = 6_500L
    const val IDLE_RESUME_DELAY_MS = 10_000L

    /**
     * Returns how long to wait before the next automatic Hero advance.
     * A positive result means the carousel should stay paused.
     */
    fun nextDelayMs(
        nowMs: Long,
        lastAdvanceAtMs: Long,
        lastInteractionAtMs: Long,
    ): Long {
        val nextAdvanceAtMs = lastAdvanceAtMs + AUTO_ADVANCE_INTERVAL_MS
        val nextIdleResumeAtMs = lastInteractionAtMs + IDLE_RESUME_DELAY_MS
        return maxOf(nextAdvanceAtMs, nextIdleResumeAtMs) - nowMs
    }
}
