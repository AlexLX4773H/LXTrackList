package com.lx.tracklist.data.remote

import android.content.Context
import okhttp3.Cache
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.File
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

object TmdbDnsHelper {

    const val REPO_URL = "https://github.com/AlexLX4773H/LXTrackList"

    fun userAgentForVersion(versionName: String = com.lx.tracklist.BuildConfig.VERSION_NAME): String =
        "LXTrackList/$versionName (Android; $REPO_URL)"

    val USER_AGENT: String = userAgentForVersion()

    internal class FallbackDns(
        private val resolvers: List<Dns>
    ) : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            var lastError: Throwable? = null
            for (resolver in resolvers) {
                try {
                    val result = resolver.lookup(hostname)
                    if (result.isNotEmpty()) {
                        return result
                    }
                } catch (e: Throwable) {
                    lastError = e
                }
            }
            throw when (lastError) {
                is UnknownHostException -> lastError
                else -> UnknownHostException("Unable to resolve host \"$hostname\"").apply {
                    if (lastError != null) initCause(lastError)
                }
            }
        }
    }

    @Volatile
    private var fallbackResolver: Dns? = null

    @Volatile
    private var activeDnsResolver: Dns = Dns.SYSTEM

    /**
     * Delegating [Dns] shared across the base [OkHttpClient] so all derived clients
     * automatically pick up the active DoH chain once initialized.
     */
    val sharedDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> = activeDnsResolver.lookup(hostname)
    }

    /**
     * Shared base [OkHttpClient] carrying the shared connection pool, dispatcher, and [sharedDns].
     * Network clients should call [newClientBuilder] to derive customized timeouts/interceptors.
     */
    val baseOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .dns(sharedDns)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun newClientBuilder(): OkHttpClient.Builder = baseOkHttpClient.newBuilder()

    /**
     * Builds or returns a singleton fallback [Dns] chain:
     * Cloudflare DoH (1.1.1.1) -> Google DoH (8.8.8.8 / dns.google) -> [Dns.SYSTEM].
     */
    fun createDoHResolver(context: Context): Dns {
        return fallbackResolver ?: synchronized(this) {
            fallbackResolver ?: buildResolver(context.applicationContext ?: context).also {
                fallbackResolver = it
                activeDnsResolver = it
            }
        }
    }

    internal fun setResolverForTest(dns: Dns) {
        activeDnsResolver = dns
    }

    internal fun resetForTest() {
        fallbackResolver = null
        activeDnsResolver = Dns.SYSTEM
    }

    private fun buildResolver(context: Context): Dns {
        val cacheDir = File(context.cacheDir, "okhttp-dns-cache")
        val dnsCache = Cache(cacheDir, 5L * 1024 * 1024) // 5 MB

        val bootstrapClient = OkHttpClient.Builder()
            .cache(dnsCache)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()

        val cloudflareDoH = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://1.1.1.1/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1")
            )
            .build()

        val googleDoH = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url("https://dns.google/dns-query".toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("8.8.8.8"),
                InetAddress.getByName("8.8.4.4")
            )
            .build()

        return FallbackDns(listOf(cloudflareDoH, googleDoH, Dns.SYSTEM))
    }
}

