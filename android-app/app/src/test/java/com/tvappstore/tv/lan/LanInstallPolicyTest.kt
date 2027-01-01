package com.tvappstore.tv.lan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanInstallPolicyTest {
    @Test
    fun acceptsApkFileNamesAndSanitizesPathsAndInvalidCharacters() {
        assertTrue(LanInstallPolicy.isApkFileName("app.apk"))
        assertTrue(LanInstallPolicy.isApkFileName("My App V2.APK"))
        assertTrue(LanInstallPolicy.isApkFileName("C:\\fakepath\\app.apk"))
        assertFalse(LanInstallPolicy.isApkFileName(".apk"))
        assertFalse(LanInstallPolicy.isApkFileName("app.apk.txt"))
        assertFalse(LanInstallPolicy.isApkFileName("app"))
        assertFalse(LanInstallPolicy.isApkFileName("app.apk\u0000"))

        assertEquals("app.apk", LanInstallPolicy.sanitizeApkFileName("C:\\temp\\app.apk"))
        assertEquals("a_b_c.apk", LanInstallPolicy.sanitizeApkFileName("a:b*c.apk"))
        assertEquals("a_b_c_.apk", LanInstallPolicy.sanitizeApkFileName("a:b*c?.apk"))
        assertNull(LanInstallPolicy.sanitizeApkFileName("..apk"))
        assertNull(LanInstallPolicy.sanitizeApkFileName("file.txt"))
        val long = "a".repeat(300) + ".apk"
        val sanitized = LanInstallPolicy.sanitizeApkFileName(long)
        assertEquals(120, sanitized!!.length)
        assertTrue(sanitized.endsWith(".apk"))
        assertEquals("电视.apk", LanInstallPolicy.sanitizeApkFileName("电视.apk"))
    }

    @Test
    fun derivesFileNameFromUrlPathAndFallsBack() {
        assertEquals("my app.apk", LanInstallPolicy.fileNameFromUrl("https://example.com/files/my%20app.apk?x=1", "fb.apk"))
        assertEquals("fallback.apk", LanInstallPolicy.fileNameFromUrl("https://example.com/download", "fallback.apk"))
        assertEquals("fallback.apk", LanInstallPolicy.fileNameFromUrl("not a url", "fallback.apk"))
    }

    @Test
    fun acceptsValidHttpApkUrls() {
        val https = LanInstallPolicy.validateApkUrl("https://example.com/path/app.apk?token=1")
        assertTrue(https.isValid)
        assertEquals("https://example.com/path/app.apk?token=1", https.normalizedUrl)

        assertTrue(LanInstallPolicy.validateApkUrl("http://192.168.1.20:8080/app.APK").isValid)
        assertTrue(LanInstallPolicy.validateApkUrl("https://cdn.example.com/app.apk").isValid)
    }

    @Test
    fun rejectsBadSchemesUserInfoAndMalformedUrls() {
        assertEquals(
            LanInstallPolicy.UrlError.UNSUPPORTED_SCHEME,
            LanInstallPolicy.validateApkUrl("ftp://example.com/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.UNSUPPORTED_SCHEME,
            LanInstallPolicy.validateApkUrl("file:///sdcard/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.USER_INFO,
            LanInstallPolicy.validateApkUrl("https://user:pass@example.com/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.USER_INFO,
            LanInstallPolicy.validateApkUrl("https://user@example.com/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.INVALID,
            LanInstallPolicy.validateApkUrl("https://example.com/app\n.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.NOT_APK,
            LanInstallPolicy.validateApkUrl("https://example.com/").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.INVALID,
            LanInstallPolicy.validateApkUrl("https://example.com/" + "a".repeat(4100) + ".apk").error,
        )
    }

    @Test
    fun requiresApkPathExtensionOnlyWhenRequested() {
        assertEquals(
            LanInstallPolicy.UrlError.NOT_APK,
            LanInstallPolicy.validateApkUrl("https://example.com/download?file=app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.NOT_APK,
            LanInstallPolicy.validateApkUrl("https://example.com/download").error,
        )
        assertTrue(LanInstallPolicy.validateApkUrl("https://example.com/app", requireApkExtension = false).isValid)
        assertEquals(
            LanInstallPolicy.UrlError.INVALID,
            LanInstallPolicy.validateApkUrl("https://example.com", requireApkExtension = false).error,
        )
    }

    @Test
    fun rejectsLocalAndRestrictedHostsButAllowsPrivateLan() {
        val forbidden = listOf(
            "http://localhost/app.apk",
            "http://localhost./app.apk",
            "http://foo.localhost/app.apk",
            "http://metadata.google.internal/computeMetadata/v1/app.apk",
            "http://169.254.169.254/latest/app.apk",
            "http://127.0.0.1/app.apk",
            "http://127.1.2.3/app.apk",
            "http://0.0.0.0/app.apk",
            "http://224.0.0.1/app.apk",
            "http://255.255.255.255/app.apk",
        )
        for (url in forbidden) {
            assertEquals(url, LanInstallPolicy.UrlError.FORBIDDEN_HOST, LanInstallPolicy.validateApkUrl(url).error)
        }
        val allowed = listOf(
            "http://192.168.1.5/app.apk",
            "http://10.0.0.2:8080/app.apk",
            "http://172.16.4.2/app.apk",
            "https://example.com/app.apk",
        )
        for (url in allowed) {
            assertTrue(url, LanInstallPolicy.validateApkUrl(url).isValid)
        }
    }

    @Test
    fun rejectsLoopbackLinkLocalMulticastAndMappedIpv6() {
        assertEquals(
            LanInstallPolicy.UrlError.FORBIDDEN_HOST,
            LanInstallPolicy.validateApkUrl("http://[::1]/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.FORBIDDEN_HOST,
            LanInstallPolicy.validateApkUrl("http://[fe80::1]/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.FORBIDDEN_HOST,
            LanInstallPolicy.validateApkUrl("http://[ff02::1]/app.apk").error,
        )
        assertEquals(
            LanInstallPolicy.UrlError.FORBIDDEN_HOST,
            LanInstallPolicy.validateApkUrl("http://[::ffff:127.0.0.1]/app.apk").error,
        )
        assertTrue(LanInstallPolicy.validateApkUrl("http://[fd00::1]/app.apk").isValid)
    }

    @Test
    fun ipv4AndIpv6RuleTables() {
        assertTrue(LanInstallPolicy.isForbiddenIpv4(intArrayOf(0, 0, 0, 0)))
        assertTrue(LanInstallPolicy.isForbiddenIpv4(intArrayOf(127, 0, 0, 1)))
        assertTrue(LanInstallPolicy.isForbiddenIpv4(intArrayOf(169, 254, 1, 1)))
        assertTrue(LanInstallPolicy.isForbiddenIpv4(intArrayOf(224, 0, 0, 1)))
        assertTrue(LanInstallPolicy.isForbiddenIpv4(intArrayOf(256, 1, 1, 1)))
        assertFalse(LanInstallPolicy.isForbiddenIpv4(intArrayOf(192, 168, 0, 10)))
        assertFalse(LanInstallPolicy.isForbiddenIpv4(intArrayOf(8, 8, 8, 8)))

        assertTrue(
            LanInstallPolicy.isForbiddenIpv6(
                intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF, 0xFF, 127, 0, 0, 1),
            ),
        )
        assertTrue(
            LanInstallPolicy.isForbiddenIpv6(
                intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1),
            ),
        )
        assertFalse(
            LanInstallPolicy.isForbiddenIpv6(
                intArrayOf(0xFD, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1),
            ),
        )
    }
}
