package com.tvappstore.tv.network

/**
 * Rejects "HTTP 200 but not an image/APK" responses from proxies and mirrors:
 * GitHub proxies, jsDelivr and campus mirrors sometimes answer missing or
 * rate-limited resources with an HTML/JSON/text error page and status 200.
 * Without this check the image loader treats that page as a successful response
 * and Coil fails to decode it, and the downloader saves it as the APK.
 */
object MediaResponseCheck {
    fun isUsable(statusCode: Int, contentType: String?, prefix: ByteArray): Boolean {
        if (statusCode == 304) return true
        if (statusCode !in 200..299) return false
        val ct = contentType.orEmpty().trim().lowercase()
        if (ct.startsWith("text/html") || ct.startsWith("application/json") || ct.startsWith("application/xml")) {
            return false
        }
        if (prefix.isEmpty()) return false
        val text = String(prefix, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (text.startsWith("{") || text.startsWith("[")) return false
        if (text.startsWith("<")) {
            val looksLikeSvg = text.contains("<svg", ignoreCase = true)
            return ct.startsWith("image/") || (ct.isEmpty() && looksLikeSvg)
        }
        if (ct.startsWith("text/")) return false
        return true
    }
}
