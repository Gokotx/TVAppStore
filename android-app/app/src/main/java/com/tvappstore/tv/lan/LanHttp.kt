package com.tvappstore.tv.lan

import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** Shared safe-DNS / HTTP client setup for LAN link resolution and background update checks. */
object LanHttp {
    fun safeDns(): Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val addresses = Dns.SYSTEM.lookup(hostname)
            if (addresses.isEmpty() || addresses.any { LanInstallPolicy.isForbiddenAddress(it) }) {
                throw LanForbiddenHostException(hostname)
            }
            return addresses
        }
    }

    fun newClient(): OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(safeDns())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun newResolverClient(base: OkHttpClient): OkHttpClient = base.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    fun isForbiddenFailure(error: Throwable): Boolean =
        generateSequence<Throwable>(error) { it.cause }.any { it is LanForbiddenHostException }
}
