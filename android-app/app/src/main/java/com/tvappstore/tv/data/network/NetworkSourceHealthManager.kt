package com.tvappstore.tv.data.network

import java.util.concurrent.ConcurrentHashMap

data class SourceHealth(
    val sourceName: String,
    val lastLatencyMs: Long? = null,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val timeoutCount: Int = 0,
    val lastSuccessAt: Long? = null,
    val lastError: String? = null,
    val cooldownUntilMs: Long = 0L,
) {
    val isInCooldown: Boolean
        get() = System.currentTimeMillis() < cooldownUntilMs
}

/**
 * Tracks independent network health per source (GitHub API, Releases, Pages, F-Droid, CDN).
 * A failing source enters cooldown without blocking other sources.
 */
class NetworkSourceHealthManager {
    private val states = ConcurrentHashMap<String, SourceHealth>()

    fun recordSuccess(sourceName: String, latencyMs: Long) {
        states.compute(sourceName) { _, prev ->
            (prev ?: SourceHealth(sourceName)).copy(
                lastLatencyMs = latencyMs,
                successCount = (prev?.successCount ?: 0) + 1,
                lastSuccessAt = System.currentTimeMillis(),
                lastError = null,
                cooldownUntilMs = 0L,
            )
        }
    }

    fun recordFailure(sourceName: String, error: String, isTimeout: Boolean = false) {
        states.compute(sourceName) { _, prev ->
            val failures = (prev?.failureCount ?: 0) + 1
            val backoffMs = minOf(60_000L * (1L shl minOf(failures, 5)), 15 * 60_000L)
            (prev ?: SourceHealth(sourceName)).copy(
                failureCount = failures,
                timeoutCount = (prev?.timeoutCount ?: 0) + if (isTimeout) 1 else 0,
                lastError = error,
                cooldownUntilMs = System.currentTimeMillis() + backoffMs,
            )
        }
    }

    fun getHealth(sourceName: String): SourceHealth = states[sourceName] ?: SourceHealth(sourceName)

    fun snapshot(): List<SourceHealth> = states.values.toList()
}