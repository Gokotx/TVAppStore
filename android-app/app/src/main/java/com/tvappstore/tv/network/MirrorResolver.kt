package com.tvappstore.tv.network

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Region-aware mirror selection.
 *
 * Outside mainland China the official URL is always used. In mainland China the
 * first request of each kind (GitHub release APK, GitHub raw image, F-Droid repo)
 * probes all candidates in parallel with a tiny Range request, picks the fastest
 * reachable host, and caches that ordering for 12 hours in SharedPreferences.
 * Callers still try the remaining candidates as fallbacks, and the downloaded APK
 * is verified afterwards (size + SHA-256 when the catalog provides one).
 */
class MirrorResolver(
    context: Context? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val regionProvider: () -> MirrorRegion = {
        MirrorCatalog.detectRegion(Locale.getDefault().country, TimeZone.getDefault().id)
    },
) {
    private val prefs: SharedPreferences? =
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val memoryCache = ConcurrentHashMap<String, CachedOrder>()
    private val probeLocks = ConcurrentHashMap<String, Any>()

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(4000, TimeUnit.MILLISECONDS)
        .readTimeout(4000, TimeUnit.MILLISECONDS)
        .callTimeout(6000, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(false)
        .build()

    private data class CachedOrder(val labels: List<String>, val savedAt: Long)

    /**
     * Ordered download/loading URLs for [originalUrl]: the best reachable source
     * first, every other candidate (including the official URL) as fallback.
     */
    fun orderCandidates(originalUrl: String): List<String> {
        val all = MirrorCatalog.candidatesFor(originalUrl)
        val kind = MirrorCatalog.kindFor(originalUrl)
        if (all.size <= 1 || kind == MirrorKind.NONE || regionProvider() != MirrorRegion.CHINA_MAINLAND) {
            return all.map { it.url }
        }
        val cached = cachedOrder(kind.cacheKey, clock())
        val ordered = if (cached != null) {
            MirrorCatalog.applyCachedOrder(all, cached)
        } else {
            val lock = probeLocks.computeIfAbsent(kind.cacheKey) { Any() }
            synchronized(lock) {
                val refreshed = cachedOrder(kind.cacheKey, clock())
                if (refreshed != null) {
                    MirrorCatalog.applyCachedOrder(all, refreshed)
                } else {
                    val probeUrl = MirrorCatalog.probeUrlFor(kind)
                    val probeCandidates = if (probeUrl != null) {
                        MirrorCatalog.candidatesFor(probeUrl)
                    } else {
                        all
                    }
                    val latencies = probeAll(probeCandidates)
                    val result = MirrorCatalog.orderByLatency(all, latencies)
                    saveOrder(kind.cacheKey, result.map { it.label })
                    Log.i(
                        TAG,
                        "mirror probe " + kind.cacheKey + ": " +
                            latencies.entries.joinToString { it.key + "=" + (it.value ?: "fail") } +
                            " -> " + result.first().label,
                    )
                    result
                }
            }
        }
        return ordered.map { it.url }
    }

    /** Clears the cached ordering for this URL's kind after all candidates failed. */
    fun invalidate(originalUrl: String) {
        val key = MirrorCatalog.kindFor(originalUrl).cacheKey
        memoryCache.remove(key)
        prefs?.edit()?.remove(key)?.apply()
    }

    private fun cachedOrder(key: String, now: Long): List<String>? {
        val entry = memoryCache[key] ?: readPrefs(key)?.also { memoryCache[key] = it } ?: return null
        if (now - entry.savedAt > CACHE_TTL_MS || now < entry.savedAt) {
            memoryCache.remove(key)
            return null
        }
        return entry.labels
    }

    private fun readPrefs(key: String): CachedOrder? {
        val raw = prefs?.getString(key, null) ?: return null
        val parts = raw.split('|')
        if (parts.size < 2) return null
        val savedAt = parts[0].toLongOrNull() ?: return null
        val labels = parts.drop(1).filter { it.isNotBlank() }
        if (labels.isEmpty()) return null
        return CachedOrder(labels, savedAt)
    }

    private fun saveOrder(key: String, labels: List<String>) {
        val entry = CachedOrder(labels, clock())
        memoryCache[key] = entry
        val raw = (listOf(entry.savedAt.toString()) + labels).joinToString("|")
        prefs?.edit()?.putString(key, raw)?.apply()
    }

    private fun probeAll(candidates: List<MirrorCandidate>): Map<String, Long?> {
        val latch = CountDownLatch(candidates.size)
        val results = ConcurrentHashMap<String, Long>()
        val calls = ArrayList<Call>(candidates.size)
        for (candidate in candidates) {
            val request = Request.Builder()
                .url(candidate.url)
                .header("Range", "bytes=0-1023")
                .header("Accept-Encoding", "identity")
                .build()
            val call = probeClient.newCall(request)
            calls.add(call)
            val startNs = System.nanoTime()
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    results[candidate.label] = -1L
                    latch.countDown()
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val usable = if (resp.code in 200..299) {
                            val prefix = runCatching { resp.peekBody(64).bytes() }.getOrDefault(ByteArray(0))
                            MediaResponseCheck.isUsable(resp.code, resp.header("Content-Type"), prefix)
                        } else {
                            false
                        }
                        results[candidate.label] = if (usable) {
                            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                        } else {
                            -1L
                        }
                    }
                    latch.countDown()
                }
            })
        }
        latch.await(PROBE_WAIT_MS, TimeUnit.MILLISECONDS)
        calls.forEach { it.cancel() }
        return candidates.associate { candidate ->
            val value = results[candidate.label]
            candidate.label to if (value != null && value >= 0L) value else null
        }
    }

    private companion object {
        const val TAG = "MirrorResolver"
        const val PREFS_NAME = "mirror_cache"
        const val CACHE_TTL_MS = 12L * 60L * 60L * 1000L
        const val PROBE_WAIT_MS = 7000L
    }
}
