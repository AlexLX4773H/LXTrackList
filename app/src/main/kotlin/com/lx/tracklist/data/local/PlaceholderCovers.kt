package com.lx.tracklist.data.local

import java.net.URI
import java.util.Locale

/**
 * Stand-in images a source hands out in place of a real poster. None of them is a poster:
 * sources never store one, a stored one counts as a broken cover, and the Library's
 * Placeholder cover filter lists the entries that have one.
 *
 * Known stand-ins, by source:
 * - MyAnimeList (anime, manga, light novels): its site icons (`/img/sp/icon/`, such as the blue
 *   `apple-touch-icon-256.png` tile or the wide `twitter-card.png` banner it shows for 18+ titles
 *   to visitors who are not logged in), its question marks (`qm_50.gif`, `questionmark_23.gif`),
 *   its "N/A" images (`na.gif`, `na_series.gif`) and the company `placeholder.png`. Jikan returns
 *   the same images.
 * - AniList: `default.jpg` in its CDN's media folders.
 * - MangaDex: `/img/cover-placeholder.jpg`.
 * - IGDB: `nocover.png` and `nocover_<hash>.jpg`.
 * - Google Books: `/googlebooks/images/no_cover_thumb.gif`, on any `books.google.*` host.
 * - Open Library: `/images/icons/avatar_book*.png`, and cover ids of 0 or below (`/b/id/-1-L.jpg`).
 * - Goodreads: anything under `/assets/nophoto/`.
 * - Kitsu: `missing.png`, the default image of its attachment storage.
 * - Any host, for Mihon/Tachiyomi and CSV imports: file names such as `no-image.png`,
 *   `nocover.jpg`, `no_photo.gif` or `placeholder.png` ([GENERIC_NAME_PREFIXES], [GENERIC_NAMES]).
 *
 * TMDB, RAWG, the Steam CDN, SteamGridDB, iTunes and the Cover Art Archive have no stand-in image:
 * a missing cover comes back empty (No Cover) or answers 404 (Broken URL).
 */
object PlaceholderCovers {

    private class SourceRule(
        val appliesTo: (host: String) -> Boolean,
        val matches: (path: String, fileName: String) -> Boolean
    )

    /** [host] is one of [domains] or a subdomain of one. */
    private fun onDomains(vararg domains: String): (String) -> Boolean = { host ->
        domains.any { host == it || host.endsWith(".$it") }
    }

    /**
     * Path fragments of MAL's stand-ins, also matched inside resized `/r/<w>x<h>/...` paths.
     * Everything in `/img/sp/icon/` is a site icon; real posters live under `/images/anime/`
     * and `/images/manga/`.
     */
    private val MAL_PLACEHOLDER_PATHS = listOf(
        "/img/sp/icon/",
        "/images/qm_",
        "/images/questionmark_",
        "/images/na.gif",
        "/images/na_series",
        "/images/company/placeholder."
    )

    private val OPEN_LIBRARY_NO_COVER_ID = Regex("/b/id/(-\\d+|0+)-[sml]\\.jpg")

    private val SOURCE_RULES = listOf(
        SourceRule(onDomains("myanimelist.net")) { path, _ ->
            MAL_PLACEHOLDER_PATHS.any { path.contains(it) }
        },
        SourceRule(onDomains("anilist.co")) { path, fileName ->
            path.contains("/media/") && fileName.substringBeforeLast('.') == "default"
        },
        SourceRule(onDomains("mangadex.org")) { path, _ ->
            path.contains("/img/cover-placeholder")
        },
        SourceRule(onDomains("igdb.com")) { _, fileName ->
            fileName.startsWith("nocover")
        },
        SourceRule({ host -> host.startsWith("books.google.") || host == "books.googleusercontent.com" }) { path, _ ->
            path.contains("/googlebooks/images/no_cover")
        },
        SourceRule(onDomains("openlibrary.org")) { path, _ ->
            path.contains("/images/icons/avatar_book") || OPEN_LIBRARY_NO_COVER_ID.containsMatchIn(path)
        },
        SourceRule(onDomains("goodreads.com", "gr-assets.com")) { path, _ ->
            path.contains("/nophoto/")
        },
        SourceRule(onDomains("kitsu.app", "kitsu.io")) { _, fileName ->
            fileName == "missing.png"
        }
    )

    /**
     * Start of a "no picture" file name on any host, compared with `-`, `_`, `.` and spaces
     * removed: `no-image.png`, `noimage_250.jpg`, `no_cover_thumb.gif`, `nophoto.png`.
     */
    private val GENERIC_NAME_PREFIXES = listOf(
        "nocover",
        "noimage",
        "noimg",
        "nophoto",
        "nopicture",
        "noposter",
        "nothumb"
    )

    /** Whole "no picture" file names on any host, compared the same way as [GENERIC_NAME_PREFIXES]. */
    private val GENERIC_NAMES = setOf(
        "placeholder",
        "coverplaceholder",
        "imageplaceholder",
        "posterplaceholder",
        "imagenotfound",
        "imagenotavailable",
        "coverunavailable",
        "defaultcover",
        "defaultposter"
    )

    private val NAME_SEPARATORS = Regex("[-_.\\s]")

    fun isPlaceholder(url: String?): Boolean {
        val clean = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val uri = try {
            URI(clean)
        } catch (_: Exception) {
            return false
        }
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        val path = uri.path?.lowercase(Locale.ROOT) ?: return false
        val fileName = path.substringAfterLast('/')
        return SOURCE_RULES.any { it.appliesTo(host) && it.matches(path, fileName) } ||
            isGenericPlaceholderName(fileName)
    }

    /** [url] trimmed, or null when it is blank or a placeholder. */
    fun realPosterOrNull(url: String?): String? =
        url?.trim()?.takeIf { it.isNotEmpty() && !isPlaceholder(it) }

    private fun isGenericPlaceholderName(fileName: String): Boolean {
        val stem = fileName.substringBeforeLast('.').replace(NAME_SEPARATORS, "")
        if (stem.isEmpty()) return false
        return stem in GENERIC_NAMES || GENERIC_NAME_PREFIXES.any { stem.startsWith(it) }
    }
}
