package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.util.decodeHtmlEntities
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Reads a MyAnimeList anime or manga page, for a MAL id that neither AniList nor Jikan returns
 * (anime 61049 is not on AniList). Only the title, poster, English title and page URL are read.
 */
internal object MalWebPageClient {

    private val TAG_PATTERN = Regex("<[^>]+>")
    private val ENGLISH_TITLE_PATTERN =
        Regex("(?is)<p\\s+[^>]*class\\s*=\\s*[\"'][^\"']*title-english[^\"']*[\"'][^>]*>(.*?)</p>")

    /** A 200 whose final URL left `/anime/<id>` or `/manga/<id>` is rejected. */
    fun fetch(client: OkHttpClient, malId: Long, isManga: Boolean): Result<JikanMediaDetails> {
        val type = typeSegment(isManga)
        val endpoint = "https://myanimelist.net/$type/$malId"
        return runCatching {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", TmdbDnsHelper.USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (response.code != 200) {
                    throw NotFoundException("MAL page HTTP ${response.code} for $type #$malId")
                }
                if (!pointsAtRequestedWork(finalUrl, type, malId)) {
                    throw IllegalStateException("MAL page for $type #$malId resolved to $finalUrl")
                }
                parse(response.body?.string().orEmpty(), malId, isManga, finalUrl)
                    ?: throw NotFoundException("MAL page for $type #$malId had no title")
            }
        }
    }

    internal fun parse(html: String, malId: Long, isManga: Boolean, pageUrl: String): JikanMediaDetails? {
        val title = metaContent(html, "og:title") ?: return null
        return JikanMediaDetails(
            malId = malId,
            title = title,
            posterUrl = metaContent(html, "og:image"),
            alternateTitle = englishTitle(html)?.takeIf { !it.equals(title, ignoreCase = true) },
            type = typeSegment(isManga),
            sourceProvider = ExternalSources.MAL,
            url = metaContent(html, "og:url") ?: pageUrl
        )
    }

    private fun typeSegment(isManga: Boolean) = if (isManga) "manga" else "anime"

    private fun pointsAtRequestedWork(url: String, type: String, malId: Long): Boolean =
        Regex("(?i)/${Regex.escape(type)}/$malId(?:/|\\?|#|$)").containsMatchIn(url)

    /** Accepts `property` before or after `content`; pages emit both orders. */
    private fun metaContent(html: String, property: String): String? {
        val prop = Regex.escape(property)
        val patterns = listOf(
            Regex("(?i)<meta\\s+[^>]*property\\s*=\\s*[\"']$prop[\"'][^>]*content\\s*=\\s*[\"']([^\"']*)[\"']"),
            Regex("(?i)<meta\\s+[^>]*content\\s*=\\s*[\"']([^\"']*)[\"'][^>]*property\\s*=\\s*[\"']$prop[\"']")
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(html)?.groupValues?.get(1)?.let(::decodeHtmlEntities)?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    private fun englishTitle(html: String): String? {
        val inner = ENGLISH_TITLE_PATTERN.find(html)?.groupValues?.get(1) ?: return null
        return decodeHtmlEntities(inner.replace(TAG_PATTERN, "")).trim().takeIf { it.isNotBlank() }
    }
}
