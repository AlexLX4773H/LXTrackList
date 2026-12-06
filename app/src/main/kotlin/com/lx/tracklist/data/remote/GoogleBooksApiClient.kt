package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import androidx.core.text.HtmlCompat
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

object GoogleBooksApiClient {

    private const val TAG = "GoogleBooksApiClient"
    private const val BASE_URL = "https://www.googleapis.com/books/v1/volumes"
    private val USER_AGENT: String get() = TmdbDnsHelper.USER_AGENT
    private const val FIELDS_PROJECTION = "&fields=items(id,volumeInfo(title,subtitle,authors,publisher,publishedDate,description,pageCount,printedPageCount,categories,imageLinks,industryIdentifiers,averageRating,language,infoLink))"
    private const val SINGLE_VOLUME_FIELDS_PROJECTION = "id,volumeInfo(title,subtitle,authors,publisher,publishedDate,description,pageCount,printedPageCount,categories,imageLinks,industryIdentifiers,averageRating,language,infoLink)"
    private val gson = Gson()

    private val okHttpClient = TmdbDnsHelper.newClientBuilder()
        .addInterceptor(HostRateLimitInterceptor())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun discoverBooks(
        subject: String? = null,
        startYear: Int? = null,
        endYear: Int? = null,
        search: String? = null,
        orderBy: String = "relevance",
        startIndex: Int = 0,
        limit: Int = 20,
        originalLanguage: String? = null,
        adultMode: com.lx.tracklist.ui.search.AdultMode = com.lx.tracklist.ui.search.AdultMode.OFF,
        context: Context? = null
    ): Result<List<BookDetails>> {
        val queryParts = mutableListOf<String>()
        if (!search.isNullOrBlank()) {
            queryParts.add(search.trim())
        }
        if (!subject.isNullOrBlank()) {
            queryParts.add("subject:$subject")
        }
        val qVal = when {
            queryParts.isNotEmpty() -> queryParts.joinToString(" ")
            !originalLanguage.isNullOrBlank() -> {
                val opt = com.lx.tracklist.ui.search.OriginalLanguageRegistry.findByCode(originalLanguage)
                val langQuery = listOfNotNull(opt?.displayName, opt?.nativeName).joinToString(" ").trim()
                if (langQuery.isNotBlank()) langQuery else "books"
            }
            else -> "subject:fiction"
        }
        val encodedQuery = URLEncoder.encode(qVal, "UTF-8")
        val clampedLimit = limit.coerceIn(1, 40)
        val apiKey = GoogleBooksConfig.getApiKey(context)
        val keyParam = if (apiKey.isNotBlank()) "&key=$apiKey" else ""
        val langParam = if (!originalLanguage.isNullOrBlank()) "&langRestrict=${originalLanguage.lowercase(java.util.Locale.ROOT)}" else ""
        val maturityParam = if (adultMode == com.lx.tracklist.ui.search.AdultMode.OFF) "&maxAllowedMaturityRating=not-mature" else ""
        val endpoint = "$BASE_URL?q=$encodedQuery&orderBy=$orderBy&startIndex=$startIndex&maxResults=$clampedLimit$keyParam$langParam$maturityParam$FIELDS_PROJECTION"

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string().orEmpty()

            if (code == 429) {
                Log.w(TAG, "Google Books discover rate limited HTTP 429: ${bodyString.take(150)}")
                return Result.failure(RateLimitException("Google Books HTTP 429: ${bodyString.take(150)}"))
            }
            if (!response.isSuccessful) {
                Log.w(TAG, "Google Books discover failed HTTP $code: ${bodyString.take(150)}")
                return Result.failure(Exception("Google Books HTTP $code: ${bodyString.take(150)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val itemsArray = rootObj?.getAsJsonArray("items")
                ?: return Result.success(emptyList())

            val results = mutableListOf<BookDetails>()
            for (i in 0 until itemsArray.size()) {
                val itemElem = itemsArray.get(i)
                if (itemElem.isJsonObject) {
                    try {
                        parseVolumeItem(itemElem.asJsonObject, originalLanguage)?.let { results.add(it) }
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing Google Books item at $i", e)
                    }
                }
            }
            Result.success(results)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying Google Books discover", e)
            Result.failure(e)
        }
    }

    fun searchBooks(
        query: String,
        context: Context? = null,
        limit: Int = 20,
        startIndex: Int = 0
    ): Result<List<BookDetails>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return Result.success(emptyList())

        val isIsbn = cleanQuery.replace("-", "").matches(Regex("^[0-9]{9}[0-9Xx]$|^[0-9]{13}$"))
        val formattedQuery = if (isIsbn) "isbn:${cleanQuery.replace("-", "")}" else cleanQuery
        val encodedQuery = URLEncoder.encode(formattedQuery, "UTF-8")
        val clampedLimit = limit.coerceIn(1, 40)

        val apiKey = GoogleBooksConfig.getApiKey(context)
        val keyParam = if (apiKey.isNotBlank()) "&key=$apiKey" else ""
        val startParam = if (startIndex > 0) "&startIndex=$startIndex" else ""
        val endpoint = "$BASE_URL?q=$encodedQuery$startParam&maxResults=$clampedLimit$keyParam$FIELDS_PROJECTION"

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            val response = okHttpClient.newCall(request).execute()
            val code = response.code
            val bodyString = response.body?.string().orEmpty()

            if (code == 429) {
                Log.w(TAG, "Google Books search rate limited HTTP 429: ${bodyString.take(150)}")
                return Result.failure(RateLimitException("Google Books HTTP 429: ${bodyString.take(150)}"))
            }
            if (!response.isSuccessful) {
                Log.w(TAG, "Google Books search failed HTTP $code: ${bodyString.take(150)}")
                return Result.failure(Exception("Google Books HTTP $code: ${bodyString.take(150)}"))
            }

            val rootObj = gson.fromJson(bodyString, JsonObject::class.java)
            val itemsArray = rootObj?.getAsJsonArray("items")
            if (itemsArray == null || itemsArray.size() == 0) {
                return Result.success(emptyList())
            }

            val results = mutableListOf<BookDetails>()
            for (i in 0 until itemsArray.size()) {
                val itemElem = itemsArray.get(i)
                if (itemElem.isJsonObject) {
                    try {
                        parseVolumeItem(itemElem.asJsonObject)?.let { results.add(it) }
                    } catch (e: Exception) {
                        Log.w(TAG, "Error parsing Google Books item at $i", e)
                    }
                }
            }
            Result.success(results)
        } catch (e: Exception) {
            Log.e(TAG, "Exception querying Google Books for '$cleanQuery'", e)
            Result.failure(e)
        }
    }

    fun searchByIsbn(
        isbn: String,
        context: Context? = null
    ): Result<BookDetails?> {
        val clean = isbn.replace(Regex("[^0-9Xx]"), "")
        if (clean.isBlank()) return Result.success(null)

        val searchRes = searchBooks("isbn:$clean", context, limit = 1)
        if (searchRes.isFailure) return Result.failure(searchRes.exceptionOrNull()!!)
        return Result.success(searchRes.getOrNull()?.firstOrNull())
    }

    fun fetchVolumeDetails(
        volumeId: String,
        context: Context? = null
    ): Result<BookDetails> {
        val apiKey = GoogleBooksConfig.getApiKey(context)
        val keyParam = if (apiKey.isNotBlank()) "?key=$apiKey" else ""
        val cleanVolumeId = URLEncoder.encode(volumeId.trim(), "UTF-8")
        val fieldsParam = if (keyParam.isBlank()) "?fields=$SINGLE_VOLUME_FIELDS_PROJECTION" else "&fields=$SINGLE_VOLUME_FIELDS_PROJECTION"
        val endpoint = "$BASE_URL/$cleanVolumeId$keyParam$fieldsParam"

        return try {
            val request = Request.Builder()
                .url(endpoint)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            val response = okHttpClient.newCall(request).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.code == 429) {
                return Result.failure(RateLimitException("Google Books volume HTTP 429: ${bodyString.take(150)}"))
            }
            if (!response.isSuccessful) {
                return Result.failure(Exception("Google Books volume HTTP ${response.code}: ${bodyString.take(150)}"))
            }

            val obj = gson.fromJson(bodyString, JsonObject::class.java)
            val details = parseVolumeItem(obj)
                ?: return Result.failure(Exception("Failed to parse volume details for $volumeId"))
            Result.success(details)
        } catch (e: Exception) {
            Log.e(TAG, "Exception fetching volume $volumeId", e)
            Result.failure(e)
        }
    }

    internal fun parseVolumeItem(itemObj: JsonObject, defaultLanguage: String? = null): BookDetails? {
        val id = itemObj.get("id")?.takeIf { !it.isJsonNull }?.asString ?: return null
        val volumeInfo = itemObj.getAsJsonObject("volumeInfo") ?: return null

        val title = volumeInfo.get("title")?.takeIf { !it.isJsonNull }?.asString?.trim() ?: "Unknown"
        val subtitle = volumeInfo.get("subtitle")?.takeIf { !it.isJsonNull }?.asString?.trim()

        val authors = mutableListOf<String>()
        volumeInfo.getAsJsonArray("authors")?.forEach { authElem ->
            if (!authElem.isJsonNull) {
                authors.add(authElem.asString.trim())
            }
        }

        val publisher = volumeInfo.get("publisher")?.takeIf { !it.isJsonNull }?.asString?.trim()
        val publishedDate = volumeInfo.get("publishedDate")?.takeIf { !it.isJsonNull }?.asString?.trim()

        val rawDescription = volumeInfo.get("description")?.takeIf { !it.isJsonNull }?.asString
        val cleanDescription = rawDescription?.let {
            try {
                HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()
            } catch (_: Exception) {
                it.replace(Regex("<[^>]*>"), "").trim()
            }
        }

        val pageCount = volumeInfo.get("pageCount")?.takeIf { !it.isJsonNull && it.asInt > 0 }?.asInt
            ?: volumeInfo.get("printedPageCount")?.takeIf { !it.isJsonNull && it.asInt > 0 }?.asInt

        var isbn10: String? = null
        var isbn13: String? = null
        volumeInfo.getAsJsonArray("industryIdentifiers")?.forEach { idElem ->
            if (idElem.isJsonObject) {
                val type = idElem.asJsonObject.get("type")?.takeIf { !it.isJsonNull }?.asString
                val identifier = idElem.asJsonObject.get("identifier")?.takeIf { !it.isJsonNull }?.asString
                if (type == "ISBN_10") isbn10 = identifier
                if (type == "ISBN_13") isbn13 = identifier
            }
        }

        val categories = mutableListOf<String>()
        volumeInfo.getAsJsonArray("categories")?.forEach { catElem ->
            if (!catElem.isJsonNull) {
                val catRaw = catElem.asString.trim()
                catRaw.split("/").forEach { part ->
                    val clean = part.trim()
                    if (clean.isNotBlank() && !categories.contains(clean)) {
                        categories.add(clean)
                    }
                }
            }
        }

        val averageRating = volumeInfo.get("averageRating")?.takeIf { !it.isJsonNull }?.asFloat
        // Google Books ratings are out of 5; scale to 10
        val scaledScore = averageRating?.let { it * 2f }

        val imageLinks = volumeInfo.getAsJsonObject("imageLinks")
        val coverUrl = resolveBestCoverUrl(imageLinks)

        val language = volumeInfo.get("language")?.takeIf { !it.isJsonNull }?.asString ?: defaultLanguage
        val infoUrl = volumeInfo.get("infoLink")?.takeIf { !it.isJsonNull }?.asString
        val maturityRating = volumeInfo.get("maturityRating")?.takeIf { !it.isJsonNull }?.asString
        val isAdult = maturityRating.equals("MATURE", ignoreCase = true)

        return BookDetails(
            id = id,
            title = title,
            subtitle = subtitle,
            authors = authors,
            publisher = publisher,
            publishedDate = publishedDate,
            description = cleanDescription,
            pageCount = pageCount,
            isbn10 = isbn10,
            isbn13 = isbn13,
            coverUrl = coverUrl,
            categories = categories,
            averageScore = scaledScore,
            sourceProvider = "Google Books",
            language = language,
            infoUrl = infoUrl,
            isAdult = isAdult
        )
    }

    private fun resolveBestCoverUrl(imageLinks: JsonObject?): String? {
        if (imageLinks == null) return null
        val raw = imageLinks.get("extraLarge")?.takeIf { !it.isJsonNull }?.asString
            ?: imageLinks.get("large")?.takeIf { !it.isJsonNull }?.asString
            ?: imageLinks.get("medium")?.takeIf { !it.isJsonNull }?.asString
            ?: imageLinks.get("small")?.takeIf { !it.isJsonNull }?.asString
            ?: imageLinks.get("thumbnail")?.takeIf { !it.isJsonNull }?.asString
            ?: imageLinks.get("smallThumbnail")?.takeIf { !it.isJsonNull }?.asString
            ?: return null

        return raw.replace("http://", "https://")
    }

    fun fetchRelatedBooks(
        title: String,
        author: String? = null,
        currentYear: String? = null,
        context: Context? = null
    ): Result<List<RelatedMediaItem>> {
        val franchisePrefix = OpenLibraryApiClient.extractFranchisePrefix(title)
        val cleanTitle = OpenLibraryApiClient.cleanSearchTitle(title)
        val query = when {
            !franchisePrefix.isNullOrBlank() && !author.isNullOrBlank() ->
                "intitle:\"$franchisePrefix\" inauthor:\"$author\""
            !franchisePrefix.isNullOrBlank() ->
                "intitle:\"$franchisePrefix\""
            !author.isNullOrBlank() ->
                "intitle:\"$cleanTitle\" inauthor:\"$author\""
            else ->
                "intitle:\"$cleanTitle\""
        }

        val searchRes = searchBooks(query, context, limit = 15)
        if (searchRes.isFailure) return Result.failure(searchRes.exceptionOrNull()!!)
        val items = searchRes.getOrDefault(emptyList())

        val currentYearInt = currentYear?.take(4)?.toIntOrNull()
        val list = mutableListOf<RelatedMediaItem>()
        val seenTitles = mutableSetOf<String>()
        val cleanCurrentTitle = cleanTitle.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

        for (item in items) {
            val norm = item.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
            if (norm == cleanCurrentTitle || norm in seenTitles) continue
            seenTitles.add(norm)

            val itemYear = item.publishedDate?.take(4)?.toIntOrNull()
            val relationship = when {
                currentYearInt != null && itemYear != null && itemYear < currentYearInt -> "Prequel"
                currentYearInt != null && itemYear != null && itemYear > currentYearInt -> "Sequel"
                else -> "Part of Series"
            }

            list.add(
                RelatedMediaItem(
                    title = item.title,
                    relationship = relationship,
                    externalId = item.id,
                    externalSource = "Google Books",
                    mediaType = MediaType.BOOK,
                    posterUrl = item.coverUrl,
                    releaseYear = item.publishedDate?.take(4),
                    score = item.averageScore
                )
            )
        }
        return Result.success(list)
    }
}

