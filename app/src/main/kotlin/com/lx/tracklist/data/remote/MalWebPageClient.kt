package com.lx.tracklist.data.remote

import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.util.decodeHtmlEntities
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Reads a MyAnimeList anime or manga page: for a MAL id that neither AniList nor Jikan returns
 * (anime 61049 is not on AniList), and for MAL's facts when AniList's are stale. Every page gives
 * the title, poster, English title and page URL; an anime page also gives its Information
 * sidebar (type, episodes, status, aired dates, broadcast, duration, rating).
 */
internal object MalWebPageClient {

    private val TAG_PATTERN = Regex("<[^>]+>")
    private val WHITESPACE = Regex("\\s+")
    private val ENGLISH_TITLE_PATTERN =
        Regex("(?is)<p\\s+[^>]*class\\s*=\\s*[\"'][^\"']*title-english[^\"']*[\"'][^>]*>(.*?)</p>")

    /** `<span class="dark_text">Label:</span> value </div>` in the Information sidebar. */
    private val INFO_FIELD_PATTERN =
        Regex("(?is)<span\\s+class\\s*=\\s*[\"']dark_text[\"']\\s*>\\s*([^<:]+):\\s*</span>(.*?)</div>")

    /** Most precise first; each must consume the whole date text. */
    private val AIRED_DATE_PATTERNS = listOf("MMM d yyyy", "MMM yyyy", "yyyy")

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
        val page = JikanMediaDetails(
            malId = malId,
            title = title,
            // A guest sees MAL's site icon as the picture of an 18+ title, not its poster.
            posterUrl = PlaceholderCovers.realPosterOrNull(metaContent(html, "og:image")),
            alternateTitle = englishTitle(html)?.takeIf { !it.equals(title, ignoreCase = true) },
            type = typeSegment(isManga),
            sourceProvider = ExternalSources.MAL,
            url = metaContent(html, "og:url") ?: pageUrl
        )
        return if (isManga) page else withAnimeInfo(page, infoFields(html))
    }

    /** Sidebar values by lower-case label, tags stripped; the first of a repeated label wins. */
    private fun infoFields(html: String): Map<String, String> {
        val fields = linkedMapOf<String, String>()
        for (match in INFO_FIELD_PATTERN.findAll(html)) {
            val label = match.groupValues[1].trim().lowercase(Locale.ROOT)
            val value = decodeHtmlEntities(match.groupValues[2].replace(TAG_PATTERN, " "))
                .replace(WHITESPACE, " ")
                .trim()
            fields.putIfAbsent(label, value)
        }
        return fields
    }

    private fun withAnimeInfo(page: JikanMediaDetails, info: Map<String, String>): JikanMediaDetails {
        if (info.isEmpty()) return page
        val type = info["type"].known()
        val totalEpisodes = info["episodes"]?.toIntOrNull()?.takeIf { it > 0 }
        val status = info["status"].known()
        val isAiring = status?.equals("Currently Airing", ignoreCase = true)
        val (start, end) = parseAiredRange(info["aired"], isFinished = status.equals("Finished Airing", ignoreCase = true))
        val broadcast = info["broadcast"].known()?.takeIf { !it.startsWith("Not scheduled", ignoreCase = true) }
        val duration = info["duration"].known()
        val schedule = JikanApiClient.airingSchedule(
            isAiring = isAiring == true,
            type = type,
            broadcastTime = broadcast,
            airedStartDate = start,
            totalEpisodes = totalEpisodes
        )
        return page.copy(
            type = type ?: page.type,
            totalEpisodes = totalEpisodes,
            isAiring = isAiring,
            airedStartDate = start,
            airedEndDate = end,
            broadcastTime = broadcast,
            nextAiringEpoch = schedule.nextAiringEpoch,
            airedEpisodes = schedule.airedEpisodes,
            durationText = duration,
            durationMinutes = JikanApiClient.parseDurationMinutes(duration),
            isAdult = info["rating"].known()?.contains("Rx", ignoreCase = true)
        )
    }

    private fun String?.known(): String? =
        this?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }

    /**
     * "Sep 25, 2026 to Oct 30, 2026", "Oct 2026 to ?", "2027 to ?" or one date, as UTC midnight.
     * A finished work with one date ended that day.
     */
    private fun parseAiredRange(aired: String?, isFinished: Boolean): Pair<Long?, Long?> {
        val text = aired.known() ?: return null to null
        val parts = text.split(" to ", ignoreCase = true)
        val start = parseAiredDate(parts[0])
        val end = if (parts.size > 1) parseAiredDate(parts[1]) else start?.takeIf { isFinished }
        return start to end
    }

    private fun parseAiredDate(text: String): Long? {
        val cleaned = text.replace(",", " ").replace(WHITESPACE, " ").trim()
        if (cleaned.isEmpty() || cleaned == "?") return null
        for (pattern in AIRED_DATE_PATTERNS) {
            val format = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val position = ParsePosition(0)
            val date = format.parse(cleaned, position)
            if (date != null && position.index == cleaned.length) return date.time
        }
        return null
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
