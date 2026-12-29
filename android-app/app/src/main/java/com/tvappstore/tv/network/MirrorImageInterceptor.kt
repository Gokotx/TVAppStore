package com.tvappstore.tv.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * OkHttp interceptor for Coil image requests: rewrites GitHub/F-Droid media URLs
 * to the mirror chosen by [MirrorResolver] (in mainland China) and falls back to
 * the next candidate (ultimately the official URL) when a mirror errors out.
 * Image requests rotate across reachable mirrors to spread concurrent loads.
 * Coil keys its caches by the original model URL, so caching is unaffected.
 */
class MirrorImageInterceptor(
    private val candidateProvider: (String) -> List<String>,
    private val onAllFailed: (String) -> Unit = {},
) : Interceptor {
    constructor(resolver: MirrorResolver) : this(
        candidateProvider = { resolver.orderImageCandidates(it) },
        onAllFailed = { resolver.invalidate(it) },
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val originalUrl = original.url.toString()
        val candidates = candidateProvider(originalUrl)
        if (candidates.size <= 1) return chain.proceed(original)

        var lastError: IOException? = null
        var sawHttpResponse = false
        for ((index, candidateUrl) in candidates.withIndex()) {
            val url = candidateUrl.toHttpUrlOrNull()
            if (url == null) {
                if (index == candidates.lastIndex) break
                continue
            }
            val request = if (url == original.url) {
                original
            } else {
                original.newBuilder().url(url).build()
            }
            try {
                val response = chain.proceed(request)
                if (isUsableImageResponse(response)) return response
                sawHttpResponse = true
                if (index == candidates.lastIndex) {
                    // Never hand a 2xx HTML/JSON error page to Coil: it would fail to
                    // decode and may cache the junk response on disk. Surface it as a
                    // network failure instead so the next load retries.
                    if (response.isSuccessful && response.code != 304) {
                        response.close()
                        throw IOException("Unusable image response for $originalUrl")
                    }
                    return response
                }
                // OkHttp requires the previous response to be closed before the next
                // candidate can be attempted on this chain.
                response.close()
            } catch (e: IOException) {
                // Coil cancels requests for cards that scrolled away; that is not a
                // mirror failure and must not trigger retries or cache invalidation.
                if (chain.call().isCanceled()) throw e
                lastError = e
            }
        }
        // A 404 on every candidate means the image itself is missing; only a total
        // network failure suggests the cached mirror ordering is stale.
        if (!sawHttpResponse) onAllFailed(originalUrl)
        throw lastError ?: IOException("Image request failed for $originalUrl")
    }

    /** A 2xx is only accepted when it actually looks like media, not an HTML/JSON error page. */
    private fun isUsableImageResponse(response: Response): Boolean {
        if (response.code == 304) return true
        if (!response.isSuccessful) return false
        val prefix = runCatching { response.peekBody(64).bytes() }.getOrNull() ?: return false
        return MediaResponseCheck.isUsable(response.code, response.header("Content-Type"), prefix)
    }
}
