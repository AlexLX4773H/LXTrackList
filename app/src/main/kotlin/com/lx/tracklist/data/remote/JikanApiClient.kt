package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.ui.search.AdultMode
import com.lx.tracklist.ui.search.AnimeDiscoveryMode
import com.lx.tracklist.ui.search.AnimeTagCategory
import com.lx.tracklist.ui.search.AnimeTagRegistry
import com.lx.tracklist.ui.search.ContentDiscoveryMode
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

data class JikanAnimeDetails(
    val malId: Long,
    val title: String?,
    val posterUrl: String?,
    val durationText: String?,
    val durationMinutes: Int?
)

data class JikanMediaDetails(
    val malId: Long?,
    val aniListId: Long? = null,
    val title: String?,
    val posterUrl: String? = null,
    val durationText: String? = null,
    val durationMinutes: Int? = null,
    val totalEpisodes: Int? = null,
    val totalChapters: Int? = null,
    val totalVolumes: Int? = null,
    val airedChapters: Int? = null,
    val alternateTitle: String? = null,
    val airedStartDate: Long? = null,
    val airedEndDate: Long? = null,
    val tags: String? = null,
    val synopsis: String? = null,
    val isAiring: Boolean? = null,
    val externalScore: Float? = null,
    val externalScoreSource: String? = null,
    val type: String? = null,
    val sourceProvider: String = ExternalSources.MAL,
    val url: String? = null,
    val totalPages: Int? = null,
    val isbn: String? = null,
    val authors: String? = null,
    val airedEpisodes: Int? = null,
    val broadcastTime: String? = null,
    val nextAiringEpoch: Long? = null,
    val isAdult: Boolean? = null,
    val originalLanguage: String? = null,
    val popularity: Int? = null,
    val relatedMedia: List<RelatedMediaItem>? = null,
    val kitsuId: String? = null
) {
    val webUrl: String?
        get() {
            if (!url.isNullOrBlank()) return url
            val id = malId?.takeIf { it > 0 }
            if (id != null) {
                val typeLower = type?.lowercase(Locale.ROOT) ?: ""
                val isMangaType = typeLower in listOf("manga", "manhwa", "manhua", "light novel", "novel", "one-shot", "doujinshi", "book") ||
                        (totalChapters != null && totalChapters > 0) || (totalPages != null && totalPages > 0)
                return if (isMangaType) "https://myanimelist.net/manga/$id" else "https://myanimelist.net/anime/$id"
            }
            val aniId = aniListId?.takeIf { it > 0 }
            if (aniId != null) {
                val typeLower = type?.lowercase(Locale.ROOT) ?: ""
                val isMangaType = typeLower in listOf("manga", "manhwa", "manhua", "light novel", "novel", "one-shot", "doujinshi", "book") ||
                        (totalChapters != null && totalChapters > 0) || (totalPages != null && totalPages > 0)
                return if (isMangaType) "https://anilist.co/manga/$aniId" else "https://anilist.co/anime/$aniId"
            }
            return null
        }

    /**
     * Resolves the canonical `(externalSource, externalId)` reference for persisting or linking.
     * Prefers [ExternalSources.MAL] whenever a real MAL ID (`idMal > 0`) is available even when
     * metadata came from AniList (e.g. light novels), falling back to [ExternalSources.ANILIST]
     * with the AniList ID only when no MAL ID exists.
     */
    fun preferredExternalRef(): Pair<String, String>? {
        val provider = sourceProvider.trim()
        val canonical = ExternalSources.canonical(provider)
        val cleanUrlId = url?.substringAfterLast('/')?.trim()?.takeIf { it.isNotBlank() }

        if (canonical == ExternalSources.MANGADEX || provider.equals("MangaDex", ignoreCase = true)) {
            val uuid = url?.let { JikanSyncManager.extractMangaDexUuid(it) } ?: cleanUrlId
            return uuid?.let { ExternalSources.MANGADEX to it }
        }

        if (canonical == ExternalSources.KITSU || provider.equals("Kitsu", ignoreCase = true)) {
            val explicitKitsuId = kitsuId?.trim()?.takeIf { it.isNotBlank() && it != "0" }
            val queryKitsuId = url?.let {
                Regex("[?&]kitsuId=([^&]+)").find(it)?.groupValues?.get(1)?.trim()?.takeIf { q -> q.isNotBlank() && q != "0" }
            }
            val resolvedKitsuId = explicitKitsuId
                ?: queryKitsuId
                ?: malId?.takeIf { it > 0 }?.toString()
                ?: cleanUrlId
            return resolvedKitsuId?.let { ExternalSources.KITSU to it }
        }

        if (canonical == ExternalSources.GOOGLE_BOOKS || canonical == ExternalSources.OPEN_LIBRARY) {
            val u = url
            val fromUrl = when {
                u != null && u.contains("id=") -> Regex("[?&]id=([^&]+)").find(u)?.groupValues?.get(1)
                cleanUrlId != null -> cleanUrlId.removePrefix("/works/").removePrefix("/").takeIf { it.isNotBlank() }
                else -> null
            }
            val bookId = fromUrl ?: isbn?.takeIf { it.isNotBlank() }
            return bookId?.let { canonical to it }
        }

        val validMal = malId?.takeIf { it > 0 }
        val validAni = aniListId?.takeIf { it > 0 }
        if (provider.contains("AniList", ignoreCase = true)) {
            if (validMal != null && (validAni != null || !provider.equals("AniList", ignoreCase = true) || cleanUrlId != validMal.toString())) {
                return ExternalSources.MAL to validMal.toString()
            }
            val aniOnlyId = (validAni ?: cleanUrlId?.toLongOrNull()?.takeIf { it > 0 })?.toString()
                ?: validMal?.toString()
                ?: cleanUrlId
            return aniOnlyId?.let { ExternalSources.ANILIST to it }
        }

        if (validMal != null) {
            val src = if (provider.isBlank() || canonical == ExternalSources.MAL) ExternalSources.MAL else (canonical ?: provider)
            return src to validMal.toString()
        }
        if (validAni != null) {
            return ExternalSources.ANILIST to validAni.toString()
        }
        return cleanUrlId?.let {
            val src = canonical ?: provider.takeIf { p -> p.isNotBlank() } ?: ExternalSources.MANGADEX
            src to it
        }
    }
}

object JikanApiClient {

    private const val TAG = "JikanApiClient"
    private val gson = Gson()
    private const val FALLBACK_BASE_URL = "https://api.jikan.moe/v4"
    internal fun resolveBaseUrl(configured: String?): String =
        configured?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: FALLBACK_BASE_URL

    val DEFAULT_BASE_URL: String = resolveBaseUrl(com.lx.tracklist.BuildConfig.JIKAN_BASE_URL)
    private val USER_AGENT: String get() = TmdbDnsHelper.USER_AGENT

    internal var okHttpClient = TmdbDnsHelper.newClientBuilder()
        .addInterceptor(HostRateLimitInterceptor())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    internal var searchOkHttpClient = okHttpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private fun safeLogDebug(message: String) {
        try {
            Log.d(TAG, message)
        } catch (_: RuntimeException) {}
    }

    private fun safeLogError(message: String, tr: Throwable? = null) {
        try {
            Log.e(TAG, message, tr)
        } catch (_: RuntimeException) {}
    }

    fun initWithDoH(context: Context) {
        try {
            val dohResolver = TmdbDnsHelper.createDoHResolver(context)
            okHttpClient = okHttpClient.newBuilder()
                .dns(dohResolver)
                .build()
            searchOkHttpClient = searchOkHttpClient.newBuilder()
                .dns(dohResolver)
                .build()
            Log.i(TAG, "Initialized Jikan OkHttpClient with DNS-over-HTTPS resolver")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize DNS-over-HTTPS resolver for Jikan client", e)
        }
    }

    // Per-host throttling is enforced centrally by HostRateLimitInterceptor on okHttpClient/searchOkHttpClient.
    private fun throttleJikan() {}

    fun JsonObject.getSafeJsonArray(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    fun JsonObject.getSafeJsonObject(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    fun sortMediaList(list: List<JikanMediaDetails>, sort: String): List<JikanMediaDetails> {
        return when (sort) {
            "SCORE_DESC" -> list.sortedWith(
                compareByDescending<JikanMediaDetails> { it.externalScore ?: 0f }
                    .thenByDescending { it.popularity ?: 0 }
            )
            "START_DATE_DESC" -> list.sortedWith(
                compareByDescending<JikanMediaDetails> { it.airedStartDate ?: 0L }
                    .thenByDescending { it.popularity ?: 0 }
            )
            "TITLE_ROMAJI" -> list.sortedWith(
                compareBy<JikanMediaDetails> { it.title?.lowercase(Locale.ROOT) ?: "" }
                    .thenByDescending { it.popularity ?: 0 }
            )
            else -> { // Default POPULARITY_DESC
                list.sortedWith(
                    compareByDescending<JikanMediaDetails> { it.popularity ?: 0 }
                        .thenByDescending { it.externalScore ?: 0f }
                )
            }
        }
    }

    fun fetchAnimeDetails(
        malId: Long,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<JikanAnimeDetails> {
        return fetchMediaDetails(malId, isManga = false, baseUrl = baseUrl).map { media ->
            JikanAnimeDetails(
                malId = media.malId ?: malId,
                title = media.title,
                posterUrl = media.posterUrl,
                durationText = media.durationText,
                durationMinutes = media.durationMinutes
            )
        }
    }

    fun fetchMediaDetails(
        malId: Long,
        isManga: Boolean,
        baseUrl: String = DEFAULT_BASE_URL,
        title: String? = null,
        isManhwa: Boolean = false
    ): Result<JikanMediaDetails> {
        val isMangaOrManhwa = isManga || isManhwa
        val primaryType = if (isMangaOrManhwa) "manga" else "anime"

        if (isManhwa) {
            // JOB-13: Look up by stored MAL ID FIRST (AniList idMal -> Jikan REST), before any title search.
            if (malId > 0) {
                val aniRes = queryAniList(malId, isManga = true)
                if (aniRes.isSuccess && !aniRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                    safeLogDebug("Successfully fetched Manhwa from AniList for MAL ID $malId")
                    return aniRes
                }
                val jikanRes = queryJikan(baseUrl, "manga", malId)
                if (jikanRes.isSuccess && !jikanRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                    safeLogDebug("Successfully fetched Manhwa from Jikan for MAL ID $malId")
                    return jikanRes
                }
            }
            // Title-based fallbacks (only when no MAL ID or both ID lookups failed; each requires confident match).
            if (!title.isNullOrBlank()) {
                val mdRes = MangaDexApiClient.searchMangaDetailsByTitle(title, isManhwa = true)
                if (mdRes.isSuccess && !mdRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                    safeLogDebug("Successfully fetched Manhwa fallback from MangaDex for '$title'")
                    return mdRes
                }
                val aniTitleRes = queryAniListByTitle(title, isManga = true, isManhwa = true)
                if (aniTitleRes.isSuccess && !aniTitleRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                    safeLogDebug("Successfully fetched Manhwa fallback from AniList by title for '$title'")
                    return aniTitleRes
                }
                val kitsuRes = KitsuApiClient.searchMangaDetailsByTitle(title)
                if (kitsuRes.isSuccess && !kitsuRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                    safeLogDebug("Successfully fetched Manhwa fallback from Kitsu for '$title'")
                    return kitsuRes
                }
            }
            return Result.failure(Exception("All Manhwa lookups failed for malId=$malId, title='$title'"))
        }

        // Same-type MAL IDs are not unique across anime and manga. A posterless same-type
        // hit is still that work; it must win over the other type's record for the same number.
        var matchingSameType: Result<JikanMediaDetails>? = null
        var anySameType: Result<JikanMediaDetails>? = null

        fun absorbSameType(result: Result<JikanMediaDetails>, source: String): Result<JikanMediaDetails>? {
            if (!result.isSuccess) return null
            val details = result.getOrNull() ?: return null
            if (anySameType == null) anySameType = result
            val matches = title.isNullOrBlank() || TachiyomiResolverManager.isConfidentExactMatch(title, details)
            if (!matches) return null
            if (!details.posterUrl.isNullOrBlank()) {
                safeLogDebug("Successfully fetched from $source for MAL ID $malId (${details.title})")
                return result
            }
            if (matchingSameType == null) matchingSameType = result
            return null
        }

        // 1. Fast Path for Anime & Japanese Manga: AniList GraphQL (Details + Airing + Relations in ~150ms)
        if (malId > 0) {
            val immediate = absorbSameType(queryAniList(malId, isManga), "AniList GraphQL")
            if (immediate != null) return immediate
        }

        // 2. Secondary Path: Jikan v4 REST Proxy
        val jikanResult = if (malId > 0) queryJikan(baseUrl, primaryType, malId) else Result.failure(Exception("No MAL ID"))
        val immediateJikan = absorbSameType(jikanResult, "Jikan")
        if (immediateJikan != null) return immediateJikan

        val jikanErr = jikanResult.exceptionOrNull()
        if (jikanResult.isFailure) {
            safeLogWarn("Jikan lookup failed for MAL ID $malId: ${jikanErr?.message}. Checking fallback sources...")
        }

        // 3. Fallback: MangaDex by title (for Manga)
        if (isManga && !title.isNullOrBlank()) {
            val mdRes = MangaDexApiClient.searchMangaDetailsByTitle(title, isManhwa = false)
            if (mdRes.isSuccess && !mdRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully fetched Manga fallback from MangaDex for '$title'")
                return mdRes
            }
        }

        // 4. Fallback: AniList by title if available
        if (!title.isNullOrBlank()) {
            val aniTitleRes = queryAniListByTitle(title, isManga = isManga, isManhwa = false)
            if (aniTitleRes.isSuccess && !aniTitleRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully fetched from AniList by title for '$title'")
                return aniTitleRes
            }
        }

        // 5. Fallback: Kitsu by title (for Anime or Manga)
        if (!title.isNullOrBlank()) {
            val kitsuRes = if (isManga) {
                KitsuApiClient.searchMangaDetailsByTitle(title)
            } else {
                KitsuApiClient.searchAnimeDetailsByTitle(title)
            }
            if (kitsuRes.isSuccess && !kitsuRes.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully fetched ${if (isManga) "Manga" else "Anime"} fallback from Kitsu for '$title'")
                return kitsuRes
            }
        }

        // A title-matching same-type record wins even without a poster. Shared MAL numbers
        // (anime 61049 vs manga 61049) must not donate the other work's cover.
        val posterlessMatch = matchingSameType
        if (posterlessMatch != null) {
            val details = posterlessMatch.getOrNull()
            safeLogDebug("Using same-type result without poster for MAL ID $malId (${details?.title})")
            return posterlessMatch
        }

        // AniList and Jikan can both miss a real MAL id (anime 61049 is not on AniList).
        // Only then read the same-type MAL page. A same-type catalog hit, even a posterless
        // one, stays on the path above. The other type is not queried here, so a shared
        // number cannot swap anime 61049 with manga 61049.
        if (malId > 0 && anySameType == null) {
            val malPage = queryMalWebPage(malId, isManga)
            if (malPage.isSuccess && !malPage.getOrNull()?.title.isNullOrBlank()) {
                val details = malPage.getOrNull()
                safeLogDebug("Successfully fetched from MAL page for $primaryType #$malId (${details?.title})")
                return malPage
            }
            safeLogWarn("MAL page lookup failed for $primaryType #$malId: ${malPage.exceptionOrNull()?.message}")
        }

        // 6-7. Cross-type only when this entry was likely filed under the wrong media type,
        // which requires the other record's title to match. A poster alone is not enough.
        if (malId > 0 && !title.isNullOrBlank()) {
            val anilistCrossResult = acceptCrossTypeIdHit(
                queryAniList(malId, !isManga),
                requestedTitle = title,
                source = "AniList"
            )
            if (anilistCrossResult != null) return anilistCrossResult

            val fallbackType = if (isManga) "anime" else "manga"
            val jikanCrossResult = acceptCrossTypeIdHit(
                queryJikan(baseUrl, fallbackType, malId),
                requestedTitle = title,
                source = "Jikan"
            )
            if (jikanCrossResult != null) return jikanCrossResult
        }

        val unmatchedSameType = anySameType
        if (unmatchedSameType != null) {
            val details = unmatchedSameType.getOrNull()
            safeLogDebug("Using same-type MAL ID $malId result (${details?.title}) after cross-type title check failed")
            return unmatchedSameType
        }

        val errorSummary = "Jikan: ${jikanErr?.message ?: "unknown"}"
        Log.e(TAG, "All metadata lookups failed for MAL ID $malId. $errorSummary")
        return Result.failure(Exception(errorSummary))
    }

    /**
     * Other-type MAL ID fallback for a misclassified entry. Rejects the hit unless [requestedTitle]
     * confidently matches, so anime 61049 cannot adopt manga 61049's poster and tags.
     */
    private fun acceptCrossTypeIdHit(
        result: Result<JikanMediaDetails>,
        requestedTitle: String,
        source: String
    ): Result<JikanMediaDetails>? {
        if (!result.isSuccess) return null
        val details = result.getOrNull() ?: return null
        if (details.posterUrl.isNullOrBlank()) return null
        if (!TachiyomiResolverManager.isConfidentExactMatch(requestedTitle, details)) {
            safeLogDebug("Rejected $source cross-type MAL hit '${details.title}' for '$requestedTitle'")
            return null
        }
        safeLogDebug("Successfully fetched from $source cross-type for '$requestedTitle' (${details.title})")
        return result
    }

    /**
     * Same-type MyAnimeList page for an id AniList and Jikan did not return.
     * Uses [okHttpClient] (15s/20s). A 200 whose final URL left `/anime/` or `/manga/` is rejected.
     */
    private fun queryMalWebPage(malId: Long, isManga: Boolean): Result<JikanMediaDetails> {
        val type = if (isManga) "manga" else "anime"
        val endpoint = "https://myanimelist.net/$type/$malId"
        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                val body = response.body?.string().orEmpty()
                if (response.code != 200) {
                    return Result.failure(NotFoundException("MAL page HTTP ${response.code} for $type #$malId"))
                }
                if (!malPageMatchesRequestedType(finalUrl, type, malId)) {
                    return Result.failure(
                        Exception("MAL page for $type #$malId resolved to $finalUrl")
                    )
                }
                val details = parseMalWebPage(body, malId, isManga, finalUrl)
                    ?: return Result.failure(NotFoundException("MAL page for $type #$malId had no title"))
                Result.success(details)
            }
        } catch (e: Exception) {
            safeLogError("Exception querying MAL page $endpoint", e)
            Result.failure(e)
        }
    }

    private fun malPageMatchesRequestedType(url: String, type: String, malId: Long): Boolean {
        return Regex("(?i)/${Regex.escape(type)}/$malId(?:/|\\?|#|$)").containsMatchIn(url)
    }

    private fun parseMalWebPage(
        html: String,
        malId: Long,
        isManga: Boolean,
        pageUrl: String
    ): JikanMediaDetails? {
        val title = htmlMetaContent(html, "og:title") ?: return null
        val posterUrl = htmlMetaContent(html, "og:image")
        val ogUrl = htmlMetaContent(html, "og:url")
        val english = malEnglishSubtitle(html)
        val alternateTitle = english
            ?.takeIf { !it.equals(title, ignoreCase = true) }
        return JikanMediaDetails(
            malId = malId,
            title = title,
            posterUrl = posterUrl,
            alternateTitle = alternateTitle,
            type = if (isManga) "manga" else "anime",
            sourceProvider = ExternalSources.MAL,
            url = ogUrl ?: pageUrl
        )
    }

    private fun htmlMetaContent(html: String, property: String): String? {
        val prop = Regex.escape(property)
        val patterns = listOf(
            Regex("(?i)<meta\\s+[^>]*property\\s*=\\s*[\"']$prop[\"'][^>]*content\\s*=\\s*[\"']([^\"']*)[\"']"),
            Regex("(?i)<meta\\s+[^>]*content\\s*=\\s*[\"']([^\"']*)[\"'][^>]*property\\s*=\\s*[\"']$prop[\"']")
        )
        for (pattern in patterns) {
            val value = pattern.find(html)?.groupValues?.getOrNull(1)?.let(::decodeHtml)?.trim()
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun malEnglishSubtitle(html: String): String? {
        val inner = Regex("(?is)<p\\s+[^>]*class\\s*=\\s*[\"'][^\"']*title-english[^\"']*[\"'][^>]*>(.*?)</p>")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?: return null
        return decodeHtml(inner.replace(Regex("<[^>]+>"), "")).trim().takeIf { it.isNotBlank() }
    }

    private fun decodeHtml(raw: String): String {
        val withNumeric = Regex("&#(x?[0-9A-Fa-f]+);").replace(raw) { match ->
            val token = match.groupValues[1]
            val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                token.substring(1).toIntOrNull(16)
            } else {
                token.toIntOrNull()
            }
            if (codePoint == null || codePoint !in 0..0x10FFFF) match.value
            else String(Character.toChars(codePoint))
        }
        return withNumeric
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
    }

    private fun queryJikan(
        baseUrl: String,
        type: String, // "anime" or "manga"
        malId: Long
    ): Result<JikanMediaDetails> {
        val endpoint = "${baseUrl.trimEnd('/')}/$type/$malId"
        return try {
            throttleJikan()
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            var response = try {
                searchOkHttpClient.newCall(request).execute()
            } catch (e: java.io.IOException) {
                Log.w(TAG, "Connection failed to Jikan ($endpoint): ${e.message}. Retrying in 1.2s...")
                try {
                    Thread.sleep(1200)
                } catch (_: InterruptedException) {}
                throttleJikan()
                searchOkHttpClient.newCall(request.newBuilder().build()).execute()
            }
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                throttleJikan()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            safeLogDebug("Jikan HTTP $code for $endpoint")

            if (code == 429) {
                return Result.failure(RateLimitException("Jikan API rate limit (429) for $type #$malId"))
            }
            if (code == 404) {
                return Result.failure(NotFoundException("Jikan entry #$malId not found in /$type/"))
            }
            if (!response.isSuccessful) {
                return Result.failure(Exception("HTTP $code from Jikan: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = jsonObject?.getAsJsonObject("data")
                ?: return Result.failure(Exception("Missing 'data' in Jikan response"))

            Result.success(parseJikanData(dataObj, fallbackMalId = malId))
        } catch (e: Exception) {
            safeLogError("Exception querying Jikan $endpoint", e)
            Result.failure(e)
        }
    }

    fun queryAniList(malId: Long, isManga: Boolean): Result<JikanMediaDetails> {
        val type = if (isManga) "MANGA" else "ANIME"
        return executeAniListMediaQuery(idMal = malId, type = type, label = "MAL ID #$malId")
    }

    fun queryAniListById(aniListId: Long, isManga: Boolean? = null): Result<JikanMediaDetails> {
        val type = when (isManga) {
            true -> "MANGA"
            false -> "ANIME"
            null -> null
        }
        return executeAniListMediaQuery(aniListId = aniListId, type = type, label = "AniList ID #$aniListId")
    }

    private fun executeAniListMediaQuery(
        idMal: Long? = null,
        aniListId: Long? = null,
        type: String? = null,
        label: String
    ): Result<JikanMediaDetails> {
        val varDefs = buildList {
            if (idMal != null) add("${'$'}idMal: Int")
            if (aniListId != null) add("${'$'}id: Int")
            if (type != null) add("${'$'}type: MediaType")
        }.joinToString(", ")

        val mediaArgs = buildList {
            if (idMal != null) add("idMal: ${'$'}idMal")
            if (aniListId != null) add("id: ${'$'}id")
            if (type != null) add("type: ${'$'}type")
        }.joinToString(", ")

        val query = """
            query ($varDefs) {
              Media($mediaArgs) {
                id
                idMal
                siteUrl
                title { romaji english native }
                synonyms
                coverImage { extraLarge large }
                duration
                episodes
                chapters
                volumes
                format
                status
                averageScore
                meanScore
                description(asHtml: false)
                startDate { year month day }
                endDate { year month day }
                isAdult
                genres
                countryOfOrigin
                tags { name }
                studios(isMain: true) { nodes { name } }
                staff(perPage: 6) { edges { role node { name { full } } } }
                nextAiringEpisode { id airingAt timeUntilAiring episode }
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      title { romaji english native userPreferred }
                      format
                      type
                      countryOfOrigin
                      coverImage { medium large }
                      startDate { year }
                      averageScore
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                if (idMal != null) addProperty("idMal", idMal)
                if (aniListId != null) addProperty("id", aniListId)
                if (type != null) addProperty("type", type)
            }
            add("variables", vars)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = jsonBody.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        return try {
            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            safeLogDebug("AniList HTTP $code for $label ($type)")

            if (!response.isSuccessful) {
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = rootObj?.getAsJsonObject("data")
            val mediaObj = dataObj?.getAsJsonObject("Media")
                ?: return Result.failure(NotFoundException("$label not found on AniList"))

            Result.success(parseAniListMedia(mediaObj, fallbackMalId = idMal))
        } catch (e: Exception) {
            safeLogError("Exception querying AniList for $label", e)
            Result.failure(e)
        }
    }

    fun cleanSearchTitle(title: String): String {
        val withoutBrackets = title
            .replace(Regex("[\\[\\(\\{（【［〔〈《].*?[\\]\\)\\}）】］〕〉》]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        val withoutTrailingUncensored = withoutBrackets
            .replace(Regex("(?i)\\s*[-–—:]?\\s*uncensored\\s*$"), "")
            .trim()
        return withoutTrailingUncensored.ifBlank { withoutBrackets.ifBlank { title.trim() } }
    }

    fun searchMediaDetailsByTitle(
        title: String,
        isManga: Boolean,
        baseUrl: String = DEFAULT_BASE_URL,
        isManhwa: Boolean = false
    ): Result<JikanMediaDetails> {
        val rawTitle = title.trim()
        if (rawTitle.isBlank()) return Result.failure(IllegalArgumentException("Title cannot be blank"))

        val cleanedTitle = cleanSearchTitle(rawTitle)
        val isMangaOrManhwa = isManga || isManhwa

        // For Manhwa, MangaDex and AniList have vastly superior coverage and faster responses than Jikan/MAL.
        // MAL has minimal Korean webtoon coverage and searching it first almost always fails and causes 429 rate limit delays.
        if (isManhwa) {
            // 1. MangaDex search
            val mdResult = MangaDexApiClient.searchMangaDetailsByTitle(cleanedTitle, isManhwa = true)
            if (mdResult.isSuccess && !mdResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully found Manhwa on MangaDex for '$cleanedTitle'")
                return mdResult
            }
            if (cleanedTitle != rawTitle) {
                val rawMdResult = MangaDexApiClient.searchMangaDetailsByTitle(rawTitle, isManhwa = true)
                if (rawMdResult.isSuccess && !rawMdResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                    Log.d(TAG, "Successfully found Manhwa on MangaDex for '$rawTitle'")
                    return rawMdResult
                }
            }

            // 2. AniList search
            val anilistResult = queryAniListByTitle(cleanedTitle, isManga = true, isManhwa = true)
            if (anilistResult.isSuccess && !anilistResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully found Manhwa on AniList for '$cleanedTitle' (MAL ID ${anilistResult.getOrNull()?.malId})")
                return anilistResult
            }
            if (cleanedTitle != rawTitle) {
                val rawAnilistResult = queryAniListByTitle(rawTitle, isManga = true, isManhwa = true)
                if (rawAnilistResult.isSuccess && !rawAnilistResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                    Log.d(TAG, "Successfully found Manhwa on AniList for '$rawTitle' (MAL ID ${rawAnilistResult.getOrNull()?.malId})")
                    return rawAnilistResult
                }
            }

            // 3. Kitsu search
            val kitsuResult = KitsuApiClient.searchMangaDetailsByTitle(cleanedTitle)
            if (kitsuResult.isSuccess && !kitsuResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully found Manhwa on Kitsu for '$cleanedTitle'")
                return kitsuResult
            }
            if (cleanedTitle != rawTitle) {
                val rawKitsuResult = KitsuApiClient.searchMangaDetailsByTitle(rawTitle)
                if (rawKitsuResult.isSuccess && !rawKitsuResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                    Log.d(TAG, "Successfully found Manhwa on Kitsu for '$rawTitle'")
                    return rawKitsuResult
                }
            }

            // 4. Fallback to Jikan (MAL) only if previous sources didn't have it
            val jikanResult = queryJikanByTitle(baseUrl, "manga", cleanedTitle)
            if (jikanResult.isSuccess && !jikanResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully found Manhwa fallback on Jikan for '$cleanedTitle'")
                return jikanResult
            }
            if (cleanedTitle != rawTitle) {
                val rawJikanResult = queryJikanByTitle(baseUrl, "manga", rawTitle)
                if (rawJikanResult.isSuccess && !rawJikanResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                    Log.d(TAG, "Successfully found Manhwa fallback on Jikan for '$rawTitle'")
                    return rawJikanResult
                }
            }
            return Result.failure(Exception("Manhwa not found on MangaDex, AniList, Kitsu, or MAL for '$rawTitle'"))
        }

        val primaryType = if (isMangaOrManhwa) "manga" else "anime"

        // 1. Try Jikan search with cleaned title (primary for Anime and Manga)
        var jikanResult = queryJikanByTitle(baseUrl, primaryType, cleanedTitle)
        if (jikanResult.isSuccess && !jikanResult.getOrNull()?.posterUrl.isNullOrBlank()) {
            val details = jikanResult.getOrNull()
            Log.d(TAG, "Successfully found by title on Jikan for '$cleanedTitle' (MAL ID ${details?.malId})")
            return jikanResult
        }

        // 2. If cleanedTitle differs from rawTitle, try raw title on Jikan
        if (cleanedTitle != rawTitle) {
            val rawJikanResult = queryJikanByTitle(baseUrl, primaryType, rawTitle)
            if (rawJikanResult.isSuccess && !rawJikanResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                val details = rawJikanResult.getOrNull()
                Log.d(TAG, "Successfully found by raw title on Jikan for '$rawTitle' (MAL ID ${details?.malId})")
                return rawJikanResult
            }
            if (rawJikanResult.isFailure && rawJikanResult.exceptionOrNull() is RateLimitException) {
                jikanResult = rawJikanResult
            }
        }

        val jikanErr = jikanResult.exceptionOrNull()
        safeLogWarn("Jikan title search failed for '$rawTitle': ${jikanErr?.message}. Falling back to secondary sources...")

        // 3. If Manga or Manhwa, Fallback 1 is MangaDex!
        if (isMangaOrManhwa) {
            val mdResult = MangaDexApiClient.searchMangaDetailsByTitle(cleanedTitle, isManhwa = isManhwa)
            if (mdResult.isSuccess && !mdResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully found ${(if (isManhwa) "Manhwa" else "Manga")} on MangaDex for '$cleanedTitle'")
                return mdResult
            }
            if (cleanedTitle != rawTitle) {
                val rawMdResult = MangaDexApiClient.searchMangaDetailsByTitle(rawTitle, isManhwa = isManhwa)
                if (rawMdResult.isSuccess && !rawMdResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                    Log.d(TAG, "Successfully found ${(if (isManhwa) "Manhwa" else "Manga")} on MangaDex for '$rawTitle'")
                    return rawMdResult
                }
            }
        }

        // 4. Fallback 2: AniList GraphQL search by title
        var anilistResult = queryAniListByTitle(cleanedTitle, isManga = isMangaOrManhwa, isManhwa = isManhwa)
        if (anilistResult.isSuccess && !anilistResult.getOrNull()?.posterUrl.isNullOrBlank()) {
            val details = anilistResult.getOrNull()
            Log.d(TAG, "Successfully found by title on AniList for '$cleanedTitle' (MAL ID ${details?.malId})")
            return anilistResult
        }

        if (cleanedTitle != rawTitle) {
            val rawAnilistResult = queryAniListByTitle(rawTitle, isManga = isMangaOrManhwa, isManhwa = isManhwa)
            if (rawAnilistResult.isSuccess && !rawAnilistResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                val details = rawAnilistResult.getOrNull()
                Log.d(TAG, "Successfully found by raw title on AniList for '$rawTitle' (MAL ID ${details?.malId})")
                return rawAnilistResult
            }
        }

        // 5. Fallback 3 is Kitsu (for Manga or Anime)
        val kitsuResult = if (isMangaOrManhwa) {
            KitsuApiClient.searchMangaDetailsByTitle(cleanedTitle)
        } else {
            KitsuApiClient.searchAnimeDetailsByTitle(cleanedTitle)
        }
        if (kitsuResult.isSuccess && !kitsuResult.getOrNull()?.posterUrl.isNullOrBlank()) {
            Log.d(TAG, "Successfully found ${(if (isMangaOrManhwa) "Manga" else "Anime")} on Kitsu for '$cleanedTitle'")
            return kitsuResult
        }
        if (cleanedTitle != rawTitle) {
            val rawKitsuResult = if (isMangaOrManhwa) {
                KitsuApiClient.searchMangaDetailsByTitle(rawTitle)
            } else {
                KitsuApiClient.searchAnimeDetailsByTitle(rawTitle)
            }
            if (rawKitsuResult.isSuccess && !rawKitsuResult.getOrNull()?.posterUrl.isNullOrBlank()) {
                Log.d(TAG, "Successfully found ${(if (isMangaOrManhwa) "Manga" else "Anime")} on Kitsu for '$rawTitle'")
                return rawKitsuResult
            }
        }

        // 6. Cross-fallback on Jikan (e.g. manga if anime or anime if manga)
        val fallbackType = if (isMangaOrManhwa) "anime" else "manga"
        val jikanCrossResult = queryJikanByTitle(baseUrl, fallbackType, cleanedTitle)
        if (jikanCrossResult.isSuccess && !jikanCrossResult.getOrNull()?.posterUrl.isNullOrBlank()) {
            val details = jikanCrossResult.getOrNull()
            Log.d(TAG, "Successfully found by cross-type title on Jikan for '$cleanedTitle' (MAL ID ${details?.malId})")
            return jikanCrossResult
        }

        // 7. Cross-fallback on AniList
        val anilistCrossResult = queryAniListByTitle(cleanedTitle, !isMangaOrManhwa)
        if (anilistCrossResult.isSuccess && !anilistCrossResult.getOrNull()?.posterUrl.isNullOrBlank()) {
            val details = anilistCrossResult.getOrNull()
            Log.d(TAG, "Successfully found by cross-type title on AniList for '$cleanedTitle' (MAL ID ${details?.malId})")
            return anilistCrossResult
        }

        val errorSummary = "Jikan search: ${jikanErr?.message ?: "not found"}, AniList search: ${anilistResult.exceptionOrNull()?.message ?: "not found"}"
        safeLogError("All title searches failed for '$rawTitle'. $errorSummary")
        return Result.failure(NotFoundException(errorSummary))
    }

    fun searchJikanDirect(
        queryTitle: String,
        isManga: Boolean,
        subType: String? = null,
        limit: Int = 20,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<JikanMediaDetails>> {
        val cleanTitle = queryTitle.trim()
        if (cleanTitle.isBlank()) return Result.success(emptyList())

        val isManhwa = subType?.equals("manhwa", ignoreCase = true) == true
        val type = if (isManga || isManhwa) "manga" else "anime"
        val encodedQuery = URLEncoder.encode(cleanTitle, "UTF-8")
        val subTypeParam = if (!subType.isNullOrBlank()) "&type=$subType" else ""
        val endpoint = "${baseUrl.trimEnd('/')}/$type?q=$encodedQuery&limit=$limit$subTypeParam"

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            val response = searchOkHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
                val dataArray = jsonObject?.getSafeJsonArray("data")
                if (dataArray != null && dataArray.size() > 0) {
                    val list = mutableListOf<JikanMediaDetails>()
                    for (i in 0 until dataArray.size()) {
                        val elem = dataArray.get(i)
                        if (elem.isJsonObject) {
                            val dataObj = elem.asJsonObject
                            val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong
                            if (malId != null) {
                                try {
                                    list.add(parseJikanData(dataObj, fallbackMalId = malId))
                                } catch (e: Exception) {
                                    Log.w(TAG, "Error parsing Jikan item at index $i", e)
                                }
                            }
                        }
                    }
                    if (list.isNotEmpty()) {
                        return Result.success(list)
                    }
                }
                Result.success(emptyList())
            } else {
                Result.failure(Exception("Jikan HTTP $code: ${bodyString.take(100)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun searchJikanMultiple(
        queryTitle: String,
        isManga: Boolean,
        subType: String? = null,
        limit: Int = 20,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<JikanMediaDetails>> {
        val cleanTitle = queryTitle.trim()
        if (cleanTitle.isBlank()) return Result.success(emptyList())

        val isManhwa = subType?.equals("manhwa", ignoreCase = true) == true
        val type = if (isManga || isManhwa) "manga" else "anime"
        val encodedQuery = URLEncoder.encode(cleanTitle, "UTF-8")
        val subTypeParam = if (!subType.isNullOrBlank()) "&type=$subType" else ""
        val pageParam = if (page > 1) "&page=$page" else ""
        val endpoint = "${baseUrl.trimEnd('/')}/$type?q=$encodedQuery&limit=$limit$subTypeParam$pageParam"

        try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan search rate limited (429) for '$cleanTitle', waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }

            val bodyString = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
                val dataArray = jsonObject?.getSafeJsonArray("data")
                if (dataArray != null && dataArray.size() > 0) {
                    val list = mutableListOf<JikanMediaDetails>()
                    for (i in 0 until dataArray.size()) {
                        val elem = dataArray.get(i)
                        if (elem.isJsonObject) {
                            val dataObj = elem.asJsonObject
                            val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong
                            if (malId != null) {
                                try {
                                    list.add(parseJikanData(dataObj, fallbackMalId = malId))
                                } catch (e: Exception) {
                                    Log.w(TAG, "Error parsing Jikan item at index $i", e)
                                }
                            }
                        }
                    }
                    if (list.isNotEmpty()) {
                        Log.d(TAG, "Jikan multiple search returned ${list.size} results for '$cleanTitle'")
                        return Result.success(list)
                    }
                }
            } else {
                Log.w(TAG, "Jikan multiple search returned HTTP $code: ${bodyString.take(150)}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Jikan multiple search failed with exception: ${e.message}")
        }

        // If Manga or Manhwa and Jikan returned empty or failed, fallback to MangaDex first!
        if (isManga || isManhwa) {
            Log.i(TAG, "Falling back to MangaDex multiple search for '$cleanTitle'...")
            val mdResult = MangaDexApiClient.searchMangaMultiple(cleanTitle, isManhwa = isManhwa, limit = limit)
            if (mdResult.isSuccess) {
                val list = mdResult.getOrDefault(emptyList())
                if (list.isNotEmpty()) {
                    Log.d(TAG, "MangaDex multiple search fallback returned ${list.size} results for '$cleanTitle'")
                    return Result.success(list)
                }
            }
        }

        // Fallback: Query AniList multiple search
        Log.i(TAG, "Falling back to AniList multiple search for '$cleanTitle' ($type, subType=$subType)")
        val anilistMultiple = queryAniListMultiple(cleanTitle, isManga || isManhwa, subType, limit)
        if (anilistMultiple.isSuccess) {
            val list = anilistMultiple.getOrDefault(emptyList())
            if (list.isNotEmpty()) {
                Log.d(TAG, "AniList multiple search fallback returned ${list.size} results for '$cleanTitle'")
                return Result.success(list)
            }
        }

        // Fallback: Query Kitsu multiple search for manga
        if (isManga || isManhwa) {
            Log.i(TAG, "Falling back to Kitsu multiple search for '$cleanTitle'...")
            val kitsuMultiple = KitsuApiClient.searchMangaMultiple(cleanTitle, limit = limit)
            if (kitsuMultiple.isSuccess) {
                val list = kitsuMultiple.getOrDefault(emptyList())
                if (list.isNotEmpty()) {
                    Log.d(TAG, "Kitsu multiple search fallback returned ${list.size} results for '$cleanTitle'")
                    return Result.success(list)
                }
            }
        }

        return Result.success(emptyList())
    }

    fun queryAniListMultiple(
        searchTitle: String,
        isManga: Boolean,
        subType: String? = null,
        limit: Int = 20,
        page: Int = 1
    ): Result<List<JikanMediaDetails>> {
        val cleanTitle = searchTitle.trim()
        if (cleanTitle.isBlank()) return Result.success(emptyList())

        val type = if (isManga) "MANGA" else "ANIME"
        val isManhwa = subType?.equals("manhwa", ignoreCase = true) == true
        val country = if (isManhwa) "KR" else null

        val query = if (country != null) {
            """
            query (${'$'}search: String, ${'$'}type: MediaType, ${'$'}perPage: Int, ${'$'}country: CountryCode) {
              Page(page: $page, perPage: ${'$'}perPage) {
                media(search: ${'$'}search, type: ${'$'}type, countryOfOrigin: ${'$'}country) {
                  id
                  idMal
                  siteUrl
                  title { romaji english native }
                  synonyms
                  coverImage { extraLarge large }
                  duration
                  episodes
                  chapters
                  volumes
                  format
                  status
                  averageScore
                  meanScore
                  popularity
                  description(asHtml: false)
                  startDate { year month day }
                  endDate { year month day }
                  isAdult
                  genres
                  tags { name }
                  studios(isMain: true) { nodes { name } }
                  staff(perPage: 6) { edges { role node { name { full } } } }
                  nextAiringEpisode { id airingAt timeUntilAiring episode }
                }
              }
            }
            """.trimIndent()
        } else {
            """
            query (${'$'}search: String, ${'$'}type: MediaType, ${'$'}perPage: Int) {
              Page(page: $page, perPage: ${'$'}perPage) {
                media(search: ${'$'}search, type: ${'$'}type) {
                  id
                  idMal
                  siteUrl
                  title { romaji english native }
                  synonyms
                  coverImage { extraLarge large }
                  duration
                  episodes
                  chapters
                  volumes
                  format
                  status
                  averageScore
                  meanScore
                  popularity
                  description(asHtml: false)
                  startDate { year month day }
                  endDate { year month day }
                  isAdult
                  genres
                  tags { name }
                  studios(isMain: true) { nodes { name } }
                  staff(perPage: 6) { edges { role node { name { full } } } }
                  nextAiringEpisode { id airingAt timeUntilAiring episode }
                }
              }
            }
            """.trimIndent()
        }

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                addProperty("search", cleanTitle)
                addProperty("type", type)
                addProperty("perPage", limit.coerceIn(1, 50))
                if (country != null) {
                    addProperty("country", country)
                }
            }
            add("variables", vars)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = jsonBody.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        return try {
            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "AniList multiple search HTTP $code for '$cleanTitle' ($type, country=$country)")

            if (!response.isSuccessful) {
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = rootObj?.getSafeJsonObject("data")
            val pageObj = dataObj?.getSafeJsonObject("Page")
            val mediaArray = pageObj?.getSafeJsonArray("media")
                ?: return Result.failure(NotFoundException("No search results on AniList for '$cleanTitle'"))

            val list = mutableListOf<JikanMediaDetails>()
            for (i in 0 until mediaArray.size()) {
                val elem = mediaArray.get(i)
                if (elem.isJsonObject) {
                    val mediaObj = elem.asJsonObject
                    val idMal = mediaObj.get("idMal")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
                    val aniId = mediaObj.get("id")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
                    val fallbackId = idMal
                    try {
                        list.add(parseAniListMedia(mediaObj, fallbackMalId = fallbackId))
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing AniList item at index $i", e)
                    }
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying AniList multiple search for '$cleanTitle'", e)
            Result.failure(e)
        }
    }

    private fun queryJikanByTitle(
        baseUrl: String,
        type: String, // "anime" or "manga"
        queryTitle: String
    ): Result<JikanMediaDetails> {
        val encodedQuery = URLEncoder.encode(queryTitle, "UTF-8")
        val endpoint = "${baseUrl.trimEnd('/')}/$type?q=$encodedQuery&limit=5"
        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            val response = searchOkHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            safeLogDebug("Jikan title search HTTP $code for $endpoint")

            if (code == 429) {
                return Result.failure(RateLimitException("Jikan API rate limit (429) for search '$queryTitle'"))
            }
            if (code == 404) {
                return Result.failure(NotFoundException("No Jikan results for '$queryTitle' in /$type/"))
            }
            if (!response.isSuccessful) {
                return Result.failure(Exception("HTTP $code from Jikan: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
            val dataArray = jsonObject?.getAsJsonArray("data")
            if (dataArray == null || dataArray.size() == 0) {
                return Result.failure(NotFoundException("No search results found for '$queryTitle' on Jikan"))
            }

            val candidates = mutableListOf<JikanMediaDetails>()
            for (i in 0 until dataArray.size()) {
                val elem = dataArray.get(i)
                if (elem.isJsonObject) {
                    val dataObj = elem.asJsonObject
                    val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                    try {
                        candidates.add(parseJikanData(dataObj, fallbackMalId = malId))
                    } catch (_: Exception) {}
                }
            }
            val confident = candidates.firstOrNull {
                TachiyomiResolverManager.isConfidentExactMatch(queryTitle, it)
            } ?: return Result.failure(NotFoundException("No confident Jikan match found for '$queryTitle'"))

            Result.success(confident)
        } catch (e: Exception) {
            safeLogError("Exception querying Jikan title search $endpoint", e)
            Result.failure(e)
        }
    }

    fun queryAniListByTitle(
        searchTitle: String,
        isManga: Boolean,
        isManhwa: Boolean = false
    ): Result<JikanMediaDetails> {
        val type = if (isManga) "MANGA" else "ANIME"
        val country = if (isManhwa) "KR" else null

        val query = if (country != null) {
            """
            query (${'$'}search: String, ${'$'}type: MediaType, ${'$'}country: CountryCode) {
              Media(search: ${'$'}search, type: ${'$'}type, countryOfOrigin: ${'$'}country) {
                id
                idMal
                siteUrl
                title { romaji english native }
                synonyms
                coverImage { extraLarge large }
                duration
                episodes
                chapters
                volumes
                format
                status
                averageScore
                meanScore
                description(asHtml: false)
                startDate { year month day }
                endDate { year month day }
                isAdult
                genres
                countryOfOrigin
                tags { name }
                studios(isMain: true) { nodes { name } }
                staff(perPage: 6) { edges { role node { name { full } } } }
                nextAiringEpisode { id airingAt timeUntilAiring episode }
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      title { romaji english native userPreferred }
                      format
                      type
                      countryOfOrigin
                      coverImage { medium large }
                      startDate { year }
                      averageScore
                    }
                  }
                }
              }
            }
            """.trimIndent()
        } else {
            """
            query (${'$'}search: String, ${'$'}type: MediaType) {
              Media(search: ${'$'}search, type: ${'$'}type) {
                id
                idMal
                siteUrl
                title { romaji english native }
                synonyms
                coverImage { extraLarge large }
                duration
                episodes
                chapters
                volumes
                format
                status
                averageScore
                meanScore
                description(asHtml: false)
                startDate { year month day }
                endDate { year month day }
                isAdult
                genres
                countryOfOrigin
                tags { name }
                studios(isMain: true) { nodes { name } }
                staff(perPage: 6) { edges { role node { name { full } } } }
                nextAiringEpisode { id airingAt timeUntilAiring episode }
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      title { romaji english native userPreferred }
                      format
                      type
                      countryOfOrigin
                      coverImage { medium large }
                      startDate { year }
                      averageScore
                    }
                  }
                }
              }
            }
            """.trimIndent()
        }

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                addProperty("search", searchTitle)
                addProperty("type", type)
                if (country != null) {
                    addProperty("country", country)
                }
            }
            add("variables", vars)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = jsonBody.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        return try {
            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            safeLogDebug("AniList title search HTTP $code for '$searchTitle' ($type, isManhwa=$isManhwa)")

            if (!response.isSuccessful) {
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = rootObj?.getAsJsonObject("data")
            val mediaObj = dataObj?.getAsJsonObject("Media")
                ?: return Result.failure(NotFoundException("Title '$searchTitle' not found on AniList"))

            val idMal = mediaObj.get("idMal")?.takeIf { !it.isJsonNull }?.asLong
            val details = parseAniListMedia(mediaObj, fallbackMalId = idMal)
            if (!TachiyomiResolverManager.isConfidentExactMatch(searchTitle, details)) {
                return Result.failure(NotFoundException("AniList result '${details.title}' did not confidently match '$searchTitle'"))
            }

            Result.success(details)
        } catch (e: Exception) {
            safeLogError("Exception querying AniList title search for '$searchTitle'", e)
            Result.failure(e)
        }
    }

    private val NON_WEEKLY_ANIME_FORMATS = setOf("OVA", "MOVIE", "SPECIAL", "MUSIC", "PV", "CM")

    fun calculateNextAiringEpochFromBroadcast(broadcastStr: String?, startDate: Long? = null): Long? {
        if (broadcastStr.isNullOrBlank()) return null
        return MediaEntry.parseBroadcastToNextEpoch(broadcastStr, System.currentTimeMillis())
    }

    fun calculateAiredEpisodes(
        startDate: Long?,
        totalEpisodes: Int?,
        hasSchedule: Boolean = false
    ): Int? = MediaEntry.projectWeeklyAiredEpisodes(
        startDate = startDate,
        totalEpisodes = totalEpisodes,
        hasSchedule = hasSchedule
    )

    fun parseJikanData(dataObj: JsonObject, fallbackMalId: Long?): JikanMediaDetails {
        val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong ?: fallbackMalId
        val title = dataObj.get("title")?.takeIf { !it.isJsonNull }?.asString
        val mediaTypeStr = dataObj.get("type")?.takeIf { !it.isJsonNull }?.asString

        val imagesObj = dataObj.getSafeJsonObject("images")
        val webpObj = imagesObj?.getSafeJsonObject("webp")
        val jpgObj = imagesObj?.getSafeJsonObject("jpg")

        val posterUrl = webpObj?.get("large_image_url")?.takeIf { !it.isJsonNull }?.asString
            ?: jpgObj?.get("large_image_url")?.takeIf { !it.isJsonNull }?.asString
            ?: webpObj?.get("image_url")?.takeIf { !it.isJsonNull }?.asString
            ?: jpgObj?.get("image_url")?.takeIf { !it.isJsonNull }?.asString

        val durationText = dataObj.get("duration")?.takeIf { !it.isJsonNull }?.asString
        val durationMinutes = parseDurationMinutes(durationText)

        val totalEpisodes = dataObj.get("episodes")?.takeIf { !it.isJsonNull }?.asInt
        val totalChapters = dataObj.get("chapters")?.takeIf { !it.isJsonNull }?.asInt
        val totalVolumes = dataObj.get("volumes")?.takeIf { !it.isJsonNull }?.asInt

        // Airing status
        val airing = dataObj.get("airing")?.takeIf { !it.isJsonNull }?.asBoolean
        val publishing = dataObj.get("publishing")?.takeIf { !it.isJsonNull }?.asBoolean
        val statusStr = dataObj.get("status")?.takeIf { !it.isJsonNull }?.asString
        val isAiring = airing ?: publishing ?: (statusStr?.equals("Currently Airing", ignoreCase = true) == true || statusStr?.equals("Publishing", ignoreCase = true) == true)

        // Broadcast / Published dates
        val dateContainer = dataObj.getSafeJsonObject("aired") ?: dataObj.getSafeJsonObject("published")
        val fromStr = dateContainer?.get("from")?.takeIf { !it.isJsonNull }?.asString
        val toStr = dateContainer?.get("to")?.takeIf { !it.isJsonNull }?.asString
        val propObj = dateContainer?.getSafeJsonObject("prop")
        val airedStartDate = parseDateStringOrProp(fromStr, propObj?.getSafeJsonObject("from"))
        val airedEndDate = parseDateStringOrProp(toStr, propObj?.getSafeJsonObject("to"))

        // Alternative titles
        val altList = mutableListOf<String>()
        val engTitle = dataObj.get("title_english")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val japTitle = dataObj.get("title_japanese")?.takeIf { !it.isJsonNull }?.asString?.trim()
        if (!engTitle.isNullOrBlank() && !engTitle.equals(title, ignoreCase = true)) {
            altList.add(engTitle)
        }
        if (!japTitle.isNullOrBlank() && !japTitle.equals(title, ignoreCase = true)) {
            altList.add(japTitle)
        }
        dataObj.getSafeJsonArray("title_synonyms")?.forEach { synElem ->
            val syn = synElem?.takeIf { !it.isJsonNull }?.asString?.trim()
            if (!syn.isNullOrBlank() && !syn.equals(title, ignoreCase = true) && !altList.contains(syn)) {
                altList.add(syn)
            }
        }
        dataObj.getSafeJsonArray("titles")?.forEach { tElem ->
            if (tElem.isJsonObject) {
                val tObj = tElem.asJsonObject
                val tStr = tObj.get("title")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!tStr.isNullOrBlank() && !tStr.equals(title, ignoreCase = true) && !altList.contains(tStr)) {
                    altList.add(tStr)
                }
            }
        }
        val alternateTitle = altList.distinct().joinToString("\n").takeIf { it.isNotBlank() }

        // Tags (genres, themes, demographics, explicit_genres)
        val tagList = mutableListOf<String>()
        listOf("genres", "themes", "demographics", "explicit_genres").forEach { arrayKey ->
            dataObj.getSafeJsonArray(arrayKey)?.forEach { item ->
                if (item.isJsonObject) {
                    val name = item.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                    if (!name.isNullOrBlank() && !tagList.contains(name)) {
                        tagList.add(name)
                    }
                }
            }
        }
        val tags = tagList.joinToString(", ").takeIf { it.isNotBlank() }

        // Synopsis / Description
        val rawSynopsis = dataObj.get("synopsis")?.takeIf { !it.isJsonNull }?.asString
        val synopsis = cleanSynopsis(rawSynopsis)

        // External Score (MAL score e.g. 7.18)
        val rawScore = dataObj.get("score")?.takeIf { !it.isJsonNull }?.asFloat
        val externalScore = rawScore?.takeIf { it > 0f }
        val externalScoreSource = if (externalScore != null) ExternalSources.MAL else null

        // Broadcast schedule
        val broadcastObj = dataObj.getSafeJsonObject("broadcast")
        val broadcastString = broadcastObj?.get("string")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val broadcastDay = broadcastObj?.get("day")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val broadcastTimeVal = broadcastObj?.get("time")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val broadcastTz = broadcastObj?.get("timezone")?.takeIf { !it.isJsonNull }?.asString?.trim() ?: "Asia/Tokyo"

        val broadcastTime = when {
            !broadcastString.isNullOrBlank() && !broadcastString.equals("Unknown", ignoreCase = true) -> broadcastString
            !broadcastDay.isNullOrBlank() && !broadcastTimeVal.isNullOrBlank() -> "$broadcastDay at $broadcastTimeVal ($broadcastTz)"
            else -> null
        }

        val isAnimeMedia = mediaTypeStr?.equals("anime", ignoreCase = true) == true ||
                mediaTypeStr?.equals("tv", ignoreCase = true) == true ||
                mediaTypeStr?.equals("movie", ignoreCase = true) == true ||
                mediaTypeStr?.equals("ova", ignoreCase = true) == true ||
                mediaTypeStr?.equals("ona", ignoreCase = true) == true ||
                mediaTypeStr?.equals("special", ignoreCase = true) == true ||
                (totalEpisodes != null && totalEpisodes > 0)

        val upperType = mediaTypeStr?.trim()?.uppercase(Locale.ROOT)
        val hasBroadcastSchedule = !broadcastTime.isNullOrBlank()
        val isNonWeeklyFormat = upperType in NON_WEEKLY_ANIME_FORMATS ||
            (upperType == "ONA" && !hasBroadcastSchedule)

        val nextAiringEpoch = if (isAiring && isAnimeMedia && hasBroadcastSchedule) {
            calculateNextAiringEpochFromBroadcast(broadcastTime)
        } else null

        val airedEpisodes = if (isAiring && isAnimeMedia && !isNonWeeklyFormat) {
            calculateAiredEpisodes(airedStartDate, totalEpisodes, hasSchedule = hasBroadcastSchedule)
        } else null

        val ratingStr = dataObj.get("rating")?.takeIf { !it.isJsonNull }?.asString
        val isAdult = ratingStr?.contains("Rx", ignoreCase = true) == true || tagList.any { it.equals("Hentai", ignoreCase = true) }

        val creatorList = mutableListOf<String>()
        dataObj.get("studios")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { elem ->
            val name = elem?.takeIf { it.isJsonObject }?.asJsonObject?.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
            if (!name.isNullOrBlank() && !creatorList.contains(name)) creatorList.add(name)
        }
        if (creatorList.isEmpty()) {
            dataObj.get("authors")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { elem ->
                val name = elem?.takeIf { it.isJsonObject }?.asJsonObject?.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!name.isNullOrBlank() && !creatorList.contains(name)) creatorList.add(name)
            }
        }
        val creatorStr = creatorList.joinToString(", ").takeIf { it.isNotBlank() }

        return JikanMediaDetails(
            malId = malId,
            title = title,
            posterUrl = posterUrl,
            durationText = durationText,
            durationMinutes = durationMinutes,
            totalEpisodes = totalEpisodes,
            totalChapters = totalChapters,
            totalVolumes = totalVolumes,
            alternateTitle = alternateTitle,
            airedStartDate = airedStartDate,
            airedEndDate = airedEndDate,
            tags = tags,
            synopsis = synopsis,
            isAiring = isAiring,
            externalScore = externalScore,
            externalScoreSource = externalScoreSource,
            type = mediaTypeStr,
            sourceProvider = ExternalSources.MAL,
            url = dataObj.get("url")?.takeIf { !it.isJsonNull }?.asString,
            airedEpisodes = airedEpisodes,
            broadcastTime = broadcastTime,
            nextAiringEpoch = nextAiringEpoch,
            isAdult = isAdult,
            authors = creatorStr,
            originalLanguage = null,
            popularity = dataObj.get("members")?.takeIf { !it.isJsonNull }?.asInt
        )
    }

    fun parseAniListMedia(mediaObj: JsonObject, fallbackMalId: Long?): JikanMediaDetails {
        val idMal = mediaObj.get("idMal")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
        val aniId = mediaObj.get("id")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
        val resolvedMalId = idMal ?: fallbackMalId?.takeIf { it != aniId && it > 0 }

        val titleObj = mediaObj.getSafeJsonObject("title")
        val engTitle = titleObj?.get("english")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val romajiTitle = titleObj?.get("romaji")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val nativeTitle = titleObj?.get("native")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val title = engTitle ?: romajiTitle ?: nativeTitle

        val coverObj = mediaObj.getSafeJsonObject("coverImage")
        val posterUrl = coverObj?.get("extraLarge")?.takeIf { !it.isJsonNull }?.asString
            ?: coverObj?.get("large")?.takeIf { !it.isJsonNull }?.asString

        val durationMinutes = mediaObj.get("duration")?.takeIf { !it.isJsonNull }?.asInt
        val totalEpisodes = mediaObj.get("episodes")?.takeIf { !it.isJsonNull }?.asInt
        val totalChapters = mediaObj.get("chapters")?.takeIf { !it.isJsonNull }?.asInt
        val totalVolumes = mediaObj.get("volumes")?.takeIf { !it.isJsonNull }?.asInt
        val format = mediaObj.get("format")?.takeIf { !it.isJsonNull }?.asString

        val statusStr = mediaObj.get("status")?.takeIf { !it.isJsonNull }?.asString
        val isAiring = statusStr?.equals("RELEASING", ignoreCase = true)

        val airedStartDate = parseAniListDate(mediaObj.getSafeJsonObject("startDate"))
        val airedEndDate = parseAniListDate(mediaObj.getSafeJsonObject("endDate"))

        // Alternative titles
        val altList = mutableListOf<String>()
        listOfNotNull(engTitle, nativeTitle, romajiTitle).forEach { t ->
            if (t.isNotBlank() && !t.equals(title, ignoreCase = true) && !altList.contains(t)) {
                altList.add(t)
            }
        }
        mediaObj.getSafeJsonArray("synonyms")?.forEach { synElem ->
            val syn = synElem?.takeIf { !it.isJsonNull }?.asString?.trim()
            if (!syn.isNullOrBlank() && !syn.equals(title, ignoreCase = true) && !altList.contains(syn)) {
                altList.add(syn)
            }
        }
        val alternateTitle = altList.distinct().joinToString("\n").takeIf { it.isNotBlank() }

        // Tags (genres + tags)
        val tagList = mutableListOf<String>()
        mediaObj.getSafeJsonArray("genres")?.forEach { g ->
            val name = g?.takeIf { !it.isJsonNull }?.asString?.trim()
            if (!name.isNullOrBlank() && !tagList.contains(name)) tagList.add(name)
        }
        mediaObj.getSafeJsonArray("tags")?.forEach { t ->
            if (t.isJsonObject) {
                val name = t.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!name.isNullOrBlank() && !tagList.contains(name)) tagList.add(name)
            }
        }
        val tags = tagList.take(15).joinToString(", ").takeIf { it.isNotBlank() }

        // Synopsis / Description
        val rawDesc = mediaObj.get("description")?.takeIf { !it.isJsonNull }?.asString
        val synopsis = cleanSynopsis(rawDesc)

        // External Score (AniList averageScore is out of 100, convert to 10-point scale e.g. 84 -> 8.4)
        val aniScoreInt = mediaObj.get("averageScore")?.takeIf { !it.isJsonNull }?.asInt
            ?: mediaObj.get("meanScore")?.takeIf { !it.isJsonNull }?.asInt
        val externalScore = aniScoreInt?.takeIf { it > 0 }?.let { it / 10.0f }
        val externalScoreSource = if (externalScore != null) ExternalSources.ANILIST else null

        val countryOfOrigin = mediaObj.get("countryOfOrigin")?.takeIf { !it.isJsonNull }?.asString
        val resolvedLang = countryOfOrigin?.let {
            OriginalLanguageRegistry.findByCode(it)?.code ?: OriginalLanguageRegistry.normalizeToIso6391(it)
        }
        val resolvedType = when {
            countryOfOrigin == "KR" && (format?.equals("MANGA", ignoreCase = true) == true || format?.equals("ONE_SHOT", ignoreCase = true) == true || format.isNullOrBlank()) -> "Manhwa"
            (countryOfOrigin == "CN" || countryOfOrigin == "HK" || countryOfOrigin == "TW") && format?.equals("MANGA", ignoreCase = true) == true -> "Manhua"
            else -> format
        }

        val nextAiringObj = mediaObj.getSafeJsonObject("nextAiringEpisode")
        val nextAiringAtSec = nextAiringObj?.get("airingAt")?.takeIf { !it.isJsonNull }?.asLong
        val nextAiringEpoch = nextAiringAtSec?.let { it * 1000L }
        val nextEpisode = nextAiringObj?.get("episode")?.takeIf { !it.isJsonNull }?.asInt
        val isAnimeMedia = format?.equals("MANGA", ignoreCase = true) != true &&
                format?.equals("NOVEL", ignoreCase = true) != true &&
                format?.equals("ONE_SHOT", ignoreCase = true) != true
        val isWeeklyBroadcastFormat = format.equals("TV", ignoreCase = true) ||
            format.equals("TV_SHORT", ignoreCase = true)
        val airedEpisodes = nextEpisode?.let { (it - 1).coerceAtLeast(0) }
            ?: if (isAiring == true && isAnimeMedia && isWeeklyBroadcastFormat) {
                calculateAiredEpisodes(airedStartDate, totalEpisodes, hasSchedule = false)
            } else null

        val broadcastTime = nextAiringEpoch?.let { epoch ->
            try {
                val jstSdf = SimpleDateFormat("EEEE's at' HH:mm '(JST)'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Tokyo")
                }
                jstSdf.format(Date(epoch))
            } catch (_: Exception) {
                null
            }
        }

        val isAdult = mediaObj.get("isAdult")?.takeIf { !it.isJsonNull }?.asBoolean
            ?: tagList.any { it.equals("Hentai", ignoreCase = true) }
        val relations = parseAniListRelations(mediaObj)

        val aniCreators = mutableListOf<String>()
        if (isAnimeMedia) {
            mediaObj.getSafeJsonObject("studios")?.get("nodes")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { node ->
                val name = node?.takeIf { it.isJsonObject }?.asJsonObject?.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!name.isNullOrBlank() && !aniCreators.contains(name)) aniCreators.add(name)
            }
        } else {
            val staffEdges = mediaObj.getSafeJsonObject("staff")?.get("edges")?.takeIf { it.isJsonArray }?.asJsonArray
            val fallbackStaff = mutableListOf<String>()
            staffEdges?.forEach { edgeElem ->
                val edge = edgeElem?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                val role = edge.get("role")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val fullName = edge.getAsJsonObject("node")?.getAsJsonObject("name")?.get("full")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!fullName.isNullOrBlank()) {
                    if (role.contains("Story", ignoreCase = true) ||
                        role.contains("Original", ignoreCase = true) ||
                        role.contains("Author", ignoreCase = true) ||
                        role.contains("Art", ignoreCase = true) ||
                        role.contains("Illustration", ignoreCase = true)
                    ) {
                        if (!aniCreators.contains(fullName)) aniCreators.add(fullName)
                    } else if (!fallbackStaff.contains(fullName)) {
                        fallbackStaff.add(fullName)
                    }
                }
            }
            if (aniCreators.isEmpty()) aniCreators.addAll(fallbackStaff.take(2))
        }
        val creatorStr = aniCreators.joinToString(", ").takeIf { it.isNotBlank() }

        return JikanMediaDetails(
            malId = resolvedMalId,
            aniListId = aniId,
            title = title,
            posterUrl = posterUrl,
            durationText = durationMinutes?.let { "$it min" },
            durationMinutes = durationMinutes,
            totalEpisodes = totalEpisodes,
            totalChapters = totalChapters,
            totalVolumes = totalVolumes,
            alternateTitle = alternateTitle,
            airedStartDate = airedStartDate,
            airedEndDate = airedEndDate,
            tags = tags,
            synopsis = synopsis,
            isAiring = isAiring,
            externalScore = externalScore,
            externalScoreSource = externalScoreSource,
            type = resolvedType,
            sourceProvider = ExternalSources.ANILIST,
            url = mediaObj.get("siteUrl")?.takeIf { !it.isJsonNull }?.asString,
            airedEpisodes = airedEpisodes,
            broadcastTime = broadcastTime,
            nextAiringEpoch = nextAiringEpoch,
            isAdult = isAdult,
            authors = creatorStr,
            originalLanguage = resolvedLang,
            popularity = mediaObj.get("popularity")?.takeIf { !it.isJsonNull }?.asInt,
            relatedMedia = relations.takeIf { it.isNotEmpty() }
        )
    }

    fun parseDateStringOrProp(dateStr: String?, propObj: JsonObject?): Long? {
        if (!dateStr.isNullOrBlank() && !dateStr.startsWith("0000")) {
            val parsed = parseIsoOrSimpleDate(dateStr)
            if (parsed != null) return parsed
        }
        if (propObj != null) {
            val year = propObj.get("year")?.takeIf { !it.isJsonNull }?.asInt
            val month = propObj.get("month")?.takeIf { !it.isJsonNull }?.asInt ?: 1
            val day = propObj.get("day")?.takeIf { !it.isJsonNull }?.asInt ?: 1
            if (year != null && year > 0) {
                val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    clear()
                    set(year, (month - 1).coerceIn(0, 11), day.coerceIn(1, 31))
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    fun parseIsoOrSimpleDate(dateStr: String?): Long? {
        if (dateStr.isNullOrBlank() || dateStr.startsWith("0000")) return null
        val clean = dateStr.trim()
        try {
            if (clean.contains("T")) {
                return OffsetDateTime.parse(clean).toInstant().toEpochMilli()
            }
        } catch (_: Exception) {}
        try {
            if (clean.length == 10 && clean.contains("-")) {
                return LocalDate.parse(clean).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
        } catch (_: Exception) {}
        try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val d = sdf.parse(clean)
            if (d != null) return d.time
        } catch (_: Exception) {}
        return null
    }

    fun parseAniListDate(dateObj: JsonObject?): Long? {
        if (dateObj == null) return null
        val year = dateObj.get("year")?.takeIf { !it.isJsonNull }?.asInt ?: return null
        val month = dateObj.get("month")?.takeIf { !it.isJsonNull }?.asInt ?: 1
        val day = dateObj.get("day")?.takeIf { !it.isJsonNull }?.asInt ?: 1
        if (year <= 0) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, (month - 1).coerceIn(0, 11), day.coerceIn(1, 31))
        }
        return cal.timeInMillis
    }

    fun cleanSynopsis(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val noHtml = text
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</?[a-zA-Z0-9]+[^>]*>"), "")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        return noHtml.ifBlank { null }
    }

    fun parseDurationMinutes(durationStr: String?): Int? {
        if (durationStr.isNullOrBlank()) return null
        val hoursMatch = Regex("(\\d+)\\s*(?:hr|hour)", RegexOption.IGNORE_CASE).find(durationStr)
        val minsMatch = Regex("(\\d+)\\s*(?:min|minute)", RegexOption.IGNORE_CASE).find(durationStr)
        val hours = hoursMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = minsMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val total = (hours * 60) + mins
        return if (total > 0) total else null
    }

    fun queryJikanRelations(
        baseUrl: String = DEFAULT_BASE_URL,
        isManga: Boolean,
        malId: Long
    ): Result<List<RelatedMediaItem>> {
        val type = if (isManga) "manga" else "anime"
        val endpoint = "${baseUrl.trimEnd('/')}/$type/$malId/relations"
        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            val response = searchOkHttpClient.newCall(request).execute()
            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("Jikan HTTP ${response.code} for relations"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
            val dataArray = jsonObject?.getSafeJsonArray("data") ?: return Result.success(emptyList())

            val list = mutableListOf<RelatedMediaItem>()
            for (i in 0 until dataArray.size()) {
                val relObj = dataArray.get(i).asJsonObject
                val relationName = relObj.get("relation")?.takeIf { !it.isJsonNull }?.asString ?: "Related"
                val entriesArray = relObj.getSafeJsonArray("entry") ?: continue

                for (j in 0 until entriesArray.size()) {
                    val entryObj = entriesArray.get(j).asJsonObject
                    val id = entryObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                    val name = entryObj.get("name")?.takeIf { !it.isJsonNull }?.asString ?: continue
                    val entryType = entryObj.get("type")?.takeIf { !it.isJsonNull }?.asString ?: type
                    val mType = if (entryType.equals("anime", ignoreCase = true)) MediaType.ANIME else MediaType.MANGA

                    list.add(
                        RelatedMediaItem(
                            title = name,
                            relationship = formatJikanRelationLabel(relationName),
                            externalId = id.toString(),
                            externalSource = ExternalSources.MAL,
                            mediaType = mType
                        )
                    )
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.w(TAG, "Exception fetching Jikan relations for $malId: ${e.message}")
            Result.failure(e)
        }
    }

    internal fun formatJikanRelationLabel(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return when {
            trimmed.isBlank() -> "Related"
            trimmed.equals("Alternative", ignoreCase = true) ||
                trimmed.equals("Alternative version", ignoreCase = true) -> "Alternative Version"
            trimmed.equals("Side story", ignoreCase = true) -> "Side Story"
            trimmed.equals("Spin-off", ignoreCase = true) -> "Spin-off"
            trimmed.equals("Parent story", ignoreCase = true) -> "Parent Story"
            else -> trimmed.replaceFirstChar { it.uppercase() }
        }
    }

    internal fun resolveRelatedMediaType(
        typeStr: String?,
        formatStr: String?,
        countryOfOrigin: String?
    ): Pair<MediaType, String?> {
        if (typeStr.equals("ANIME", ignoreCase = true)) {
            return MediaType.ANIME to null
        }
        val cleanFormat = formatStr?.trim()?.uppercase(Locale.US)
        if (cleanFormat == "NOVEL") {
            return MediaType.BOOK to "Light Novel"
        }
        val cleanCountry = countryOfOrigin?.trim()?.uppercase(Locale.US)
        if (cleanCountry == "KR") {
            return MediaType.MANHWA to null
        }
        return MediaType.MANGA to null
    }

    fun formatAniListRelationType(relType: String?): String {
        return when (relType?.uppercase()) {
            "SEQUEL" -> "Sequel"
            "PREQUEL" -> "Prequel"
            "SIDE_STORY" -> "Side Story"
            "SPIN_OFF" -> "Spin-off"
            "ALTERNATIVE" -> "Alternative Version"
            "PARENT" -> "Parent Story"
            "SUMMARY" -> "Summary"
            "ADAPTATION" -> "Adaptation"
            "CHARACTER" -> "Character"
            "OTHER" -> "Other"
            null -> "Related"
            else -> relType.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
    }

    fun parseAniListRelations(mediaObj: JsonObject?): List<RelatedMediaItem> {
        if (mediaObj == null) return emptyList()
        val relationsObj = mediaObj.getSafeJsonObject("relations") ?: return emptyList()
        val edgesArray = relationsObj.getSafeJsonArray("edges") ?: return emptyList()

        val list = mutableListOf<RelatedMediaItem>()
        for (i in 0 until edgesArray.size()) {
            val edgeElem = edgesArray.get(i)
            if (!edgeElem.isJsonObject) continue
            val edgeObj = edgeElem.asJsonObject
            val relTypeRaw = edgeObj.get("relationType")?.takeIf { !it.isJsonNull }?.asString
            val nodeObj = edgeObj.getAsJsonObject("node") ?: continue

            val id = nodeObj.get("id")?.takeIf { !it.isJsonNull && it.asLong > 0 }?.asLong ?: continue
            val idMal = nodeObj.get("idMal")?.takeIf { !it.isJsonNull && it.asLong > 0 }?.asLong
            val finalExternalId = (idMal ?: id).toString()

            val titleObj = nodeObj.getAsJsonObject("title")
            val english = titleObj?.get("english")?.takeIf { !it.isJsonNull }?.asString?.trim()
            val userPreferred = titleObj?.get("userPreferred")?.takeIf { !it.isJsonNull }?.asString?.trim()
            val romaji = titleObj?.get("romaji")?.takeIf { !it.isJsonNull }?.asString?.trim()
            val title = english?.takeIf { it.isNotBlank() }
                ?: userPreferred?.takeIf { it.isNotBlank() }
                ?: romaji?.takeIf { it.isNotBlank() }
                ?: continue

            val typeStr = nodeObj.get("type")?.takeIf { !it.isJsonNull }?.asString ?: "ANIME"
            val formatStr = nodeObj.get("format")?.takeIf { !it.isJsonNull }?.asString
            val countryStr = nodeObj.get("countryOfOrigin")?.takeIf { !it.isJsonNull }?.asString
            val (mediaType, subCategory) = resolveRelatedMediaType(typeStr, formatStr, countryStr)

            val coverImageObj = nodeObj.getAsJsonObject("coverImage")
            val posterUrl = coverImageObj?.get("large")?.takeIf { !it.isJsonNull }?.asString
                ?: coverImageObj?.get("medium")?.takeIf { !it.isJsonNull }?.asString

            val startDateObj = nodeObj.getAsJsonObject("startDate")
            val year = startDateObj?.get("year")?.takeIf { !it.isJsonNull }?.asInt
            val releaseYear = year?.takeIf { it > 0 }?.toString()

            val avgScore = nodeObj.get("averageScore")?.takeIf { !it.isJsonNull }?.asFloat
            val score = if (avgScore != null && avgScore > 0f) avgScore / 10f else null

            val formattedRel = formatAniListRelationType(relTypeRaw)

            list.add(
                RelatedMediaItem(
                    title = title,
                    relationship = formattedRel,
                    externalId = finalExternalId,
                    externalSource = if (idMal != null) ExternalSources.MAL else ExternalSources.ANILIST,
                    mediaType = mediaType,
                    posterUrl = posterUrl,
                    releaseYear = releaseYear,
                    score = score,
                    subCategory = subCategory
                )
            )
        }
        return list
    }

    fun queryAniListRelations(
        malId: Long? = null,
        aniListId: Long? = null,
        isManga: Boolean
    ): Result<List<RelatedMediaItem>> {
        val type = if (isManga) "MANGA" else "ANIME"
        val query = """
            query (${'$'}idMal: Int, ${'$'}id: Int, ${'$'}type: MediaType) {
              Media(idMal: ${'$'}idMal, id: ${'$'}id, type: ${'$'}type) {
                id
                idMal
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      siteUrl
                      title {
                        english
                        romaji
                        userPreferred
                      }
                      type
                      format
                      countryOfOrigin
                      coverImage {
                        large
                        medium
                      }
                      averageScore
                      startDate {
                        year
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                if (malId != null && malId > 0) addProperty("idMal", malId)
                if (aniListId != null && aniListId > 0) addProperty("id", aniListId)
                addProperty("type", type)
            }
            add("variables", vars)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = jsonBody.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        return try {
            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "AniList relations HTTP $code for MAL ID $malId / AniList ID $aniListId ($type)")

            if (!response.isSuccessful) {
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = rootObj?.getAsJsonObject("data")
            val mediaObj = dataObj?.getAsJsonObject("Media")
                ?: return Result.failure(NotFoundException("Media ID $malId relations not found on AniList"))

            Result.success(parseAniListRelations(mediaObj))
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying AniList relations for MAL ID $malId", e)
            Result.failure(e)
        }
    }

    fun queryAniListRelationsByTitle(searchTitle: String, isManga: Boolean): Result<List<RelatedMediaItem>> {
        val type = if (isManga) "MANGA" else "ANIME"
        val query = """
            query (${'$'}search: String, ${'$'}type: MediaType) {
              Media(search: ${'$'}search, type: ${'$'}type) {
                id
                idMal
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      siteUrl
                      title {
                        english
                        romaji
                        userPreferred
                      }
                      type
                      format
                      countryOfOrigin
                      coverImage {
                        large
                        medium
                      }
                      averageScore
                      startDate {
                        year
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                addProperty("search", searchTitle)
                addProperty("type", type)
            }
            add("variables", vars)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = jsonBody.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        return try {
            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "AniList relations by title HTTP $code for '$searchTitle' ($type)")

            if (!response.isSuccessful) {
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = rootObj?.getAsJsonObject("data")
            val mediaObj = dataObj?.getAsJsonObject("Media")
                ?: return Result.failure(NotFoundException("Title '$searchTitle' relations not found on AniList"))

            Result.success(parseAniListRelations(mediaObj))
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying AniList relations for title '$searchTitle'", e)
            Result.failure(e)
        }
    }

    internal enum class RelatedFetchStrategy {
        MAL_THEN_ANILIST_BY_MAL_ID,
        ANILIST_BY_ID,
        TITLE_ONLY
    }

    internal fun relatedFetchStrategyFor(
        externalSource: String?,
        externalId: String?,
        malId: Long?
    ): RelatedFetchStrategy {
        val canonicalSrc = ExternalSources.canonical(externalSource, externalId)
        val numericId = externalId?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: malId?.takeIf { it > 0 }
        return when (canonicalSrc) {
            ExternalSources.ANILIST -> if (numericId != null) RelatedFetchStrategy.ANILIST_BY_ID else RelatedFetchStrategy.TITLE_ONLY
            ExternalSources.MANGADEX, ExternalSources.KITSU -> RelatedFetchStrategy.TITLE_ONLY
            ExternalSources.MAL, null -> if (numericId != null) RelatedFetchStrategy.MAL_THEN_ANILIST_BY_MAL_ID else RelatedFetchStrategy.TITLE_ONLY
            else -> RelatedFetchStrategy.TITLE_ONLY
        }
    }

    fun fetchRelatedEntries(
        malId: Long? = null,
        isManga: Boolean,
        title: String? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        externalSource: String? = null,
        externalId: String? = null
    ): Result<List<RelatedMediaItem>> = fetchRelatedEntriesInternal(
        malId = malId,
        isManga = isManga,
        title = title,
        externalSource = externalSource,
        externalId = externalId,
        fetchJikanByMalId = { id -> queryJikanRelations(baseUrl, isManga, id) },
        fetchAniListByMalId = { id -> queryAniListRelations(malId = id, isManga = isManga) },
        fetchAniListByAniId = { id -> queryAniListRelations(aniListId = id, isManga = isManga) },
        fetchAniListByTitle = { q -> queryAniListRelationsByTitle(q, isManga) }
    )

    private fun safeLogWarn(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: RuntimeException) {
            // Ignored under unmocked local JVM unit tests.
        }
    }

    internal fun fetchRelatedEntriesInternal(
        malId: Long? = null,
        isManga: Boolean,
        title: String? = null,
        externalSource: String? = null,
        externalId: String? = null,
        fetchJikanByMalId: (Long) -> Result<List<RelatedMediaItem>>,
        fetchAniListByMalId: (Long) -> Result<List<RelatedMediaItem>>,
        fetchAniListByAniId: (Long) -> Result<List<RelatedMediaItem>>,
        fetchAniListByTitle: (String) -> Result<List<RelatedMediaItem>>
    ): Result<List<RelatedMediaItem>> {
        var lastException: Throwable? = null
        var anyProviderSucceeded = false

        val strategy = relatedFetchStrategyFor(externalSource, externalId, malId)
        val numericId = externalId?.trim()?.toLongOrNull()?.takeIf { it > 0 } ?: malId?.takeIf { it > 0 }

        when (strategy) {
            RelatedFetchStrategy.MAL_THEN_ANILIST_BY_MAL_ID -> {
                if (numericId != null) {
                    val jikanRes = fetchJikanByMalId(numericId)
                    if (jikanRes.isSuccess) {
                        anyProviderSucceeded = true
                        val items = jikanRes.getOrDefault(emptyList())
                        if (items.isNotEmpty()) return jikanRes
                    } else {
                        lastException = jikanRes.exceptionOrNull()
                        safeLogWarn("Jikan relations query failed for MAL ID $numericId (${lastException?.message}). Falling back to AniList...")
                    }

                    // Fallback to AniList by MAL ID (idMal) — never reinterpret a MAL ID as an AniList ID.
                    val anilistRes = fetchAniListByMalId(numericId)
                    if (anilistRes.isSuccess) {
                        anyProviderSucceeded = true
                        val items = anilistRes.getOrDefault(emptyList())
                        if (items.isNotEmpty()) return anilistRes
                    } else {
                        lastException = anilistRes.exceptionOrNull()
                        safeLogWarn("AniList relations query failed for MAL ID $numericId (${lastException?.message}).")
                    }
                }
            }
            RelatedFetchStrategy.ANILIST_BY_ID -> {
                if (numericId != null) {
                    val anilistDirectRes = fetchAniListByAniId(numericId)
                    if (anilistDirectRes.isSuccess) {
                        anyProviderSucceeded = true
                        val items = anilistDirectRes.getOrDefault(emptyList())
                        if (items.isNotEmpty()) return anilistDirectRes
                    } else {
                        lastException = anilistDirectRes.exceptionOrNull()
                        safeLogWarn("AniList direct relations query failed for AniList ID $numericId (${lastException?.message}).")
                    }
                }
            }
            RelatedFetchStrategy.TITLE_ONLY -> Unit
        }

        // Fallback to AniList by exact title if provided
        if (!title.isNullOrBlank()) {
            val rawRes = fetchAniListByTitle(title.trim())
            if (rawRes.isSuccess) {
                anyProviderSucceeded = true
                val items = rawRes.getOrDefault(emptyList())
                if (items.isNotEmpty()) {
                    return rawRes
                }
            } else {
                lastException = rawRes.exceptionOrNull()
            }

            val cleaned = cleanSearchTitle(title)
            if (cleaned != title.trim()) {
                val anilistTitleRes = fetchAniListByTitle(cleaned)
                if (anilistTitleRes.isSuccess) {
                    anyProviderSucceeded = true
                    val items = anilistTitleRes.getOrDefault(emptyList())
                    if (items.isNotEmpty()) {
                        return anilistTitleRes
                    }
                } else {
                    lastException = anilistTitleRes.exceptionOrNull()
                }
            }
        }

        // If any provider succeeded (even if zero relations found), return success with empty list
        if (anyProviderSucceeded) {
            return Result.success(emptyList())
        }

        // If we experienced an error during all attempts and id or title was provided:
        if (lastException != null && (numericId != null || !title.isNullOrBlank())) {
            if (lastException is NotFoundException ||
                lastException.message?.contains("404", ignoreCase = true) == true ||
                lastException.message?.contains("not found", ignoreCase = true) == true
            ) {
                return Result.success(emptyList())
            }
            return Result.failure(lastException)
        }

        return Result.success(emptyList())
    }

    fun queryAniListSeasonal(
        year: Int,
        season: String,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        perPage: Int = 25
    ): Result<List<JikanMediaDetails>> = queryAniListDiscovery(
        mode = AnimeDiscoveryMode.SEASONAL,
        year = year,
        season = season,
        sort = sort,
        search = search,
        adultMode = adultMode,
        page = page,
        perPage = perPage
    )

    fun queryAniListDiscovery(
        mode: AnimeDiscoveryMode = AnimeDiscoveryMode.SEASONAL,
        year: Int? = null,
        season: String? = null,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        adultMode: AdultMode = AdultMode.OFF,
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        page: Int = 1,
        perPage: Int = 25
    ): Result<List<JikanMediaDetails>> {
        val effectiveLanguages = if (originalLanguages.isNotEmpty()) originalLanguages else originalLanguage?.let { setOf(it) } ?: emptySet()
        if (effectiveLanguages.size > 1) {
            return try {
                val futures = effectiveLanguages.map { lang ->
                    CompletableFuture.supplyAsync {
                        queryAniListDiscovery(
                            mode = mode,
                            year = year,
                            season = season,
                            sort = sort,
                            search = search,
                            includedTags = includedTags,
                            excludedTags = excludedTags,
                            adultMode = adultMode,
                            originalLanguages = setOf(lang),
                            originalLanguage = lang,
                            page = page,
                            perPage = perPage
                        ).getOrDefault(emptyList()).filter {
                            OriginalLanguageRegistry.matches(lang, it.originalLanguage)
                        }
                    }
                }
                val allResults = futures.flatMap { future ->
                    try {
                        future.join()
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed sub-query for multi-language AniList discovery (lang)", e)
                        emptyList()
                    }
                }
                val distinct = allResults.distinctBy { it.malId ?: it.title ?: "" }
                Result.success(sortMediaList(distinct, sort))
            } catch (e: Exception) {
                Log.e(TAG, "Exception querying multi-language AniList discovery", e)
                Result.failure(e)
            }
        }
        val hasSearch = !search.isNullOrBlank()
        val adultParam = when (adultMode) {
            AdultMode.OFF -> ", isAdult: false"
            AdultMode.ONLY -> ", isAdult: true"
            AdultMode.INCLUDE -> ""
        }

        val genreIn = includedTags.filter { AnimeTagRegistry.getCategory(it) == AnimeTagCategory.GENRE }
        val tagIn = includedTags.filter { AnimeTagRegistry.getCategory(it) != AnimeTagCategory.GENRE }
        val genreNotIn = excludedTags.filter { AnimeTagRegistry.getCategory(it) == AnimeTagCategory.GENRE }
        val tagNotIn = excludedTags.filter { AnimeTagRegistry.getCategory(it) != AnimeTagCategory.GENRE }

        val isSeasonal = mode == AnimeDiscoveryMode.SEASONAL && year != null && !season.isNullOrBlank()

        val aniCountry = if (effectiveLanguages.size == 1) {
            OriginalLanguageRegistry.toAniListCountryCode(effectiveLanguages.first())
        } else null

        val varDefs = mutableListOf<String>()
        varDefs.add("${'$'}page: Int")
        varDefs.add("${'$'}perPage: Int")
        varDefs.add("${'$'}sort: [MediaSort]")
        if (hasSearch) varDefs.add("${'$'}search: String")
        if (isSeasonal) {
            varDefs.add("${'$'}season: MediaSeason")
            varDefs.add("${'$'}seasonYear: Int")
        }
        if (!aniCountry.isNullOrBlank()) varDefs.add("${'$'}country: CountryCode")
        if (genreIn.isNotEmpty()) varDefs.add("${'$'}genreIn: [String]")
        if (genreNotIn.isNotEmpty()) varDefs.add("${'$'}genreNotIn: [String]")
        if (tagIn.isNotEmpty()) varDefs.add("${'$'}tagIn: [String]")
        if (tagNotIn.isNotEmpty()) varDefs.add("${'$'}tagNotIn: [String]")

        val mediaArgs = mutableListOf<String>()
        mediaArgs.add("type: ANIME")
        mediaArgs.add("sort: ${'$'}sort")
        if (hasSearch) mediaArgs.add("search: ${'$'}search")
        if (isSeasonal) {
            mediaArgs.add("season: ${'$'}season")
            mediaArgs.add("seasonYear: ${'$'}seasonYear")
        }
        if (!aniCountry.isNullOrBlank()) mediaArgs.add("countryOfOrigin: ${'$'}country")
        if (genreIn.isNotEmpty()) mediaArgs.add("genre_in: ${'$'}genreIn")
        if (genreNotIn.isNotEmpty()) mediaArgs.add("genre_not_in: ${'$'}genreNotIn")
        if (tagIn.isNotEmpty()) mediaArgs.add("tag_in: ${'$'}tagIn")
        if (tagNotIn.isNotEmpty()) mediaArgs.add("tag_not_in: ${'$'}tagNotIn")

        val query = """
            query (${varDefs.joinToString(", ")}) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo {
                  hasNextPage
                  total
                }
                media(${mediaArgs.joinToString(", ")}$adultParam) {
                  id
                  idMal
                  isAdult
                  siteUrl
                  title { romaji english native }
                  synonyms
                  coverImage { extraLarge large }
                  duration
                  episodes
                  chapters
                  volumes
                  format
                  status
                  averageScore
                  meanScore
                  popularity
                  description(asHtml: false)
                  startDate { year month day }
                  endDate { year month day }
                  isAdult
                  genres
                  tags { name }
                  countryOfOrigin
                  studios(isMain: true) { nodes { name } }
                  staff(perPage: 6) { edges { role node { name { full } } } }
                  nextAiringEpisode { id airingAt timeUntilAiring episode }
                }
              }
            }
        """.trimIndent()

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                addProperty("page", page)
                addProperty("perPage", perPage.coerceIn(1, 50))
                val sortArray = JsonArray().apply { add(sort) }
                add("sort", sortArray)
                if (hasSearch && search != null) addProperty("search", search.trim())
                if (isSeasonal && season != null && year != null) {
                    addProperty("season", season.uppercase(Locale.ROOT))
                    addProperty("seasonYear", year)
                }
                if (!aniCountry.isNullOrBlank()) {
                    addProperty("country", aniCountry)
                }
                if (genreIn.isNotEmpty()) {
                    val arr = JsonArray()
                    genreIn.forEach { arr.add(it) }
                    add("genreIn", arr)
                }
                if (genreNotIn.isNotEmpty()) {
                    val arr = JsonArray()
                    genreNotIn.forEach { arr.add(it) }
                    add("genreNotIn", arr)
                }
                if (tagIn.isNotEmpty()) {
                    val arr = JsonArray()
                    tagIn.forEach { arr.add(it) }
                    add("tagIn", arr)
                }
                if (tagNotIn.isNotEmpty()) {
                    val arr = JsonArray()
                    tagNotIn.forEach { arr.add(it) }
                    add("tagNotIn", arr)
                }
            }
            add("variables", vars)
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = jsonBody.toString().toRequestBody(mediaType)

        val request = Request.Builder()
            .url("https://graphql.anilist.co")
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(requestBody)
            .build()

        return try {
            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "AniList discovery HTTP $code for mode=$mode (sort=$sort, search=$search, adultMode=$adultMode, tags=+${includedTags.size}/-${excludedTags.size})")

            if (!response.isSuccessful) {
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val dataObj = rootObj?.getSafeJsonObject("data")
            val pageObj = dataObj?.getSafeJsonObject("Page")
            val mediaArray = pageObj?.getSafeJsonArray("media")
                ?: return Result.failure(NotFoundException("No anime found on AniList for mode=$mode"))

            val list = mutableListOf<JikanMediaDetails>()
            for (i in 0 until mediaArray.size()) {
                val elem = mediaArray.get(i)
                if (elem.isJsonObject) {
                    val mediaObj = elem.asJsonObject
                    val idMal = mediaObj.get("idMal")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
                    val aniId = mediaObj.get("id")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
                    val fallbackId = idMal
                    try {
                        list.add(parseAniListMedia(mediaObj, fallbackMalId = fallbackId))
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing AniList discovery item at index $i", e)
                    }
                }
            }

            val filteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult == true }
                AdultMode.OFF -> list.filterNot { it.isAdult == true }
                AdultMode.INCLUDE -> list
            }
            Result.success(filteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying AniList discovery for mode=$mode", e)
            Result.failure(e)
        }
    }

    fun queryAniListSeasonal(
        year: Int,
        season: String,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includeAdult: Boolean,
        page: Int = 1,
        perPage: Int = 25
    ): Result<List<JikanMediaDetails>> = queryAniListSeasonal(
        year, season, sort, search, if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF, page, perPage
    )

    fun queryJikanSeasonal(
        year: Int,
        season: String,
        search: String? = null,
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        limit: Int = 25,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<JikanMediaDetails>> {
        val cleanSeason = season.lowercase(Locale.ROOT)
        val adultParam = when (adultMode) {
            AdultMode.OFF -> "&sfw=true"
            AdultMode.ONLY -> "&genres=12&rating=rx"
            AdultMode.INCLUDE -> ""
        }
        val endpoint = "${baseUrl.trimEnd('/')}/seasons/$year/$cleanSeason?page=$page&limit=$limit$adultParam"

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            if (code == 429) {
                Log.w(TAG, "Jikan seasonal rate limited (429) for $cleanSeason $year, waiting 1s...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }

            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("Jikan seasonal HTTP $code: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
            val dataArray = jsonObject?.getSafeJsonArray("data")
                ?: return Result.success(emptyList())

            val list = mutableListOf<JikanMediaDetails>()
            for (i in 0 until dataArray.size()) {
                val elem = dataArray.get(i)
                if (elem.isJsonObject) {
                    val dataObj = elem.asJsonObject
                    val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong
                    if (malId != null) {
                        try {
                            list.add(parseJikanData(dataObj, fallbackMalId = malId))
                        } catch (e: Exception) {
                            Log.w(TAG, "Error parsing Jikan seasonal item at index $i", e)
                        }
                    }
                }
            }

            val modeFilteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult == true }
                AdultMode.OFF -> list.filterNot { it.isAdult == true }
                AdultMode.INCLUDE -> list
            }

            val filteredList = if (!search.isNullOrBlank()) {
                val q = search.trim().lowercase(Locale.ROOT)
                modeFilteredList.filter { item ->
                    item.title?.lowercase(Locale.ROOT)?.contains(q) == true ||
                    item.alternateTitle?.lowercase(Locale.ROOT)?.contains(q) == true
                }
            } else {
                modeFilteredList
            }

            Result.success(filteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying Jikan seasonal for $cleanSeason $year", e)
            Result.failure(e)
        }
    }

    fun queryJikanSeasonal(
        year: Int,
        season: String,
        search: String? = null,
        includeAdult: Boolean,
        page: Int = 1,
        limit: Int = 25,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<JikanMediaDetails>> = queryJikanSeasonal(
        year, season, search, if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF, page, limit, baseUrl
    )

    fun queryJikanDiscovery(
        mode: AnimeDiscoveryMode = AnimeDiscoveryMode.SEASONAL,
        year: Int? = null,
        season: String? = null,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        limit: Int = 25,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<JikanMediaDetails>> {
        val adultParam = when (adultMode) {
            AdultMode.OFF -> "&sfw=true"
            AdultMode.ONLY -> "&genres=12&rating=rx"
            AdultMode.INCLUDE -> ""
        }
        val incIds = includedTags.mapNotNull { AnimeTagRegistry.getMalId(it) }
        val excIds = excludedTags.mapNotNull { AnimeTagRegistry.getMalId(it) }
        val genresParam = if (incIds.isNotEmpty()) "&genres=${incIds.joinToString(",")}" else ""
        val genresExcParam = if (excIds.isNotEmpty()) "&genres_exclude=${excIds.joinToString(",")}" else ""

        val endpoint = if (mode == AnimeDiscoveryMode.SEASONAL && incIds.isEmpty() && excIds.isEmpty() && year != null && !season.isNullOrBlank()) {
            val cleanSeason = season.lowercase(Locale.ROOT)
            "${baseUrl.trimEnd('/')}/seasons/$year/$cleanSeason?page=$page&limit=$limit$adultParam"
        } else {
            val orderParam = when (sort) {
                "SCORE_DESC" -> "&order_by=score&sort=desc"
                "START_DATE_DESC" -> "&order_by=start_date&sort=desc"
                "TITLE_ROMAJI" -> "&order_by=title&sort=asc"
                else -> "&order_by=members&sort=desc"
            }
            val searchParam = if (!search.isNullOrBlank()) "&q=${URLEncoder.encode(search.trim(), "UTF-8")}" else ""
            "${baseUrl.trimEnd('/')}/anime?page=$page&limit=$limit$orderParam$genresParam$genresExcParam$adultParam$searchParam"
        }

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            if (code == 429) {
                Log.w(TAG, "Jikan discovery rate limited (429), waiting 1s...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }

            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("Jikan discovery HTTP $code: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
            val dataArray = jsonObject?.getSafeJsonArray("data")
                ?: return Result.success(emptyList())

            val list = mutableListOf<JikanMediaDetails>()
            for (i in 0 until dataArray.size()) {
                val elem = dataArray.get(i)
                if (elem.isJsonObject) {
                    val dataObj = elem.asJsonObject
                    val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong
                    if (malId != null) {
                        try {
                            list.add(parseJikanData(dataObj, fallbackMalId = malId))
                        } catch (e: Exception) {
                            Log.w(TAG, "Error parsing Jikan discovery item at index $i", e)
                        }
                    }
                }
            }

            val modeFilteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult == true }
                AdultMode.OFF -> list.filterNot { it.isAdult == true }
                AdultMode.INCLUDE -> list
            }

            val filteredList = if (!search.isNullOrBlank()) {
                val q = search.trim().lowercase(Locale.ROOT)
                modeFilteredList.filter { item ->
                    item.title?.lowercase(Locale.ROOT)?.contains(q) == true ||
                    item.alternateTitle?.lowercase(Locale.ROOT)?.contains(q) == true
                }
            } else {
                modeFilteredList
            }

            Result.success(filteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying Jikan discovery for mode=$mode", e)
            Result.failure(e)
        }
    }

    fun fetchAnimeDiscovery(
        mode: AnimeDiscoveryMode = AnimeDiscoveryMode.SEASONAL,
        year: Int? = null,
        season: String? = null,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        adultMode: AdultMode = AdultMode.OFF,
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        page: Int = 1,
        limit: Int = 25
    ): Result<List<JikanMediaDetails>> {
        val effectiveLanguages = if (originalLanguages.isNotEmpty()) originalLanguages else originalLanguage?.let { setOf(it) } ?: emptySet()
        // 1. Try AniList GraphQL first for fast, direct sorted response
        val anilistRes = queryAniListDiscovery(
            mode = mode,
            year = year,
            season = season,
            sort = sort,
            search = search,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = effectiveLanguages,
            page = page,
            perPage = limit
        )
        if (anilistRes.isSuccess) {
            val list = anilistRes.getOrDefault(emptyList()).let { items ->
                if (effectiveLanguages.isNotEmpty()) {
                    items.filter { OriginalLanguageRegistry.matchesAny(effectiveLanguages, it.originalLanguage) }
                } else items
            }
            if (list.isNotEmpty()) {
                Log.d(TAG, "Successfully fetched ${list.size} anime from AniList (mode=$mode, sort=$sort, lang=$effectiveLanguages, tags=+${includedTags.size}/-${excludedTags.size})")
                return Result.success(list)
            }
        }

        // If AniList succeeded but returned no items for non-Japanese filters, don't fall back to Jikan
        // because Jikan (MAL) does not support non-Japanese filtering and will only time out or return empty.
        if (anilistRes.isSuccess && effectiveLanguages.isNotEmpty() && !effectiveLanguages.any { it.equals("ja", ignoreCase = true) }) {
            return Result.success(emptyList())
        }

        // 2. Fall back to Jikan API v4
        Log.w(TAG, "AniList discovery lookup failed or empty. Falling back to Jikan for mode=$mode...")
        val jikanRes = queryJikanDiscovery(
            mode = mode,
            year = year,
            season = season,
            sort = sort,
            search = search,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            page = page,
            limit = limit
        )
        if (jikanRes.isSuccess) {
            val list = jikanRes.getOrDefault(emptyList()).let { items ->
                if (effectiveLanguages.isNotEmpty()) {
                    items.filter { OriginalLanguageRegistry.matchesAny(effectiveLanguages, it.originalLanguage) }
                } else items
            }
            val sortedList = sortMediaList(list, sort)
            return Result.success(sortedList)
        }

        return if (anilistRes.isSuccess) Result.success(emptyList()) else anilistRes
    }

    fun queryAniListMangaDiscovery(
        isManhwa: Boolean = false,
        isLightNovel: Boolean = false,
        mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        startYear: Int? = null,
        endYear: Int? = null,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        adultMode: AdultMode = AdultMode.OFF,
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        page: Int = 1,
        perPage: Int = 25
    ): Result<List<JikanMediaDetails>> {
        val effectiveLanguages = if (originalLanguages.isNotEmpty()) originalLanguages else originalLanguage?.let { setOf(it) } ?: emptySet()
        if (effectiveLanguages.size > 1) {
            return try {
                val futures = effectiveLanguages.map { lang ->
                    CompletableFuture.supplyAsync {
                        queryAniListMangaDiscovery(
                            isManhwa = isManhwa,
                            isLightNovel = isLightNovel,
                            mode = mode,
                            startYear = startYear,
                            endYear = endYear,
                            sort = sort,
                            search = search,
                            includedTags = includedTags,
                            excludedTags = excludedTags,
                            adultMode = adultMode,
                            originalLanguages = setOf(lang),
                            originalLanguage = lang,
                            page = page,
                            perPage = perPage
                        ).getOrDefault(emptyList()).filter {
                            OriginalLanguageRegistry.matches(lang, it.originalLanguage)
                        }
                    }
                }
                val allResults = futures.flatMap { future ->
                    try {
                        future.join()
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed sub-query for multi-language AniList manga discovery", e)
                        emptyList()
                    }
                }
                val distinct = allResults.distinctBy { it.malId ?: it.title ?: "" }
                Result.success(sortMediaList(distinct, sort))
            } catch (e: Exception) {
                Log.e(TAG, "Exception querying multi-language AniList manga discovery", e)
                Result.failure(e)
            }
        }
        val hasSearch = !search.isNullOrBlank()
        val adultParam = when (adultMode) {
            AdultMode.OFF -> ", isAdult: false"
            AdultMode.ONLY -> ", isAdult: true"
            AdultMode.INCLUDE -> ""
        }

        val genreIn = includedTags.filter { AnimeTagRegistry.getCategory(it) == AnimeTagCategory.GENRE }
        val tagIn = includedTags.filter { AnimeTagRegistry.getCategory(it) != AnimeTagCategory.GENRE }
        val genreNotIn = excludedTags.filter { AnimeTagRegistry.getCategory(it) == AnimeTagCategory.GENRE }
        val tagNotIn = excludedTags.filter { AnimeTagRegistry.getCategory(it) != AnimeTagCategory.GENRE }

        val isByYear = mode == ContentDiscoveryMode.BY_YEAR && (startYear != null || endYear != null)

        val aniCountry = if (effectiveLanguages.size == 1) {
            OriginalLanguageRegistry.toAniListCountryCode(effectiveLanguages.first())
        } else null
        val effectiveCountry = aniCountry ?: if (isManhwa) "KR" else null

        val varDefs = mutableListOf<String>()
        varDefs.add("${'$'}page: Int")
        varDefs.add("${'$'}perPage: Int")
        varDefs.add("${'$'}sort: [MediaSort]")
        if (hasSearch) varDefs.add("${'$'}search: String")
        if (isByYear) {
            if (startYear != null) varDefs.add("${'$'}startDate_greater: FuzzyDateInt")
            if (endYear != null) varDefs.add("${'$'}startDate_lesser: FuzzyDateInt")
        }
        if (!effectiveCountry.isNullOrBlank()) varDefs.add("${'$'}country: CountryCode")
        if (genreIn.isNotEmpty()) varDefs.add("${'$'}genreIn: [String]")
        if (genreNotIn.isNotEmpty()) varDefs.add("${'$'}genreNotIn: [String]")
        if (tagIn.isNotEmpty()) varDefs.add("${'$'}tagIn: [String]")
        if (tagNotIn.isNotEmpty()) varDefs.add("${'$'}tagNotIn: [String]")

        val mediaArgs = mutableListOf<String>()
        mediaArgs.add("type: MANGA")
        if (isLightNovel) {
            mediaArgs.add("format: NOVEL")
        }
        if (!effectiveCountry.isNullOrBlank()) {
            mediaArgs.add("countryOfOrigin: ${'$'}country")
        }
        mediaArgs.add("sort: ${'$'}sort")
        if (hasSearch) mediaArgs.add("search: ${'$'}search")
        if (isByYear) {
            if (startYear != null) mediaArgs.add("startDate_greater: ${'$'}startDate_greater")
            if (endYear != null) mediaArgs.add("startDate_lesser: ${'$'}startDate_lesser")
        }
        if (genreIn.isNotEmpty()) mediaArgs.add("genre_in: ${'$'}genreIn")
        if (genreNotIn.isNotEmpty()) mediaArgs.add("genre_not_in: ${'$'}genreNotIn")
        if (tagIn.isNotEmpty()) mediaArgs.add("tag_in: ${'$'}tagIn")
        if (tagNotIn.isNotEmpty()) mediaArgs.add("tag_not_in: ${'$'}tagNotIn")

        val query = """
            query (${varDefs.joinToString(", ")}) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo {
                  hasNextPage
                  total
                }
                media(${mediaArgs.joinToString(", ")}$adultParam) {
                  id
                  idMal
                  isAdult
                  siteUrl
                  title { romaji english native }
                  synonyms
                  coverImage { extraLarge large }
                  duration
                  episodes
                  chapters
                  volumes
                  format
                  status
                  averageScore
                  meanScore
                  popularity
                  description(asHtml: false)
                  startDate { year month day }
                  endDate { year month day }
                  isAdult
                  genres
                  tags { name }
                  countryOfOrigin
                  studios(isMain: true) { nodes { name } }
                  staff(perPage: 6) { edges { role node { name { full } } } }
                }
              }
            }
        """.trimIndent()

        val jsonBody = JsonObject().apply {
            addProperty("query", query)
            val vars = JsonObject().apply {
                addProperty("page", page)
                addProperty("perPage", perPage.coerceIn(1, 50))
                val sortArray = JsonArray().apply { add(sort) }
                add("sort", sortArray)
                if (hasSearch && search != null) addProperty("search", search.trim())
                if (isByYear) {
                    if (startYear != null) addProperty("startDate_greater", startYear * 10000)
                    if (endYear != null) addProperty("startDate_lesser", endYear * 10000 + 1231)
                }
                if (!effectiveCountry.isNullOrBlank()) {
                    addProperty("country", effectiveCountry)
                }
                if (genreIn.isNotEmpty()) {
                    add("genreIn", JsonArray().apply { genreIn.forEach { add(it) } })
                }
                if (genreNotIn.isNotEmpty()) {
                    add("genreNotIn", JsonArray().apply { genreNotIn.forEach { add(it) } })
                }
                if (tagIn.isNotEmpty()) {
                    add("tagIn", JsonArray().apply { tagIn.forEach { add(it) } })
                }
                if (tagNotIn.isNotEmpty()) {
                    add("tagNotIn", JsonArray().apply { tagNotIn.forEach { add(it) } })
                }
            }
            add("variables", vars)
        }

        return try {
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonBody.toString().toRequestBody(mediaType)
            val request = Request.Builder()
                .url("https://graphql.anilist.co")
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .post(requestBody)
                .build()

            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            // If rate limited (429), wait 1s and retry once
            if (code == 429) {
                Log.w(TAG, "Jikan request rate limited (429), waiting 1s before retry...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response.close()
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }
            val bodyString = response.body?.string().orEmpty()

            if (!response.isSuccessful) {
                Log.w(TAG, "AniList Manga discovery HTTP $code: ${bodyString.take(150)}")
                return Result.failure(Exception("AniList HTTP $code: ${bodyString.take(150)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val mediaArray = rootObj?.getAsJsonObject("data")
                ?.getAsJsonObject("Page")
                ?.getAsJsonArray("media")
                ?: return Result.success(emptyList())

            val list = mutableListOf<JikanMediaDetails>()
            for (i in 0 until mediaArray.size()) {
                val elem = mediaArray.get(i)
                if (elem.isJsonObject) {
                    val mediaObj = elem.asJsonObject
                    val idMal = mediaObj.get("idMal")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
                    val aniId = mediaObj.get("id")?.takeIf { !it.isJsonNull }?.asLong?.takeIf { it > 0 }
                    val fallbackId = idMal
                    try {
                        list.add(parseAniListMedia(mediaObj, fallbackMalId = fallbackId))
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing AniList manga discovery item at index $i", e)
                    }
                }
            }

            val filteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult == true }
                AdultMode.OFF -> list.filterNot { it.isAdult == true }
                AdultMode.INCLUDE -> list
            }
            Result.success(filteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying AniList manga discovery", e)
            Result.failure(e)
        }
    }

    fun queryJikanMangaDiscovery(
        type: String = "manga",
        startYear: Int? = null,
        endYear: Int? = null,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        limit: Int = 25,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<JikanMediaDetails>> {
        val adultParam = when (adultMode) {
            AdultMode.OFF -> "&sfw=true"
            AdultMode.ONLY -> "&genres=12"
            AdultMode.INCLUDE -> ""
        }
        val incIds = includedTags.mapNotNull { AnimeTagRegistry.getMalId(it) }
        val excIds = excludedTags.mapNotNull { AnimeTagRegistry.getMalId(it) }
        val genresParam = if (incIds.isNotEmpty()) "&genres=${incIds.joinToString(",")}" else ""
        val genresExcParam = if (excIds.isNotEmpty()) "&genres_exclude=${excIds.joinToString(",")}" else ""
        val orderParam = when (sort) {
            "SCORE_DESC" -> "&order_by=score&sort=desc"
            "START_DATE_DESC" -> "&order_by=start_date&sort=desc"
            "TITLE_ROMAJI" -> "&order_by=title&sort=asc"
            else -> "&order_by=popularity&sort=desc"
        }
        val searchParam = if (!search.isNullOrBlank()) "&q=${URLEncoder.encode(search.trim(), "UTF-8")}" else ""
        val startDateParam = if (startYear != null) "&start_date=${startYear}-01-01" else ""
        val endDateParam = if (endYear != null) "&end_date=${endYear}-12-31" else ""
        val endpoint = "${baseUrl.trimEnd('/')}/manga?type=$type&page=$page&limit=$limit$orderParam$genresParam$genresExcParam$adultParam$searchParam$startDateParam$endDateParam"

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            var response = searchOkHttpClient.newCall(request).execute()
            var code = response.code

            if (code == 429) {
                Log.w(TAG, "Jikan manga discovery rate limited (429), waiting 1s...")
                try {
                    Thread.sleep(1000)
                } catch (_: InterruptedException) {}
                response = searchOkHttpClient.newCall(request.newBuilder().build()).execute()
                code = response.code
            }

            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("Jikan manga discovery HTTP $code: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
            val dataArray = jsonObject?.getSafeJsonArray("data")
                ?: return Result.success(emptyList())

            val list = mutableListOf<JikanMediaDetails>()
            for (i in 0 until dataArray.size()) {
                val elem = dataArray.get(i)
                if (elem.isJsonObject) {
                    val dataObj = elem.asJsonObject
                    val malId = dataObj.get("mal_id")?.takeIf { !it.isJsonNull }?.asLong
                    if (malId != null) {
                        try {
                            list.add(parseJikanData(dataObj, fallbackMalId = malId))
                        } catch (e: Exception) {
                            Log.w(TAG, "Error parsing Jikan manga discovery item at index $i", e)
                        }
                    }
                }
            }

            val modeFilteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult == true }
                AdultMode.OFF -> list.filterNot { it.isAdult == true }
                AdultMode.INCLUDE -> list
            }
            Result.success(modeFilteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying Jikan manga discovery", e)
            Result.failure(e)
        }
    }

    fun fetchMangaDiscovery(
        isManhwa: Boolean = false,
        isLightNovel: Boolean = false,
        mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        startYear: Int? = null,
        endYear: Int? = null,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        adultMode: AdultMode = AdultMode.OFF,
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        page: Int = 1,
        limit: Int = 25
    ): Result<List<JikanMediaDetails>> {
        val effectiveLanguages = if (originalLanguages.isNotEmpty()) originalLanguages else originalLanguage?.let { setOf(it) } ?: emptySet()
        val anilistRes = queryAniListMangaDiscovery(
            isManhwa = isManhwa,
            isLightNovel = isLightNovel,
            mode = mode,
            startYear = startYear,
            endYear = endYear,
            sort = sort,
            search = search,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = effectiveLanguages,
            page = page,
            perPage = limit
        )
        if (anilistRes.isSuccess) {
            val list = anilistRes.getOrDefault(emptyList()).let { items ->
                if (effectiveLanguages.isNotEmpty()) {
                    items.filter { OriginalLanguageRegistry.matchesAny(effectiveLanguages, it.originalLanguage) }
                } else items
            }
            if (list.isNotEmpty()) {
                return Result.success(list)
            }
        }

        // If AniList succeeded but returned no items for non-Japanese / Manhwa filters, don't fall back to Jikan
        // because Jikan (MAL) does not support non-Japanese filtering and will only time out or return empty.
        if (anilistRes.isSuccess && (isManhwa || (effectiveLanguages.isNotEmpty() && !effectiveLanguages.any { it.equals("ja", ignoreCase = true) }))) {
            return Result.success(emptyList())
        }

        val jikanType = when {
            isLightNovel -> "lightnovel"
            isManhwa -> "manhwa"
            else -> "manga"
        }
        val jikanRes = queryJikanMangaDiscovery(
            type = jikanType,
            startYear = if (mode == ContentDiscoveryMode.BY_YEAR) startYear else null,
            endYear = if (mode == ContentDiscoveryMode.BY_YEAR) endYear else null,
            sort = sort,
            search = search,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            page = page,
            limit = limit
        )
        if (jikanRes.isSuccess) {
            val list = jikanRes.getOrDefault(emptyList()).let { items ->
                if (effectiveLanguages.isNotEmpty()) {
                    items.filter { OriginalLanguageRegistry.matchesAny(effectiveLanguages, it.originalLanguage) }
                } else items
            }
            if (list.isNotEmpty()) {
                val sortedList = sortMediaList(list, sort)
                return Result.success(sortedList)
            }
        }

        return if (anilistRes.isSuccess) Result.success(emptyList()) else anilistRes
    }

    fun fetchSeasonalAnime(
        year: Int,
        season: String,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        adultMode: AdultMode = AdultMode.OFF,
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        page: Int = 1,
        limit: Int = 25
    ): Result<List<JikanMediaDetails>> = fetchAnimeDiscovery(
        mode = AnimeDiscoveryMode.SEASONAL,
        year = year,
        season = season,
        sort = sort,
        search = search,
        adultMode = adultMode,
        originalLanguages = originalLanguages,
        originalLanguage = originalLanguage,
        page = page,
        limit = limit
    )

    fun fetchSeasonalAnime(
        year: Int,
        season: String,
        sort: String = "POPULARITY_DESC",
        search: String? = null,
        includeAdult: Boolean,
        page: Int = 1,
        limit: Int = 25
    ): Result<List<JikanMediaDetails>> = fetchSeasonalAnime(
        year = year,
        season = season,
        sort = sort,
        search = search,
        adultMode = if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF,
        originalLanguage = null,
        page = page,
        limit = limit
    )
}

class RateLimitException(message: String) : Exception(message)
class NotFoundException(message: String) : Exception(message)
