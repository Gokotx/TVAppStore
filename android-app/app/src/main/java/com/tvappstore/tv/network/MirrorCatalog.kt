package com.tvappstore.tv.network

import java.util.Locale

enum class MirrorRegion { CHINA_MAINLAND, GLOBAL }

enum class MirrorKind(val cacheKey: String) {
    GITHUB_RELEASE("github_release"),
    GITHUB_RAW("github_raw"),
    GITHUB_API("github_api"),
    FDROID_REPO("fdroid_repo"),
    NONE("none"),
}

data class MirrorCandidate(
    val label: String,
    val url: String,
    val viaMirror: Boolean,
    /** False for mirrors that are only reliable for small probes, not full downloads. */
    val rotatable: Boolean = true,
)

/**
 * Pure URL rewriting and candidate ordering rules for the community mirrors.
 * Android-specific probing/caching lives in [MirrorResolver].
 */
object MirrorCatalog {
    const val LABEL_DIRECT = "direct"

    private val CHINA_TIME_ZONES = setOf(
        "Asia/Shanghai",
        "Asia/Chongqing",
        "Asia/Harbin",
        "Asia/Urumqi",
        "Asia/Kashgar",
        "PRC",
    )

    private data class PrefixMirror(val label: String, val prefix: String, val rotatable: Boolean = true)

    // Verified to answer GitHub release / raw requests with HTTP 206 at build time.
    // ghproxy.net answers small probes but repeatedly stalls full image downloads,
    // so it is kept as a fallback and never included in image rotation.
    private val GH_PROXIES = listOf(
        PrefixMirror("gh-proxy.org", "https://gh-proxy.org/"),
        PrefixMirror("ghproxy.net", "https://ghproxy.net/", rotatable = false),
    )

    // gh-proxy.org also forwards api.github.com JSON; ghproxy.net only supports
    // github.com release/raw/archive paths, so API checks use a dedicated list.
    private val API_PROXIES = listOf(
        PrefixMirror("gh-proxy.org", "https://gh-proxy.org/"),
    )

    private val JSDELIVR = listOf(
        "jsdelivr-gcore" to "https://gcore.jsdelivr.net/gh/",
        "jsdelivr-testingcf" to "https://testingcf.jsdelivr.net/gh/",
    )

    // Verified F-Droid mirrors (repo/ directory incl. per-app icon paths).
    private val FDROID_MIRRORS = listOf(
        PrefixMirror("nju", "https://mirror.nju.edu.cn/fdroid/repo/"),
        PrefixMirror("tuna", "https://mirrors.tuna.tsinghua.edu.cn/fdroid/repo/"),
        PrefixMirror("hust", "https://mirrors.hust.edu.cn/fdroid/repo/"),
        PrefixMirror("zju", "https://mirrors.zju.edu.cn/fdroid/repo/"),
    )

    private val GITHUB_RELEASE_REGEX =
        Regex("^https://github\\.com/[^/]+/[^/]+/releases/download/.+", RegexOption.IGNORE_CASE)
    private const val RAW_PREFIX = "https://raw.githubusercontent.com/"
    private const val GITHUB_API_PREFIX = "https://api.github.com/"
    private const val FDROID_PREFIX = "https://f-droid.org/repo/"

    // Latency probes use fixed, known-good assets instead of whichever URL happens
    // to be requested first. A single missing image in the catalog must not poison
    // the cached ordering for the whole kind.
    private const val PROBE_GITHUB_RELEASE =
        "https://github.com/termux/termux-app/releases/download/v0.119.0-beta.3/" +
            "termux-app_v0.119.0-beta.3%2Bapt-android-7-github-debug_x86_64.apk"
    private const val PROBE_GITHUB_RAW =
        "https://raw.githubusercontent.com/Gokotx/TVAppStore/main/" +
            "android-app/app/src/main/res/mipmap-xxxhdpi/ic_launcher.png"
    private const val PROBE_GITHUB_API =
        "https://api.github.com/repos/termux/termux-app/releases/latest"
    private const val PROBE_FDROID_REPO =
        "https://f-droid.org/repo/org.jellyfin.androidtv/en-US/" +
            "icon_WNAOP6fEejq3JZi4eaiyummteKMOE_-M95RYCVQtFro=.png"

    /** Stable probe URL for [kind], or null when the kind is not mirrored. */
    fun probeUrlFor(kind: MirrorKind): String? = when (kind) {
        MirrorKind.GITHUB_RELEASE -> PROBE_GITHUB_RELEASE
        MirrorKind.GITHUB_RAW -> PROBE_GITHUB_RAW
        MirrorKind.GITHUB_API -> PROBE_GITHUB_API
        MirrorKind.FDROID_REPO -> PROBE_FDROID_REPO
        MirrorKind.NONE -> null
    }

    /**
     * Mainland China is inferred offline from the SIM/locale country or a China
     * time zone (many imported TV boxes keep en-US locale but use Asia/Shanghai).
     */
    fun detectRegion(country: String?, timeZoneId: String?): MirrorRegion {
        val normalizedCountry = country.orEmpty().trim().uppercase(Locale.US)
        if (normalizedCountry == "CN") return MirrorRegion.CHINA_MAINLAND
        val zone = timeZoneId.orEmpty().trim()
        if (CHINA_TIME_ZONES.any { it.equals(zone, ignoreCase = true) }) return MirrorRegion.CHINA_MAINLAND
        return MirrorRegion.GLOBAL
    }

    fun kindFor(url: String): MirrorKind = when {
        GITHUB_RELEASE_REGEX.matches(url) -> MirrorKind.GITHUB_RELEASE
        url.startsWith(RAW_PREFIX, ignoreCase = true) -> MirrorKind.GITHUB_RAW
        url.startsWith(GITHUB_API_PREFIX, ignoreCase = true) -> MirrorKind.GITHUB_API
        url.startsWith(FDROID_PREFIX, ignoreCase = true) -> MirrorKind.FDROID_REPO
        else -> MirrorKind.NONE
    }

    /** Canonical order: original first, then mirrors. */
    fun candidatesFor(url: String): List<MirrorCandidate> {
        val direct = MirrorCandidate(LABEL_DIRECT, url, viaMirror = false)
        val mirrors = when (kindFor(url)) {
            MirrorKind.GITHUB_RELEASE ->
                GH_PROXIES.map {
                    MirrorCandidate(it.label, it.prefix + url, viaMirror = true, rotatable = it.rotatable)
                }

            MirrorKind.GITHUB_RAW -> buildList {
                GH_PROXIES.forEach {
                    add(MirrorCandidate(it.label, it.prefix + url, viaMirror = true, rotatable = it.rotatable))
                }
                jsDelivrPath(url)?.let { (owner, repo, ref, filePath) ->
                    JSDELIVR.forEach { (label, prefix) ->
                        add(MirrorCandidate(label, "$prefix$owner/$repo@$ref/$filePath", viaMirror = true))
                    }
                }
            }

            MirrorKind.GITHUB_API ->
                API_PROXIES.map {
                    MirrorCandidate(it.label, it.prefix + url, viaMirror = true, rotatable = it.rotatable)
                }

            MirrorKind.FDROID_REPO -> {
                val rest = url.substring(FDROID_PREFIX.length)
                FDROID_MIRRORS.map { MirrorCandidate(it.label, it.prefix + rest, viaMirror = true) }
            }

            MirrorKind.NONE -> emptyList()
        }
        return listOf(direct) + mirrors
    }

    /** raw.githubusercontent.com/o/r/ref/path -> (o, r, ref, path) for jsDelivr. */
    private fun jsDelivrPath(rawUrl: String): List<String>? {
        val pathPart = rawUrl.substring(RAW_PREFIX.length)
            .substringBefore('?')
            .substringBefore('#')
        val segments = pathPart.split('/')
        if (segments.size < 4) return null
        val owner = segments[0]
        val repo = segments[1]
        val ref = segments[2]
        if (owner.isBlank() || repo.isBlank() || ref.isBlank()) return null
        val filePath = segments.drop(3).joinToString("/")
        if (filePath.isBlank()) return null
        return listOf(owner, repo, ref, filePath)
    }

    /**
     * Safe ordering before the latency probe has finished: use the mirrors first and
     * keep the official host last, since raw.githubusercontent.com is usually blocked
     * in mainland China.
     */
    fun defaultChinaOrder(candidates: List<MirrorCandidate>): List<MirrorCandidate> =
        candidates.filter { it.viaMirror } + candidates.filter { !it.viaMirror }

    /**
     * Rotates the starting candidate across the mirrors that answered the probe (or
     * all mirrors while the probe is still pending) so concurrent image requests
     * spread across several mirrors instead of sharing one proxy's bandwidth.
     */
    fun rotateImageOrder(
        candidates: List<MirrorCandidate>,
        reachableLabels: Set<String>,
        startIndex: Int,
    ): List<MirrorCandidate> {
        if (candidates.size <= 1) return candidates
        val primary = if (reachableLabels.isEmpty()) {
            candidates.filter { it.viaMirror && it.rotatable }
        } else {
            candidates.filter { it.rotatable && it.label in reachableLabels }
        }
        if (primary.isEmpty()) return candidates
        val primaryLabels = primary.mapTo(HashSet()) { it.label }
        val fallback = candidates.filter { it.label !in primaryLabels }
        val size = primary.size
        val shift = ((startIndex % size) + size) % size
        return primary.drop(shift) + primary.take(shift) + fallback
    }

    /** Reorders [candidates] to follow previously probed [labels], keeping leftovers at the end. */
    fun applyCachedOrder(candidates: List<MirrorCandidate>, labels: List<String>): List<MirrorCandidate> {
        if (labels.isEmpty()) return candidates
        val byLabel = candidates.associateBy { it.label }
        val ordered = ArrayList<MirrorCandidate>(candidates.size)
        labels.forEach { label ->
            val candidate = byLabel[label] ?: return@forEach
            if (ordered.none { it.label == label }) ordered.add(candidate)
        }
        candidates.forEach { candidate ->
            if (ordered.none { it.label == candidate.label }) ordered.add(candidate)
        }
        return ordered
    }

    /**
     * Sorts reachable candidates by latency (fastest first). Unreachable candidates
     * stay at the end, original host first, so a completely blocked probe still tries
     * the official URL before relying on third-party mirrors.
     */
    fun orderByLatency(
        candidates: List<MirrorCandidate>,
        latencyMs: Map<String, Long?>,
    ): List<MirrorCandidate> {
        val reachable = candidates
            .filter { latencyMs[it.label] != null }
            .sortedBy { latencyMs[it.label] ?: Long.MAX_VALUE }
        val unreachable = candidates
            .filter { latencyMs[it.label] == null }
            .sortedBy { if (it.viaMirror) 1 else 0 }
        return reachable + unreachable
    }
}
