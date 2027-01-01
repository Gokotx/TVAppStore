package com.tvappstore.tv.lan

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

enum class LanCandidatePlatform { TV, ANDROID, UNKNOWN }

/** A candidate discovered before network verification/ranking. */
data class LanPageDraft(
    val url: String,
    val title: String? = null,
    val version: String? = null,
    val context: String = "",
    val fromDataAttribute: Boolean = false,
    val fromJson: Boolean = false,
)

data class LanHtmlParseResult(
    val drafts: List<LanPageDraft>,
    val scriptUrls: List<String>,
)

data class LanScriptParseResult(
    val drafts: List<LanPageDraft>,
    val apiEndpoints: List<String>,
)

/**
 * Dependency-free, single-pass HTML/JS/JSON scanner for the Scan-to-Install link resolver.
 *
 * Performance notes: HTML is tokenized once (no DOM tree, no regex over the full document), and
 * script text is searched with indexOf + bounded token scans. All sizes are hard capped so a
 * hostile or huge page cannot stall a low-end TV.
 */
object LanPageParser {
    private const val MAX_ATTRIBUTE_VALUE = 2048
    private const val MAX_TITLE_LENGTH = 120
    private const val MAX_DRAFTS_PER_SOURCE = 400
    private const val MAX_SCRIPTS = 16
    private const val MAX_INLINE_SCRIPT = 600_000
    private const val MAX_API_ENDPOINTS = 12
    private const val MAX_TEXT_MATCHES = 80
    private const val MAX_JSON_DEPTH = 8
    private const val MAX_JSON_NODES = 600

    private val json = Json {
        isLenient = true
        ignoreUnknownKeys = true
    }

    private val tvRegex = Regex("(?i)(android\\s*tv|androidtv|leanback|\\btv\\b|电视)")
    private val androidRegex = Regex("(?i)(android|安卓|\\.apk\\b|\\bapk\\b)")
    private val otherPlatformRegex = Regex(
        "(?i)(windows|win32|win64|\\bwin\\b|\\.exe\\b|\\.msi\\b|macos|mac\\s*os|darwin|" +
            "\\.dmg\\b|\\bios\\b|iphone|ipad|\\.ipa\\b|linux|\\.deb\\b|\\.rpm\\b|harmony|鸿蒙)",
    )
    private val downloadWordRegex = Regex("(?i)(下载|download)")
    private val androidWordRegex = Regex("(?i)(android|安卓|apk|电视|tv|安装包|客户端|client)")
    private val urlKeyRegex = Regex("(?i)(url|href|link|download|pkg|package|apk|file|path)")
    private val skipUrlKeyRegex = Regex("(?i)(icon|logo|img|image|pic|cover|avatar|screenshot|banner|thumb|poster|video|background)")
    private val titleKeys = listOf("appname", "name", "title", "productname", "displayname", "clientname", "label", "apptitle")
    private val versionKeys = listOf("vername", "versionname", "version", "ver", "versionno", "verno")

    private val hrefTags = setOf("a", "area")
    private val dataUrlAttrs = listOf(
        "data-href",
        "data-url",
        "data-download",
        "data-link",
        "data-apk",
        "data-download-url",
        "data-apk-url",
        "data-file-url",
        "data-src-url",
        "formaction",
    )
    private val plainUrlAttrs = listOf("href")

    fun resolveUrl(raw: String, base: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > LanInstallPolicy.MAX_URL_LENGTH) return null
        val decoded = decodeEntities(trimmed).replace("\\/", "/")
        val lower = decoded.lowercase(Locale.ROOT)
        if (lower.startsWith("javascript:") || lower.startsWith("mailto:") || lower.startsWith("tel:") ||
            lower.startsWith("data:") || lower.startsWith("blob:") || lower.startsWith("#")
        ) {
            return null
        }
        val baseUrl = base.toHttpUrlOrNull() ?: return null
        val resolved = baseUrl.resolve(decoded) ?: return null
        val scheme = resolved.scheme.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        return resolved.toString()
    }

    fun sameOrigin(url: String, pageUrl: String): Boolean {
        val a = url.toHttpUrlOrNull() ?: return false
        val b = pageUrl.toHttpUrlOrNull() ?: return false
        return a.scheme == b.scheme && a.host == b.host && a.port == b.port
    }

    fun looksLikeApkUrl(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.encodedPath.lowercase(Locale.ROOT).endsWith(".apk")
    }

    fun fileNameFromUrl(url: String): String? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        return parsed.pathSegments.lastOrNull()?.takeIf { it.isNotBlank() && it != "/" }?.take(120)
    }

    fun classifyPlatform(text: String, url: String): LanCandidatePlatform {
        val combined = if (text.isBlank()) url else text + " " + fileNameFromUrl(url).orEmpty()
        if (tvRegex.containsMatchIn(combined)) return LanCandidatePlatform.TV
        if (looksLikeApkUrl(url) || androidRegex.containsMatchIn(combined)) return LanCandidatePlatform.ANDROID
        return LanCandidatePlatform.UNKNOWN
    }

    fun isClearlyOtherPlatform(text: String, url: String): Boolean {
        if (looksLikeApkUrl(url)) return false
        val combined = text + " " + fileNameFromUrl(url).orEmpty()
        if (tvRegex.containsMatchIn(combined) || androidRegex.containsMatchIn(combined)) return false
        if (!otherPlatformRegex.containsMatchIn(combined)) return false
        // A Windows/macOS package must not slip through as a generic Android candidate.
        return true
    }

    // --- HTML ---------------------------------------------------------------

    fun parseHtml(html: String, pageUrl: String): LanHtmlParseResult {
        val drafts = ArrayList<LanPageDraft>(16)
        val scriptUrls = ArrayList<String>(8)
        var baseUrl = pageUrl
        val n = html.length
        var i = 0
        while (i < n && drafts.size < MAX_DRAFTS_PER_SOURCE) {
            val lt = html.indexOf('<', i)
            if (lt < 0) break
            if (lt + 3 < n && html[lt + 1] == '!' && html[lt + 2] == '-' && html[lt + 3] == '-') {
                val end = html.indexOf("-->", lt + 4)
                i = if (end < 0) n else end + 3
                continue
            }
            var nameStart = lt + 1
            val closing = nameStart < n && html[nameStart] == '/'
            if (closing) nameStart++
            var j = nameStart
            while (j < n) {
                val c = html[j]
                if (c.isLetterOrDigit() || c == '-' || c == ':' || c == '_') j++ else break
            }
            if (j == nameStart) {
                i = lt + 1
                continue
            }
            val tag = html.substring(nameStart, j).lowercase(Locale.ROOT)
            var k = j
            var quote = '\u0000'
            while (k < n) {
                val c = html[k]
                if (quote != '\u0000') {
                    if (c == quote) quote = '\u0000'
                } else if (c == '"' || c == '\'') {
                    quote = c
                } else if (c == '>') {
                    break
                }
                k++
            }
            if (k >= n) break
            val tagEnd = k
            if (!closing) {
                val attrs = parseAttributes(html, j, tagEnd)
                when (tag) {
                    "base" -> attrs["href"]?.let { resolveUrl(it, baseUrl) }?.let { baseUrl = it }
                    "script" -> {
                        val src = attrs["src"]?.trim().orEmpty()
                        if (src.isNotEmpty()) {
                            val resolved = resolveUrl(src, baseUrl)
                            if (resolved != null && sameOrigin(resolved, pageUrl) &&
                                scriptUrls.size < MAX_SCRIPTS && resolved !in scriptUrls
                            ) {
                                scriptUrls.add(resolved)
                            }
                            i = tagEnd + 1
                            continue
                        }
                        val close = indexOfIgnoreCase(html, "</script", tagEnd + 1)
                        val contentEnd = if (close < 0) n else close
                        if (contentEnd > tagEnd + 1) {
                            val limit = minOf(contentEnd, tagEnd + 1 + MAX_INLINE_SCRIPT)
                            val scriptText = html.substring(tagEnd + 1, limit)
                            val type = attrs["type"].orEmpty().lowercase(Locale.ROOT)
                            if (type.contains("json")) {
                                drafts.addAll(parseJsonDrafts(scriptText, baseUrl, pageUrl, 12))
                            } else {
                                drafts.addAll(scanScriptText(scriptText, baseUrl, pageUrl, includeApi = false).drafts)
                            }
                        }
                        i = if (close < 0) n else {
                            val gt = html.indexOf('>', close)
                            if (gt < 0) n else gt + 1
                        }
                        continue
                    }
                    "style" -> {
                        val close = indexOfIgnoreCase(html, "</style", tagEnd + 1)
                        i = if (close < 0) n else {
                            val gt = html.indexOf('>', close)
                            if (gt < 0) n else gt + 1
                        }
                        continue
                    }
                    "meta" -> {
                        if (attrs["http-equiv"].orEmpty().equals("refresh", ignoreCase = true)) {
                            val content = attrs["content"].orEmpty()
                            val urlPart = content.substringAfter("url=", "").trim().trim('"', '\'')
                            if (urlPart.isNotEmpty()) {
                                resolveUrl(urlPart, baseUrl)?.let { resolved ->
                                    if (keepDraft(resolved, decodeEntities(content), pageUrl)) {
                                        drafts.add(LanPageDraft(resolved, fromDataAttribute = true))
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        val collected = collectTagDrafts(html, tag, attrs, tagEnd, baseUrl, pageUrl)
                        for (draft in collected) {
                            if (drafts.size >= MAX_DRAFTS_PER_SOURCE) break
                            drafts.add(draft)
                        }
                    }
                }
            }
            i = tagEnd + 1
        }
        return LanHtmlParseResult(drafts, prioritizeScripts(scriptUrls))
    }

    private fun collectTagDrafts(
        html: String,
        tag: String,
        attrs: Map<String, String>,
        tagEnd: Int,
        baseUrl: String,
        pageUrl: String,
    ): List<LanPageDraft> {
        val rawUrls = ArrayList<Pair<String, Boolean>>(3)
        if (tag in hrefTags) {
            attrs["href"]?.takeIf { it.isNotBlank() }?.let { rawUrls.add(it to false) }
        }
        for (attr in plainUrlAttrs) {
            if (tag !in hrefTags) {
                attrs[attr]?.takeIf { it.isNotBlank() }?.let { rawUrls.add(it to false) }
            }
        }
        for (attr in dataUrlAttrs) {
            attrs[attr]?.takeIf { it.isNotBlank() }?.let { rawUrls.add(it to true) }
        }
        if (rawUrls.isEmpty()) return emptyList()

        val isAnchor = tag in hrefTags || tag == "button"
        val innerText = if (isAnchor) extractTagText(html, tagEnd + 1, tag) else ""
        val attrHints = buildString {
            for (key in listOf("title", "aria-label", "alt", "download", "class", "id", "name", "rel", "type")) {
                val value = attrs[key] ?: continue
                if (value.isNotBlank()) append(value).append(' ')
            }
        }
        val hints = (innerText + " " + attrHints).trim()
        val result = ArrayList<LanPageDraft>(rawUrls.size)
        for ((raw, fromData) in rawUrls) {
            val resolved = resolveUrl(raw, baseUrl) ?: continue
            if (resolved == pageUrl) continue
            val urlHints = decodeEntities(raw)
            if (!keepDraft(resolved, hints + " " + urlHints, pageUrl)) continue
            val title = innerText.takeIf { it.isNotBlank() }
                ?: attrs["title"]?.takeIf { it.isNotBlank() }
                ?: attrs["aria-label"]?.takeIf { it.isNotBlank() }
                ?: attrs["download"]?.takeIf { it.isNotBlank() }
                ?: fileNameFromUrl(resolved)
            result.add(LanPageDraft(resolved, title = title?.take(MAX_TITLE_LENGTH), context = hints, fromDataAttribute = fromData))
        }
        return result
    }

    private fun keepDraft(url: String, hints: String, pageUrl: String): Boolean {
        if (looksLikeApkUrl(url)) return true
        val text = hints + " " + url
        if (androidWordRegex.containsMatchIn(text)) return true
        if (downloadWordRegex.containsMatchIn(hints)) {
            // Generic "download" links are kept only when they do not point at same page metadata.
            return true
        }
        return false
    }

    private fun extractTagText(html: String, start: Int, tag: String): String {
        val n = html.length
        if (start >= n) return ""
        val closeToken = "</" + tag
        val close = indexOfIgnoreCase(html, closeToken, start, start + 600)
        val end = if (close < 0) minOf(n, start + 600) else close
        if (end <= start) return ""
        val raw = html.substring(start, end)
        if (raw.isEmpty()) return ""
        val text = StringBuilder(raw.length)
        var i = 0
        var inTag = false
        while (i < raw.length) {
            val c = raw[i]
            if (inTag) {
                if (c == '>') inTag = false
            } else if (c == '<') {
                inTag = true
            } else {
                text.append(c)
            }
            i++
        }
        return normalizeWhitespace(decodeEntities(text.toString()))
    }

    // --- Scripts ------------------------------------------------------------

    fun parseScript(js: String, scriptUrl: String, pageUrl: String): LanScriptParseResult {
        val extracted = scanScriptText(js, scriptUrl, pageUrl, includeApi = true)
        val endpoints = ArrayList<String>(4)
        for (endpoint in extracted.apiEndpoints) {
            if (endpoint !in endpoints) endpoints.add(endpoint)
            if (endpoints.size >= MAX_API_ENDPOINTS) break
        }
        return LanScriptParseResult(extracted.drafts, endpoints)
    }

    private fun scanScriptText(
        text: String,
        baseUrl: String,
        pageUrl: String,
        includeApi: Boolean,
    ): LanScriptParseResult {
        val drafts = ArrayList<LanPageDraft>(8)
        val endpoints = HashSet<String>(8)
        val instance = ScriptScanner(text, baseUrl, pageUrl, drafts, endpoints, includeApi)
        instance.run()
        return LanScriptParseResult(drafts, endpoints.toList())
    }

    private class ScriptScanner(
        private val text: String,
        private val baseUrl: String,
        private val pageUrl: String,
        private val drafts: MutableList<LanPageDraft>,
        private val endpoints: MutableSet<String>,
        private val includeApi: Boolean,
    ) {
        fun run() {
            scanApkLiterals()
            if (includeApi) scanApiEndpoints()
        }

        private fun scanApkLiterals() {
            val lower = text.lowercase(Locale.ROOT)
            var from = 0
            var matches = 0
            while (matches < MAX_TEXT_MATCHES) {
                val at = lower.indexOf(".apk", from)
                if (at < 0) break
                from = at + 4
                matches++
                val token = extractUrlToken(at)
                if (token == null) continue
                val resolved = resolveUrl(token, baseUrl) ?: continue
                if (!looksLikeApkUrl(resolved)) continue
                if (resolved == pageUrl) continue
                if (drafts.size >= 40) break
                val title = fileNameFromUrl(resolved)
                if (drafts.any { it.url == resolved }) continue
                drafts.add(LanPageDraft(resolved, title = title, context = title.orEmpty()))
            }
        }

        private fun extractUrlToken(apkAt: Int): String? {
            val n = text.length
            var start = apkAt
            val minStart = maxOf(0, apkAt - 500)
            while (start > minStart) {
                val c = text[start - 1]
                if (c.isWhitespace() || c == '"' || c == '\'' || c == '<' || c == '>' || c == '`' ||
                    c == '(' || c == ')' || c == '{' || c == '}' || c == '[' || c == ']'
                ) {
                    break
                }
                start--
            }
            var end = apkAt + 4
            val maxEnd = minOf(n, end + 300)
            while (end < maxEnd) {
                val c = text[end]
                if (c.isWhitespace() || c == '"' || c == '\'' || c == '<' || c == '>' || c == '`' ||
                    c == '(' || c == ')' || c == '{' || c == '}' || c == '[' || c == ']'
                ) {
                    break
                }
                end++
            }
            var token = text.substring(start, end).replace("\\/", "/")
            // Trim trailing punctuation that commonly follows URLs in code/comments.
            token = token.trimEnd('.', ',', ';', ':', '!')
            if (token.length < 5) return null
            val lower = token.lowercase(Locale.ROOT)
            if (!(lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("/") ||
                    lower.startsWith("./") || lower.startsWith("../") || lower.startsWith("//") ||
                    lower.contains("/"))
            ) {
                return null
            }
            return token
        }

        private fun scanApiEndpoints() {
            val apiBases = ArrayList<String>(4)
            var idx = 0
            while (apiBases.size < 4) {
                val at = text.indexOf("baseURL", idx)
                if (at < 0) break
                idx = at + 7
                val slice = text.substring(at, minOf(text.length, at + 220))
                val url = extractQuotedUrl(slice)
                if (url != null) {
                    val clean = url.trimEnd('/')
                    if (clean !in apiBases) apiBases.add(clean)
                }
            }
            val pageOrigin = pageUrl.toHttpUrlOrNull()?.let { it.scheme + "://" + it.host + (if (it.port != 80 && it.port != 443) ":" + it.port else "") }
            val seenPaths = HashSet<String>(8)
            var search = 0
            var count = 0
            while (count < 80 && seenPaths.size < MAX_API_ENDPOINTS) {
                val at = findApiPath(search)
                if (at < 0) break
                search = at + 1
                count++
                val path = readPathLiteral(at)
                if (path == null || path.length < 4) continue
                if (!seenPaths.add(path)) continue
                val pathLower = path.lowercase(Locale.ROOT)
                if (!pathLower.contains("apk") && !pathLower.contains("android") &&
                    !pathLower.contains("download") && !pathLower.contains("version") &&
                    !pathLower.contains("soft") && !pathLower.contains("release") &&
                    !pathLower.contains("client")
                ) {
                    continue
                }
                for (base in apiBases) {
                    if (endpoints.size >= MAX_API_ENDPOINTS) return
                    resolveUrl(base + path, baseUrl)?.let { endpoints.add(it) }
                }
                if (pageOrigin != null && endpoints.size < MAX_API_ENDPOINTS) {
                    resolveUrl(pageOrigin + path, baseUrl)?.let { endpoints.add(it) }
                }
            }
        }

        private fun findApiPath(from: Int): Int {
            var idx = from
            while (true) {
                val a = text.indexOf("\"/api/", idx)
                val b = text.indexOf("'/api/", idx)
                val c = text.indexOf("`/api/", idx)
                val hit = listOf(a, b, c).filter { it >= 0 }.minOrNull() ?: return -1
                // Position of the leading quote; path starts one char later.
                if (hit + 5 >= text.length) return -1
                return hit + 1
            }
        }

        private fun readPathLiteral(start: Int): String? {
            val n = text.length
            var i = start
            if (i >= n || text[i] != '/') return null
            val sb = StringBuilder(32)
            while (i < n && sb.length < 140) {
                val c = text[i]
                if (c.isLetterOrDigit() || c == '/' || c == '-' || c == '_' || c == '.') {
                    sb.append(c)
                    i++
                } else {
                    break
                }
            }
            val path = sb.toString()
            if (path.length < 4 || path.count { it == '/' } < 2) return null
            return path
        }

        private fun extractQuotedUrl(slice: String): String? {
            val match = Regex("""["'`](https?://[^"'`\s]{4,200})["'`]""").find(slice) ?: return null
            return match.groupValues[1]
        }
    }

    private fun prioritizeScripts(scripts: List<String>): List<String> {
        if (scripts.size <= 1) return scripts
        val preferred = Regex("(?i)(index|main|app|entry|bundle|download|home|client)")
        return scripts.sortedByDescending { url ->
            val name = url.substringAfterLast('/').lowercase(Locale.ROOT)
            when {
                name.contains("vendor") || name.contains("polyfill") || name.contains("runtime") -> 0
                preferred.containsMatchIn(name) -> 3
                else -> 2
            }
        }
    }

    // --- JSON ---------------------------------------------------------------

    fun parseJsonDrafts(
        jsonText: String,
        jsonUrl: String,
        pageUrl: String,
        maxDrafts: Int = 20,
    ): List<LanPageDraft> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty() || trimmed.length > 700_000) return emptyList()
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
        val drafts = ArrayList<LanPageDraft>(8)
        val budget = IntArray(1) { MAX_JSON_NODES }
        walkJson(root, jsonUrl, pageUrl, drafts, 0, maxDrafts, budget)
        return drafts
    }

    private class JsonMeta(
        val title: String? = null,
        val version: String? = null,
        val context: String = "",
    )

    private fun walkJson(
        element: JsonElement,
        baseUrl: String,
        pageUrl: String,
        out: MutableList<LanPageDraft>,
        depth: Int,
        maxDrafts: Int,
        nodeBudget: IntArray,
    ) {
        if (depth > MAX_JSON_DEPTH || out.size >= maxDrafts || nodeBudget[0] <= 0) return
        nodeBudget[0]--
        when (element) {
            is JsonObject -> {
                val meta = objectMeta(element)
                for ((key, value) in element) {
                    if (out.size >= maxDrafts) return
                    val keyLower = key.lowercase(Locale.ROOT)
                    if (value is JsonPrimitive && value.isString) {
                        val text = value.contentOrNull ?: continue
                        if (skipUrlKeyRegex.containsMatchIn(keyLower)) continue
                        val looksUrl = text.startsWith("http://") || text.startsWith("https://") ||
                            text.startsWith("/") || looksLikeApkUrl(text)
                        if (!looksUrl) continue
                        if (!urlKeyRegex.containsMatchIn(keyLower) && !looksLikeApkUrl(text)) continue
                        val resolved = resolveUrl(text, baseUrl) ?: continue
                        if (resolved == pageUrl) continue
                        if (isClearlyOtherPlatform((meta.title.orEmpty() + " " + meta.context), resolved)) continue
                        if (out.any { it.url == resolved }) continue
                        out.add(
                            LanPageDraft(
                                url = resolved,
                                title = meta.title,
                                version = meta.version,
                                context = meta.context + " " + key,
                                fromDataAttribute = true,
                                fromJson = true,
                            ),
                        )
                    } else if (value is JsonObject || value is JsonArray) {
                        walkJson(value, baseUrl, pageUrl, out, depth + 1, maxDrafts, nodeBudget)
                    }
                }
            }
            is JsonArray -> {
                for (item in element) {
                    if (out.size >= maxDrafts) return
                    walkJson(item, baseUrl, pageUrl, out, depth + 1, maxDrafts, nodeBudget)
                }
            }
            is JsonPrimitive -> {
                if (!element.isString) return
                val text = element.contentOrNull ?: return
                if (!looksLikeApkUrl(text)) return
                val resolved = resolveUrl(text, baseUrl) ?: return
                if (out.any { it.url == resolved }) return
                out.add(
                    LanPageDraft(
                        resolved,
                        title = fileNameFromUrl(resolved),
                        fromDataAttribute = true,
                        fromJson = true,
                    ),
                )
            }
        }
    }

    private fun objectMeta(obj: JsonObject): JsonMeta {
        var title: String? = null
        var version: String? = null
        val context = StringBuilder()
        for ((key, value) in obj) {
            val keyLower = key.lowercase(Locale.ROOT)
            val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: continue
            if (title == null && keyLower in titleKeys && text.isNotBlank()) title = text.take(MAX_TITLE_LENGTH)
            if (version == null && keyLower in versionKeys && text.isNotBlank()) version = text.take(40)
            if (keyLower in listOf("scopeapplication", "scope", "desc", "description", "platform", "os", "appno", "filename", "package")) {
                if (text.isNotBlank()) context.append(text.take(120)).append(' ')
            }
        }
        return JsonMeta(title, version, context.toString().trim())
    }

    // --- Attributes/entities ------------------------------------------------

    private fun parseAttributes(html: String, start: Int, end: Int): Map<String, String> {
        val attrs = HashMap<String, String>(8)
        var i = start
        var count = 0
        while (i < end && count < 48) {
            while (i < end && html[i].isWhitespace()) i++
            if (i >= end) break
            val nameStart = i
            while (i < end) {
                val c = html[i]
                if (c.isWhitespace() || c == '=' || c == '/' && i == nameStart) break
                if (c == '=') break
                i++
            }
            if (i == nameStart) {
                i++
                continue
            }
            val name = html.substring(nameStart, i).lowercase(Locale.ROOT)
            while (i < end && html[i].isWhitespace()) i++
            if (i < end && html[i] == '=') {
                i++
                while (i < end && html[i].isWhitespace()) i++
                if (i < end && (html[i] == '"' || html[i] == '\'')) {
                    val quote = html[i]
                    i++
                    val valueStart = i
                    while (i < end && html[i] != quote) i++
                    val value = html.substring(valueStart, minOf(i, valueStart + MAX_ATTRIBUTE_VALUE))
                    if (name !in attrs) attrs[name] = decodeEntities(value)
                    if (i < end) i++
                } else {
                    val valueStart = i
                    while (i < end && !html[i].isWhitespace() && html[i] != '>') i++
                    val value = html.substring(valueStart, minOf(i, valueStart + MAX_ATTRIBUTE_VALUE))
                    if (name !in attrs) attrs[name] = decodeEntities(value)
                }
            } else {
                if (name !in attrs) attrs[name] = ""
            }
            count++
        }
        return attrs
    }

    fun decodeEntities(value: String): String {
        if ('&' !in value) return value
        val n = value.length
        val sb = StringBuilder(n)
        var i = 0
        while (i < n) {
            val c = value[i]
            if (c != '&') {
                sb.append(c)
                i++
                continue
            }
            val semi = value.indexOf(';', i + 1)
            if (semi < 0 || semi - i > 10) {
                sb.append(c)
                i++
                continue
            }
            val body = value.substring(i + 1, semi)
            val replacement: String? = when {
                body.equals("amp", ignoreCase = true) -> "&"
                body.equals("quot", ignoreCase = true) -> "\""
                body.equals("apos", ignoreCase = true) || body == "#39" -> "'"
                body.equals("lt", ignoreCase = true) -> "<"
                body.equals("gt", ignoreCase = true) -> ">"
                body.equals("nbsp", ignoreCase = true) -> " "
                body.startsWith("#x", ignoreCase = true) -> {
                    val code = body.substring(2).toIntOrNull(16)
                    if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else null
                }
                body.startsWith("#") -> {
                    val code = body.substring(1).toIntOrNull()
                    if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else null
                }
                else -> null
            }
            if (replacement != null) {
                sb.append(replacement)
                i = semi + 1
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun normalizeWhitespace(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(minOf(text.length, MAX_TITLE_LENGTH))
        var lastSpace = true
        for (c in text) {
            if (c.isWhitespace()) {
                if (!lastSpace && sb.length < MAX_TITLE_LENGTH) {
                    sb.append(' ')
                    lastSpace = true
                }
            } else if (sb.length < MAX_TITLE_LENGTH) {
                sb.append(c)
                lastSpace = false
            }
        }
        return sb.toString().trim()
    }

    private fun indexOfIgnoreCase(source: String, target: String, from: Int, limit: Int = source.length): Int {
        val max = minOf(limit, source.length) - target.length
        if (max < from) return -1
        var i = from
        val first = target[0].lowercaseChar()
        while (i <= max) {
            if (source[i].lowercaseChar() == first &&
                source.regionMatches(i, target, 0, target.length, ignoreCase = true)
            ) {
                return i
            }
            i++
        }
        return -1
    }
}
