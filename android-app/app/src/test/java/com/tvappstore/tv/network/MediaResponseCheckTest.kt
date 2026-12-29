package com.tvappstore.tv.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaResponseCheckTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val html = "<!DOCTYPE html><html><body>rate limited</body></html>".toByteArray()
    private val svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".toByteArray()

    @Test
    fun acceptsRealImageAndBinaryResponses() {
        assertTrue(MediaResponseCheck.isUsable(200, "image/png", png))
        assertTrue(MediaResponseCheck.isUsable(206, "image/webp", png))
        assertTrue(MediaResponseCheck.isUsable(200, "application/octet-stream", "PK\u0003\u0004".toByteArray()))
        assertTrue(MediaResponseCheck.isUsable(200, "image/svg+xml", svg))
        assertTrue(MediaResponseCheck.isUsable(304, null, ByteArray(0)))
    }

    @Test
    fun rejectsHtmlErrorPagesEvenWithHttp200() {
        assertFalse(MediaResponseCheck.isUsable(200, "text/html; charset=utf-8", html))
        assertFalse(MediaResponseCheck.isUsable(200, "application/octet-stream", html))
        assertFalse(MediaResponseCheck.isUsable(200, null, "\n  <html>error</html>".toByteArray()))
    }

    @Test
    fun rejectsJsonEmptyAndErrorStatuses() {
        assertFalse(MediaResponseCheck.isUsable(200, "application/json", "{\"error\":\"not found\"}".toByteArray()))
        assertFalse(MediaResponseCheck.isUsable(200, "text/plain", "upstream error".toByteArray()))
        assertFalse(MediaResponseCheck.isUsable(200, "image/png", ByteArray(0)))
        assertFalse(MediaResponseCheck.isUsable(404, "image/png", png))
        assertFalse(MediaResponseCheck.isUsable(429, "text/html", html))
        assertFalse(MediaResponseCheck.isUsable(502, "text/html", html))
    }
}
