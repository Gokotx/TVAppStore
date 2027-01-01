package com.tvappstore.tv.lan

import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.Locale

/** DNS lookup found a forbidden (loopback/link-local/metadata) address for the host. */
internal class LanForbiddenHostException(host: String) : UnknownHostException(host)

/**
 * Pure validation rules for Scan to Install. Kept free of Android dependencies so they can be
 * covered by JVM unit tests. Network-time DNS checks live in LanInstallManager because they
 * need to resolve hostnames and re-check every redirect.
 */
object LanInstallPolicy {
    const val MAX_APK_BYTES: Long = 512L * 1024L * 1024L
    const val MAX_DOWNLOAD_REDIRECTS: Int = 5
    const val MAX_URL_LENGTH: Int = 4096
    const val MAX_RESOLVE_REDIRECTS: Int = 5
    private const val MAX_FILE_NAME_LENGTH: Int = 120

    enum class UrlError {
        INVALID,
        UNSUPPORTED_SCHEME,
        USER_INFO,
        FORBIDDEN_HOST,
        NOT_APK,
    }

    data class UrlCheck(
        val normalizedUrl: String? = null,
        val error: UrlError? = null,
    ) {
        val isValid: Boolean get() = error == null && normalizedUrl != null
    }

    private val forbiddenHosts = setOf(
        "localhost",
        "localhost.localdomain",
        "metadata",
        "metadata.google.internal",
        "instance-data",
        "169.254.169.254",
    )

    fun isApkFileName(raw: String): Boolean {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        return base.length > 4 && base.lowercase(Locale.ROOT).endsWith(".apk")
    }

    /**
     * Returns a safe on-disk display name ending in .apk, or null when [raw] is not an APK file
     * name. Path components, control characters and characters Windows/Android reject are removed.
     */
    fun sanitizeApkFileName(raw: String): String? {
        if (!isApkFileName(raw)) return null
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        val cleaned = buildString {
            for (ch in base) {
                val code = ch.code
                when {
                    code < 0x20 || code == 0x7F -> Unit
                    ch in "\\/:*?\"<>|" -> append('_')
                    else -> append(ch)
                }
            }
        }.trim().trim('.')
        if (!cleaned.lowercase(Locale.ROOT).endsWith(".apk")) return null
        val stem = cleaned.dropLast(4).trim().trim('.')
        if (stem.isEmpty()) return null
        val clippedStem = if (stem.length > MAX_FILE_NAME_LENGTH - 4) {
            stem.take(MAX_FILE_NAME_LENGTH - 4)
        } else {
            stem
        }
        return clippedStem + ".apk"
    }

    fun fileNameFromUrl(rawUrl: String, fallback: String): String {
        val pathName = runCatching {
            val uri = URI(rawUrl)
            uri.path.orEmpty().substringAfterLast('/')
        }.getOrNull().orEmpty()
        val decoded = runCatching { URLDecoder.decode(pathName, "UTF-8") }.getOrDefault(pathName)
        return sanitizeApkFileName(decoded) ?: fallback
    }

    fun validateApkUrl(
        raw: String,
        requireApkExtension: Boolean = true,
        allowEmptyPath: Boolean = false,
    ): UrlCheck {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) {
            return UrlCheck(error = UrlError.INVALID)
        }
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
            return UrlCheck(error = UrlError.INVALID)
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return UrlCheck(error = UrlError.INVALID)
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") {
            return UrlCheck(error = UrlError.UNSUPPORTED_SCHEME)
        }
        val authority = uri.rawAuthority ?: return UrlCheck(error = UrlError.INVALID)
        if (uri.rawUserInfo != null || '@' in authority) {
            return UrlCheck(error = UrlError.USER_INFO)
        }
        val host = uri.host?.lowercase(Locale.ROOT)?.removeSurrounding("[", "]")
            ?: return UrlCheck(error = UrlError.INVALID)
        if (host.isBlank() || '%' in host) return UrlCheck(error = UrlError.INVALID)
        val port = uri.port
        if (port != -1 && (port < 1 || port > 65535)) return UrlCheck(error = UrlError.INVALID)
        if (isForbiddenHostName(host)) return UrlCheck(error = UrlError.FORBIDDEN_HOST)
        if (looksLikeIpv4Literal(host)) {
            val bytes = parseIpv4(host) ?: return UrlCheck(error = UrlError.INVALID)
            if (isForbiddenIpv4(bytes)) return UrlCheck(error = UrlError.FORBIDDEN_HOST)
        } else if (':' in host) {
            val parsed = runCatching { InetAddress.getByName(host) }.getOrNull()
                ?: return UrlCheck(error = UrlError.INVALID)
            if (isForbiddenAddressBytes(parsed.address)) {
                return UrlCheck(error = UrlError.FORBIDDEN_HOST)
            }
        }
        val path = uri.path.orEmpty()
        if (path.isBlank() && !allowEmptyPath) return UrlCheck(error = UrlError.INVALID)
        if (requireApkExtension && !path.lowercase(Locale.ROOT).endsWith(".apk")) {
            return UrlCheck(error = UrlError.NOT_APK)
        }
        return UrlCheck(normalizedUrl = trimmed)
    }

    fun isForbiddenHostName(host: String): Boolean {
        val lower = host.lowercase(Locale.ROOT).trimEnd('.')
        return lower in forbiddenHosts || lower.endsWith(".localhost")
    }

    fun isForbiddenAddress(address: InetAddress): Boolean {
        if (address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isAnyLocalAddress || address.isMulticastAddress
        ) {
            return true
        }
        if (address is Inet6Address) {
            // Java may not mark IPv4-compatible/mapped addresses as loopback.
            val bytes = address.address
            if (bytes.size == 16 && bytes.sliceArray(0 until 12).all { it == 0.toByte() }) {
                return isForbiddenIpv4(IntArray(4) { bytes[12 + it].toInt() and 0xFF })
            }
        }
        return isForbiddenAddressBytes(address.address)
    }

    fun isForbiddenAddressBytes(bytes: ByteArray): Boolean = when (bytes.size) {
        4 -> isForbiddenIpv4(IntArray(4) { bytes[it].toInt() and 0xFF })
        16 -> isForbiddenIpv6(IntArray(16) { bytes[it].toInt() and 0xFF })
        else -> true
    }

    fun isForbiddenIpv4(octets: IntArray): Boolean {
        if (octets.size != 4 || octets.any { it !in 0..255 }) return true
        val a = octets[0]
        val b = octets[1]
        return when {
            a == 0 -> true                // "this" network / unspecified 0.0.0.0
            a == 127 -> true              // loopback
            a == 169 && b == 254 -> true  // link-local + cloud metadata 169.254.169.254
            a >= 224 -> true              // multicast + reserved + broadcast
            else -> false
        }
    }

    fun isForbiddenIpv6(groups: IntArray): Boolean {
        if (groups.size != 16 || groups.any { it !in 0..255 }) return true
        val allZeroPrefix10 = groups.sliceArray(0 until 10).all { it == 0 }
        val mapped = allZeroPrefix10 && groups[10] == 0xFF && groups[11] == 0xFF
        if (mapped) return isForbiddenIpv4(groups.sliceArray(12 until 16))
        val compatible = groups.sliceArray(0 until 12).all { it == 0 }
        if (compatible) {
            val tail = groups.sliceArray(12 until 16)
            if (tail.all { it == 0 }) return true // unspecified ::
            return isForbiddenIpv4(tail)
        }
        // Unique local fc00::/7 is allowed (private LAN); block multicast, link-local, site-local.
        if (groups[0] == 0xFF) return true
        if (groups[0] == 0xFE && (groups[1] and 0xC0) == 0x80) return true
        if (groups[0] == 0xFE && (groups[1] and 0xC0) == 0xC0) return true
        return false
    }

    private fun looksLikeIpv4Literal(host: String): Boolean {
        val parts = host.split('.')
        return parts.size == 4 && parts.all { it.isNotEmpty() && it.all(Char::isDigit) }
    }

    private fun parseIpv4(host: String): IntArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val octets = IntArray(4)
        for (i in 0..3) {
            val part = parts[i]
            if (part.isEmpty() || part.length > 3) return null
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..255) return null
            octets[i] = value
        }
        return octets
    }
}
