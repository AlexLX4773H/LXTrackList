package com.lx.tracklist.data.remote

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Wikimedia answers 403 to requests that carry OkHttp's default User-Agent, so app icons from
 * Wikimedia Commons fail to load. This gives requests to Wikimedia hosts a descriptive
 * User-Agent unless the request already sets one. Other hosts are left unchanged.
 */
class WikimediaUserAgentInterceptor(
    private val userAgent: String = TmdbDnsHelper.USER_AGENT
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header("User-Agent") != null || !isWikimediaHost(request.url.host)) {
            return chain.proceed(request)
        }
        return chain.proceed(request.newBuilder().header("User-Agent", userAgent).build())
    }

    private fun isWikimediaHost(host: String): Boolean =
        WIKIMEDIA_DOMAINS.any { host == it || host.endsWith(".$it") }

    private companion object {
        val WIKIMEDIA_DOMAINS = listOf("wikimedia.org", "wikipedia.org", "wikidata.org")
    }
}
