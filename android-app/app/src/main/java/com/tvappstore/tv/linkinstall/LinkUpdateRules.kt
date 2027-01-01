package com.tvappstore.tv.linkinstall

import com.tvappstore.tv.lan.LanResolvedCandidate
import java.net.URI
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Pure candidate ranking/version rules for link-install update checks. Kept free of Android
 * dependencies so they can be covered by JVM unit tests. A high rank is only a reason to
 * download and inspect an APK; the caller still verifies package, signature, version and ABI.
 */
object LinkUpdateRules {
    const val MAX_UPDATE_CANDIDATES = 3
    const val MIN_TITLE_SIMILARITY = 0.35

    fun normalizeText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val out = StringBuilder(raw.length)
        for (ch in raw.lowercase(Locale.ROOT)) {
            if (ch.isLetterOrDigit()) out.append(ch)
        }
        return out.toString()
    }

    /** Dice coefficient over character bigrams, with a containment fallback for long names. */
    fun titleSimilarity(a: String?, b: String?): Double {
        val x = normalizeText(a)
        val y = normalizeText(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        if (x == y) return 1.0
        if (min(x.length, y.length) >= 4 && (x.contains(y) || y.contains(x))) return 0.9
        if (x.length < 2 || y.length < 2) return 0.0
        val bx = bigrams(x)
        val by = bigrams(y)
        if (bx.isEmpty() || by.isEmpty()) return 0.0
        var common = 0
        for ((gram, count) in bx) {
            val other = by[gram] ?: 0
            common += min(count, other)
        }
        return (2.0 * common) / (x.length - 1 + y.length - 1).toDouble()
    }

    private fun bigrams(value: String): Map<String, Int> {
        val map = HashMap<String, Int>(value.length)
        for (i in 0 until value.length - 1) {
            val gram = value.substring(i, i + 2)
            map[gram] = (map[gram] ?: 0) + 1
        }
        return map
    }

    fun stripVersionSuffix(name: String?): String {
        val raw = name?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        var base = raw.substringAfterLast('/').substringAfterLast('\\')
        if (base.lowercase(Locale.ROOT).endsWith(".apk")) base = base.dropLast(4)
        base = base.replace(Regex("""(?i)(?:^|[\s._-])v?\d+(?:\.\d+){1,3}(?=$|[\s._-])"""), " ")
        return base.trim { it.isWhitespace() || it == '-' || it == '_' || it == '.' }
    }

    private fun numericParts(raw: String?): List<Long>? {
        val value = raw?.trim().orEmpty().removePrefix("v").removePrefix("V")
        if (value.isEmpty()) return null
        val parts = Regex("\\d+").findAll(value).map { it.value.toLongOrNull() ?: 0L }.toList()
        return parts.takeIf { it.isNotEmpty() }
    }

    /** Returns <0, 0, >0 like a comparator; null when either side has no numeric version. */
    fun compareVersionNames(a: String?, b: String?): Int? {
        val left = numericParts(a) ?: return null
        val right = numericParts(b) ?: return null
        val size = max(left.size, right.size)
        for (i in 0 until size) {
            val l = left.getOrElse(i) { 0L }
            val r = right.getOrElse(i) { 0L }
            if (l != r) return l.compareTo(r)
        }
        return 0
    }

    fun isVersionHintNewer(candidateVersion: String?, installedVersion: String?): Boolean =
        (compareVersionNames(candidateVersion, installedVersion) ?: 0) > 0

    private data class UrlParts(
        val host: String,
        val segments: List<String>,
        val fileName: String,
    )

    private fun parseUrl(raw: String?): UrlParts? {
        if (raw.isNullOrBlank()) return null
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val file = segments.lastOrNull()?.substringBefore('?').orEmpty()
        return UrlParts(host, segments, file)
    }

    /** Purely a ranking hint; updates are never identified by URL equality alone. */
    fun urlAffinity(record: LinkInstallRecord, candidateUrl: String): Double {
        val candidate = parseUrl(candidateUrl) ?: return 0.0
        val oldApk = parseUrl(record.apkUrl)
        val source = parseUrl(record.sourceUrl)
        var score = 0.0
        val comparable = listOfNotNull(oldApk, source)
        for (part in comparable) {
            if (part.host == candidate.host) score = max(score, 0.18)
            if (part.host == candidate.host && part.segments.dropLast(1) == candidate.segments.dropLast(1) &&
                part.segments.isNotEmpty()
            ) {
                score = max(score, 0.32)
            }
            val nameScore = max(
                titleSimilarity(stripVersionSuffix(part.fileName), stripVersionSuffix(candidate.fileName)),
                titleSimilarity(part.fileName, candidate.fileName),
            )
            if (part.host == candidate.host && nameScore > 0.0) {
                score = max(score, 0.35 + 0.25 * nameScore)
            }
        }
        if (record.apkUrl.equals(candidateUrl, ignoreCase = true)) score = max(score, 1.0)
        return min(score, 1.0)
    }

    fun candidateDisplayTitle(candidate: LanResolvedCandidate): String? =
        candidate.title?.takeIf { it.isNotBlank() }
            ?: candidate.fileName?.takeIf { it.isNotBlank() }?.let(::stripVersionSuffix)?.takeIf { it.isNotBlank() }
            ?: parseUrl(candidate.url)?.fileName?.let(::stripVersionSuffix)?.takeIf { it.isNotBlank() }

    private fun candidateTitleScore(record: LinkInstallRecord, candidate: LanResolvedCandidate): Double {
        val oldNames = listOfNotNull(
            record.label,
            record.apkTitle,
            record.apkFileName?.let(::stripVersionSuffix),
        ).mapNotNull { it.takeIf(String::isNotBlank) }
        val newNames = listOfNotNull(
            candidate.title,
            candidate.fileName?.let(::stripVersionSuffix),
            parseUrl(candidate.url)?.fileName?.let(::stripVersionSuffix),
        ).mapNotNull { it.takeIf(String::isNotBlank) }
        var best = 0.0
        for (old in oldNames) {
            for (new in newNames) {
                best = max(best, titleSimilarity(old, new))
            }
        }
        return best
    }

    private fun score(record: LinkInstallRecord, candidate: LanResolvedCandidate): Double {
        val title = candidateTitleScore(record, candidate)
        val url = urlAffinity(record, candidate.url)
        val newer = isVersionHintNewer(candidate.version, record.installedVersionName)
        return title * 0.62 + url * 0.33 + if (newer) 0.2 else 0.0
    }

    /**
     * Picks at most [max] candidates worth downloading. A candidate must share a meaningful
     * title/URL signal with the installed app; newer version hints only boost the score.
     * Verification is still strict in the checker (same package, signature, higher versionCode,
     * compatible ABI).
     */
    fun rankCandidates(
        record: LinkInstallRecord,
        candidates: List<LanResolvedCandidate>,
        max: Int = MAX_UPDATE_CANDIDATES,
    ): List<LanResolvedCandidate> {
        if (candidates.isEmpty() || max <= 0) return emptyList()
        data class Scored(val candidate: LanResolvedCandidate, val score: Double)
        val plausible = ArrayList<Scored>(candidates.size)
        for (candidate in candidates) {
            val title = candidateTitleScore(record, candidate)
            val url = urlAffinity(record, candidate.url)
            // Version hints only boost ranking; a candidate still needs a title/URL signal
            // so unrelated APKs on the page are never downloaded or prompted.
            if (title < MIN_TITLE_SIMILARITY && url < 0.25) continue
            plausible.add(Scored(candidate, score(record, candidate)))
        }
        return plausible
            .sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.candidate.url })
            .take(max)
            .map { it.candidate }
    }
}
