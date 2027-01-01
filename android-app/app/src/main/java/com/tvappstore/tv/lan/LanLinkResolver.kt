package com.tvappstore.tv.lan

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale

/** A verified or suspected APK link returned to the phone for confirmation. */
data class LanResolvedCandidate(
    val url: String,
    val title: String?,
    val version: String?,
    val platform: LanCandidatePlatform,
    val verified: Boolean,
    val fileName: String?,
)

sealed class LanResolveResult {
    data class Success(
        val candidates: List<LanResolvedCandidate>,
        val notModified: Boolean = false,
        val etag: String? = null,
        val lastModified: String? = null,
    ) : LanResolveResult()
    data class Failure(val error: LanInstallError) : LanResolveResult()
}

/** Previous page validators for a conditional resolve request. */
data class PageValidators(val etag: String? = null, val lastModified: String? = null)

/**
 * Layered, no-WebView link resolver.
 *
 * Layers (each bounded in bytes, time and count):
 *  1. .apk URL or direct APK response -> single verified candidate.
 *  2. Static HTML (links, data attributes, meta refresh, inline JSON) + same-origin JS bundles.
 *  3. Read-only GET of keyword-filtered API endpoints found in JS, recursively reading JSON
 *     wrappers (e.g. signed tempUrl responses).
 *  4. Range probe (first 4 bytes) for remaining non-.apk download endpoints.
 *
 * Every request goes through LanInstallPolicy and the client's safe DNS; redirects are followed
 * manually and re-validated, blocking https -> http downgrades.
 */
class LanLinkResolver(
    private val client: OkHttpClient,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
) {
    companion object {
        const val DEFAULT_TIMEOUT_MS = 12_000L
        private const val MAX_PAGE_BYTES = 2 * 1024 * 1024
        private const val MAX_SCRIPT_BYTES = 1_500_000
        private const val MAX_TOTAL_SCRIPT_BYTES = 4 * 1024 * 1024
        private const val MAX_SCRIPTS = 4
        private const val MAX_API_BYTES = 512 * 1024
        private const val MAX_WRAPPER_BYTES = 64 * 1024
        private const val MAX_WRAPPERS = 6
        private const val MAX_PROBES = 6
        private const val MAX_CANDIDATES = 20
        private const val MAX_JSON_DRAFTS = 40
        private const val MAX_TITLE = 120
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Safari/537.36"
        private const val PAGE_ACCEPT = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val DISPOSITION_FILENAME = Regex("(?i)filename\\*?=(?:UTF-8''|\")?([^\";]+)")
        private val HINT_WORDS = Regex("(?i)(android|apk|安卓|电视|\\btv\\b|下载|download|安装包)")
        private val WRAPPER_SKIP = Regex(
            "(?i)(privacy|agreement|policy|support|help|docs|wiki|faq|homepage|website|license|" +
                "icon|logo|image|photo|video|avatar)",
        )

        private val platformOrder = mapOf(
            LanCandidatePlatform.TV to 0,
            LanCandidatePlatform.ANDROID to 1,
            LanCandidatePlatform.UNKNOWN to 2,
        )

        /** Pure ranking/dedup step, exposed for JVM tests. */
        fun finalizeCandidates(raw: List<LanResolvedCandidate>): List<LanResolvedCandidate> {
            val byUrl = LinkedHashMap<String, LanResolvedCandidate>(raw.size)
            for (candidate in raw) {
                val existing = byUrl[candidate.url]
                if (existing == null) {
                    byUrl[candidate.url] = candidate
                } else {
                    byUrl[candidate.url] = existing.copy(
                        title = existing.title ?: candidate.title,
                        version = existing.version ?: candidate.version,
                        verified = existing.verified || candidate.verified,
                        fileName = existing.fileName ?: candidate.fileName,
                    )
                }
            }
            return byUrl.values.sortedWith(
                compareBy(
                    { platformOrder[it.platform] ?: 2 },
                    { if (it.verified) 0 else 1 },
                    { if (!it.title.isNullOrBlank()) 0 else 1 },
                    { if (!it.version.isNullOrBlank()) 0 else 1 },
                ),
            ).take(MAX_CANDIDATES)
        }
    }

    private var deadlineNanos: Long = 0L

    private fun remainingMs(): Long = (deadlineNanos - System.nanoTime()) / 1_000_000L

    fun resolve(rawUrl: String, validators: PageValidators? = null): LanResolveResult {
        deadlineNanos = System.nanoTime() + timeoutMs * 1_000_000L
        val check = LanInstallPolicy.validateApkUrl(
            rawUrl,
            requireApkExtension = false,
            allowEmptyPath = true,
        )
        if (!check.isValid) return LanResolveResult.Failure(mapUrlError(check.error))
        val startUrl = check.normalizedUrl!!

        // Direct .apk links never need page discovery.
        if (LanPageParser.looksLikeApkUrl(startUrl)) {
            return LanResolveResult.Success(listOf(directCandidate(startUrl, verified = true)))
        }

        val collected = ArrayList<LanResolvedCandidate>(16)
        val seen = HashSet<String>(32)
        var sawPage = false
        var deadlineHit = false

        fun addCandidate(candidate: LanResolvedCandidate) {
            if (candidate.url.length > LanInstallPolicy.MAX_URL_LENGTH) return
            val urlCheck = LanInstallPolicy.validateApkUrl(
                candidate.url,
                requireApkExtension = false,
                allowEmptyPath = true,
            )
            if (!urlCheck.isValid) return
            if (!seen.add(candidate.url)) return
            if (collected.size >= MAX_CANDIDATES * 2) return
            collected.add(candidate)
        }

        fun processDraft(draft: LanPageDraft, wrapperDepth: Int, wrapperBudget: IntArray) {
            if (remainingMs() <= 0) {
                deadlineHit = true
                return
            }
            val title = cleanTitle(draft.title)
            val version = cleanVersion(draft.version)
            val context = draft.context.take(400)
            val platformText = listOfNotNull(title, version, context).joinToString(" ")
            if (LanPageParser.isClearlyOtherPlatform(platformText, draft.url)) return

            if (LanPageParser.looksLikeApkUrl(draft.url)) {
                addCandidate(
                    LanResolvedCandidate(
                        url = draft.url,
                        title = title,
                        version = version,
                        platform = LanPageParser.classifyPlatform(platformText, draft.url),
                        verified = true,
                        fileName = LanPageParser.fileNameFromUrl(draft.url),
                    ),
                )
                return
            }

            if (draft.fromJson && wrapperDepth < 2 && wrapperBudget[0] > 0) {
                wrapperBudget[0]--
                followWrapper(
                    draft = draft,
                    platformText = platformText,
                    title = title,
                    version = version,
                    context = context,
                    depth = wrapperDepth,
                    publish = ::addCandidate,
                    emit = ::processDraft,
                    budget = wrapperBudget,
                )
                return
            }
            // Non-.apk HTML candidates are probed later in a bounded second phase.
        }

        val nonJsonDrafts = ArrayList<LanPageDraft>(16)

        fun processOrQueue(draft: LanPageDraft, depth: Int, wrapperBudget: IntArray) {
            if (draft.fromJson) {
                processDraft(draft, depth, wrapperBudget)
            } else if (!LanPageParser.looksLikeApkUrl(draft.url)) {
                nonJsonDrafts.add(draft)
            } else {
                processDraft(draft, depth, wrapperBudget)
            }
        }

        var pageEtag: String? = null
        var pageLastModified: String? = null
        when (val initial = fetchFollowing(startUrl, MAX_PAGE_BYTES, PAGE_ACCEPT, sniffApk = true, validators = validators)) {
            is FetchResult.NotModified -> return LanResolveResult.Success(
                candidates = emptyList(),
                notModified = true,
                etag = initial.etag,
                lastModified = initial.lastModified,
            )
            is FetchResult.Error -> return LanResolveResult.Failure(initial.error)
            is FetchResult.HttpError -> return LanResolveResult.Failure(
                if (initial.code == 403 || initial.code == 404 || initial.code == 410) {
                    LanInstallError.INVALID_URL
                } else {
                    LanInstallError.NETWORK
                },
            )
            is FetchResult.Ok -> {
                pageEtag = initial.etag
                pageLastModified = initial.lastModified
                sawPage = true
                if (initial.apk || looksLikeApk(initial.bytes)) {
                    val name = dispositionFileName(initial.contentDisposition)
                    val candidate = directCandidate(initial.url, verified = true, title = name)
                    return LanResolveResult.Success(
                        candidates = listOf(candidate),
                        etag = initial.etag,
                        lastModified = initial.lastModified,
                    )
                }
                val contentType = initial.contentType.lowercase(Locale.ROOT)
                val text = decodeBody(initial.bytes, initial.contentType)
                val trimmed = text.trimStart()
                val wrapperBudget = IntArray(1) { MAX_WRAPPERS }
                val drafts = ArrayList<LanPageDraft>(32)

                if (contentType.contains("json") || trimmed.startsWith("{") || trimmed.startsWith("[")) {
                    drafts.addAll(LanPageParser.parseJsonDrafts(text, initial.url, initial.url, MAX_JSON_DRAFTS))
                } else if (contentType.contains("html") || contentType.contains("xml") || contentType.startsWith("text/") || contentType.isBlank()) {
                    val html = LanPageParser.parseHtml(text, initial.url)
                    drafts.addAll(html.drafts)
                    val endpoints = LinkedHashSet<String>(8)
                    var scriptsFetched = 0
                    var scriptBytes = 0
                    for (scriptUrl in html.scriptUrls) {
                        if (scriptsFetched >= MAX_SCRIPTS || scriptBytes >= MAX_TOTAL_SCRIPT_BYTES || remainingMs() <= 0) break
                        val limit = minOf(MAX_SCRIPT_BYTES, MAX_TOTAL_SCRIPT_BYTES - scriptBytes)
                        val res = fetchFollowing(scriptUrl, limit, "*/*")
                        if (res is FetchResult.Ok) {
                            scriptsFetched++
                            scriptBytes += res.bytes.size
                            val js = decodeBody(res.bytes, res.contentType)
                            val parsedScript = LanPageParser.parseScript(js, res.url, initial.url)
                            drafts.addAll(parsedScript.drafts)
                            for (endpoint in parsedScript.apiEndpoints) {
                                if (endpoints.size >= 6) break
                                if (endpoints.add(endpoint)) Unit
                            }
                        }
                    }
                    for (endpoint in endpoints) {
                        if (remainingMs() <= 0) {
                            deadlineHit = true
                            break
                        }
                        val res = fetchFollowing(
                            endpoint,
                            MAX_API_BYTES,
                            "application/json, text/plain, */*",
                        )
                        if (res is FetchResult.Ok) {
                            val apiText = decodeBody(res.bytes, res.contentType).trimStart()
                            if (apiText.startsWith("{") || apiText.startsWith("[")) {
                                drafts.addAll(
                                    LanPageParser.parseJsonDrafts(apiText, res.url, initial.url, MAX_JSON_DRAFTS),
                                )
                            }
                        }
                    }
                }

                if (remainingMs() <= 0) deadlineHit = true

                // Deduplicate drafts before any network follow-ups.
                val merged = LinkedHashMap<String, LanPageDraft>(drafts.size)
                for (draft in drafts) {
                    val existing = merged[draft.url]
                    merged[draft.url] = if (existing == null) {
                        draft
                    } else {
                        existing.copy(
                            title = existing.title ?: draft.title,
                            version = existing.version ?: draft.version,
                            context = if (draft.context.length > existing.context.length) draft.context else existing.context,
                            fromDataAttribute = existing.fromDataAttribute || draft.fromDataAttribute,
                            fromJson = existing.fromJson || draft.fromJson,
                        )
                    }
                }

                for (draft in merged.values) {
                    if (remainingMs() <= 0) {
                        deadlineHit = true
                        break
                    }
                    processOrQueue(draft, 0, wrapperBudget)
                }
            }
        }

        // Bounded Range probes for non-.apk links found in HTML/data attributes.
        if (remainingMs() > 0 && nonJsonDrafts.isNotEmpty()) {
            val ordered = nonJsonDrafts.sortedWith(
                compareBy(
                    { if (it.fromDataAttribute) 0 else 1 },
                    { if (HINT_WORDS.containsMatchIn((it.title ?: "") + " " + it.context)) 0 else 1 },
                ),
            )
            var probes = 0
            for (draft in ordered) {
                if (probes >= MAX_PROBES || remainingMs() <= 0) {
                    if (remainingMs() <= 0) deadlineHit = true
                    break
                }
                val title = cleanTitle(draft.title)
                val version = cleanVersion(draft.version)
                val context = draft.context.take(400)
                val platformText = listOfNotNull(title, version, context).joinToString(" ")
                if (LanPageParser.isClearlyOtherPlatform(platformText, draft.url)) continue
                probes++
                when (val probe = probeApk(draft.url)) {
                    is ProbeResult.Apk -> addCandidate(
                        LanResolvedCandidate(
                            url = draft.url,
                            title = title ?: probe.title,
                            version = version,
                            platform = LanPageParser.classifyPlatform(platformText, draft.url),
                            verified = true,
                            fileName = probe.fileName ?: LanPageParser.fileNameFromUrl(draft.url),
                        ),
                    )
                    ProbeResult.Unverified -> if (HINT_WORDS.containsMatchIn(platformText + " " + draft.url)) {
                        addCandidate(
                            LanResolvedCandidate(
                                url = draft.url,
                                title = title,
                                version = version,
                                platform = LanPageParser.classifyPlatform(platformText, draft.url),
                                verified = false,
                                fileName = LanPageParser.fileNameFromUrl(draft.url),
                            ),
                        )
                    }
                    ProbeResult.Dead -> Unit
                }
            }
        }

        if (collected.isEmpty()) {
            return LanResolveResult.Failure(
                when {
                    deadlineHit -> LanInstallError.RESOLVE_TIMEOUT
                    sawPage -> LanInstallError.NO_APK_FOUND
                    else -> LanInstallError.RESOLVE_FAILED
                },
            )
        }
        val finalized = finalizeCandidates(collected)
        if (finalized.isEmpty()) return LanResolveResult.Failure(LanInstallError.NO_APK_FOUND)
        return LanResolveResult.Success(
            candidates = finalized,
            etag = pageEtag,
            lastModified = pageLastModified,
        )
    }

    /**
     * Follows a JSON-origin non-.apk link. Returns true when the link was consumed (either an APK
     * or JSON that was expanded), false when it looked like an ordinary page and should be probed.
     */
    private fun followWrapper(
        draft: LanPageDraft,
        platformText: String,
        title: String?,
        version: String?,
        context: String,
        depth: Int,
        publish: (LanResolvedCandidate) -> Unit,
        emit: (LanPageDraft, Int, IntArray) -> Unit,
        budget: IntArray,
    ) {
        if (WRAPPER_SKIP.containsMatchIn(draft.url) && !HINT_WORDS.containsMatchIn(draft.url + " " + draft.context)) {
            return
        }
        val res = fetchFollowing(draft.url, MAX_WRAPPER_BYTES, "application/json, */*", sniffApk = true)
        if (res !is FetchResult.Ok) return
        if (res.apk || looksLikeApk(res.bytes)) {
            val name = dispositionFileName(res.contentDisposition)
            publish(
                LanResolvedCandidate(
                    url = res.url,
                    title = title ?: name,
                    version = version,
                    platform = LanPageParser.classifyPlatform(platformText, res.url),
                    verified = true,
                    fileName = name ?: LanPageParser.fileNameFromUrl(res.url),
                ),
            )
            return
        }
        val text = decodeBody(res.bytes, res.contentType)
        val trimmed = text.trimStart()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return
        val children = LanPageParser.parseJsonDrafts(text, res.url, res.url, 12)
        for (child in children) {
            if (depth + 1 >= 2) {
                if (LanPageParser.looksLikeApkUrl(child.url)) {
                    val childTitle = cleanTitle(child.title) ?: title
                    val childVersion = cleanVersion(child.version) ?: version
                    val childContext = (child.context + " " + context).trim().take(400)
                    val text2 = listOfNotNull(childTitle, childVersion, childContext).joinToString(" ")
                    if (LanPageParser.isClearlyOtherPlatform(text2, child.url)) continue
                    publish(
                        LanResolvedCandidate(
                            url = child.url,
                            title = childTitle,
                            version = childVersion,
                            platform = LanPageParser.classifyPlatform(text2, child.url),
                            verified = true,
                            fileName = LanPageParser.fileNameFromUrl(child.url),
                        ),
                    )
                }
                continue
            }
            val inherited = child.copy(
                title = child.title ?: title,
                version = child.version ?: version,
                context = (child.context + " " + context).trim().take(400),
                fromDataAttribute = true,
                fromJson = true,
            )
            emit(inherited, depth + 1, budget)
        }
    }

    private sealed class ProbeResult {
        data class Apk(val fileName: String?, val title: String?) : ProbeResult()
        data object Unverified : ProbeResult()
        data object Dead : ProbeResult()
    }

    private fun probeApk(url: String): ProbeResult {
        val res = fetchFollowing(url, 4, "*/*", sniffApk = true)
        return when (res) {
            is FetchResult.Ok -> {
                if (res.apk || looksLikeApk(res.bytes)) {
                    val name = dispositionFileName(res.contentDisposition)
                    ProbeResult.Apk(fileName = name, title = name?.removeSuffix(".apk"))
                } else {
                    ProbeResult.Dead
                }
            }
            is FetchResult.HttpError -> when {
                res.code == 405 || res.code == 416 || res.code == 429 || res.code >= 500 -> ProbeResult.Unverified
                else -> ProbeResult.Dead
            }
            is FetchResult.NotModified -> ProbeResult.Dead
            is FetchResult.Error -> when (res.error) {
                LanInstallError.NETWORK,
                LanInstallError.RESOLVE_TIMEOUT,
                LanInstallError.NO_APK_FOUND,
                LanInstallError.RESOLVE_FAILED,
                -> ProbeResult.Unverified
                else -> ProbeResult.Dead
            }
        }
    }

    private fun directCandidate(
        url: String,
        verified: Boolean,
        title: String? = null,
    ): LanResolvedCandidate {
        val fileName = LanPageParser.fileNameFromUrl(url)
        val strippedTitle = cleanTitle(title)?.let {
            if (it.lowercase(Locale.ROOT).endsWith(".apk")) it.dropLast(4).trim() else it
        }?.takeIf { it.isNotEmpty() }
        val displayTitle = strippedTitle
            ?: fileName?.let { if (it.lowercase(Locale.ROOT).endsWith(".apk")) it.dropLast(4) else it }
        return LanResolvedCandidate(
            url = url,
            title = displayTitle,
            version = null,
            platform = LanPageParser.classifyPlatform(displayTitle.orEmpty(), url),
            verified = verified,
            fileName = fileName,
        )
    }

    private fun cleanTitle(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        if (value.length > MAX_TITLE) return value.take(MAX_TITLE)
        return value
    }

    private fun cleanVersion(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return value.take(40)
    }

    // --- Network ------------------------------------------------------------

    private sealed class FetchResult {
        data class Ok(
            val code: Int,
            val url: String,
            val contentType: String,
            val contentDisposition: String?,
            val bytes: ByteArray,
            val apk: Boolean,
            val etag: String? = null,
            val lastModified: String? = null,
        ) : FetchResult()

        data class NotModified(val etag: String?, val lastModified: String?) : FetchResult()
        data class HttpError(val code: Int) : FetchResult()
        data class Error(val error: LanInstallError) : FetchResult()
    }

    private fun fetchFollowing(
        startUrl: String,
        maxBytes: Int,
        accept: String,
        range: String? = null,
        sniffApk: Boolean = false,
        validators: PageValidators? = null,
    ): FetchResult {
        var currentUrl = startUrl
        var redirects = 0
        var conditional = validators
        while (true) {
            if (remainingMs() <= 0) return FetchResult.Error(LanInstallError.RESOLVE_TIMEOUT)
            val check = LanInstallPolicy.validateApkUrl(
                currentUrl,
                requireApkExtension = false,
                allowEmptyPath = true,
            )
            if (!check.isValid) return FetchResult.Error(mapUrlError(check.error))
            currentUrl = check.normalizedUrl!!
            val builder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", accept)
                .header("Accept-Encoding", "identity")
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            if (range != null) builder.header("Range", range)
            conditional?.etag?.takeIf { it.isNotBlank() }?.let { builder.header("If-None-Match", it) }
            conditional?.lastModified?.takeIf { it.isNotBlank() }?.let { builder.header("If-Modified-Since", it) }
            val response = try {
                client.newCall(builder.build()).execute()
            } catch (e: IOException) {
                val forbidden = generateSequence<Throwable>(e) { it.cause }
                    .any { it is LanForbiddenHostException }
                return FetchResult.Error(
                    if (forbidden) LanInstallError.FORBIDDEN_HOST else LanInstallError.NETWORK,
                )
            }
            try {
                if (response.code in REDIRECT_CODES) {
                    val location = response.header("Location")
                    if (location.isNullOrBlank()) return FetchResult.Error(LanInstallError.RESOLVE_FAILED)
                    if (redirects >= LanInstallPolicy.MAX_RESOLVE_REDIRECTS) {
                        return FetchResult.Error(LanInstallError.TOO_MANY_REDIRECTS)
                    }
                    val next = currentUrl.toHttpUrlOrNull()
                        ?.resolve(location.trim())
                        ?.toString()
                        ?: return FetchResult.Error(LanInstallError.INVALID_URL)
                    if (currentUrl.lowercase(Locale.ROOT).startsWith("https://") &&
                        next.lowercase(Locale.ROOT).startsWith("http://")
                    ) {
                        return FetchResult.Error(LanInstallError.UNSUPPORTED_SCHEME)
                    }
                    val nextCheck = LanInstallPolicy.validateApkUrl(
                        next,
                        requireApkExtension = false,
                        allowEmptyPath = true,
                    )
                    if (!nextCheck.isValid) return FetchResult.Error(mapUrlError(nextCheck.error))
                    currentUrl = nextCheck.normalizedUrl!!
                    redirects++
                    conditional = null
                    continue
                }
                if (response.code == 304 && conditional != null) {
                    return FetchResult.NotModified(
                        etag = response.header("ETag") ?: conditional.etag,
                        lastModified = response.header("Last-Modified") ?: conditional.lastModified,
                    )
                }
                if (!response.isSuccessful) return FetchResult.HttpError(response.code)
                val responseEtag = response.header("ETag")
                val responseLastModified = response.header("Last-Modified")
                val contentType = response.header("Content-Type").orEmpty()
                val disposition = response.header("Content-Disposition")
                val body = response.body ?: return FetchResult.Error(LanInstallError.RESOLVE_FAILED)
                val stream = try {
                    body.byteStream()
                } catch (_: IOException) {
                    return FetchResult.Error(LanInstallError.NETWORK)
                }
                val first = readUpTo(stream, minOf(4, maxBytes))
                val headerApk = headerSaysApk(contentType, disposition)
                val isApk = headerApk || looksLikeApk(first)
                val bytes = if (sniffApk && isApk) {
                    first
                } else {
                    val out = ByteArrayOutputStream(minOf(maxBytes, 16 * 1024).coerceAtLeast(64))
                    out.write(first)
                    if (first.size < maxBytes) appendCapped(stream, out, maxBytes - first.size)
                    out.toByteArray()
                }
                return FetchResult.Ok(
                    code = response.code,
                    url = currentUrl,
                    contentType = contentType,
                    contentDisposition = disposition,
                    bytes = bytes,
                    apk = sniffApk && isApk,
                    etag = responseEtag,
                    lastModified = responseLastModified,
                )
            } finally {
                runCatching { response.close() }
            }
        }
    }

    private fun readUpTo(stream: InputStream, limit: Int): ByteArray {
        if (limit <= 0) return ByteArray(0)
        val out = ByteArrayOutputStream(limit)
        appendCapped(stream, out, limit)
        return out.toByteArray()
    }

    private fun appendCapped(stream: InputStream, out: ByteArrayOutputStream, limit: Int) {
        if (limit <= 0) return
        val buffer = ByteArray(minOf(16 * 1024, limit).coerceAtLeast(64))
        var remaining = limit
        while (remaining > 0) {
            if (remainingMs() <= 0) break
            val read = try {
                stream.read(buffer, 0, minOf(buffer.size, remaining))
            } catch (_: IOException) {
                break
            }
            if (read < 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun headerSaysApk(contentType: String, disposition: String?): Boolean {
        val type = contentType.lowercase(Locale.ROOT)
        if (type.contains("android.package-archive")) return true
        if (!disposition.isNullOrBlank()) {
            val name = dispositionFileName(disposition)
            if (name != null && name.lowercase(Locale.ROOT).endsWith(".apk")) return true
        }
        return false
    }

    private fun looksLikeApk(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    private fun dispositionFileName(disposition: String?): String? {
        if (disposition.isNullOrBlank()) return null
        val match = DISPOSITION_FILENAME.find(disposition) ?: return null
        val raw = match.groupValues[1].trim().trim('"', '\'')
        val decoded = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val cleaned = decoded.substringAfterLast('/').substringAfterLast('\\').trim()
        if (cleaned.isEmpty()) return null
        return cleaned.take(120)
    }

    private fun decodeBody(bytes: ByteArray, contentType: String): String {
        val charset = resolveCharset(bytes, contentType)
        return String(bytes, charset)
    }

    private fun resolveCharset(bytes: ByteArray, contentType: String): Charset {
        val fromHeader = Regex("(?i)charset\\s*=\\s*\"?([a-z0-9._-]+)").find(contentType)?.groupValues?.get(1)
        if (!fromHeader.isNullOrBlank()) {
            runCatching { return Charset.forName(fromHeader) }
        }
        val sniffLimit = minOf(bytes.size, 4096)
        if (sniffLimit > 16) {
            val head = String(bytes, 0, sniffLimit, StandardCharsets.ISO_8859_1)
            val fromMeta = Regex("(?i)charset\\s*=\\s*[\"']?([a-z0-9._-]+)").find(head)?.groupValues?.get(1)
            if (!fromMeta.isNullOrBlank() && !fromMeta.equals("utf-8", ignoreCase = true)) {
                runCatching { return Charset.forName(fromMeta) }
            }
        }
        return StandardCharsets.UTF_8
    }

    private fun mapUrlError(error: LanInstallPolicy.UrlError?): LanInstallError = when (error) {
        LanInstallPolicy.UrlError.UNSUPPORTED_SCHEME -> LanInstallError.UNSUPPORTED_SCHEME
        LanInstallPolicy.UrlError.FORBIDDEN_HOST -> LanInstallError.FORBIDDEN_HOST
        LanInstallPolicy.UrlError.NOT_APK -> LanInstallError.NOT_APK
        LanInstallPolicy.UrlError.USER_INFO,
        LanInstallPolicy.UrlError.INVALID,
        null,
        -> LanInstallError.INVALID_URL
    }
}
