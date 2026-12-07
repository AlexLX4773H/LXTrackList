package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.ui.search.AdultMode
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import com.lx.tracklist.ui.search.TmdbTagRegistry
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

data class TmdbMediaDetails(
    val tmdbId: Long,
    val title: String?,
    val posterUrl: String?,
    val backdropUrl: String? = null,
    val durationMinutes: Int? = null,
    val totalEpisodes: Int? = null,
    val totalSeasons: Int? = null,
    val seasonEpisodes: List<Int>? = null,
    val alternateTitle: String? = null,
    val airedStartDate: Long? = null,
    val airedEndDate: Long? = null,
    val tags: String? = null,
    val synopsis: String? = null,
    val isAiring: Boolean? = null,
    val externalScore: Float? = null,
    val externalScoreSource: String? = null,
    val type: String? = null, // "Movie" or "TV"
    val imdbId: String? = null,
    val sourceProvider: String = "TMDB",
    val originalLanguage: String? = null,
    val relatedItems: List<RelatedMediaItem>? = null,
    val movieSeriesName: String? = null,
    val movieSeriesNumber: Int? = null,
    val studios: List<String> = emptyList(),
    val publishers: List<String> = emptyList(),
    val airedEpisodes: Int? = null,
    val nextAiringEpoch: Long? = null,
    val directors: List<String> = emptyList(),
    val creators: List<String> = emptyList(),
    val isAdult: Boolean = false
) {
    val studioString: String
        get() = studios.joinToString(", ")

    val publisherString: String
        get() = publishers.joinToString(", ")

    val directorString: String
        get() = directors.joinToString(", ")

    val creatorString: String
        get() = creators.joinToString(", ")

    fun resolveCreatorFor(isTv: Boolean): String? {
        return if (isTv) {
            creatorString.takeIf { it.isNotBlank() }
                ?: publisherString.takeIf { it.isNotBlank() }
                ?: studioString.takeIf { it.isNotBlank() }
        } else {
            directorString.takeIf { it.isNotBlank() }
                ?: studioString.takeIf { it.isNotBlank() }
                ?: publisherString.takeIf { it.isNotBlank() }
        }
    }

    fun buildDescriptionWithMetadata(): String {
        return buildMovieTvDescriptionWithMetadata(synopsis, studios, publishers)
    }
}

fun buildMovieTvDescriptionWithMetadata(
    baseSummary: String?,
    studios: List<String> = emptyList(),
    publishers: List<String> = emptyList()
): String {
    val metaLines = mutableListOf<String>()
    val studioList = studios.filter { it.isNotBlank() }.distinct()
    val pubList = publishers.filter { it.isNotBlank() }.distinct()

    if (studioList.isNotEmpty()) {
        metaLines.add("Studio: ${studioList.joinToString(", ")}")
    }
    if (pubList.isNotEmpty()) {
        val distinctPubs = pubList.filterNot { pub -> studioList.any { it.equals(pub, ignoreCase = true) } }
        if (distinctPubs.isNotEmpty()) {
            metaLines.add("Publisher: ${distinctPubs.joinToString(", ")}")
        } else if (studioList.isEmpty()) {
            metaLines.add("Publisher: ${pubList.joinToString(", ")}")
        }
    }

    var cleanSummary = baseSummary?.trim().orEmpty()
    if (cleanSummary.isNotBlank()) {
        cleanSummary = cleanSummary.lines().filterNot { line ->
            val l = line.trim()
            l.startsWith("Studio:", ignoreCase = true) ||
            l.startsWith("Studio / Developer:", ignoreCase = true) ||
            l.startsWith("Studio / Publisher:", ignoreCase = true) ||
            l.startsWith("Publisher:", ignoreCase = true) ||
            l.startsWith("Network:", ignoreCase = true) ||
            l.startsWith("Broadcaster:", ignoreCase = true) ||
            l.startsWith("Production:", ignoreCase = true)
        }.joinToString("\n").trim()
    }

    val metaBlock = metaLines.joinToString("\n")
    return when {
        cleanSummary.isNotBlank() && metaBlock.isNotBlank() -> "$cleanSummary\n\n$metaBlock"
        metaBlock.isNotBlank() -> metaBlock
        else -> cleanSummary
    }
}

data class TmdbSearchResult(
    val tmdbId: Long,
    val title: String,
    val originalTitle: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null,
    val releaseDate: Long? = null,
    val releaseYear: String? = null,
    val voteAverage: Float? = null,
    val isMovie: Boolean,
    val isAdult: Boolean = false,
    val originalLanguage: String? = null,
    val genreIds: List<Int> = emptyList(),
    val popularity: Float? = null
) {
    val webUrl: String
        get() = if (isMovie) "https://www.themoviedb.org/movie/$tmdbId" else "https://www.themoviedb.org/tv/$tmdbId"
}

/** A fetched movie or show as a search-result row, for a lookup by TMDB id. */
fun TmdbMediaDetails.toSearchResult(isMovie: Boolean) = TmdbSearchResult(
    tmdbId = tmdbId,
    title = title?.takeIf { it.isNotBlank() } ?: "TMDB #$tmdbId",
    originalTitle = alternateTitle?.lineSequence()?.firstOrNull()?.trim(),
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
    overview = synopsis,
    releaseDate = airedStartDate,
    voteAverage = externalScore,
    isMovie = isMovie,
    isAdult = isAdult,
    originalLanguage = originalLanguage
)

object TmdbApiClient {

    private const val TAG = "TmdbApiClient"
    private val gson = Gson()
    const val DEFAULT_BASE_URL = "https://api.themoviedb.org/3"
    const val FALLBACK_BASE_URL = "https://api.tmdb.org/3"
    const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p"
    const val POSTER_SIZE_MEDIUM = "w500"
    const val POSTER_SIZE_ORIGINAL = "original"
    const val BACKDROP_SIZE = "w780"

    @Volatile
    private var okHttpClient: OkHttpClient = buildDefaultClient()

    @Volatile
    private var preferredBaseUrl: String = DEFAULT_BASE_URL

    private fun buildDefaultClient(): OkHttpClient {
        return TmdbDnsHelper.newClientBuilder()
            .addInterceptor(HostRateLimitInterceptor())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Initializes the OkHttpClient with DNS-over-HTTPS.
     * Call once from Application.onCreate() or lazily on first use.
     */
    fun initWithDoH(context: Context) {
        try {
            val dohResolver = TmdbDnsHelper.createDoHResolver(context)
            okHttpClient = TmdbDnsHelper.newClientBuilder()
                .dns(dohResolver)
                .addInterceptor(HostRateLimitInterceptor())
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
            Log.i(TAG, "Initialized TMDB OkHttpClient with DNS-over-HTTPS resolver")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize DNS-over-HTTPS resolver for TMDB client", e)
        }
    }

    fun getPreferredBaseUrl(): String = preferredBaseUrl

    fun resetPreferredBaseUrl() {
        preferredBaseUrl = DEFAULT_BASE_URL
    }

    private fun isConnectionFailure(ex: Throwable?): Boolean {
        var current: Throwable? = ex
        while (current != null) {
            if (current is ConnectException ||
                current is SocketTimeoutException ||
                current is UnknownHostException ||
                current is SocketException ||
                current is SSLException
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    private inline fun <T> withFallback(
        baseUrl: String = DEFAULT_BASE_URL,
        operation: (baseUrl: String) -> Result<T>
    ): Result<T> {
        if (baseUrl != DEFAULT_BASE_URL) {
            val result = operation(baseUrl)
            if (result.isFailure && isConnectionFailure(result.exceptionOrNull())) {
                val fallbackUrl = if (baseUrl == FALLBACK_BASE_URL) DEFAULT_BASE_URL else FALLBACK_BASE_URL
                Log.w(TAG, "TMDB explicit domain $baseUrl unreachable, retrying with fallback $fallbackUrl")
                return operation(fallbackUrl)
            }
            return result
        }

        val currentUrl = preferredBaseUrl
        val result = operation(currentUrl)
        if (result.isFailure && isConnectionFailure(result.exceptionOrNull())) {
            val fallbackUrl = if (currentUrl == DEFAULT_BASE_URL) FALLBACK_BASE_URL else DEFAULT_BASE_URL
            Log.w(TAG, "TMDB domain $currentUrl unreachable (${result.exceptionOrNull()?.javaClass?.simpleName}), switching to fallback $fallbackUrl")
            val fallbackResult = operation(fallbackUrl)
            if (fallbackResult.isSuccess) {
                preferredBaseUrl = fallbackUrl
                Log.i(TAG, "Sticky TMDB domain updated to $fallbackUrl")
            }
            return fallbackResult
        }
        return result
    }

    fun buildImageUrl(path: String?, size: String = POSTER_SIZE_MEDIUM): String? {
        if (path.isNullOrBlank()) return null
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$IMAGE_BASE_URL/$size$cleanPath"
    }

    internal fun parseTmdbSearchItem(item: JsonObject, isMovie: Boolean): TmdbSearchResult? {
        val id = item.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: return null
        val titleKey = if (isMovie) "title" else "name"
        val origTitleKey = if (isMovie) "original_title" else "original_name"
        val dateKey = if (isMovie) "release_date" else "first_air_date"

        val itemTitle = item.get(titleKey)?.takeIf { !it.isJsonNull }?.asString
            ?: item.get(origTitleKey)?.takeIf { !it.isJsonNull }?.asString ?: "Untitled"
        val origTitle = item.get(origTitleKey)?.takeIf { !it.isJsonNull }?.asString
        val posterPath = item.get("poster_path")?.takeIf { !it.isJsonNull }?.asString
        val backdropPath = item.get("backdrop_path")?.takeIf { !it.isJsonNull }?.asString
        val posterUrl = buildImageUrl(posterPath) ?: buildImageUrl(backdropPath)
        val backdropUrl = buildImageUrl(backdropPath, BACKDROP_SIZE)
        val dateStr = item.get(dateKey)?.takeIf { !it.isJsonNull }?.asString
        val releaseDate = parseDateString(dateStr)
        val releaseYear = dateStr?.take(4)?.takeIf { it.length == 4 && it.all { c -> c.isDigit() } }
        val voteAvg = item.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat?.takeIf { it > 0f }
        val popularity = item.get("popularity")?.takeIf { !it.isJsonNull }?.asFloat
        val overview = item.get("overview")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
        val isAdult = item.get("adult")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
        val rawOrigLang = item.get("original_language")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
        val origLang = com.lx.tracklist.ui.search.OriginalLanguageRegistry.normalizeToIso6391(rawOrigLang)
        val genreIds = item.get("genre_ids")
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?.mapNotNull { el -> el.takeIf { !it.isJsonNull }?.asInt }
            ?: emptyList()

        return TmdbSearchResult(
            tmdbId = id,
            title = itemTitle,
            originalTitle = origTitle,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            overview = overview,
            releaseDate = releaseDate,
            releaseYear = releaseYear,
            voteAverage = voteAvg,
            isMovie = isMovie,
            isAdult = isAdult,
            originalLanguage = origLang,
            genreIds = genreIds,
            popularity = popularity
        )
    }

    private fun buildRequest(url: String, token: String): Request {
        val builder = Request.Builder()
            .header("Accept", "application/json")

        // If the token is a v3 API key (shorter string without periods)
        val finalUrl = if (!token.contains(".") && token.length <= 40) {
            val separator = if (url.contains("?")) "&" else "?"
            "$url${separator}api_key=$token"
        } else {
            builder.header("Authorization", "Bearer $token")
            url
        }

        return builder.url(finalUrl).get().build()
    }

    fun JsonObject.optJsonObject(key: String): JsonObject? {
        val elem = get(key) ?: return null
        return if (elem.isJsonObject) elem.asJsonObject else null
    }

    fun JsonObject.optJsonArray(key: String): JsonArray? {
        val elem = get(key) ?: return null
        return if (elem.isJsonArray) elem.asJsonArray else null
    }

    fun fetchMovieDetails(
        tmdbId: Long,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<TmdbMediaDetails> = withFallback(baseUrl) { activeBaseUrl ->
        fetchMovieDetailsInternal(tmdbId, context, activeBaseUrl)
    }

    private fun fetchMovieDetailsInternal(
        tmdbId: Long,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<TmdbMediaDetails> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val endpoint = "${baseUrl.trimEnd('/')}/movie/$tmdbId?append_to_response=alternative_titles,credits,recommendations,external_ids"
        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "TMDB movie details HTTP $code for $endpoint")

            if (code == 429) {
                return Result.failure(TmdbRateLimitException("TMDB rate limit (429) for movie #$tmdbId"))
            }
            if (code == 401) {
                return Result.failure(TmdbAuthException("Invalid TMDB API credentials (401)"))
            }
            if (code == 404) {
                return Result.failure(TmdbNotFoundException("TMDB movie #$tmdbId not found"))
            }
            if (!response.isSuccessful) {
                return Result.failure(Exception("TMDB HTTP $code: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
                ?: return Result.failure(Exception("Empty JSON response for movie #$tmdbId"))

            val collectionId = jsonObject.optJsonObject("belongs_to_collection")
                ?.get("id")?.takeIf { !it.isJsonNull }?.asLong
            val collectionParts = if (collectionId != null && collectionId > 0) {
                fetchCollectionPartsInternal(collectionId, token, baseUrl)
            } else {
                emptyList()
            }

            Result.success(parseMovieDetails(jsonObject, tmdbId, collectionParts))
        } catch (e: Exception) {
            Log.e(TAG, "Exception fetching TMDB movie #$tmdbId", e)
            Result.failure(e)
        }
    }

    private fun fetchCollectionPartsInternal(
        collectionId: Long,
        token: String,
        baseUrl: String
    ): List<JsonObject> {
        return try {
            val collectionEndpoint = "${baseUrl.trimEnd('/')}/collection/$collectionId"
            val colReq = buildRequest(collectionEndpoint, token)
            val colResp = okHttpClient.newCall(colReq).execute()
            val colBody = colResp.body?.string() ?: ""
            if (!colResp.isSuccessful) return emptyList()
            val colJson = gson.fromJson(colBody, JsonObject::class.java) ?: return emptyList()
            val parts = colJson.optJsonArray("parts") ?: return emptyList()
            val list = mutableListOf<JsonObject>()
            for (i in 0 until parts.size()) {
                parts.get(i)?.takeIf { it.isJsonObject }?.asJsonObject?.let { list.add(it) }
            }
            list
        } catch (e: Exception) {
            Log.w(TAG, "Exception fetching TMDB collection #$collectionId: ${e.message}")
            emptyList()
        }
    }

    fun fetchTvDetails(
        tmdbId: Long,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<TmdbMediaDetails> = withFallback(baseUrl) { activeBaseUrl ->
        fetchTvDetailsInternal(tmdbId, context, activeBaseUrl)
    }

    private fun fetchTvDetailsInternal(
        tmdbId: Long,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<TmdbMediaDetails> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val endpoint = "${baseUrl.trimEnd('/')}/tv/$tmdbId?append_to_response=alternative_titles,credits,recommendations,external_ids"
        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "TMDB TV details HTTP $code for $endpoint")

            if (code == 429) {
                return Result.failure(TmdbRateLimitException("TMDB rate limit (429) for TV show #$tmdbId"))
            }
            if (code == 401) {
                return Result.failure(TmdbAuthException("Invalid TMDB API credentials (401)"))
            }
            if (code == 404) {
                return Result.failure(TmdbNotFoundException("TMDB TV show #$tmdbId not found"))
            }
            if (!response.isSuccessful) {
                return Result.failure(Exception("TMDB HTTP $code: ${bodyString.take(200)}"))
            }

            val jsonObject = gson.fromJson(bodyString, JsonObject::class.java)
                ?: return Result.failure(Exception("Empty JSON response for TV show #$tmdbId"))

            Result.success(parseTvDetails(jsonObject, tmdbId))
        } catch (e: Exception) {
            Log.e(TAG, "Exception fetching TMDB TV show #$tmdbId", e)
            Result.failure(e)
        }
    }

    fun fetchMediaDetails(
        tmdbId: Long,
        isTv: Boolean,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<TmdbMediaDetails> {
        return if (isTv) {
            fetchTvDetails(tmdbId, context, baseUrl)
        } else {
            fetchMovieDetails(tmdbId, context, baseUrl)
        }
    }

    internal fun normalizeTitleForMatch(title: String?): String {
        if (title.isNullOrBlank()) return ""
        val decomposed = Normalizer.normalize(title, Normalizer.Form.NFKD)
        return decomposed
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]"), "")
    }

    internal fun findBestConfidentSearchMatch(
        queryTitle: String,
        results: JsonArray,
        isMovie: Boolean,
        expectedYear: Int? = null
    ): JsonObject? {
        val normQuery = normalizeTitleForMatch(queryTitle)
        if (normQuery.isBlank()) return null

        val requireYear = expectedYear != null && expectedYear > 1800
        var bestObj: JsonObject? = null
        var bestPopularity = Double.NEGATIVE_INFINITY

        for (i in 0 until results.size()) {
            val obj = results.get(i)?.takeIf { it.isJsonObject }?.asJsonObject ?: continue
            val candTitle = if (isMovie) {
                obj.get("title")?.takeIf { !it.isJsonNull }?.asString
            } else {
                obj.get("name")?.takeIf { !it.isJsonNull }?.asString
            }
            val candOrigTitle = if (isMovie) {
                obj.get("original_title")?.takeIf { !it.isJsonNull }?.asString
            } else {
                obj.get("original_name")?.takeIf { !it.isJsonNull }?.asString
            }

            val normTitle = normalizeTitleForMatch(candTitle)
            val normOrigTitle = normalizeTitleForMatch(candOrigTitle)
            val titleMatches = (normTitle.isNotBlank() && normTitle == normQuery) ||
                (normOrigTitle.isNotBlank() && normOrigTitle == normQuery)
            if (!titleMatches) continue

            if (requireYear) {
                val dateField = if (isMovie) "release_date" else "first_air_date"
                val candYear = obj.get(dateField)?.takeIf { !it.isJsonNull }?.asString?.trim()?.take(4)?.toIntOrNull()
                if (candYear == null || candYear != expectedYear) continue
            }

            val pop = obj.get("popularity")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0
            if (bestObj == null || pop > bestPopularity) {
                bestObj = obj
                bestPopularity = pop
            }
        }
        return bestObj
    }

    fun searchMovieByTitle(
        title: String,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        expectedYear: Int? = null
    ): Result<TmdbMediaDetails> = withFallback(baseUrl) { activeBaseUrl ->
        searchMovieByTitleInternal(title, context, activeBaseUrl, expectedYear)
    }

    private fun searchMovieByTitleInternal(
        title: String,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        expectedYear: Int? = null
    ): Result<TmdbMediaDetails> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val encodedQuery = URLEncoder.encode(title.trim(), "UTF-8")
        val endpoint = "${baseUrl.trimEnd('/')}/search/movie?query=$encodedQuery&page=1&include_adult=false"

        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "TMDB movie search HTTP $code for '$title'")

            if (code == 429) return Result.failure(TmdbRateLimitException("TMDB rate limit for '$title'"))
            if (code == 401) return Result.failure(TmdbAuthException("Invalid TMDB API credentials"))
            if (!response.isSuccessful) return Result.failure(Exception("TMDB search HTTP $code: ${bodyString.take(200)}"))

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val results = rootObj?.getAsJsonArray("results")
            if (results == null || results.size() == 0) {
                return Result.failure(TmdbNotFoundException("No movie results for '$title' on TMDB"))
            }

            val confidentMatch = findBestConfidentSearchMatch(
                queryTitle = title,
                results = results,
                isMovie = true,
                expectedYear = expectedYear
            ) ?: return Result.failure(TmdbNotFoundException("No confident movie match for '$title' on TMDB"))
            val tmdbId = confidentMatch.get("id")?.takeIf { !it.isJsonNull }?.asLong
                ?: return Result.failure(TmdbNotFoundException("Missing ID in TMDB movie search result"))

            // Fetch full movie details to get runtime, full genres, alt titles, imdb_id
            fetchMovieDetails(tmdbId, context, baseUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Exception searching TMDB movie for '$title'", e)
            Result.failure(e)
        }
    }

    fun searchTvByTitle(
        title: String,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        expectedYear: Int? = null
    ): Result<TmdbMediaDetails> = withFallback(baseUrl) { activeBaseUrl ->
        searchTvByTitleInternal(title, context, activeBaseUrl, expectedYear)
    }

    private fun searchTvByTitleInternal(
        title: String,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        expectedYear: Int? = null
    ): Result<TmdbMediaDetails> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val encodedQuery = URLEncoder.encode(title.trim(), "UTF-8")
        val endpoint = "${baseUrl.trimEnd('/')}/search/tv?query=$encodedQuery&page=1&include_adult=false"

        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            Log.d(TAG, "TMDB TV search HTTP $code for '$title'")

            if (code == 429) return Result.failure(TmdbRateLimitException("TMDB rate limit for '$title'"))
            if (code == 401) return Result.failure(TmdbAuthException("Invalid TMDB API credentials"))
            if (!response.isSuccessful) return Result.failure(Exception("TMDB search HTTP $code: ${bodyString.take(200)}"))

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val results = rootObj?.getAsJsonArray("results")
            if (results == null || results.size() == 0) {
                return Result.failure(TmdbNotFoundException("No TV show results for '$title' on TMDB"))
            }

            val confidentMatch = findBestConfidentSearchMatch(
                queryTitle = title,
                results = results,
                isMovie = false,
                expectedYear = expectedYear
            ) ?: return Result.failure(TmdbNotFoundException("No confident TV show match for '$title' on TMDB"))
            val tmdbId = confidentMatch.get("id")?.takeIf { !it.isJsonNull }?.asLong
                ?: return Result.failure(TmdbNotFoundException("Missing ID in TMDB TV search result"))

            // Fetch full TV details to get seasons, episodes, runtime, full genres, alt titles
            fetchTvDetails(tmdbId, context, baseUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Exception searching TMDB TV for '$title'", e)
            Result.failure(e)
        }
    }

    fun searchMoviesMultiple(
        title: String,
        context: Context? = null,
        year: Int? = null,
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = withFallback(baseUrl) { activeBaseUrl ->
        searchMoviesMultipleInternal(title, context, year, adultMode, page, activeBaseUrl)
    }

    fun searchMoviesMultiple(
        title: String,
        context: Context? = null,
        year: Int? = null,
        includeAdult: Boolean,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = searchMoviesMultiple(
        title, context, year, if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF, page, baseUrl
    )

    private fun searchMoviesMultipleInternal(
        title: String,
        context: Context? = null,
        year: Int? = null,
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val encodedQuery = URLEncoder.encode(title.trim(), "UTF-8")
        val yearParam = if (year != null && year > 1900) "&primary_release_year=$year" else ""
        val includeAdult = adultMode != AdultMode.OFF
        val endpoint = "${baseUrl.trimEnd('/')}/search/movie?query=$encodedQuery&page=$page&include_adult=$includeAdult$yearParam"

        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("TMDB search HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val results = rootObj?.getAsJsonArray("results") ?: return Result.success(emptyList())

            val list = mutableListOf<TmdbSearchResult>()
            for (i in 0 until results.size()) {
                parseTmdbSearchItem(results.get(i).asJsonObject, isMovie = true)?.let { list.add(it) }
            }
            val filteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult }
                AdultMode.OFF -> list.filterNot { it.isAdult }
                AdultMode.INCLUDE -> list
            }
            Result.success(filteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception searching TMDB movies for '$title'", e)
            Result.failure(e)
        }
    }

    fun searchTvMultiple(
        title: String,
        context: Context? = null,
        year: Int? = null,
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = withFallback(baseUrl) { activeBaseUrl ->
        searchTvMultipleInternal(title, context, year, adultMode, page, activeBaseUrl)
    }

    fun searchTvMultiple(
        title: String,
        context: Context? = null,
        year: Int? = null,
        includeAdult: Boolean,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = searchTvMultiple(
        title, context, year, if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF, page, baseUrl
    )

    private fun searchTvMultipleInternal(
        title: String,
        context: Context? = null,
        year: Int? = null,
        adultMode: AdultMode = AdultMode.OFF,
        page: Int = 1,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val encodedQuery = URLEncoder.encode(title.trim(), "UTF-8")
        val yearParam = if (year != null && year > 1900) "&first_air_date_year=$year" else ""
        val includeAdult = adultMode != AdultMode.OFF
        val endpoint = "${baseUrl.trimEnd('/')}/search/tv?query=$encodedQuery&page=$page&include_adult=$includeAdult$yearParam"

        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("TMDB search HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val results = rootObj?.getAsJsonArray("results") ?: return Result.success(emptyList())

            val list = mutableListOf<TmdbSearchResult>()
            for (i in 0 until results.size()) {
                parseTmdbSearchItem(results.get(i).asJsonObject, isMovie = false)?.let { list.add(it) }
            }
            val filteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult }
                AdultMode.OFF -> list.filterNot { it.isAdult }
                AdultMode.INCLUDE -> list
            }
            Result.success(filteredList)
        } catch (e: Exception) {
            Log.e(TAG, "Exception searching TMDB TV for '$title'", e)
            Result.failure(e)
        }
    }

    fun discoverMovies(
        year: Int? = null,
        startYear: Int? = null,
        endYear: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        adultMode: AdultMode = AdultMode.OFF,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = withFallback(baseUrl) { activeBaseUrl ->
        val effectiveLanguages = if (originalLanguages.isNotEmpty()) originalLanguages else originalLanguage?.let { setOf(it) } ?: emptySet()
        discoverMoviesInternal(year, startYear, endYear, sortBy, page, adultMode, includedTags, excludedTags, effectiveLanguages, context, activeBaseUrl)
    }

    fun discoverMovies(
        year: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        adultMode: AdultMode = AdultMode.OFF,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = discoverMovies(
        year = year,
        startYear = null,
        endYear = year,
        sortBy = sortBy,
        page = page,
        adultMode = adultMode,
        includedTags = includedTags,
        excludedTags = excludedTags,
        originalLanguages = originalLanguages,
        originalLanguage = originalLanguage,
        context = context,
        baseUrl = baseUrl
    )

    fun discoverMovies(
        year: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        includeAdult: Boolean,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = discoverMovies(
        year = year,
        startYear = null,
        endYear = year,
        sortBy = sortBy,
        page = page,
        adultMode = if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF,
        includedTags = emptySet(),
        excludedTags = emptySet(),
        originalLanguage = null,
        context = context,
        baseUrl = baseUrl
    )

    private fun discoverMoviesInternal(
        year: Int?,
        startYear: Int? = null,
        endYear: Int? = null,
        sortBy: String,
        page: Int,
        adultMode: AdultMode = AdultMode.OFF,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val voteGteParam = if (sortBy.startsWith("vote_average")) "&vote_count.gte=50" else ""
        val yearParam = when {
            startYear != null && endYear != null && startYear != endYear ->
                "&primary_release_date.gte=${startYear}-01-01&primary_release_date.lte=${endYear}-12-31"
            startYear != null && endYear != null && startYear == endYear ->
                "&primary_release_year=$startYear"
            year != null && year > 1900 ->
                "&primary_release_year=$year"
            startYear != null ->
                "&primary_release_date.gte=${startYear}-01-01"
            endYear != null ->
                "&primary_release_date.lte=${endYear}-12-31"
            else -> ""
        }
        val includeAdult = adultMode != AdultMode.OFF
        val withGenres = includedTags.mapNotNull { TmdbTagRegistry.getMovieGenreId(it) }
        val withoutGenres = excludedTags.mapNotNull { TmdbTagRegistry.getMovieGenreId(it) }
        val withGenresParam = if (withGenres.isNotEmpty()) "&with_genres=${withGenres.joinToString("|")}" else ""
        val withoutGenresParam = if (withoutGenres.isNotEmpty()) "&without_genres=${withoutGenres.joinToString(",")}" else ""
        val langParam = if (originalLanguages.isNotEmpty()) {
            val joined = originalLanguages.map { it.trim().lowercase() }.joinToString("|")
            "&with_original_language=${URLEncoder.encode(joined, "UTF-8")}"
        } else ""
        val endpoint = "${baseUrl.trimEnd('/')}/discover/movie?sort_by=$sortBy&page=$page&include_adult=$includeAdult$yearParam$voteGteParam$withGenresParam$withoutGenresParam$langParam"

        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("TMDB discover movies HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val results = rootObj?.getAsJsonArray("results") ?: return Result.success(emptyList())

            val list = mutableListOf<TmdbSearchResult>()
            for (i in 0 until results.size()) {
                parseTmdbSearchItem(results.get(i).asJsonObject, isMovie = true)?.let { list.add(it) }
            }
            val filteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult }
                AdultMode.OFF -> list.filterNot { it.isAdult }
                AdultMode.INCLUDE -> list
            }
            val langFiltered = if (originalLanguages.isNotEmpty()) {
                filteredList.filter { OriginalLanguageRegistry.matchesAny(originalLanguages, it.originalLanguage) }
            } else {
                filteredList
            }
            if (adultMode == AdultMode.ONLY && langFiltered.isEmpty() && page <= 2) {
                val nextRes = discoverMoviesInternal(
                    year = year,
                    startYear = startYear,
                    endYear = endYear,
                    sortBy = sortBy,
                    page = page + 1,
                    adultMode = adultMode,
                    includedTags = includedTags,
                    excludedTags = excludedTags,
                    originalLanguages = originalLanguages,
                    context = context,
                    baseUrl = baseUrl
                )
                if (nextRes.isSuccess && nextRes.getOrDefault(emptyList()).isNotEmpty()) {
                    return nextRes
                }
            }
            Result.success(langFiltered)
        } catch (e: Exception) {
            Log.e(TAG, "Exception discovering TMDB movies (year=$year, sort=$sortBy)", e)
            Result.failure(e)
        }
    }

    fun discoverTvShows(
        year: Int? = null,
        startYear: Int? = null,
        endYear: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        adultMode: AdultMode = AdultMode.OFF,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = withFallback(baseUrl) { activeBaseUrl ->
        val effectiveLanguages = if (originalLanguages.isNotEmpty()) originalLanguages else originalLanguage?.let { setOf(it) } ?: emptySet()
        discoverTvShowsInternal(year, startYear, endYear, sortBy, page, adultMode, includedTags, excludedTags, effectiveLanguages, context, activeBaseUrl)
    }

    fun discoverTvShows(
        year: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        adultMode: AdultMode = AdultMode.OFF,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        originalLanguage: String? = null,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = discoverTvShows(
        year = year,
        startYear = null,
        endYear = year,
        sortBy = sortBy,
        page = page,
        adultMode = adultMode,
        includedTags = includedTags,
        excludedTags = excludedTags,
        originalLanguages = originalLanguages,
        originalLanguage = originalLanguage,
        context = context,
        baseUrl = baseUrl
    )

    fun discoverTvShows(
        year: Int? = null,
        sortBy: String = "popularity.desc",
        page: Int = 1,
        includeAdult: Boolean,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> = discoverTvShows(
        year = year,
        startYear = null,
        endYear = year,
        sortBy = sortBy,
        page = page,
        adultMode = if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF,
        includedTags = emptySet(),
        excludedTags = emptySet(),
        originalLanguages = emptySet(),
        originalLanguage = null,
        context = context,
        baseUrl = baseUrl
    )

    private fun discoverTvShowsInternal(
        year: Int?,
        startYear: Int? = null,
        endYear: Int? = null,
        sortBy: String,
        page: Int,
        adultMode: AdultMode = AdultMode.OFF,
        includedTags: Set<String> = emptySet(),
        excludedTags: Set<String> = emptySet(),
        originalLanguages: Set<String> = emptySet(),
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<TmdbSearchResult>> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB Read Access Token is not configured."))
        }

        val voteGteParam = if (sortBy.startsWith("vote_average")) "&vote_count.gte=20" else ""
        val yearParam = when {
            startYear != null && endYear != null && startYear != endYear ->
                "&first_air_date.gte=${startYear}-01-01&first_air_date.lte=${endYear}-12-31"
            startYear != null && endYear != null && startYear == endYear ->
                "&first_air_date_year=$startYear"
            year != null && year > 1900 ->
                "&first_air_date_year=$year"
            startYear != null ->
                "&first_air_date.gte=${startYear}-01-01"
            endYear != null ->
                "&first_air_date.lte=${endYear}-12-31"
            else -> ""
        }
        val includeAdult = adultMode != AdultMode.OFF
        val withGenres = includedTags.mapNotNull { TmdbTagRegistry.getTvGenreId(it) }
        val withoutGenres = excludedTags.mapNotNull { TmdbTagRegistry.getTvGenreId(it) }
        val withGenresParam = if (withGenres.isNotEmpty()) "&with_genres=${withGenres.joinToString("|")}" else ""
        val withoutGenresParam = if (withoutGenres.isNotEmpty()) "&without_genres=${withoutGenres.joinToString(",")}" else ""
        val langParam = if (originalLanguages.isNotEmpty()) {
            val joined = originalLanguages.map { it.trim().lowercase() }.joinToString("|")
            "&with_original_language=${URLEncoder.encode(joined, "UTF-8")}"
        } else ""
        val endpoint = "${baseUrl.trimEnd('/')}/discover/tv?sort_by=$sortBy&page=$page&include_adult=$includeAdult$yearParam$voteGteParam$withGenresParam$withoutGenresParam$langParam"

        return try {
            val request = buildRequest(endpoint, token)
            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string() ?: ""

            if (!response.isSuccessful) {
                return Result.failure(Exception("TMDB discover TV HTTP $code: ${bodyString.take(200)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val results = rootObj?.getAsJsonArray("results") ?: return Result.success(emptyList())

            val list = mutableListOf<TmdbSearchResult>()
            for (i in 0 until results.size()) {
                parseTmdbSearchItem(results.get(i).asJsonObject, isMovie = false)?.let { list.add(it) }
            }
            val filteredList = when (adultMode) {
                AdultMode.ONLY -> list.filter { it.isAdult }
                AdultMode.OFF -> list.filterNot { it.isAdult }
                AdultMode.INCLUDE -> list
            }
            val langFiltered = if (originalLanguages.isNotEmpty()) {
                filteredList.filter { OriginalLanguageRegistry.matchesAny(originalLanguages, it.originalLanguage) }
            } else {
                filteredList
            }
            if (adultMode == AdultMode.ONLY && langFiltered.isEmpty() && page <= 2) {
                val nextRes = discoverTvShowsInternal(
                    year = year,
                    startYear = startYear,
                    endYear = endYear,
                    sortBy = sortBy,
                    page = page + 1,
                    adultMode = adultMode,
                    includedTags = includedTags,
                    excludedTags = excludedTags,
                    originalLanguages = originalLanguages,
                    context = context,
                    baseUrl = baseUrl
                )
                if (nextRes.isSuccess && nextRes.getOrDefault(emptyList()).isNotEmpty()) {
                    return nextRes
                }
            }
            Result.success(langFiltered)
        } catch (e: Exception) {
            Log.e(TAG, "Exception discovering TMDB TV (year=$year, sort=$sortBy)", e)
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
        isTv: Boolean,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        expectedYear: Int? = null
    ): Result<TmdbMediaDetails> {
        val rawTitle = title.trim()
        if (rawTitle.isBlank()) return Result.failure(IllegalArgumentException("Title cannot be blank"))

        val cleanedTitle = cleanSearchTitle(rawTitle)

        // 1. Search primary media type with cleaned title
        val primaryResult = if (isTv) {
            searchTvByTitle(cleanedTitle, context, baseUrl, expectedYear)
        } else {
            searchMovieByTitle(cleanedTitle, context, baseUrl, expectedYear)
        }
        if (primaryResult.isSuccess && !primaryResult.getOrNull()?.posterUrl.isNullOrBlank()) {
            return primaryResult
        }

        // 2. Try raw title with primary type if cleaned title differed
        if (cleanedTitle != rawTitle) {
            val rawResult = if (isTv) {
                searchTvByTitle(rawTitle, context, baseUrl, expectedYear)
            } else {
                searchMovieByTitle(rawTitle, context, baseUrl, expectedYear)
            }
            if (rawResult.isSuccess && (primaryResult.isFailure || !rawResult.getOrNull()?.posterUrl.isNullOrBlank())) {
                return rawResult
            }
        }

        return primaryResult
    }

    fun parseMovieDetails(
        obj: JsonObject,
        fallbackId: Long,
        collectionParts: List<JsonObject>? = null
    ): TmdbMediaDetails {
        val id = obj.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: fallbackId
        val title = obj.get("title")?.takeIf { !it.isJsonNull }?.asString
            ?: obj.get("original_title")?.takeIf { !it.isJsonNull }?.asString

        val originalTitle = obj.get("original_title")?.takeIf { !it.isJsonNull }?.asString
        val posterPath = obj.get("poster_path")?.takeIf { !it.isJsonNull }?.asString
        val backdropPath = obj.get("backdrop_path")?.takeIf { !it.isJsonNull }?.asString
        val posterUrl = buildImageUrl(posterPath) ?: buildImageUrl(backdropPath)
        val backdropUrl = buildImageUrl(backdropPath, BACKDROP_SIZE)

        val runtime = obj.get("runtime")?.takeIf { !it.isJsonNull }?.asInt
        val durationMinutes = if (runtime != null && runtime > 0) runtime else null

        val releaseDateStr = obj.get("release_date")?.takeIf { !it.isJsonNull }?.asString
        val airedStartDate = parseDateString(releaseDateStr)
        val isAdult = obj.get("adult")?.takeIf { !it.isJsonNull }?.asBoolean ?: false

        val voteAvg = obj.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
        val externalScore = voteAvg?.takeIf { it > 0f }

        val overview = obj.get("overview")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
        val extIdsObj = obj.optJsonObject("external_ids")
        val imdbId = obj.get("imdb_id")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
            ?: extIdsObj?.get("imdb_id")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }

        // Genres
        val tagList = mutableListOf<String>()
        obj.optJsonArray("genres")?.forEach { elem ->
            if (elem.isJsonObject) {
                val gName = elem.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!gName.isNullOrBlank() && !tagList.contains(gName)) tagList.add(gName)
            }
        }
        val tags = tagList.joinToString(", ").takeIf { it.isNotBlank() }

        // Alternative titles
        val altList = mutableListOf<String>()
        if (!originalTitle.isNullOrBlank() && !originalTitle.equals(title, ignoreCase = true)) {
            altList.add(originalTitle)
        }
        val altTitlesObj = obj.optJsonObject("alternative_titles")
        altTitlesObj?.optJsonArray("titles")?.forEach { elem ->
            if (elem.isJsonObject) {
                val t = elem.asJsonObject.get("title")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!t.isNullOrBlank() && !t.equals(title, ignoreCase = true) && !altList.contains(t)) {
                    altList.add(t)
                }
            }
        }
        val alternateTitle = altList.distinct().joinToString("\n").takeIf { it.isNotBlank() }

        // PAR-05: Movies rely on airedStartDate for upcoming/NYA; never mark movies as airing
        val isAiring = false

        // Related recommendations and franchise collection (consolidated single-roundtrip)
        val recList = mutableListOf<RelatedMediaItem>()
        val seenIds = mutableSetOf<Long>()
        seenIds.add(id)

        val collectionObj = obj.optJsonObject("belongs_to_collection")
        val collectionId = collectionObj?.get("id")?.takeIf { !it.isJsonNull }?.asLong
        val movieSeriesName = collectionObj?.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }

        val rawCollectionParts: List<JsonObject> = collectionParts?.takeIf { it.isNotEmpty() }
            ?: obj.optJsonObject("collection")?.optJsonArray("parts")
                ?.mapNotNull { it.takeIf { elem -> elem.isJsonObject }?.asJsonObject }
            ?: collectionObj?.optJsonArray("parts")
                ?.mapNotNull { it.takeIf { elem -> elem.isJsonObject }?.asJsonObject }
            ?: emptyList()

        val sortedCollectionParts = rawCollectionParts.sortedWith(
            compareBy<JsonObject>(
                { part ->
                    part.get("release_date")?.takeIf { !it.isJsonNull }?.asString?.trim()?.takeIf { it.isNotBlank() }
                        ?: "9999-99-99"
                },
                { part ->
                    part.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: Long.MAX_VALUE
                }
            )
        )
        val movieSeriesNumber = sortedCollectionParts
            .indexOfFirst { part -> part.get("id")?.takeIf { !it.isJsonNull }?.asLong == id }
            .takeIf { it >= 0 }
            ?.plus(1)
        val collectionPartIds = sortedCollectionParts
            .mapNotNull { part -> part.get("id")?.takeIf { !it.isJsonNull }?.asLong }
            .toSet()

        val currentRelDate = releaseDateStr ?: ""
        for (part in sortedCollectionParts) {
            val partId = part.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
            if (seenIds.contains(partId)) continue
            seenIds.add(partId)

            val partTitle = part.get("title")?.takeIf { !it.isJsonNull }?.asString ?: continue
            val partDate = part.get("release_date")?.takeIf { !it.isJsonNull }?.asString ?: ""
            val partPoster = buildImageUrl(part.get("poster_path")?.takeIf { !it.isJsonNull }?.asString)
            val partScore = part.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
            val relYear = partDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

            val relationship = if (partDate.isNotBlank() && currentRelDate.isNotBlank()) {
                if (partDate > currentRelDate) "Sequel" else if (partDate < currentRelDate) "Prequel" else "Part of Series"
            } else {
                "Part of Series"
            }

            recList.add(
                RelatedMediaItem(
                    title = partTitle,
                    relationship = relationship,
                    externalId = partId.toString(),
                    externalSource = "TMDB",
                    mediaType = MediaType.MOVIE,
                    posterUrl = partPoster,
                    releaseYear = relYear,
                    score = partScore
                )
            )
        }

        val recResults = obj.optJsonObject("recommendations")?.optJsonArray("results")
        if (recResults != null) {
            for (i in 0 until recResults.size().coerceAtMost(8)) {
                val elem = recResults.get(i)
                if (!elem.isJsonObject) continue
                val rec = elem.asJsonObject
                val recId = rec.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                if (seenIds.contains(recId)) continue
                seenIds.add(recId)

                val recTitle = rec.get("title")?.takeIf { !it.isJsonNull }?.asString ?: continue
                val recDate = rec.get("release_date")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val recPoster = buildImageUrl(rec.get("poster_path")?.takeIf { !it.isJsonNull }?.asString)
                val recScore = rec.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
                val relYear = recDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

                val recCollectionId = rec.optJsonObject("belongs_to_collection")
                    ?.get("id")?.takeIf { !it.isJsonNull }?.asLong
                val inSameCollection = (collectionId != null && recCollectionId != null && recCollectionId == collectionId) ||
                    collectionPartIds.contains(recId)
                val relationship = if (inSameCollection) {
                    if (recDate.isNotBlank() && currentRelDate.isNotBlank()) {
                        if (recDate > currentRelDate) "Sequel" else if (recDate < currentRelDate) "Prequel" else "Part of Series"
                    } else {
                        "Part of Series"
                    }
                } else {
                    "Recommended"
                }

                recList.add(
                    RelatedMediaItem(
                        title = recTitle,
                        relationship = relationship,
                        externalId = recId.toString(),
                        externalSource = "TMDB",
                        mediaType = MediaType.MOVIE,
                        posterUrl = recPoster,
                        releaseYear = relYear,
                        score = recScore
                    )
                )
            }
        }

        val rawOrigLang = obj.get("original_language")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
            ?: obj.optJsonArray("spoken_languages")?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject?.get("iso_639_1")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
        val origLang = com.lx.tracklist.ui.search.OriginalLanguageRegistry.normalizeToIso6391(rawOrigLang)

        // Directors from credits.crew
        val directorList = mutableListOf<String>()
        obj.optJsonObject("credits")?.optJsonArray("crew")?.forEach { elem ->
            if (elem.isJsonObject) {
                val crewObj = elem.asJsonObject
                val job = crewObj.get("job")?.takeIf { !it.isJsonNull }?.asString?.trim()
                val personName = crewObj.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (job.equals("Director", ignoreCase = true) && !personName.isNullOrBlank() && !directorList.contains(personName)) {
                    directorList.add(personName)
                }
            }
        }

        // Production companies (Studios)
        val studioList = mutableListOf<String>()
        obj.optJsonArray("production_companies")?.forEach { elem ->
            if (elem.isJsonObject) {
                val compName = elem.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!compName.isNullOrBlank() && !studioList.contains(compName)) {
                    studioList.add(compName)
                }
            }
        }

        return TmdbMediaDetails(
            tmdbId = id,
            title = title,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            durationMinutes = durationMinutes,
            totalEpisodes = null,
            totalSeasons = null,
            alternateTitle = alternateTitle,
            airedStartDate = airedStartDate,
            airedEndDate = airedStartDate,
            tags = tags,
            synopsis = overview,
            isAiring = isAiring,
            externalScore = externalScore,
            externalScoreSource = if (externalScore != null) ExternalSources.TMDB else null,
            type = "Movie",
            imdbId = imdbId,
            sourceProvider = "TMDB",
            originalLanguage = origLang,
            relatedItems = recList.takeIf { it.isNotEmpty() },
            movieSeriesName = movieSeriesName,
            movieSeriesNumber = movieSeriesNumber,
            studios = studioList,
            directors = directorList,
            isAdult = isAdult
        )
    }

    fun parseTvDetails(obj: JsonObject, fallbackId: Long): TmdbMediaDetails {
        val id = obj.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: fallbackId
        val name = obj.get("name")?.takeIf { !it.isJsonNull }?.asString
            ?: obj.get("original_name")?.takeIf { !it.isJsonNull }?.asString

        val originalName = obj.get("original_name")?.takeIf { !it.isJsonNull }?.asString
        val posterPath = obj.get("poster_path")?.takeIf { !it.isJsonNull }?.asString
        val backdropPath = obj.get("backdrop_path")?.takeIf { !it.isJsonNull }?.asString
        val posterUrl = buildImageUrl(posterPath) ?: buildImageUrl(backdropPath)
        val backdropUrl = buildImageUrl(backdropPath, BACKDROP_SIZE)

        // Episode runtime (array of ints, take first or average, fallback to episode objects)
        var durationMinutes: Int? = null
        val runtimes = obj.optJsonArray("episode_run_time")
        if (runtimes != null && runtimes.size() > 0) {
            val first = runtimes.get(0)?.takeIf { !it.isJsonNull }?.asInt
            if (first != null && first > 0) {
                durationMinutes = first
            }
        }
        if (durationMinutes == null) {
            val lastEpRuntime = obj.optJsonObject("last_episode_to_air")?.get("runtime")?.takeIf { !it.isJsonNull }?.asInt
            if (lastEpRuntime != null && lastEpRuntime > 0) {
                durationMinutes = lastEpRuntime
            }
        }
        if (durationMinutes == null) {
            val nextEpRuntime = obj.optJsonObject("next_episode_to_air")?.get("runtime")?.takeIf { !it.isJsonNull }?.asInt
            if (nextEpRuntime != null && nextEpRuntime > 0) {
                durationMinutes = nextEpRuntime
            }
        }
        if (durationMinutes == null) {
            val directRuntime = obj.get("runtime")?.takeIf { !it.isJsonNull }?.asInt
            if (directRuntime != null && directRuntime > 0) {
                durationMinutes = directRuntime
            }
        }

        val seasonPairs = mutableListOf<Pair<Int, Int>>()
        obj.optJsonArray("seasons")?.forEach { elem ->
            if (elem.isJsonObject) {
                val sObj = elem.asJsonObject
                val sNum = sObj.get("season_number")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                val epCount = sObj.get("episode_count")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                if (sNum > 0) {
                    seasonPairs.add(sNum to epCount.coerceAtLeast(0))
                }
            }
        }
        val rawTotalSeasons = obj.get("number_of_seasons")?.takeIf { !it.isJsonNull }?.asInt
        val maxSeasonNum = maxOf(
            rawTotalSeasons ?: 0,
            seasonPairs.maxOfOrNull { it.first } ?: 0
        )
        val seasonEpisodes = if (seasonPairs.isNotEmpty() && maxSeasonNum > 0) {
            val map = seasonPairs.toMap()
            (1..maxSeasonNum).map { s -> map[s] ?: 0 }.takeIf { list -> list.any { it > 0 } }
        } else null

        val rawTotalEpisodes = obj.get("number_of_episodes")?.takeIf { !it.isJsonNull }?.asInt
        val sumSeasonEpisodes = seasonEpisodes?.sum()?.takeIf { it > 0 }
        val totalEpisodes = when {
            rawTotalEpisodes != null && rawTotalEpisodes > 0 -> {
                if (sumSeasonEpisodes != null && rawTotalEpisodes <= 1 && sumSeasonEpisodes > rawTotalEpisodes) {
                    sumSeasonEpisodes
                } else {
                    rawTotalEpisodes
                }
            }
            sumSeasonEpisodes != null -> sumSeasonEpisodes
            else -> rawTotalEpisodes
        }
        val totalSeasons = maxSeasonNum.takeIf { it > 0 } ?: rawTotalSeasons

        val statusStr = obj.get("status")?.takeIf { !it.isJsonNull }?.asString
        val isAdult = obj.get("adult")?.takeIf { !it.isJsonNull }?.asBoolean ?: false
        val isAiring = statusStr != null && (
                statusStr.equals("Returning Series", ignoreCase = true) ||
                        statusStr.equals("In Production", ignoreCase = true) ||
                        statusStr.equals("Planned", ignoreCase = true)
                )

        val firstAirDateStr = obj.get("first_air_date")?.takeIf { !it.isJsonNull }?.asString
        val lastAirDateStr = obj.get("last_air_date")?.takeIf { !it.isJsonNull }?.asString
            ?: obj.optJsonObject("last_episode_to_air")?.get("air_date")?.takeIf { !it.isJsonNull }?.asString
            ?: obj.optJsonArray("seasons")
                ?.mapNotNull { if (it.isJsonObject) it.asJsonObject else null }
                ?.filter { (it.get("season_number")?.takeIf { s -> !s.isJsonNull }?.asInt ?: 0) > 0 }
                ?.maxByOrNull { it.get("season_number")?.asInt ?: 0 }
                ?.get("air_date")?.takeIf { !it.isJsonNull }?.asString

        val airedStartDate = parseDateString(firstAirDateStr)
        val airedEndDate = if (isAiring) null else parseDateString(lastAirDateStr)

        val voteAvg = obj.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
        val externalScore = voteAvg?.takeIf { it > 0f }

        val overview = obj.get("overview")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }

        // Genres
        val tagList = mutableListOf<String>()
        obj.optJsonArray("genres")?.forEach { elem ->
            if (elem.isJsonObject) {
                val gName = elem.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!gName.isNullOrBlank() && !tagList.contains(gName)) tagList.add(gName)
            }
        }
        val tags = tagList.joinToString(", ").takeIf { it.isNotBlank() }

        // Alternative titles
        val altList = mutableListOf<String>()
        if (!originalName.isNullOrBlank() && !originalName.equals(name, ignoreCase = true)) {
            altList.add(originalName)
        }
        val altTitlesObj = obj.optJsonObject("alternative_titles")
        altTitlesObj?.optJsonArray("results")?.forEach { elem ->
            if (elem.isJsonObject) {
                val t = elem.asJsonObject.get("title")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!t.isNullOrBlank() && !t.equals(name, ignoreCase = true) && !altList.contains(t)) {
                    altList.add(t)
                }
            }
        }
        val alternateTitle = altList.distinct().joinToString("\n").takeIf { it.isNotBlank() }

        // Related recommendations (consolidated single-roundtrip)
        val recList = mutableListOf<RelatedMediaItem>()
        val seenIds = mutableSetOf<Long>()
        seenIds.add(id)

        val recResults = obj.optJsonObject("recommendations")?.optJsonArray("results")
        if (recResults != null) {
            for (i in 0 until recResults.size().coerceAtMost(8)) {
                val rec = recResults.get(i).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                val recId = rec.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                if (seenIds.contains(recId)) continue
                seenIds.add(recId)

                val recTitle = rec.get("name")?.takeIf { !it.isJsonNull }?.asString
                    ?: rec.get("original_name")?.takeIf { !it.isJsonNull }?.asString ?: continue
                val recDate = rec.get("first_air_date")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val recPoster = buildImageUrl(rec.get("poster_path")?.takeIf { !it.isJsonNull }?.asString)
                val recScore = rec.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
                val relYear = recDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

                recList.add(
                    RelatedMediaItem(
                        title = recTitle,
                        relationship = "Recommended",
                        externalId = recId.toString(),
                        externalSource = "TMDB",
                        mediaType = MediaType.SHOW,
                        posterUrl = recPoster,
                        releaseYear = relYear,
                        score = recScore
                    )
                )
            }
        }

        val tvExtIdsObj = obj.optJsonObject("external_ids")
        val tvImdbId = obj.get("imdb_id")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
            ?: tvExtIdsObj?.get("imdb_id")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }

        val rawTvOrigLang = obj.get("original_language")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
            ?: obj.optJsonArray("spoken_languages")?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject?.get("iso_639_1")?.takeIf { !it.isJsonNull }?.asString?.trim()?.ifBlank { null }
        val tvOrigLang = com.lx.tracklist.ui.search.OriginalLanguageRegistry.normalizeToIso6391(rawTvOrigLang)

        // Production companies (Studios)
        val studioList = mutableListOf<String>()
        obj.optJsonArray("production_companies")?.forEach { elem ->
            if (elem.isJsonObject) {
                val compName = elem.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!compName.isNullOrBlank() && !studioList.contains(compName)) {
                    studioList.add(compName)
                }
            }
        }

        // Creators from created_by
        val creatorList = mutableListOf<String>()
        obj.optJsonArray("created_by")?.forEach { elem ->
            if (elem.isJsonObject) {
                val creatorName = elem.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!creatorName.isNullOrBlank() && !creatorList.contains(creatorName)) {
                    creatorList.add(creatorName)
                }
            }
        }

        // Networks (Publishers / Broadcasters)
        val networkList = mutableListOf<String>()
        obj.optJsonArray("networks")?.forEach { elem ->
            if (elem.isJsonObject) {
                val netName = elem.asJsonObject.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()
                if (!netName.isNullOrBlank() && !networkList.contains(netName)) {
                    networkList.add(netName)
                }
            }
        }

        val lastEpObj = obj.optJsonObject("last_episode_to_air")
        val lastEpSeasonNum = lastEpObj?.get("season_number")?.takeIf { !it.isJsonNull }?.asInt
        val lastEpNumInSeason = lastEpObj?.get("episode_number")?.takeIf { !it.isJsonNull }?.asInt
        val cumulativeAiredEpisodes = if (lastEpNumInSeason != null && lastEpNumInSeason > 0) {
            if (lastEpSeasonNum != null && lastEpSeasonNum > 1) {
                val priorSeasonsCount = seasonPairs
                    .filter { (sNum, _) -> sNum in 1 until lastEpSeasonNum }
                    .sumOf { it.second }
                priorSeasonsCount + lastEpNumInSeason
            } else {
                lastEpNumInSeason
            }
        } else if (isAiring) {
            rawTotalEpisodes
        } else {
            null
        }

        val nextEpObj = obj.optJsonObject("next_episode_to_air")
        val nextAirDateStr = nextEpObj?.get("air_date")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val nextAiringEpoch = if (!nextAirDateStr.isNullOrBlank()) {
            parseDateString(nextAirDateStr)
        } else {
            null
        }

        return TmdbMediaDetails(
            tmdbId = id,
            title = name,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            durationMinutes = durationMinutes,
            totalEpisodes = totalEpisodes,
            totalSeasons = totalSeasons,
            seasonEpisodes = seasonEpisodes,
            alternateTitle = alternateTitle,
            airedStartDate = airedStartDate,
            airedEndDate = airedEndDate,
            tags = tags,
            synopsis = overview,
            isAiring = isAiring,
            externalScore = externalScore,
            externalScoreSource = if (externalScore != null) ExternalSources.TMDB else null,
            type = "TV",
            imdbId = tvImdbId,
            sourceProvider = "TMDB",
            originalLanguage = tvOrigLang,
            relatedItems = recList.takeIf { it.isNotEmpty() },
            studios = studioList,
            publishers = networkList,
            airedEpisodes = cumulativeAiredEpisodes,
            nextAiringEpoch = nextAiringEpoch,
            creators = creatorList,
            isAdult = isAdult
        )
    }

    fun parseDateString(dateStr: String?): Long? {
        if (dateStr.isNullOrBlank() || dateStr.startsWith("0000")) return null
        val clean = dateStr.trim()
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

    fun fetchRelatedEntries(
        tmdbId: Long,
        isTv: Boolean,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<RelatedMediaItem>> = withFallback(baseUrl) { activeBaseUrl ->
        fetchRelatedEntriesInternal(tmdbId, isTv, context, activeBaseUrl)
    }

    private fun fetchRelatedEntriesInternal(
        tmdbId: Long,
        isTv: Boolean,
        context: Context? = null,
        baseUrl: String = DEFAULT_BASE_URL
    ): Result<List<RelatedMediaItem>> {
        val token = TmdbConfig.getAccessToken(context)
        if (token.isBlank()) {
            return Result.failure(TmdbAuthException("TMDB token not configured"))
        }

        val list = mutableListOf<RelatedMediaItem>()
        val seenIds = mutableSetOf<Long>()
        seenIds.add(tmdbId)

        return try {
            if (!isTv) {
                val movieEndpoint = "${baseUrl.trimEnd('/')}/movie/$tmdbId?append_to_response=recommendations"
                val request = buildRequest(movieEndpoint, token)
                val response = okHttpClient.newCall(request).execute()
                val body = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    val root = gson.fromJson(body, JsonObject::class.java)
                    val currentReleaseDate = root.get("release_date")?.takeIf { !it.isJsonNull }?.asString ?: ""

                    // Check collection (sequels / prequels in franchise)
                    val collectionObj = root.optJsonObject("belongs_to_collection")
                    val collectionId = collectionObj?.get("id")?.takeIf { !it.isJsonNull }?.asLong
                    if (collectionId != null) {
                        val collectionEndpoint = "${baseUrl.trimEnd('/')}/collection/$collectionId"
                        val colReq = buildRequest(collectionEndpoint, token)
                        val colResp = okHttpClient.newCall(colReq).execute()
                        val colBody = colResp.body?.string() ?: ""
                        if (colResp.isSuccessful) {
                            val colJson = gson.fromJson(colBody, JsonObject::class.java)
                            val parts = colJson?.optJsonArray("parts")
                            if (parts != null) {
                                for (i in 0 until parts.size()) {
                                    val part = parts.get(i).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                                    val partId = part.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                                    if (seenIds.contains(partId)) continue
                                    seenIds.add(partId)

                                    val partTitle = part.get("title")?.takeIf { !it.isJsonNull }?.asString ?: continue
                                    val partDate = part.get("release_date")?.takeIf { !it.isJsonNull }?.asString ?: ""
                                    val partPoster = buildImageUrl(part.get("poster_path")?.takeIf { !it.isJsonNull }?.asString)
                                    val partScore = part.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
                                    val relYear = partDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

                                    val relationship = if (partDate.isNotBlank() && currentReleaseDate.isNotBlank()) {
                                        if (partDate > currentReleaseDate) "Sequel" else "Prequel"
                                    } else {
                                        "Part of Series"
                                    }

                                    list.add(
                                        RelatedMediaItem(
                                            title = partTitle,
                                            relationship = relationship,
                                            externalId = partId.toString(),
                                            externalSource = "TMDB",
                                            mediaType = MediaType.MOVIE,
                                            posterUrl = partPoster,
                                            releaseYear = relYear,
                                            score = partScore
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Also recommendations
                    val recResults = root.optJsonObject("recommendations")?.optJsonArray("results")
                    if (recResults != null) {
                        for (i in 0 until recResults.size().coerceAtMost(6)) {
                            val rec = recResults.get(i).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                            val recId = rec.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                            if (seenIds.contains(recId)) continue
                            seenIds.add(recId)

                            val recTitle = rec.get("title")?.takeIf { !it.isJsonNull }?.asString ?: continue
                            val recDate = rec.get("release_date")?.takeIf { !it.isJsonNull }?.asString ?: ""
                            val recPoster = buildImageUrl(rec.get("poster_path")?.takeIf { !it.isJsonNull }?.asString)
                            val recScore = rec.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
                            val relYear = recDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

                            list.add(
                                RelatedMediaItem(
                                    title = recTitle,
                                    relationship = "Recommended",
                                    externalId = recId.toString(),
                                    externalSource = "TMDB",
                                    mediaType = MediaType.MOVIE,
                                    posterUrl = recPoster,
                                    releaseYear = relYear,
                                    score = recScore
                                )
                            )
                        }
                    }
                }
            } else {
                // TV recommendations
                val tvEndpoint = "${baseUrl.trimEnd('/')}/tv/$tmdbId?append_to_response=recommendations"
                val request = buildRequest(tvEndpoint, token)
                val response = okHttpClient.newCall(request).execute()
                val body = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    val root = gson.fromJson(body, JsonObject::class.java)
                    val recResults = root?.optJsonObject("recommendations")?.optJsonArray("results")
                    if (recResults != null) {
                        for (i in 0 until recResults.size().coerceAtMost(6)) {
                            val rec = recResults.get(i).takeIf { it.isJsonObject }?.asJsonObject ?: continue
                            val recId = rec.get("id")?.takeIf { !it.isJsonNull }?.asLong ?: continue
                            if (seenIds.contains(recId)) continue
                            seenIds.add(recId)

                            val recTitle = rec.get("name")?.takeIf { !it.isJsonNull }?.asString
                                ?: rec.get("original_name")?.takeIf { !it.isJsonNull }?.asString ?: continue
                            val recDate = rec.get("first_air_date")?.takeIf { !it.isJsonNull }?.asString ?: ""
                            val recPoster = buildImageUrl(rec.get("poster_path")?.takeIf { !it.isJsonNull }?.asString)
                            val recScore = rec.get("vote_average")?.takeIf { !it.isJsonNull }?.asFloat
                            val relYear = recDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

                            list.add(
                                RelatedMediaItem(
                                    title = recTitle,
                                    relationship = "Recommended",
                                    externalId = recId.toString(),
                                    externalSource = "TMDB",
                                    mediaType = MediaType.SHOW,
                                    posterUrl = recPoster,
                                    releaseYear = relYear,
                                    score = recScore
                                )
                            )
                        }
                    }
                }
            }
            Result.success(list)
        } catch (e: Exception) {
            Log.w(TAG, "Exception fetching TMDB related entries for #$tmdbId", e)
            Result.failure(e)
        }
    }
}

class TmdbRateLimitException(message: String) : Exception(message)
class TmdbNotFoundException(message: String) : Exception(message)
class TmdbAuthException(message: String) : Exception(message)

