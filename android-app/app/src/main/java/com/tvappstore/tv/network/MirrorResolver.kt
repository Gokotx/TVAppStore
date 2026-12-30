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
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Region-aware mirror selection.
 *
 * Outside mainland China the official URL is always used. In mainland China the
 * first request of each kind (GitHub release APK, GitHub raw image, F-Droid repo)
 * starts a background probe of all candidates using a small Range sample, then
 * caches the ordering for 12 hours in SharedPreferences. Requests never wait for
 * the probe: they use a mirror-first default order, and image loads additionally
 * rotate across the fastest reachable mirrors to spread concurrent previews.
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
    private val probing = ConcurrentHashMap.newKeySet<String>()
    private val rotationCounters = ConcurrentHashMap<String, AtomicInteger>()
    private val probeExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "mirror-probe").apply { isDaemon = true }
    }

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(5000, TimeUnit.MILLISECONDS)
        .readTimeout(5000, TimeUnit.MILLISECONDS)
        .callTimeout(9000, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private data class CachedOrder(
        val labels: List<String>,
        val reachable: Set<String>,
        val savedAt: Long,
    )

    /** Starts background latency probes for media kinds that are not cached yet. */
    fun warmUp() {
        if (regionProvider() != MirrorRegion.CHINA_MAINLAND) return
        val now = clock()
        listOf(MirrorKind.GITHUB_RAW, MirrorKind.GITHUB_API, MirrorKind.FDROID_REPO).forEach { kind ->
            if (cachedOrder(kind.cacheKey, now) == null) requestProbe(kind)
        }
    }

    /**
     * Ordered download URLs for [originalUrl]: the best reachable source first,
     * every other candidate (including the official URL) as fallback.
     */
    fun orderCandidates(originalUrl: String): List<String> = ordered(originalUrl, rotate = false)

    /**
     * Ordered image URLs for [originalUrl]: like [orderCandidates], but consecutive
     * requests rotate across the reachable mirrors so parallel previews share their
     * combined throughput instead of queueing behind a single proxy.
     */
    fun orderImageCandidates(originalUrl: String): List<String> = ordered(originalUrl, rotate = true)

    private fun ordered(originalUrl: String, rotate: Boolean): List<String> {
        val all = MirrorCatalog.candidatesFor(originalUrl)
        val kind = MirrorCatalog.kindFor(originalUrl)
        if (all.size <= 1 || kind == MirrorKind.NONE || regionProvider() != MirrorRegion.CHINA_MAINLAND) {
            return all.map { it.url }
        }
        val cached = cachedOrder(kind.cacheKey, clock())
        val applied = if (cached != null) {
            MirrorCatalog.applyCachedOrder(all, cached.labels)
        } else {
            // Never block the first image/download on the probe. Use the known-good
            // mirror-first order right away and refine it in the background.
            requestProbe(kind)
            MirrorCatalog.applyCachedOrder(all, MirrorCatalog.defaultChinaOrder(all).map { it.label })
        }
        val ordered = if (rotate) {
            val counter = rotationCounters.computeIfAbsent(kind.cacheKey) { AtomicInteger(0) }
            MirrorCatalog.rotateImageOrder(
                applied,
                cached?.reachable.orEmpty(),
                counter.getAndIncrement(),
            )
        } else {
            applied
        }
        return ordered.map { it.url }
    }

    /** Clears the cached ordering for this URL's kind after all candidates failed. */
    fun invalidate(originalUrl: String) {
        val key = MirrorCatalog.kindFor(originalUrl).cacheKey
        memoryCache.remove(key)
        prefs?.edit()?.remove(key)?.apply()
    }

    private fun requestProbe(kind: MirrorKind) {
        if (kind == MirrorKind.NONE) return
        if (!probing.add(kind.cacheKey)) return
        runCatching {
            probeExecutor.execute {
                try {
                    probeNow(kind)
                } catch (_: Throwable) {
                    // Keep using the default mirror-first ordering if probing fails.
                } finally {
                    probing.remove(kind.cacheKey)
                }
            }
        }.onFailure { probing.remove(kind.cacheKey) }
    }

    private fun probeNow(kind: MirrorKind) {
        val probeUrl = MirrorCatalog.probeUrlFor(kind) ?: return
        val probeCandidates = MirrorCatalog.candidatesFor(probeUrl)
        if (probeCandidates.size <= 1) return
        val latencies = probeAll(probeCandidates, kind)
        val result = MirrorCatalog.orderByLatency(probeCandidates, latencies)
        val reachable = latencies.filterValues { it != null }
        val best = reachable.values.filterNotNull().minOrNull()
        // Rotate only across mirrors close to the fastest one; a slow mirror would
        // otherwise hold one preview hostage for tens of seconds.
        val preferred = if (best == null) {
            emptySet()
        } else {
            val cutoff = best * 5 / 2 + 300L
            reachable.filterValues { (it ?: Long.MAX_VALUE) <= cutoff }.keys
        }
        saveOrder(kind.cacheKey, result.map { it.label }, preferred)
        Log.i(
            TAG,
            "mirror probe " + kind.cacheKey + ": " +
                latencies.entries.joinToString { it.key + "=" + (it.value ?: "fail") } +
                " -> " + result.first().label,
        )
    }

    private fun cachedOrder(key: String, now: Long): CachedOrder? {
        val entry = memoryCache[key] ?: readPrefs(key)?.also { memoryCache[key] = it } ?: return null
        if (now - entry.savedAt > CACHE_TTL_MS || now < entry.savedAt) {
            memoryCache.remove(key)
            return null
        }
        return entry
    }

    private fun readPrefs(key: String): CachedOrder? {
        val raw = prefs?.getString(key, null) ?: return null
        val parts = raw.split('|')
        // Legacy entries have no reachability info; drop them once and re-probe.
        if (parts.size < 4 || parts[0] != CACHE_VERSION) return null
        val savedAt = parts[1].toLongOrNull() ?: return null
        val reachableCount = (parts[2].toIntOrNull() ?: return null).coerceAtLeast(0)
        val labels = parts.drop(3).filter { it.isNotBlank() }
        if (labels.isEmpty()) return null
        return CachedOrder(
            labels = labels,
            reachable = labels.take(reachableCount.coerceAtMost(labels.size)).toSet(),
            savedAt = savedAt,
        )
    }

    private fun saveOrder(key: String, labels: List<String>, reachable: Set<String>) {
        val entry = CachedOrder(labels, reachable, clock())
        memoryCache[key] = entry
        // orderByLatency puts all reachable candidates first, so a prefix count suffices.
        val reachableCount = labels.count { it in reachable }
        val raw = (listOf(CACHE_VERSION, entry.savedAt.toString(), reachableCount.toString()) + labels)
            .joinToString("|")
        prefs?.edit()?.putString(key, raw)?.apply()
    }

    private fun probeAll(candidates: List<MirrorCandidate>, kind: MirrorKind): Map<String, Long?> {
        val latch = CountDownLatch(candidates.size)
        val results = ConcurrentHashMap<String, Long>()
        val calls = ArrayList<Call>(candidates.size)
        for (candidate in candidates) {
            val request = Request.Builder()
                .url(candidate.url)
                .header("Range", "bytes=0-$PROBE_RANGE_END")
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
                            // 206 means the mirror honored the Range request, so reading
                            // the whole 48KB sample gives a rough throughput ranking.
                            // For 200 responses only peek to avoid downloading a huge APK.
                            val prefix = if (resp.code == 206) {
                                runCatching {
                                    val bytes = resp.body?.bytes() ?: ByteArray(0)
                                    bytes.copyOf(minOf(bytes.size, 64))
                                }.getOrDefault(ByteArray(0))
                            } else {
                                runCatching { resp.peekBody(64).bytes() }.getOrDefault(ByteArray(0))
                            }
                            if (kind == MirrorKind.GITHUB_API) {
                                isUsableApiProbe(resp.code, prefix)
                            } else {
                                MediaResponseCheck.isUsable(resp.code, resp.header("Content-Type"), prefix)
                            }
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

    /** API mirrors answer with JSON, which the media validator intentionally rejects. */
    private fun isUsableApiProbe(code: Int, prefix: ByteArray): Boolean {
        if (code !in 200..299) return false
        val text = String(prefix, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return text.startsWith("{") || text.startsWith("[")
    }

    private companion object {
        const val TAG = "MirrorResolver"
        const val PREFS_NAME = "mirror_cache"
        const val CACHE_VERSION = "v2"
        const val CACHE_TTL_MS = 12L * 60L * 60L * 1000L
        const val PROBE_WAIT_MS = 10000L
        const val PROBE_RANGE_END = 49_151 // 48 KiB sample, still tiny for every mirror
    }
}
