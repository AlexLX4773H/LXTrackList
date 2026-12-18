package com.lx.tracklist.data.remote

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class WikidataSoftwareEntity(
    val qid: String,
    val label: String,
    val description: String?,
    val aliases: List<String>,
    val enwikiTitle: String?,
    val developerIds: List<String>,
    val publisherIds: List<String>,
    val licenseIds: List<String>,
    val osIds: List<String>,
    val platformIds: List<String>,
    val instanceOfIds: List<String>,
    val genreIds: List<String>,
    val websiteUrl: String?,
    val logoFile: String?,
    val releaseDateMillis: Long?,
    val latestVersion: String?,
    val flathubId: String?,
    val appStoreId: String?,
    val isSoftware: Boolean,
    /** Number of wiki pages about the item; counted only when every sitelink was requested. */
    val sitelinkCount: Int = 0
)

/** One page of browse results, in rank order. */
data class WikidataBrowsePage(
    val entities: List<WikidataSoftwareEntity>,
    val hasMore: Boolean
)

/** Item ids from one page of a search, and whether the search has more pages. */
internal data class WikidataSearchPage(
    val ids: List<String>,
    val hasMore: Boolean
)

data class WikipediaIntro(
    val extract: String,
    val thumbnailUrl: String?,
    /** Raw operating system / platform names from the article's infobox, e.g. "Windows", "POSIX". */
    val platforms: List<String> = emptyList()
)

object WikidataApiClient {
    private const val WIKIDATA_API = "https://www.wikidata.org/w/api.php"
    private const val WIKIPEDIA_API = "https://en.wikipedia.org/w/api.php"
    private const val VIDEO_GAME_QID = "Q7889"
    private const val WIKIMEDIA_PROJECT_PAGE_QID = "Q14204246"
    private const val POPULAR_PROFILE = "popular_inclinks_pv"

    /** Term languages to request and read, in preference order: English, then the language-neutral "mul". */
    private val LABEL_LANGUAGES = listOf("en", "mul")

    private val QID_REGEX = Regex("^Q\\d+$")
    private val INFOBOX_PLATFORM_FIELD_REGEX = Regex("^\\s*\\|\\s*(?:operating[ _]system|platform)\\s*=(.*)$", RegexOption.IGNORE_CASE)
    private val INFOBOX_FIELD_START_REGEX = Regex("^\\s*\\|\\s*[A-Za-z_][A-Za-z0-9_ ]*=")
    private val LIST_TEMPLATE_OPEN_REGEX = Regex(
        "\\{\\{\\s*(?:nowrap|plainlist|plain list|flatlist|flat list|ubl|unbulleted list|hlist|bulleted list)\\s*\\|",
        RegexOption.IGNORE_CASE
    )

    private val SOFTWARE_SIGNAL_PROPS = listOf(
        "P348", "P306", "P400", "P277", "P1324", "P4655", "P3861", "P3418", "P178"
    )
    private val SOFTWARE_CLASS_QIDS = setOf(
        "Q7397",    // software
        "Q166142",  // application software
        "Q620615",  // mobile app
        "Q218616",  // proprietary software
        "Q506883"   // free and open-source software
    )
    private val WIKIDATA_TIME_REGEX = Regex("""^\+?(\d{4})-(\d{2})-(\d{2})T.*""")

    // Matches descriptions where "video game" (or "video game series") is the head noun, not a modifier.
    private val VIDEO_GAME_DESCRIPTION_REGEX = Regex(
        "^(?:.*\\s)?video game(?: series)?(?:\\s+(?:developed|published|released|made|created|designed|by|for|from)\\b.*)?$"
    )

    internal fun isVideoGameDescription(description: String?): Boolean {
        val clean = description?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return false
        return VIDEO_GAME_DESCRIPTION_REGEX.matches(clean)
    }

    private val httpClient = TmdbDnsHelper.newClientBuilder()
        .addInterceptor(HostRateLimitInterceptor())
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    internal fun newRequest(url: String): Request =
        Request.Builder()
            .url(url)
            .header("User-Agent", TmdbDnsHelper.USER_AGENT)
            .header("Accept", "application/json")
            .build()

    internal fun buildSearchUrl(query: String, limit: Int = 10): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        return "$WIKIDATA_API?action=wbsearchentities&search=$encoded&language=en&uselang=en&type=item&limit=$limit&format=json"
    }

    /**
     * [allSitelinks] asks for every wiki's sitelink, so [WikidataSoftwareEntity.sitelinkCount] can rank
     * popularity; otherwise only English Wikipedia's is returned.
     */
    internal fun buildEntitiesUrl(ids: List<String>, props: String, allSitelinks: Boolean = false): String {
        val joinedIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(50).joinToString("|")
        val siteFilter = if (allSitelinks) "" else "&sitefilter=enwiki"
        return "$WIKIDATA_API?action=wbgetentities&ids=$joinedIds&props=$props&languages=${LABEL_LANGUAGES.joinToString("|")}$siteFilter&format=json"
    }

    /**
     * CirrusSearch keywords for browsing software: items that are an instance of one of [classIds], run
     * on one of [includedPlatformIds] (operating system P306 or platform P400), are none of
     * [excludedClassIds], run on none of [excludedPlatformIds], and are not video games or Wikipedia's own
     * project pages (tools like AutoWikiBrowser).
     * [requireOperatingSystem] also requires an operating system (P306): with only broad classes, that keeps
     * apps and drops languages, kernels and file formats.
     */
    internal fun buildBrowseQuery(
        classIds: Collection<String>,
        includedPlatformIds: Collection<String>,
        excludedPlatformIds: Collection<String>,
        excludedClassIds: Collection<String>,
        requireOperatingSystem: Boolean = false
    ): String {
        fun classes(ids: Collection<String>) = ids.distinct().joinToString("|") { "P31=$it" }
        fun platforms(ids: Collection<String>) = ids.distinct().joinToString("|") { "P306=$it|P400=$it" }
        val parts = mutableListOf<String>()
        if (classIds.isNotEmpty()) parts.add("haswbstatement:${classes(classIds)}")
        if (includedPlatformIds.isNotEmpty()) {
            parts.add("haswbstatement:${platforms(includedPlatformIds)}")
        } else if (requireOperatingSystem) {
            parts.add("haswbstatement:P306")
        }
        if (excludedClassIds.isNotEmpty()) parts.add("-haswbstatement:${classes(excludedClassIds)}")
        if (excludedPlatformIds.isNotEmpty()) parts.add("-haswbstatement:${platforms(excludedPlatformIds)}")
        parts.add("-haswbstatement:P31=$VIDEO_GAME_QID|P31=$WIKIMEDIA_PROJECT_PAGE_QID")
        return parts.joinToString(" ")
    }

    /** Full-text search ranked by incoming links and page views, the closest Wikidata has to "most popular". */
    internal fun buildBrowseSearchUrl(srsearch: String, offset: Int, limit: Int): String {
        val encoded = URLEncoder.encode(srsearch, "UTF-8").replace("+", "%20")
        return "$WIKIDATA_API?action=query&list=search&srsearch=$encoded&srsort=relevance&srqiprofile=$POPULAR_PROFILE" +
            "&srlimit=$limit&sroffset=$offset&srprop=&format=json"
    }

    internal fun parseSearchPage(json: String): WikidataSearchPage {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val ids = root.getAsJsonObject("query")
                ?.getAsJsonArray("search")
                ?.mapNotNull { elem ->
                    elem.takeIf { it.isJsonObject }
                        ?.asJsonObject
                        ?.get("title")
                        ?.takeIf { it.isJsonPrimitive }
                        ?.asString
                        ?.trim()
                        ?.takeIf { QID_REGEX.matches(it) }
                }
                .orEmpty()
            WikidataSearchPage(ids, hasMore = root.has("continue"))
        } catch (_: Exception) {
            WikidataSearchPage(emptyList(), hasMore = false)
        }
    }

    /**
     * English Wikipedia articles whose software infobox says the first release was in [year]
     * (`| released = {{Start date and age|YYYY|...}}`), ranked by popularity, with their Wikidata items.
     * Wikidata's own search cannot filter by date.
     */
    internal fun buildWikipediaYearSearchUrl(year: Int, offset: Int, limit: Int): String {
        val search = "hastemplate:\"Infobox software\" insource:\"released Start date and age $year\""
        val encoded = URLEncoder.encode(search, "UTF-8").replace("+", "%20")
        return "$WIKIPEDIA_API?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=0" +
            "&gsrlimit=$limit&gsroffset=$offset&gsrsort=relevance&gsrqiprofile=$POPULAR_PROFILE" +
            "&prop=pageprops&ppprop=wikibase_item&format=json&formatversion=2"
    }

    internal fun parseWikipediaYearSearch(json: String): WikidataSearchPage {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val ids = root.getAsJsonObject("query")
                ?.getAsJsonArray("pages")
                ?.mapNotNull { elem ->
                    val page = elem.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                    val qid = page.getAsJsonObject("pageprops")
                        ?.get("wikibase_item")
                        ?.takeIf { it.isJsonPrimitive }
                        ?.asString
                        ?.trim()
                        ?.takeIf { QID_REGEX.matches(it) }
                        ?: return@mapNotNull null
                    val index = page.get("index")?.takeIf { it.isJsonPrimitive }?.asInt ?: Int.MAX_VALUE
                    index to qid
                }
                ?.sortedBy { it.first }
                ?.map { it.second }
                ?.distinct()
                .orEmpty()
            WikidataSearchPage(ids, hasMore = root.has("continue"))
        } catch (_: Exception) {
            WikidataSearchPage(emptyList(), hasMore = false)
        }
    }

    /**
     * Reads a single-valued term (label or description) in [LABEL_LANGUAGES] order. Many items now keep
     * their name only under "mul" (the language-neutral label), e.g. VLC media player (Q171477).
     */
    private fun readTerm(obj: JsonObject, field: String): String? {
        val terms = obj.getAsJsonObject(field) ?: return null
        return LABEL_LANGUAGES.firstNotNullOfOrNull { lang ->
            terms.getAsJsonObject(lang)
                ?.get("value")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        }
    }

    /** Reads aliases in [LABEL_LANGUAGES] order, deduplicated case-insensitively. */
    private fun readAliases(obj: JsonObject): List<String> {
        val aliasesObj = obj.getAsJsonObject("aliases") ?: return emptyList()
        val seen = mutableSetOf<String>()
        return LABEL_LANGUAGES.flatMap { lang ->
            aliasesObj.getAsJsonArray(lang)?.mapNotNull { aliasElem ->
                aliasElem.takeIf { it.isJsonObject }
                    ?.asJsonObject
                    ?.get("value")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            } ?: emptyList()
        }.filter { seen.add(it.lowercase(Locale.ROOT)) }
    }

    internal fun buildWikipediaIntroUrl(enwikiTitle: String): String {
        val encoded = URLEncoder.encode(enwikiTitle.trim(), "UTF-8").replace("+", "%20")
        // revisions/rvsection=0 brings the lead wikitext in the same request, for the infobox's operating systems.
        return "$WIKIPEDIA_API?action=query&prop=extracts|pageimages|revisions&exintro=1&explaintext=1&exchars=1200&piprop=thumbnail&pithumbsize=512" +
            "&rvprop=content&rvslots=main&rvsection=0&format=json&formatversion=2&titles=$encoded"
    }

    /** Full-text search for the item that has [prop] = [value], e.g. P4655 (Flathub ID) = org.freecad.FreeCAD. */
    internal fun buildStatementSearchUrl(prop: String, value: String): String {
        val encoded = URLEncoder.encode("haswbstatement:${prop.trim()}=${value.trim()}", "UTF-8").replace("+", "%20")
        return "$WIKIDATA_API?action=query&list=search&srsearch=$encoded&srlimit=1&srprop=&format=json"
    }

    internal fun parseStatementSearch(json: String): String? {
        return try {
            JsonParser.parseString(json).asJsonObject
                .getAsJsonObject("query")
                ?.getAsJsonArray("search")
                ?.firstOrNull()
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.get("title")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.trim()
                ?.takeIf { QID_REGEX.matches(it) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads the `operating_system` and `platform` fields of the infobox in [wikitext] and returns their
     * entries as plain names, in order: link display text, with references, comments and list templates removed.
     */
    internal fun parseInfoboxPlatforms(wikitext: String): List<String> {
        val lines = wikitext.lines()
        val values = mutableListOf<String>()
        var i = 0
        while (i < lines.size) {
            val match = INFOBOX_PLATFORM_FIELD_REGEX.find(lines[i])
            if (match == null) {
                i++
                continue
            }
            val value = StringBuilder(match.groupValues[1])
            var depth = braceDepth(value)
            i++
            while (i < lines.size) {
                val line = lines[i]
                val trimmed = line.trim()
                if (depth <= 0 && (INFOBOX_FIELD_START_REGEX.containsMatchIn(line) || trimmed.startsWith("}}"))) break
                value.append('\n').append(line)
                depth += braceDepth(line)
                i++
            }
            values += value.toString()
        }
        val seen = mutableSetOf<String>()
        return values.flatMap { splitInfoboxValue(it) }
            .filter { seen.add(it.lowercase(Locale.ROOT)) }
    }

    private fun braceDepth(text: CharSequence): Int {
        val s = text.toString()
        return Regex("\\{\\{").findAll(s).count() - Regex("\\}\\}").findAll(s).count()
    }

    private fun splitInfoboxValue(raw: String): List<String> {
        var text = raw
            .replace(Regex("<ref[^>/]*/>", RegexOption.IGNORE_CASE), "")
            .replace(Regex("<ref[^>]*>.*?</ref>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), ",")
            // [[target|display]] → display, [[target]] → target
            .replace(Regex("\\[\\[([^\\]|]*)\\|([^\\]]*)]]")) { it.groupValues[2] }
            .replace(Regex("\\[\\[([^\\]]*)]]")) { it.groupValues[1] }
            // List wrappers keep their contents; any other template is dropped.
            .replace(LIST_TEMPLATE_OPEN_REGEX, ",")
        while (true) {
            val next = text.replace(Regex("\\{\\{[^{}]*}}"), "")
            if (next == text) break
            text = next
        }
        // Links are resolved by now, so a remaining "|" separates list-template items: {{Unbulleted list|a|b}}.
        return text.replace("}}", ",")
            .split(',', '\n', '*', ';', '(', ')', '•', '·', '|')
            .map { it.replace(Regex("'{2,}"), "").replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }
    }

    fun commonsFileUrl(fileName: String, width: Int = 512): String {
        val clean = fileName.trim()
            .removePrefix("File:")
            .removePrefix("file:")
            .trim()
            .replace(' ', '_')
        val encoded = URLEncoder.encode(clean, "UTF-8")
        return "https://commons.wikimedia.org/wiki/Special:FilePath/$encoded?width=$width"
    }

    internal fun parseSearchIds(json: String): List<String> {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val arr = root.getAsJsonArray("search") ?: return emptyList()
            arr.mapNotNull { elem ->
                elem.takeIf { it.isJsonObject }
                    ?.asJsonObject
                    ?.get("id")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseEntities(json: String): List<WikidataSoftwareEntity> {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val entitiesObj = root.getAsJsonObject("entities") ?: return emptyList()
            entitiesObj.entrySet().mapNotNull { (key, elem) ->
                if (!elem.isJsonObject) return@mapNotNull null
                val obj = elem.asJsonObject
                if (obj.has("missing")) return@mapNotNull null
                val qid = obj.get("id")?.takeIf { it.isJsonPrimitive }?.asString?.trim() ?: key
                val label = readTerm(obj, "labels").orEmpty()
                val description = readTerm(obj, "descriptions")
                val aliases = readAliases(obj)
                val sitelinks = obj.getAsJsonObject("sitelinks")
                val enwikiTitle = sitelinks
                    ?.getAsJsonObject("enwiki")
                    ?.get("title")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }

                val claims = obj.getAsJsonObject("claims")
                val instanceOfIds = extractEntityIds(claims, "P31")
                val developerIds = extractEntityIds(claims, "P178")
                val publisherIds = extractEntityIds(claims, "P123")
                val licenseIds = extractEntityIds(claims, "P275")
                val osIds = extractEntityIds(claims, "P306")
                val platformIds = extractEntityIds(claims, "P400")
                val genreIds = extractEntityIds(claims, "P136")

                val websiteUrl = selectPreferredOrFirst(extractRankedStrings(claims, "P856"))
                val logoFile = selectPreferredOrFirst(extractRankedStrings(claims, "P154"))
                val flathubId = selectPreferredOrFirst(extractRankedStrings(claims, "P4655"))
                val appStoreId = selectPreferredOrFirst(extractRankedStrings(claims, "P3861"))

                val versionClaims = extractRankedStrings(claims, "P348")
                val latestVersion = versionClaims.lastOrNull { it.first == "preferred" }?.second
                    ?: versionClaims.lastOrNull()?.second

                val releaseDateMillis = extractEarliestTimeMillis(claims, "P577")
                    ?: extractEarliestTimeMillis(claims, "P571")

                val isExcluded = VIDEO_GAME_QID in instanceOfIds || isVideoGameDescription(description)
                val hasSoftwareSignal = SOFTWARE_SIGNAL_PROPS.any { hasNonDeprecatedClaim(claims, it) }
                val hasSoftwareClass = instanceOfIds.any { it in SOFTWARE_CLASS_QIDS }
                val isSoftware = !isExcluded && (hasSoftwareSignal || hasSoftwareClass)

                WikidataSoftwareEntity(
                    qid = qid,
                    label = label,
                    description = description,
                    aliases = aliases,
                    enwikiTitle = enwikiTitle,
                    developerIds = developerIds,
                    publisherIds = publisherIds,
                    licenseIds = licenseIds,
                    osIds = osIds,
                    platformIds = platformIds,
                    instanceOfIds = instanceOfIds,
                    genreIds = genreIds,
                    websiteUrl = websiteUrl,
                    logoFile = logoFile,
                    releaseDateMillis = releaseDateMillis,
                    latestVersion = latestVersion,
                    flathubId = flathubId,
                    appStoreId = appStoreId,
                    isSoftware = isSoftware,
                    sitelinkCount = sitelinks?.size() ?: 0
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseLabels(json: String): Map<String, String> {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val entitiesObj = root.getAsJsonObject("entities") ?: return emptyMap()
            val out = LinkedHashMap<String, String>()
            for ((key, elem) in entitiesObj.entrySet()) {
                val obj = elem.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                if (obj.has("missing")) continue
                val qid = obj.get("id")?.takeIf { it.isJsonPrimitive }?.asString?.trim() ?: key
                val label = readTerm(obj, "labels")
                if (label != null) {
                    out[qid] = label
                }
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    internal fun parseWikipediaIntro(json: String): WikipediaIntro? {
        return try {
            val root = JsonParser.parseString(json).asJsonObject
            val pages = root.getAsJsonObject("query")?.getAsJsonArray("pages") ?: return null
            val page = pages.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
            if (page.has("missing") && page.get("missing").asBoolean) return null
            val extract = page.get("extract")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return null
            val thumbnailUrl = page.getAsJsonObject("thumbnail")
                ?.get("source")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            val leadWikitext = page.getAsJsonArray("revisions")
                ?.firstOrNull()
                ?.takeIf { it.isJsonObject }
                ?.asJsonObject
                ?.getAsJsonObject("slots")
                ?.getAsJsonObject("main")
                ?.get("content")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                .orEmpty()
            WikipediaIntro(extract = extract, thumbnailUrl = thumbnailUrl, platforms = parseInfoboxPlatforms(leadWikitext))
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseWikidataTime(time: String, precision: Int): Long? {
        val match = WIKIDATA_TIME_REGEX.matchEntire(time.trim()) ?: return null
        if (precision < 9) return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val rawMonth = match.groupValues[2].toIntOrNull() ?: 0
        val rawDay = match.groupValues[3].toIntOrNull() ?: 0
        val month = when {
            precision == 9 -> 1
            rawMonth in 1..12 -> rawMonth
            else -> 1
        }
        val day = when {
            precision <= 10 -> 1
            rawDay in 1..31 -> rawDay
            else -> 1
        }
        return try {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            cal.clear()
            cal.isLenient = false
            cal.set(year, month - 1, day, 0, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchSoftware(query: String, limit: Int = 10): Result<List<WikidataSoftwareEntity>> {
        if (query.isBlank()) return Result.success(emptyList())
        return withContext(Dispatchers.IO) {
            try {
                val searchBody = executeGet(buildSearchUrl(query, limit))
                val ids = parseSearchIds(searchBody)
                if (ids.isEmpty()) return@withContext Result.success(emptyList())
                Result.success(fetchSoftwareEntitiesInOrder(ids))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /** One page of software matching the CirrusSearch keywords [srsearch] (see [buildBrowseQuery]), most popular first. */
    suspend fun browseSoftware(srsearch: String, offset: Int, limit: Int): Result<WikidataBrowsePage> =
        browsePage { parseSearchPage(executeGet(buildBrowseSearchUrl(srsearch, offset, limit))) }

    /** One page of software first released in [year], by English Wikipedia's infobox, most popular first. */
    suspend fun browseSoftwareReleasedIn(year: Int, offset: Int, limit: Int): Result<WikidataBrowsePage> =
        browsePage { parseWikipediaYearSearch(executeGet(buildWikipediaYearSearchUrl(year, offset, limit))) }

    private suspend fun browsePage(search: () -> WikidataSearchPage): Result<WikidataBrowsePage> =
        withContext(Dispatchers.IO) {
            try {
                val page = search()
                Result.success(WikidataBrowsePage(fetchSoftwareEntitiesInOrder(page.ids), page.hasMore))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /** Software entities for [ids] (50 per request), in the order given, with every sitelink for popularity. */
    private fun fetchSoftwareEntitiesInOrder(ids: List<String>): List<WikidataSoftwareEntity> {
        if (ids.isEmpty()) return emptyList()
        val byId = ids.distinct().chunked(50).flatMap { chunk ->
            parseEntities(executeGet(buildEntitiesUrl(chunk, "labels|descriptions|aliases|claims|sitelinks", allSitelinks = true)))
        }.filter { it.isSoftware }.associateBy { it.qid }
        return ids.distinct().mapNotNull { byId[it] }
    }

    suspend fun getEntity(qid: String): Result<WikidataSoftwareEntity?> {
        val clean = qid.trim()
        if (clean.isEmpty()) return Result.success(null)
        return withContext(Dispatchers.IO) {
            try {
                val body = executeGet(
                    buildEntitiesUrl(listOf(clean), "labels|descriptions|aliases|claims|sitelinks")
                )
                Result.success(parseEntities(body).firstOrNull())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchLabels(ids: Collection<String>): Result<Map<String, String>> {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return Result.success(emptyMap())
        return withContext(Dispatchers.IO) {
            try {
                val merged = LinkedHashMap<String, String>()
                for (chunk in cleanIds.chunked(50)) {
                    val body = executeGet(buildEntitiesUrl(chunk, "labels"))
                    merged.putAll(parseLabels(body))
                }
                Result.success(merged)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    /** Finds the QID of the item that has [prop] = [value]; `null` when Wikidata has no such item. */
    suspend fun findQidByStatement(prop: String, value: String): Result<String?> {
        if (prop.isBlank() || value.isBlank()) return Result.success(null)
        return withContext(Dispatchers.IO) {
            try {
                Result.success(parseStatementSearch(executeGet(buildStatementSearchUrl(prop, value))))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun fetchWikipediaIntro(enwikiTitle: String): Result<WikipediaIntro?> {
        val clean = enwikiTitle.trim()
        if (clean.isEmpty()) return Result.success(null)
        return withContext(Dispatchers.IO) {
            try {
                val body = executeGet(buildWikipediaIntroUrl(clean))
                Result.success(parseWikipediaIntro(body))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun executeGet(url: String): String {
        val request = newRequest(url)
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} from ${request.url.host}")
            }
            return response.body?.string() ?: throw IOException("Empty response from ${request.url.host}")
        }
    }

    private fun nonDeprecatedClaims(claims: JsonObject?, prop: String): List<JsonObject> {
        val arr: JsonArray = claims?.getAsJsonArray(prop) ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val rank = obj.get("rank")?.takeIf { it.isJsonPrimitive }?.asString
            if (rank == "deprecated") null else obj
        }
    }

    private fun hasNonDeprecatedClaim(claims: JsonObject?, prop: String): Boolean =
        nonDeprecatedClaims(claims, prop).isNotEmpty()

    private fun extractEntityIds(claims: JsonObject?, prop: String): List<String> {
        val out = mutableListOf<String>()
        for (claim in nonDeprecatedClaims(claims, prop)) {
            val snak = claim.getAsJsonObject("mainsnak") ?: continue
            if (snak.get("snaktype")?.takeIf { it.isJsonPrimitive }?.asString != "value") continue
            val id = snak.getAsJsonObject("datavalue")
                ?.getAsJsonObject("value")
                ?.get("id")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: continue
            out.add(id)
        }
        return out.distinct()
    }

    private fun extractRankedStrings(claims: JsonObject?, prop: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        for (claim in nonDeprecatedClaims(claims, prop)) {
            val rank = claim.get("rank")?.takeIf { it.isJsonPrimitive }?.asString ?: "normal"
            val snak = claim.getAsJsonObject("mainsnak") ?: continue
            if (snak.get("snaktype")?.takeIf { it.isJsonPrimitive }?.asString != "value") continue
            val prim = snak.getAsJsonObject("datavalue")?.get("value") ?: continue
            if (!prim.isJsonPrimitive) continue
            val str = prim.asString.trim().takeIf { it.isNotBlank() } ?: continue
            out.add(rank to str)
        }
        return out
    }

    private fun selectPreferredOrFirst(values: List<Pair<String, String>>): String? =
        values.firstOrNull { it.first == "preferred" }?.second ?: values.firstOrNull()?.second

    private fun extractEarliestTimeMillis(claims: JsonObject?, prop: String): Long? {
        return nonDeprecatedClaims(claims, prop).mapNotNull { claim ->
            val snak = claim.getAsJsonObject("mainsnak") ?: return@mapNotNull null
            if (snak.get("snaktype")?.takeIf { it.isJsonPrimitive }?.asString != "value") return@mapNotNull null
            val valObj = snak.getAsJsonObject("datavalue")?.getAsJsonObject("value") ?: return@mapNotNull null
            val time = valObj.get("time")?.takeIf { it.isJsonPrimitive }?.asString ?: return@mapNotNull null
            val precision = valObj.get("precision")?.takeIf { it.isJsonPrimitive }?.asInt ?: 11
            parseWikidataTime(time, precision)
        }.minOrNull()
    }
}
