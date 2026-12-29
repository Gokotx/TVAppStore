package com.tvappstore.tv.network

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * OkHttp interceptor for Coil image requests: rewrites GitHub/F-Droid media URLs
 * to the mirror chosen by [MirrorResolver] (in mainland China) and falls back to
 * the next candidate (ultimately the official URL) when a mirror errors out.
 * Coil keys its caches by the original model URL, so caching is unaffected.
 */
class MirrorImageInterceptor(
    private val resolver: MirrorResolver,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val originalUrl = original.url.toString()
        val candidates = resolver.orderCandidates(originalUrl)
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
                if (response.isSuccessful || response.code == 304) return response
                sawHttpResponse = true
                if (index == candidates.lastIndex) return response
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
        if (!sawHttpResponse) resolver.invalidate(originalUrl)
        throw lastError ?: IOException("Image request failed for $originalUrl")
    }
}
