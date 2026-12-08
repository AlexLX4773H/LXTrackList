package com.lx.tracklist.data.remote.mal

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanMediaDetails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.lx.tracklist.data.remote.HostRateLimitInterceptor
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

object MalApiClient {

    private const val TAG = "MalApiClient"
    private const val BASE_URL = "https://api.myanimelist.net/v2"
    private const val ANIME_FACTS_FIELDS =
        "num_episodes,status,start_date,end_date,media_type,nsfw,rating,broadcast,mean,average_episode_duration,main_picture"

    private val httpClient = com.lx.tracklist.data.remote.TmdbDnsHelper.newClientBuilder()
        .addInterceptor(HostRateLimitInterceptor())
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** For requests made with the app's client ID instead of a profile's token. */
    internal var factsHttpClient: OkHttpClient = httpClient

    private val gson = Gson()

    /**
     * MAL's own facts for anime [malId] (episodes, status, dates, broadcast, rating), read with
     * the app's [clientId] alone, so no profile has to be connected to MAL. Builds without a
     * client ID get a failure and send nothing.
     */
    fun fetchAnimeFactsByClientId(
        malId: Long,
        clientId: String = MalAuthManager.getClientId()
    ): Result<JikanMediaDetails> {
        val id = clientId.trim()
        if (id.isEmpty()) return Result.failure(IllegalStateException("No MAL client ID in this build"))
        return runCatching {
            val request = Request.Builder()
                .url("$BASE_URL/anime/$malId?fields=$ANIME_FACTS_FIELDS")
                .header("X-MAL-CLIENT-ID", id)
                .get()
                .build()
            factsHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("MAL API HTTP ${response.code} for anime #$malId")
                parseAnimeFacts(response.body?.string().orEmpty(), malId)
            }
        }
    }

    /**
     * The poster of MAL anime or manga [malId], read with the app's [clientId] alone. MAL's API
     * gives an 18+ title's real picture, where its page and Jikan show guests the site icon.
     * Succeeds with null when MAL has no picture.
     */
    fun fetchMainPictureByClientId(
        malId: Long,
        isManga: Boolean,
        clientId: String = MalAuthManager.getClientId()
    ): Result<String?> {
        val id = clientId.trim()
        if (id.isEmpty()) return Result.failure(IllegalStateException("No MAL client ID in this build"))
        val type = if (isManga) "manga" else "anime"
        return runCatching {
            val request = Request.Builder()
                .url("$BASE_URL/$type/$malId?fields=main_picture")
                .header("X-MAL-CLIENT-ID", id)
                .get()
                .build()
            factsHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("MAL API HTTP ${response.code} for $type #$malId")
                parseMainPicture(response.body?.string().orEmpty())
            }
        }
    }

    internal fun parseMainPicture(json: String): String? {
        val picture = gson.fromJson(json, MalMainPictureResponse::class.java)?.mainPicture
        return PlaceholderCovers.realPosterOrNull(picture?.large ?: picture?.medium)
    }

    internal fun parseAnimeFacts(json: String, malId: Long): JikanMediaDetails {
        val node = gson.fromJson(json, MalAnimeFactsResponse::class.java)
        val resolvedId = node.id?.takeIf { it > 0 } ?: malId
        val type = node.mediaType?.trim()?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) }
            ?.let(::displayMediaType)
        val isAiring = node.status?.equals("currently_airing", ignoreCase = true)
        val totalEpisodes = node.numEpisodes?.takeIf { it > 0 }
        val start = parseMalDateToMillis(node.startDate)
        val broadcast = node.broadcast?.let(::formatBroadcast)
        val schedule = JikanApiClient.airingSchedule(
            isAiring = isAiring == true,
            type = type,
            broadcastTime = broadcast,
            airedStartDate = start,
            totalEpisodes = totalEpisodes
        )
        val score = node.mean?.takeIf { it > 0f }
        return JikanMediaDetails(
            malId = resolvedId,
            title = node.title,
            posterUrl = PlaceholderCovers.realPosterOrNull(node.mainPicture?.large ?: node.mainPicture?.medium),
            durationMinutes = node.averageEpisodeDuration?.takeIf { it > 0 }?.let { ((it + 30) / 60).coerceAtLeast(1) },
            totalEpisodes = totalEpisodes,
            airedStartDate = start,
            airedEndDate = parseMalDateToMillis(node.endDate),
            isAiring = isAiring,
            externalScore = score,
            externalScoreSource = score?.let { ExternalSources.MAL },
            type = type,
            sourceProvider = ExternalSources.MAL,
            url = "https://myanimelist.net/anime/$resolvedId",
            airedEpisodes = schedule.airedEpisodes,
            broadcastTime = broadcast,
            nextAiringEpoch = schedule.nextAiringEpoch,
            isAdult = node.nsfw.equals("black", ignoreCase = true) || node.rating.equals("rx", ignoreCase = true)
        )
    }

    /** "ova" → "OVA", "movie" → "Movie", "tv_special" → "TV Special", as Jikan spells them. */
    private fun displayMediaType(raw: String): String =
        raw.split('_').joinToString(" ") { part ->
            if (part.length <= 3) part.uppercase(Locale.ROOT)
            else part.replaceFirstChar { it.titlecase(Locale.ROOT) }
        }

    /** "Sundays at 23:00 (JST)", the form Jikan and the MAL page use. MAL broadcasts in JST. */
    private fun formatBroadcast(broadcast: MalBroadcast): String? {
        val day = broadcast.dayOfTheWeek?.trim()?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() && it != "other" } ?: return null
        val time = broadcast.startTime?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return "${day.replaceFirstChar { it.titlecase(Locale.ROOT) }}s at $time (JST)"
    }

    /**
     * Executes an authenticated request with automatic 401 token refresh and retry.
     */
    private suspend fun executeWithAuth(
        context: Context,
        userId: Long,
        requestBuilder: (token: String) -> Request
    ): Result<Response> = withContext(Dispatchers.IO) {
        val initialToken = MalAuthManager.getValidAccessToken(context, userId)
            ?: return@withContext Result.failure(IllegalStateException("User $userId is not connected to MAL"))

        var request = requestBuilder(initialToken)
        try {
            var response = httpClient.newCall(request).execute()

            // If unauthorized (401), try refreshing token once and retry
            if (response.code == 401) {
                response.close()
                Log.d(TAG, "401 received from MAL. Attempting proactive token refresh...")
                val refreshResult = MalAuthManager.refreshAccessToken(context, userId)
                if (refreshResult.isSuccess) {
                    val newToken = refreshResult.getOrThrow()
                    request = requestBuilder(newToken)
                    response = httpClient.newCall(request).execute()
                } else {
                    return@withContext Result.failure(
                        Exception("MAL session expired. Please re-authenticate in Settings.")
                    )
                }
            }

            Result.success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Network exception during MAL request", e)
            Result.failure(e)
        }
    }

    /**
     * Update Anime status, episodes watched, score, and rewatch count.
     */
    suspend fun updateAnimeStatus(
        context: Context,
        userId: Long,
        malAnimeId: Long,
        status: String?,
        numWatchedEpisodes: Int?,
        score: Int?,
        isRewatching: Boolean? = null,
        numTimesRewatched: Int? = null
    ): Result<MalAnimeListStatus> = withContext(Dispatchers.IO) {
        val formBuilder = FormBody.Builder()
        status?.let { formBuilder.add("status", it) }
        numWatchedEpisodes?.let { formBuilder.add("num_watched_episodes", it.toString()) }
        score?.let { formBuilder.add("score", it.toString()) }
        isRewatching?.let { formBuilder.add("is_rewatching", it.toString()) }
        numTimesRewatched?.let { formBuilder.add("num_times_rewatched", it.toString()) }

        val formBody = formBuilder.build()

        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url("$BASE_URL/anime/$malAnimeId/my_list_status")
                .header("Authorization", "Bearer $token")
                .patch(formBody)
                .build()
        }

        result.mapCatching { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body.isNullOrBlank()) {
                throw IOException("MAL anime status update failed: HTTP ${response.code} ($body)")
            }
            gson.fromJson(body, MalAnimeListStatus::class.java)
        }
    }

    /**
     * Update Manga status, chapters/volumes read, score, and reread count.
     */
    suspend fun updateMangaStatus(
        context: Context,
        userId: Long,
        malMangaId: Long,
        status: String?,
        numVolumesRead: Int?,
        numChaptersRead: Int?,
        score: Int?,
        isRereading: Boolean? = null,
        numTimesReread: Int? = null
    ): Result<MalMangaListStatus> = withContext(Dispatchers.IO) {
        val formBuilder = FormBody.Builder()
        status?.let { formBuilder.add("status", it) }
        numVolumesRead?.let { formBuilder.add("num_volumes_read", it.toString()) }
        numChaptersRead?.let { formBuilder.add("num_chapters_read", it.toString()) }
        score?.let { formBuilder.add("score", it.toString()) }
        isRereading?.let { formBuilder.add("is_rereading", it.toString()) }
        numTimesReread?.let { formBuilder.add("num_times_reread", it.toString()) }

        val formBody = formBuilder.build()

        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url("$BASE_URL/manga/$malMangaId/my_list_status")
                .header("Authorization", "Bearer $token")
                .patch(formBody)
                .build()
        }

        result.mapCatching { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body.isNullOrBlank()) {
                throw IOException("MAL manga status update failed: HTTP ${response.code} ($body)")
            }
            gson.fromJson(body, MalMangaListStatus::class.java)
        }
    }

    /**
     * Delete an anime entry from the user's MAL list.
     */
    suspend fun deleteAnimeStatus(
        context: Context,
        userId: Long,
        malAnimeId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url("$BASE_URL/anime/$malAnimeId/my_list_status")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
        }

        result.mapCatching { response ->
            if (!response.isSuccessful && response.code != 404) {
                throw IOException("Failed to delete anime from MAL: HTTP ${response.code}")
            }
            Unit
        }
    }

    /**
     * Delete a manga entry from the user's MAL list.
     */
    suspend fun deleteMangaStatus(
        context: Context,
        userId: Long,
        malMangaId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url("$BASE_URL/manga/$malMangaId/my_list_status")
                .header("Authorization", "Bearer $token")
                .delete()
                .build()
        }

        result.mapCatching { response ->
            if (!response.isSuccessful && response.code != 404) {
                throw IOException("Failed to delete manga from MAL: HTTP ${response.code}")
            }
            Unit
        }
    }

    /**
     * Fetch user's anime list with paging.
     */
    suspend fun getUserAnimeList(
        context: Context,
        userId: Long,
        status: String? = null,
        offset: Int = 0,
        limit: Int = 100
    ): Result<MalAnimeListResponse> = withContext(Dispatchers.IO) {
        val fields = "list_status{num_episodes_watched,score,status,is_rewatching,num_times_rewatched,updated_at}," +
                     "num_episodes,start_date,end_date,alternative_titles,genres,synopsis,mean," +
                     "media_type,studios,average_episode_duration,status"

        var url = "$BASE_URL/users/@me/animelist?fields=$fields&limit=$limit&offset=$offset&nsfw=true"
        if (!status.isNullOrBlank()) {
            url += "&status=$status"
        }

        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        }

        result.mapCatching { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body.isNullOrBlank()) {
                throw IOException("Failed to fetch MAL anime list: HTTP ${response.code}")
            }
            gson.fromJson(body, MalAnimeListResponse::class.java)
        }
    }

    /**
     * Fetch user's manga list with paging.
     */
    suspend fun getUserMangaList(
        context: Context,
        userId: Long,
        status: String? = null,
        offset: Int = 0,
        limit: Int = 100
    ): Result<MalMangaListResponse> = withContext(Dispatchers.IO) {
        val fields = "list_status{num_volumes_read,num_chapters_read,score,status,is_rereading,num_times_reread,updated_at}," +
                     "num_volumes,num_chapters,start_date,end_date,alternative_titles,genres,synopsis,mean," +
                     "media_type,authors{first_name,last_name},status"

        var url = "$BASE_URL/users/@me/mangalist?fields=$fields&limit=$limit&offset=$offset&nsfw=true"
        if (!status.isNullOrBlank()) {
            url += "&status=$status"
        }

        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        }

        result.mapCatching { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body.isNullOrBlank()) {
                throw IOException("Failed to fetch MAL manga list: HTTP ${response.code}")
            }
            gson.fromJson(body, MalMangaListResponse::class.java)
        }
    }

    /**
     * Fetch user's status for a specific anime from MyAnimeList.
     */
    suspend fun getAnimeUserStatus(
        context: Context,
        userId: Long,
        malAnimeId: Long
    ): Result<MalAnimeDetailsResponse> = withContext(Dispatchers.IO) {
        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url("$BASE_URL/anime/$malAnimeId?fields=my_list_status,num_episodes")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        }

        result.mapCatching { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body.isNullOrBlank()) {
                throw IOException("Failed to fetch MAL anime status: HTTP ${response.code}")
            }
            gson.fromJson(body, MalAnimeDetailsResponse::class.java)
        }
    }

    /**
     * Fetch user's status for a specific manga from MyAnimeList.
     */
    suspend fun getMangaUserStatus(
        context: Context,
        userId: Long,
        malMangaId: Long
    ): Result<MalMangaDetailsResponse> = withContext(Dispatchers.IO) {
        val result = executeWithAuth(context, userId) { token ->
            Request.Builder()
                .url("$BASE_URL/manga/$malMangaId?fields=my_list_status,num_volumes,num_chapters")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        }

        result.mapCatching { response ->
            val body = response.body?.string()
            if (!response.isSuccessful || body.isNullOrBlank()) {
                throw IOException("Failed to fetch MAL manga status: HTTP ${response.code}")
            }
            gson.fromJson(body, MalMangaDetailsResponse::class.java)
        }
    }
}

