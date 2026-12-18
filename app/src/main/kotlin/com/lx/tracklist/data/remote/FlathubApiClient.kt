package com.lx.tracklist.data.remote

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class FlathubApp(
    val appId: String,
    val name: String,
    val summary: String?,
    val description: String?,
    val developerName: String?,
    val license: String?,
    val isFreeLicense: Boolean,
    val iconUrl: String?,
    val categories: List<String>,
    val homepageUrl: String?,
    val latestVersion: String?,
    /** Installs over the last month, from search hits; `null` for app details. */
    val installsLastMonth: Long? = null
)

object FlathubApiClient {
    private const val BASE_URL = "https://flathub.org/api/v2"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient = TmdbDnsHelper.newClientBuilder()
        .addInterceptor(HostRateLimitInterceptor())
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    internal fun buildSearchBody(query: String, hits: Int = 10): String {
        val obj = JsonObject()
        obj.addProperty("query", query.trim())
        obj.addProperty("hits_per_page", hits)
        obj.addProperty("page", 1)
        return obj.toString()
    }

    internal fun parseSearchHits(json: String): List<FlathubApp> {
        return try {
            val root = JsonParser.parseString(json).takeIf { it.isJsonObject }?.asJsonObject ?: return emptyList()
            val hits = root.get("hits")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
            hits.mapNotNull { elem ->
                try {
                    elem?.takeIf { it.isJsonObject }?.asJsonObject?.let(::parseAppObject)
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseAppstream(json: String): FlathubApp? {
        return try {
            val obj = JsonParser.parseString(json).takeIf { it.isJsonObject }?.asJsonObject ?: return null
            parseAppObject(obj)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseAppObject(obj: JsonObject): FlathubApp? {
        val appId = obj.stringOrNull("app_id") ?: obj.stringOrNull("id") ?: return null
        val name = obj.stringOrNull("name") ?: return null
        val summary = obj.stringOrNull("summary")
        val rawDesc = obj.stringOrNull("description")
        val description = rawDesc?.let(::htmlToPlainText)?.takeIf { it.isNotBlank() }
        val developerName = obj.stringOrNull("developer_name")
        val license = obj.stringOrNull("project_license") ?: obj.stringOrNull("license")
        val isFreeLicense = obj.get("is_free_license")
            ?.takeIf { it.isJsonPrimitive }
            ?.asBoolean
            ?: false

        val largestIcon = obj.arrayOrNull("icons")
            ?.mapNotNull { elem ->
                val iconObj = elem.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val url = iconObj.stringOrNull("url") ?: return@mapNotNull null
                val width = iconObj.get("width")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt ?: 0
                width to url
            }
            ?.maxByOrNull { it.first }
            ?.second
        val iconUrl = largestIcon ?: obj.stringOrNull("icon")

        val seenCategories = HashSet<String>()
        val categories = (obj.stringList("categories") + obj.stringList("main_categories") + obj.stringList("sub_categories"))
            .map(::humanizeCategory)
            .filter { it.isNotBlank() && seenCategories.add(it.lowercase(Locale.ROOT)) }

        val homepageUrl = obj.objectOrNull("urls")?.stringOrNull("homepage")

        val releases = obj.arrayOrNull("releases")
            ?.mapNotNull { elem ->
                val rel = elem.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val version = rel.stringOrNull("version") ?: return@mapNotNull null
                val type = rel.stringOrNull("type")
                type to version
            }
            ?: emptyList()
        val latestVersion = releases.firstOrNull { it.first.equals("stable", ignoreCase = true) }?.second
            ?: releases.firstOrNull()?.second

        return FlathubApp(
            appId = appId,
            name = name,
            summary = summary,
            description = description,
            developerName = developerName,
            license = license,
            isFreeLicense = isFreeLicense,
            iconUrl = iconUrl,
            categories = categories,
            homepageUrl = homepageUrl,
            latestVersion = latestVersion,
            installsLastMonth = obj.get("installs_last_month")
                ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
                ?.asLong
        )
    }

    internal fun htmlToPlainText(html: String): String {
        if (html.isBlank()) return ""
        var text = html
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n\n")
            .replace(Regex("(?i)<p(?:\\s[^>]*)?>"), "\n")
            .replace(Regex("(?i)</?(?:ul|ol)(?:\\s[^>]*)?>"), "\n")
            .replace(Regex("(?i)<li(?:\\s[^>]*)?>"), "\n• ")
            .replace(Regex("(?i)</li>"), "")
            .replace(Regex("<[^>]+>"), "")
        text = decodeHtmlEntities(text)
        return text.lines()
            .map { it.trim() }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    internal fun humanizeCategory(raw: String): String =
        raw.trim()
            .replace(Regex("^(\\d+)([A-Z][a-z])"), "$1 $2")
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")
            .replace(Regex("\\s+"), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

    suspend fun searchApps(query: String, limit: Int = 10): Result<List<FlathubApp>> {
        if (query.isBlank()) return Result.success(emptyList())
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("$BASE_URL/search?locale=en")
                    .post(buildSearchBody(query, limit).toRequestBody(JSON_MEDIA_TYPE))
                    .header("User-Agent", TmdbDnsHelper.USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} from flathub.org")
                    }
                    val body = response.body?.string().orEmpty()
                    Result.success(parseSearchHits(body))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getApp(appId: String): Result<FlathubApp?> {
        val clean = appId.trim()
        if (clean.isEmpty()) return Result.success(null)
        return withContext(Dispatchers.IO) {
            try {
                val encodedId = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
                val request = Request.Builder()
                    .url("$BASE_URL/appstream/$encodedId?locale=en")
                    .header("User-Agent", TmdbDnsHelper.USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        return@withContext Result.success(null)
                    }
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} from flathub.org")
                    }
                    val body = response.body?.string().orEmpty()
                    Result.success(parseAppstream(body))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun decodeHtmlEntities(input: String): String =
        input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotBlank() }

    private fun JsonObject.arrayOrNull(key: String) =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.objectOrNull(key: String) =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.stringList(key: String): List<String> {
        return try {
            val elem = get(key) ?: return emptyList()
            when {
                elem.isJsonNull -> emptyList()
                elem.isJsonArray -> elem.asJsonArray.mapNotNull { item ->
                    item?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                        ?.asString?.trim()?.takeIf { it.isNotBlank() }
                }
                elem.isJsonPrimitive && elem.asJsonPrimitive.isString -> {
                    listOfNotNull(elem.asString.trim().takeIf { it.isNotBlank() })
                }
                else -> emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
