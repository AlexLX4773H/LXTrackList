package com.lx.tracklist.data.local

import java.net.URI
import java.util.Locale

/**
 * Stand-in images a source hands out in place of a real poster. MyAnimeList serves one of its
 * site icons as the picture of an 18+ title to visitors who are not logged in: the blue
 * "MyAnimeList" tile (`apple-touch-icon-256.png`) or the wide "MyAnimeList" banner
 * (`twitter-card.png`), so its page and Jikan both return it. Its "no picture" images are
 * question marks. None of these is a poster: sources never store one, and a stored one counts
 * as a broken cover.
 */
object PlaceholderCovers {

    private const val MAL_HOST = "myanimelist.net"

    /**
     * Path fragments of MAL's stand-ins, also matched inside resized `/r/<w>x<h>/...` paths.
     * Everything in `/img/sp/icon/` is a site icon; real posters live under `/images/anime/`
     * and `/images/manga/`.
     */
    private val MAL_PLACEHOLDER_PATHS = listOf(
        "/img/sp/icon/",
        "/images/qm_",
        "/images/questionmark_"
    )

    fun isPlaceholder(url: String?): Boolean {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val uri = try {
            URI(clean)
        } catch (_: Exception) {
            return false
        }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (host != MAL_HOST && !host.endsWith(".$MAL_HOST")) return false
        val path = uri.path?.lowercase(Locale.ROOT) ?: return false
        return MAL_PLACEHOLDER_PATHS.any { path.contains(it) }
    }

    /** [url] trimmed, or null when it is blank or a placeholder. */
    fun realPosterOrNull(url: String?): String? =
        url?.trim()?.takeIf { it.isNotEmpty() && !isPlaceholder(it) }
}
