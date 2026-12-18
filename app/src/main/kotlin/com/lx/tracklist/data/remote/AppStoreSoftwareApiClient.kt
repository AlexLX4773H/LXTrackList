package com.lx.tracklist.data.remote

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

enum class AppStoreEntity(val param: String, val platform: String) {
    IOS("software", "iOS"),
    MAC("desktopSoftware", "macOS")
}

data class AppStoreApp(
    val trackId: String,
    val name: String,
    val developer: String?,
    val description: String?,
    val artworkUrl: String?,
    val genres: List<String>,
    val rating: Float?,
    val ratingCount: Int,
    val version: String?,
    val releaseDateMillis: Long?,
    val price: Double?,
    val viewUrl: String?,
    val sellerUrl: String?,
    val platforms: List<String>
)

object AppStoreSoftwareApiClient {
    private const val SEARCH_BASE = "https://itunes.apple.com/search"
    private const val LOOKUP_BASE = "https://itunes.apple.com/lookup"

    private val httpClient = TmdbDnsHelper.newClientBuilder()
        .addInterceptor(HostRateLimitInterceptor())
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    internal fun buildSearchUrl(query: String, entity: AppStoreEntity, limit: Int = 5): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return "$SEARCH_BASE?term=$encoded&media=software&entity=${entity.param}&limit=$limit&country=us"
    }

    internal fun buildLookupUrl(trackId: String): String {
        val encoded = URLEncoder.encode(trackId.trim(), "UTF-8")
        return "$LOOKUP_BASE?id=$encoded&country=us"
    }

    internal fun parseResults(json: String, entity: AppStoreEntity?): List<AppStoreApp> {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val arr = root.getAsJsonArray("results") ?: return emptyList()
            arr.mapNotNull { elem ->
                val obj = elem.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val trackId = obj.stringOrNull("trackId") ?: return@mapNotNull null
                val name = obj.stringOrNull("trackName") ?: return@mapNotNull null
                val developer = obj.stringOrNull("sellerName") ?: obj.stringOrNull("artistName")
                val description = obj.stringOrNull("description")
                val artworkUrl = obj.stringOrNull("artworkUrl512") ?: obj.stringOrNull("artworkUrl100")

                val genres = obj.getAsJsonArray("genres")
                    ?.mapNotNull { g -> g.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotBlank() } }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOfNotNull(obj.stringOrNull("primaryGenreName"))

                val rating = obj.get("averageUserRating")?.takeIf { it.isJsonPrimitive }?.asFloat
                val ratingCount = obj.get("userRatingCount")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
                val version = obj.stringOrNull("version")
                val releaseDateMillis = parseIsoInstantMillis(obj.stringOrNull("releaseDate"))
                val price = obj.get("price")?.takeIf { it.isJsonPrimitive }?.asDouble
                val viewUrl = obj.stringOrNull("trackViewUrl")
                val sellerUrl = obj.stringOrNull("sellerUrl")

                val supportedDevices = obj.getAsJsonArray("supportedDevices")
                    ?.mapNotNull { d -> d.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotBlank() } }
                    ?: emptyList()
                val kind = obj.stringOrNull("kind")
                val platforms = resolvePlatforms(entity, supportedDevices, kind)

                AppStoreApp(
                    trackId = trackId,
                    name = name,
                    developer = developer,
                    description = description,
                    artworkUrl = artworkUrl,
                    genres = genres,
                    rating = rating,
                    ratingCount = ratingCount,
                    version = version,
                    releaseDateMillis = releaseDateMillis,
                    price = price,
                    viewUrl = viewUrl,
                    sellerUrl = sellerUrl,
                    platforms = platforms
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun search(
        query: String,
        limit: Int = 5,
        beforeRequest: (suspend () -> Unit)? = null
    ): Result<List<AppStoreApp>> {
        if (query.isBlank()) return Result.success(emptyList())
        return withContext(Dispatchers.IO) {
            var iosError: Throwable? = null
            var macError: Throwable? = null
            val iosList = try {
                beforeRequest?.invoke()
                val body = executeGet(buildSearchUrl(query, AppStoreEntity.IOS, limit))
                parseResults(body, AppStoreEntity.IOS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                iosError = e
                null
            }
            val macList = try {
                beforeRequest?.invoke()
                val body = executeGet(buildSearchUrl(query, AppStoreEntity.MAC, limit))
                parseResults(body, AppStoreEntity.MAC)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                macError = e
                null
            }

            if (iosList == null && macList == null) {
                return@withContext Result.failure(iosError ?: macError ?: IOException("App Store search failed"))
            }

            val mergedById = LinkedHashMap<String, AppStoreApp>()
            for (app in (iosList.orEmpty() + macList.orEmpty())) {
                val existing = mergedById[app.trackId]
                if (existing == null) {
                    mergedById[app.trackId] = app
                } else {
                    mergedById[app.trackId] = existing.copy(
                        platforms = (existing.platforms + app.platforms).distinct()
                    )
                }
            }
            Result.success(mergedById.values.toList())
        }
    }

    suspend fun lookup(
        trackId: String,
        beforeRequest: (suspend () -> Unit)? = null
    ): Result<AppStoreApp?> {
        val clean = trackId.trim()
        if (clean.isEmpty()) return Result.success(null)
        return withContext(Dispatchers.IO) {
            try {
                beforeRequest?.invoke()
                val body = executeGet(buildLookupUrl(clean))
                Result.success(parseResults(body, entity = null).firstOrNull())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", TmdbDnsHelper.USER_AGENT)
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} from itunes.apple.com")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun resolvePlatforms(
        entity: AppStoreEntity?,
        supportedDevices: List<String>,
        kind: String?
    ): List<String> {
        val list = mutableListOf<String>()
        if (entity != null) {
            list.add(entity.platform)
        } else {
            if (supportedDevices.any { it.startsWith("iPhone", ignoreCase = true) || it.startsWith("iPod", ignoreCase = true) } ||
                kind.equals("software", ignoreCase = true)
            ) {
                list.add("iOS")
            }
            if (supportedDevices.any { it.equals("MacDesktop", ignoreCase = true) || it.startsWith("Mac", ignoreCase = true) } ||
                kind.equals("mac-software", ignoreCase = true)
            ) {
                list.add("macOS")
            }
        }
        if (supportedDevices.any { it.startsWith("iPad", ignoreCase = true) }) {
            list.add("iPadOS")
        }
        return list.distinct()
    }

    private fun parseIsoInstantMillis(raw: String?): Long? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(clean)?.time?.let { return it }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotBlank() }
}
