package com.tvappstore.tv.network

import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class MirrorImageInterceptorTest {
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
    private val html = "<html><body>blocked by mirror</body></html>".toByteArray()
    private val originUrl = "https://raw.githubusercontent.com/o/r/main/a.png"
    private val mirrorUrl = "https://gh-proxy.org/$originUrl"

    @Test
    fun htmlErrorPageWithHttp200FallsBackToNextCandidate() {
        val chain = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { req ->
                if (req.url.toString() == mirrorUrl) {
                    response(req, 200, "text/html", html)
                } else {
                    response(req, 200, "image/png", png)
                }
            },
        )
        var invalidated: String? = null
        val interceptor = MirrorImageInterceptor({ listOf(mirrorUrl, originUrl) }, { invalidated = it })

        val result = interceptor.intercept(chain)

        assertEquals(originUrl, result.request.url.toString())
        assertEquals("image/png", result.header("Content-Type"))
        assertEquals(listOf(mirrorUrl, originUrl), chain.requestedUrls)
        assertEquals(null, invalidated)
    }

    @Test
    fun httpErrorFallsBackToNextCandidate() {
        val chain = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { req ->
                if (req.url.toString() == mirrorUrl) {
                    response(req, 403, "text/plain", "forbidden".toByteArray())
                } else {
                    response(req, 200, "image/png", png)
                }
            },
        )
        val interceptor = MirrorImageInterceptor({ listOf(mirrorUrl, originUrl) })

        val result = interceptor.intercept(chain)

        assertEquals(originUrl, result.request.url.toString())
        assertEquals(2, chain.proceedCount)
    }

    @Test
    fun allHtmlPagesFailsWithoutHandingJunkToCoilOrInvalidatingCache() {
        val chain = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { req -> response(req, 200, "text/html", html) },
        )
        var invalidated = false
        val interceptor = MirrorImageInterceptor({ listOf(mirrorUrl, originUrl) }, { invalidated = true })

        try {
            interceptor.intercept(chain)
            fail("expected IOException")
        } catch (_: IOException) {
            assertEquals(2, chain.proceedCount)
            assertFalse("HTTP responses mean connectivity is fine, cache should not be dropped", invalidated)
        }
    }

    @Test
    fun lastCandidateHttpErrorIsReturnedToCaller() {
        val chain = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { req -> response(req, 404, "text/plain", "missing".toByteArray()) },
        )
        val interceptor = MirrorImageInterceptor({ listOf(mirrorUrl, originUrl) })

        val result = interceptor.intercept(chain)

        assertEquals(404, result.code)
        assertEquals(originUrl, result.request.url.toString())
    }

    @Test
    fun networkErrorFallsBackAndOnlyInvalidatesWhenEveryCandidateFails() {
        val failingMirror = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { req ->
                if (req.url.toString() == mirrorUrl) throw IOException("reset")
                response(req, 200, "image/png", png)
            },
        )
        var invalidated = false
        val interceptor = MirrorImageInterceptor({ listOf(mirrorUrl, originUrl) }, { invalidated = true })
        assertEquals(originUrl, interceptor.intercept(failingMirror).request.url.toString())
        assertFalse(invalidated)

        val allFail = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { throw IOException("unreachable") },
        )
        try {
            interceptor.intercept(allFail)
            fail("expected IOException")
        } catch (_: IOException) {
            assertTrue(invalidated)
            assertEquals(2, allFail.proceedCount)
        }
    }

    @Test
    fun cancelledCallDoesNotTryNextCandidateOrInvalidateCache() {
        val chain = FakeChain(
            original = Request.Builder().url(originUrl).build(),
            handler = { throw IOException("Canceled") },
            canceled = true,
        )
        var invalidated = false
        val interceptor = MirrorImageInterceptor({ listOf(mirrorUrl, originUrl) }, { invalidated = true })

        try {
            interceptor.intercept(chain)
            fail("expected IOException")
        } catch (_: IOException) {
            assertEquals(1, chain.proceedCount)
            assertFalse(invalidated)
        }
    }

    private fun response(request: Request, code: Int, contentType: String?, body: ByteArray): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")
            .apply { if (contentType != null) header("Content-Type", contentType) }
            .body(body.toResponseBody(contentType?.toMediaTypeOrNull()))
            .build()

    private class FakeChain(
        private val original: Request,
        private val handler: (Request) -> Response,
        private val canceled: Boolean = false,
    ) : Interceptor.Chain {
        var proceedCount = 0
        val requestedUrls = mutableListOf<String>()

        override fun request(): Request = original

        override fun proceed(request: Request): Response {
            proceedCount++
            requestedUrls.add(request.url.toString())
            return handler(request)
        }

        override fun connection(): Connection? = null
        override fun call(): Call = FakeCall(original, canceled)
        override fun connectTimeoutMillis(): Int = 10_000
        override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun readTimeoutMillis(): Int = 10_000
        override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
        override fun writeTimeoutMillis(): Int = 10_000
        override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    }

    private class FakeCall(private val original: Request, private val canceled: Boolean) : Call {
        override fun request(): Request = original
        override fun execute(): Response = throw UnsupportedOperationException()
        override fun enqueue(responseCallback: okhttp3.Callback) = throw UnsupportedOperationException()
        override fun cancel() = Unit
        override fun isExecuted(): Boolean = false
        override fun isCanceled(): Boolean = canceled
        override fun timeout(): Timeout = Timeout()
        override fun clone(): Call = FakeCall(original, canceled)
    }
}
