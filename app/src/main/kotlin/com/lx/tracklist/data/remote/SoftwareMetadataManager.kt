package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.MetadataMergeRules
import com.lx.tracklist.data.model.SoftwarePlatforms
import com.lx.tracklist.data.model.TitleMatch
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.IOException
import java.util.Locale

internal class SoftwareProviders(
    val wikidataSearch: suspend (query: String, limit: Int) -> Result<List<WikidataSoftwareEntity>>,
    val wikidataEntity: suspend (qid: String) -> Result<WikidataSoftwareEntity?>,
    val wikidataLabels: suspend (ids: Collection<String>) -> Result<Map<String, String>>,
    val wikipediaIntro: suspend (title: String) -> Result<WikipediaIntro?>,
    val flathubSearch: suspend (query: String, limit: Int) -> Result<List<FlathubApp>>,
    val flathubApp: suspend (id: String) -> Result<FlathubApp?>,
    val appStoreSearch: suspend (query: String, limit: Int, beforeRequest: (suspend () -> Unit)?) -> Result<List<AppStoreApp>>,
    val appStoreLookup: suspend (id: String, beforeRequest: (suspend () -> Unit)?) -> Result<AppStoreApp?>,
    /** QID of the item with the given statement (P4655 Flathub ID, P3861 App Store ID), or `null`. */
    val wikidataByStatement: suspend (prop: String, value: String) -> Result<String?>
) {
    companion object {
        val Live = SoftwareProviders(
            wikidataSearch = { query, limit -> WikidataApiClient.searchSoftware(query, limit) },
            wikidataEntity = { qid -> WikidataApiClient.getEntity(qid) },
            wikidataLabels = { ids -> WikidataApiClient.fetchLabels(ids) },
            wikipediaIntro = { title -> WikidataApiClient.fetchWikipediaIntro(title) },
            flathubSearch = { query, limit -> FlathubApiClient.searchApps(query, limit) },
            flathubApp = { id -> FlathubApiClient.getApp(id) },
            appStoreSearch = { query, limit, beforeRequest ->
                AppStoreSoftwareApiClient.search(query, limit, beforeRequest)
            },
            appStoreLookup = { id, beforeRequest ->
                AppStoreSoftwareApiClient.lookup(id, beforeRequest)
            },
            wikidataByStatement = { prop, value -> WikidataApiClient.findQidByStatement(prop, value) }
        )
    }
}

object SoftwareMetadataManager {

    private const val WIKIDATA_FLATHUB_ID_PROP = "P4655"
    private const val WIKIDATA_APP_STORE_ID_PROP = "P3861"

    internal const val ALL_PROVIDERS_FAILED_MESSAGE =
        "Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again."

    suspend fun searchSoftware(query: String, limit: Int = 20): Result<List<SoftwareSearchResult>> =
        searchSoftwareInternal(query, limit, beforeAppStoreRequest = null)

    internal suspend fun searchSoftwareInternal(
        query: String,
        limit: Int = 20,
        beforeAppStoreRequest: (suspend () -> Unit)? = null,
        providers: SoftwareProviders = SoftwareProviders.Live
    ): Result<List<SoftwareSearchResult>> {
        val clean = query.trim()
        if (clean.isBlank()) return Result.success(emptyList())
        return searchWith(
            query = clean,
            limit = limit,
            wikidata = { searchWikidataHits(clean, providers = providers) },
            flathub = { providers.flathubSearch(clean, 10).map { list -> list.map { it.toSearchResult() } } },
            appStore = {
                providers.appStoreSearch(clean, 5, beforeAppStoreRequest).map { list -> list.map { it.toSearchResult() } }
            }
        )
    }

    internal suspend fun searchWith(
        query: String,
        limit: Int,
        wikidata: suspend () -> Result<List<SoftwareSearchResult>>,
        flathub: suspend () -> Result<List<SoftwareSearchResult>>,
        appStore: suspend () -> Result<List<SoftwareSearchResult>>
    ): Result<List<SoftwareSearchResult>> {
        val clean = query.trim()
        if (clean.isBlank()) return Result.success(emptyList())
        return coroutineScope {
            val wdDeferred = async { runProviderSafe(wikidata) }
            val fhDeferred = async { runProviderSafe(flathub) }
            val asDeferred = async { runProviderSafe(appStore) }

            val wdRes = wdDeferred.await()
            val fhRes = fhDeferred.await()
            val asRes = asDeferred.await()

            if (wdRes.isFailure && fhRes.isFailure && asRes.isFailure) {
                return@coroutineScope Result.failure(IOException(ALL_PROVIDERS_FAILED_MESSAGE))
            }

            val merged = mergeSearchResults(
                query = clean,
                batches = listOf(
                    wdRes.getOrDefault(emptyList()),
                    fhRes.getOrDefault(emptyList()),
                    asRes.getOrDefault(emptyList())
                ),
                limit = limit
            )
            Result.success(merged)
        }
    }

    internal fun normalizeTitle(raw: String): String {
        val stripped = raw.replace("®", "").replace("™", "")
        val cutDash = stripped.indexOf(" - ")
        val cutColon = stripped.indexOf(": ")
        val cutAt = listOf(cutDash, cutColon).filter { it >= 0 }.minOrNull()
        val head = if (cutAt != null) stripped.substring(0, cutAt) else stripped
        return head.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
    }

    internal fun mergeSearchResults(
        query: String,
        batches: List<List<SoftwareSearchResult>>,
        limit: Int
    ): List<SoftwareSearchResult> {
        val merged = mutableListOf<SoftwareSearchResult>()
        val allHits = batches.flatten()
        for (hit in allHits) {
            val matchIndex = merged.indexOfFirst { existing -> isSameSoftware(existing, hit) }
            if (matchIndex >= 0) {
                merged[matchIndex] = mergePair(merged[matchIndex], hit)
            } else {
                merged.add(hit)
            }
        }

        val normQuery = normalizeTitle(query)
        return merged.sortedWith(
            compareByDescending<SoftwareSearchResult> { normalizeTitle(it.title) == normQuery }
                .thenByDescending { !it.wikidataId.isNullOrBlank() }
                .thenByDescending { !it.iconUrl.isNullOrBlank() }
                .thenBy { sourcePriority(it.externalSource) }
        ).take(limit.coerceAtLeast(0))
    }

    suspend fun getSoftwareDetails(hit: SoftwareSearchResult): Result<SoftwareDetails> =
        fetchDetailsInternal(
            anchorTitle = hit.title,
            initialWdId = hit.wikidataId?.takeIf { it.isNotBlank() }
                ?: hit.externalId.takeIf { ExternalSources.canonical(hit.externalSource) == ExternalSources.WIKIDATA && it.isNotBlank() },
            initialFhId = hit.flathubId?.takeIf { it.isNotBlank() }
                ?: hit.externalId.takeIf { ExternalSources.canonical(hit.externalSource) == ExternalSources.FLATHUB && it.isNotBlank() },
            initialAsId = hit.appStoreId?.takeIf { it.isNotBlank() }
                ?: hit.externalId.takeIf { ExternalSources.canonical(hit.externalSource) == ExternalSources.APP_STORE && it.isNotBlank() },
            fallbackHit = hit,
            strict = false,
            beforeAppStoreRequest = null
        ).mapCatching { details ->
            details ?: throw IOException("No software metadata returned for \"${hit.title}\"")
        }

    suspend fun getSoftwareDetails(
        externalId: String,
        externalSource: String,
        title: String
    ): Result<SoftwareDetails> {
        val canon = ExternalSources.canonical(externalSource, externalId)
        val cleanId = externalId.trim().takeIf { it.isNotBlank() }
        return fetchDetailsInternal(
            anchorTitle = title,
            initialWdId = cleanId?.takeIf { canon == ExternalSources.WIKIDATA },
            initialFhId = cleanId?.takeIf { canon == ExternalSources.FLATHUB },
            initialAsId = cleanId?.takeIf { canon == ExternalSources.APP_STORE },
            fallbackHit = null,
            strict = false,
            beforeAppStoreRequest = null
        ).mapCatching { details ->
            details ?: throw IOException("No software metadata returned for \"$title\"")
        }
    }

    suspend fun resolveSoftwareMetadataForSync(
        entry: MediaEntry,
        skipIdLookup: Boolean = false
    ): Result<SoftwareDetails?> =
        resolveSoftwareMetadataForSyncInternal(
            entry = entry,
            skipIdLookup = skipIdLookup,
            beforeAppStoreRequest = null
        )

    internal suspend fun resolveSoftwareMetadataForSyncInternal(
        entry: MediaEntry,
        skipIdLookup: Boolean = false,
        beforeAppStoreRequest: (suspend () -> Unit)? = null,
        providers: SoftwareProviders = SoftwareProviders.Live
    ): Result<SoftwareDetails?> {
        val cleanId = entry.externalId?.trim()?.takeIf { it.isNotBlank() }
        val canonSrc = ExternalSources.canonical(entry.externalSource, cleanId)

        if (!skipIdLookup && cleanId != null && canonSrc != null) {
            val res = fetchDetailsInternal(
                anchorTitle = entry.title,
                initialWdId = cleanId.takeIf { canonSrc == ExternalSources.WIKIDATA },
                initialFhId = cleanId.takeIf { canonSrc == ExternalSources.FLATHUB },
                initialAsId = cleanId.takeIf { canonSrc == ExternalSources.APP_STORE },
                fallbackHit = null,
                strict = true,
                beforeAppStoreRequest = beforeAppStoreRequest,
                providers = providers
            )
            if (res.isFailure) return Result.failure(res.exceptionOrNull()!!)
            val details = res.getOrNull()
            if (details != null) return Result.success(details)
        }

        if (entry.title.isBlank()) return Result.success(null)
        val searchRes = searchSoftwareInternal(
            query = entry.title,
            limit = 10,
            beforeAppStoreRequest = beforeAppStoreRequest,
            providers = providers
        )
        if (searchRes.isFailure) return Result.failure(searchRes.exceptionOrNull()!!)
        val hits = searchRes.getOrNull().orEmpty()
        // A hit whose own title matches always wins over one that only matches through an alias.
        val topHit = hits.firstOrNull { isSyncMatch(entry, it, useAliases = false) }
            ?: hits.firstOrNull { isSyncMatch(entry, it, useAliases = true) }
            ?: return Result.success(null)

        val topHitWdId = topHit.wikidataId?.takeIf { it.isNotBlank() }
            ?: topHit.externalId.takeIf { ExternalSources.canonical(topHit.externalSource) == ExternalSources.WIKIDATA && it.isNotBlank() }
        // A store hit can win on its exact title while Wikidata knows the same app under another name
        // ("Autodesk Fusion" vs "Fusion 360"). Wikidata is the only source of Windows, so link it too.
        val initialWdId = topHitWdId ?: hits.firstOrNull { hit ->
            hit !== topHit && !hit.wikidataId.isNullOrBlank() &&
                (isSyncMatch(entry, hit, useAliases = false) || isSyncMatch(entry, hit, useAliases = true))
        }?.wikidataId
        val initialFhId = topHit.flathubId?.takeIf { it.isNotBlank() }
            ?: topHit.externalId.takeIf { ExternalSources.canonical(topHit.externalSource) == ExternalSources.FLATHUB && it.isNotBlank() }
        val initialAsId = topHit.appStoreId?.takeIf { it.isNotBlank() }
            ?: topHit.externalId.takeIf { ExternalSources.canonical(topHit.externalSource) == ExternalSources.APP_STORE && it.isNotBlank() }

        val detailsRes = fetchDetailsInternal(
            anchorTitle = topHit.title,
            initialWdId = initialWdId,
            initialFhId = initialFhId,
            initialAsId = initialAsId,
            fallbackHit = topHit,
            strict = true,
            beforeAppStoreRequest = beforeAppStoreRequest,
            providers = providers
        )
        if (detailsRes.isFailure) return Result.failure(detailsRes.exceptionOrNull()!!)
        return Result.success(detailsRes.getOrNull() ?: hitToDetails(topHit))
    }

    internal suspend fun fetchDetailsInternal(
        anchorTitle: String,
        initialWdId: String? = null,
        initialFhId: String? = null,
        initialAsId: String? = null,
        fallbackHit: SoftwareSearchResult? = null,
        strict: Boolean = false,
        beforeAppStoreRequest: (suspend () -> Unit)? = null,
        providers: SoftwareProviders = SoftwareProviders.Live
    ): Result<SoftwareDetails?> = coroutineScope {
        var attempted = 0
        var failures = 0
        var lastError: Throwable? = null

        var wikidataEntity: WikidataSoftwareEntity? = null
        var labels: Map<String, String> = emptyMap()
        if (!initialWdId.isNullOrBlank()) {
            attempted++
            val wdRes = providers.wikidataEntity(initialWdId)
            if (wdRes.isFailure) {
                failures++
                lastError = wdRes.exceptionOrNull()
            } else {
                wikidataEntity = wdRes.getOrNull()
            }
        }
        if (wikidataEntity == null && initialWdId.isNullOrBlank()) {
            // Flathub and the App Store never report Windows; the Wikidata item that names this store
            // listing usually does. Best effort: a failed lookup leaves the store data as it is.
            wikidataEntity = findWikidataByStoreIds(initialFhId, initialAsId, providers)
        }

        val enwikiTitle = wikidataEntity?.enwikiTitle
        val fhId = initialFhId?.takeIf { it.isNotBlank() } ?: wikidataEntity?.flathubId?.takeIf { it.isNotBlank() }
        val asId = initialAsId?.takeIf { it.isNotBlank() } ?: wikidataEntity?.appStoreId?.takeIf { it.isNotBlank() }

        val labelIds = wikidataEntity?.let { wd ->
            (wd.developerIds + wd.publisherIds + wd.licenseIds + wd.osIds + wd.platformIds + wd.instanceOfIds + wd.genreIds)
                .distinct()
        }.orEmpty()

        val labelsDeferred = if (labelIds.isNotEmpty()) {
            attempted++
            async { providers.wikidataLabels(labelIds) }
        } else null

        val wikiDeferred = if (!enwikiTitle.isNullOrBlank()) {
            attempted++
            async { providers.wikipediaIntro(enwikiTitle) }
        } else null

        val flathubDeferred = if (!fhId.isNullOrBlank()) {
            attempted++
            async { providers.flathubApp(fhId) }
        } else null

        val appStoreDeferred = if (!asId.isNullOrBlank()) {
            attempted++
            async { providers.appStoreLookup(asId, beforeAppStoreRequest) }
        } else null

        if (labelsDeferred != null) {
            val r = labelsDeferred.await()
            if (r.isFailure) {
                failures++
                lastError = lastError ?: r.exceptionOrNull()
            } else {
                labels = r.getOrDefault(emptyMap())
            }
        }

        val wikipedia = wikiDeferred?.await()?.let { r ->
            if (r.isFailure) {
                failures++
                lastError = lastError ?: r.exceptionOrNull()
                null
            } else r.getOrNull()
        }

        val flathub = flathubDeferred?.await()?.let { r ->
            if (r.isFailure) {
                failures++
                lastError = lastError ?: r.exceptionOrNull()
                null
            } else r.getOrNull()
        }

        val appStore = appStoreDeferred?.await()?.let { r ->
            if (r.isFailure) {
                failures++
                lastError = lastError ?: r.exceptionOrNull()
                null
            } else r.getOrNull()
        }

        if (attempted > 0 && failures >= attempted && lastError != null) {
            return@coroutineScope Result.failure(lastError)
        }
        if (strict && failures > 0 && lastError != null) {
            return@coroutineScope Result.failure(lastError)
        }

        val merged = mergeDetails(
            anchorTitle = anchorTitle,
            wikidata = wikidataEntity,
            labels = labels,
            wikipedia = wikipedia,
            flathub = flathub,
            appStore = appStore
        )

        if (merged != null) {
            return@coroutineScope Result.success(merged)
        }
        val hitFallback = fallbackHit?.takeIf { hasAnyHitContent(it) }?.let(::hitToDetails)
        if (hitFallback != null) {
            return@coroutineScope Result.success(hitFallback)
        }
        Result.success(null)
    }

    private suspend fun findWikidataByStoreIds(
        flathubId: String?,
        appStoreId: String?,
        providers: SoftwareProviders
    ): WikidataSoftwareEntity? {
        val statements = listOfNotNull(
            flathubId?.trim()?.takeIf { it.isNotBlank() }?.let { WIKIDATA_FLATHUB_ID_PROP to it },
            appStoreId?.trim()?.takeIf { it.isNotBlank() }?.let { WIKIDATA_APP_STORE_ID_PROP to it }
        )
        for ((prop, value) in statements) {
            val qid = providers.wikidataByStatement(prop, value).getOrNull() ?: continue
            val entity = providers.wikidataEntity(qid).getOrNull()
            if (entity != null) return entity
        }
        return null
    }

    internal fun mergeDetails(
        anchorTitle: String,
        wikidata: WikidataSoftwareEntity?,
        labels: Map<String, String>,
        wikipedia: WikipediaIntro?,
        flathub: FlathubApp?,
        appStore: AppStoreApp?
    ): SoftwareDetails? {
        if (wikidata == null && flathub == null && appStore == null) return null

        val externalId: String
        val externalSource: String
        when {
            wikidata != null -> {
                externalId = wikidata.qid
                externalSource = ExternalSources.WIKIDATA
            }
            flathub != null -> {
                externalId = flathub.appId
                externalSource = ExternalSources.FLATHUB
            }
            else -> {
                externalId = appStore!!.trackId
                externalSource = ExternalSources.APP_STORE
            }
        }

        val title = wikidata?.label?.takeIf { it.isNotBlank() }
            ?: flathub?.name?.takeIf { it.isNotBlank() }
            ?: appStore?.name?.takeIf { it.isNotBlank() }
            ?: anchorTitle

        val wdDevelopers = wikidata?.developerIds.orEmpty()
            .mapNotNull { labels[it] }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val fhDevelopers = listOfNotNull(flathub?.developerName?.trim()?.takeIf { it.isNotBlank() })
        val asDevelopers = listOfNotNull(appStore?.developer?.trim()?.takeIf { it.isNotBlank() })
        val developers = when {
            wdDevelopers.isNotEmpty() -> wdDevelopers
            fhDevelopers.isNotEmpty() -> fhDevelopers
            else -> asDevelopers
        }

        val publishers = wikidata?.publisherIds.orEmpty()
            .mapNotNull { labels[it] }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

        val wdLicense = wikidata?.licenseIds.orEmpty()
            .mapNotNull { labels[it] }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
            .takeIf { it.isNotBlank() }
        val license = wdLicense ?: flathub?.license?.trim()?.takeIf { it.isNotBlank() }

        val latestVersion = wikidata?.latestVersion?.takeIf { it.isNotBlank() }
            ?: flathub?.latestVersion?.takeIf { it.isNotBlank() }
            ?: appStore?.version?.takeIf { it.isNotBlank() }

        val websiteUrl = wikidata?.websiteUrl?.takeIf { it.isNotBlank() }
            ?: flathub?.homepageUrl?.takeIf { it.isNotBlank() }
            ?: appStore?.sellerUrl?.takeIf { it.isNotBlank() }

        val wikiBody = wikipedia?.extract?.trim()?.takeIf { it.isNotBlank() }
        val fhBody = flathub?.description?.trim()?.takeIf { it.isNotBlank() }
            ?: flathub?.summary?.trim()?.takeIf { it.isNotBlank() }
        val asBody = appStore?.description?.trim()?.takeIf { it.isNotBlank() }?.take(1200)
        val wdBody = wikidata?.description?.trim()?.takeIf { it.isNotBlank() }

        val body = wikiBody ?: fhBody ?: asBody ?: wdBody
        val enwiki = wikidata?.enwikiTitle?.takeIf { it.isNotBlank() }
        val wikipediaUrl = if (wikiBody != null && body == wikiBody && enwiki != null) {
            wikipediaArticleUrl(enwiki)
        } else {
            null
        }

        val description = buildSoftwareDescriptionWithMetadata(
            body = body,
            developers = developers,
            publishers = publishers,
            license = license,
            latestVersion = latestVersion,
            websiteUrl = websiteUrl,
            wikipediaUrl = wikipediaUrl
        ).takeIf { it.isNotBlank() }

        val iconUrl = flathub?.iconUrl?.takeIf { it.isNotBlank() }
            ?: appStore?.artworkUrl?.takeIf { it.isNotBlank() }
            ?: wikidata?.logoFile?.takeIf { it.isNotBlank() }?.let { WikidataApiClient.commonsFileUrl(it) }
            ?: wikipedia?.thumbnailUrl?.takeIf { it.isNotBlank() }

        val releaseDateMillis = wikidata?.releaseDateMillis ?: appStore?.releaseDateMillis

        val wdPlatforms = (wikidata?.osIds.orEmpty() + wikidata?.platformIds.orEmpty()).mapNotNull { labels[it] }
        val fhPlatforms = if (flathub != null) listOf("Linux") else emptyList()
        val asPlatforms = appStore?.platforms.orEmpty()
        val wpPlatforms = wikipedia?.platforms.orEmpty()
        val platforms = SoftwarePlatforms.fromProvider(wdPlatforms + wpPlatforms + fhPlatforms + asPlatforms)

        val wdGenres = wikidata?.genreIds.orEmpty().mapNotNull { labels[it] }
        val isFreeFromWikidata = wikidata?.let { wd ->
            "Q506883" in wd.instanceOfIds ||
                (wd.instanceOfIds + wd.licenseIds).any { id ->
                    val lbl = labels[id]?.lowercase(Locale.ROOT).orEmpty()
                    lbl.contains("free software") || lbl.contains("open-source") || lbl.contains("open source")
                }
        } == true
        val isFree = flathub?.isFreeLicense == true || isFreeFromWikidata

        val rawTags = buildList {
            addAll(flathub?.categories.orEmpty())
            addAll(appStore?.genres.orEmpty())
            addAll(wdGenres)
            if (isFree) add("Open Source")
        }
        val seenTags = HashSet<String>()
        val tags = rawTags
            .map { it.trim() }
            .filter { it.isNotEmpty() && seenTags.add(it.lowercase(Locale.ROOT)) }
            .take(8)

        val score = if (appStore?.rating != null && appStore.ratingCount >= 5) {
            appStore.rating * 2f
        } else {
            null
        }
        val scoreSource = if (score != null) ExternalSources.APP_STORE else null

        val alternateTitles = MetadataMergeRules.capAlternateTitles(
            MetadataMergeRules.mergeAlternateTitles(
                entryTitle = title,
                current = emptyList(),
                incoming = wikidata?.aliases.orEmpty() + listOfNotNull(wikidata?.label, flathub?.name, appStore?.name),
                confirmedMatch = true
            )
        )

        return SoftwareDetails(
            externalId = externalId,
            externalSource = externalSource,
            title = title,
            description = description,
            developers = developers,
            publishers = publishers,
            iconUrl = iconUrl,
            releaseDateMillis = releaseDateMillis,
            platforms = platforms,
            tags = tags,
            license = license,
            latestVersion = latestVersion,
            websiteUrl = websiteUrl,
            score = score,
            scoreSource = scoreSource,
            alternateTitles = alternateTitles,
            wikidataId = wikidata?.qid,
            flathubId = flathub?.appId ?: wikidata?.flathubId,
            appStoreId = appStore?.trackId ?: wikidata?.appStoreId
        )
    }

    internal suspend fun searchWikidataHits(
        query: String,
        providers: SoftwareProviders = SoftwareProviders.Live
    ): Result<List<SoftwareSearchResult>> {
        val entitiesRes = providers.wikidataSearch(query, 10)
        if (entitiesRes.isFailure) return Result.failure(entitiesRes.exceptionOrNull()!!)
        val entities = entitiesRes.getOrDefault(emptyList())
        if (entities.isEmpty()) return Result.success(emptyList())

        val devIds = entities.flatMap { it.developerIds }
        val extraIds = entities.flatMap { it.osIds + it.platformIds + it.licenseIds }
        val labelIds = (devIds + extraIds).distinct()
        val labels = if (labelIds.isNotEmpty()) {
            providers.wikidataLabels(labelIds).getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        val hits = entities.map { e ->
            val dev = e.developerIds.mapNotNull { labels[it] }.distinct().joinToString(", ").takeIf { it.isNotBlank() }
            val plats = SoftwarePlatforms.fromProvider((e.osIds + e.platformIds).mapNotNull { labels[it] })
            val lic = e.licenseIds.mapNotNull { labels[it] }.distinct().joinToString(", ").takeIf { it.isNotBlank() }
            SoftwareSearchResult(
                externalId = e.qid,
                externalSource = ExternalSources.WIKIDATA,
                title = e.label.ifBlank { e.qid },
                developer = dev,
                summary = e.description,
                iconUrl = e.logoFile?.let { WikidataApiClient.commonsFileUrl(it) },
                releaseDateMillis = e.releaseDateMillis,
                platforms = plats,
                tags = emptyList(),
                license = lic,
                score = null,
                webUrl = "https://www.wikidata.org/wiki/${e.qid}",
                wikidataId = e.qid,
                flathubId = e.flathubId,
                appStoreId = e.appStoreId,
                aliases = e.aliases
            )
        }
        return Result.success(hits)
    }

    /**
     * True when [hit] confidently names the same software as [entry] (by title, or by one of the
     * hit's aliases when [useAliases]) and its developer does not contradict the entry's.
     */
    private fun isSyncMatch(entry: MediaEntry, hit: SoftwareSearchResult, useAliases: Boolean): Boolean {
        val candidateAltTitles = if (useAliases) hit.aliases.joinToString("\n").takeIf { it.isNotBlank() } ?: return false else null
        return TitleMatch.isConfidentExactMatch(entry.title, hit.title, candidateAltTitles, entry.alternateTitle) &&
            MediaRepository.isSoftwareIdentityCompatible(
                entry,
                MediaEntry(
                    title = hit.title,
                    mediaType = MediaType.SOFTWARE,
                    status = entry.status,
                    creator = hit.developer
                )
            )
    }

    private suspend fun runProviderSafe(
        block: suspend () -> Result<List<SoftwareSearchResult>>
    ): Result<List<SoftwareSearchResult>> = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun isSameSoftware(a: SoftwareSearchResult, b: SoftwareSearchResult): Boolean {
        if (!a.wikidataId.isNullOrBlank() && a.wikidataId.equals(b.wikidataId, ignoreCase = true)) return true
        if (!a.flathubId.isNullOrBlank() && a.flathubId.equals(b.flathubId, ignoreCase = true)) return true
        if (!a.appStoreId.isNullOrBlank() && a.appStoreId.equals(b.appStoreId, ignoreCase = true)) return true
        val normA = normalizeTitle(a.title)
        val normB = normalizeTitle(b.title)
        if (normA.isEmpty() || normA != normB) return false
        return developersLooselyMatch(a.developer, b.developer)
    }

    private fun developersLooselyMatch(a: String?, b: String?): Boolean {
        val ca = a?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return false
        val cb = b?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return false
        return ca == cb || ca.contains(cb) || cb.contains(ca)
    }

    private fun mergePair(first: SoftwareSearchResult, second: SoftwareSearchResult): SoftwareSearchResult {
        val (anchor, other) = if (sourcePriority(first.externalSource) <= sourcePriority(second.externalSource)) {
            first to second
        } else {
            second to first
        }
        val candidates = listOf(anchor, other)
        val bestIcon = candidates
            .sortedBy { iconPriority(it.externalSource) }
            .firstNotNullOfOrNull { it.iconUrl?.takeIf { url -> url.isNotBlank() } }
        val bestDate = candidates
            .sortedBy { releaseDatePriority(it.externalSource) }
            .firstNotNullOfOrNull { it.releaseDateMillis }
        val mergedPlatforms = SoftwarePlatforms.fromProvider(anchor.platforms + other.platforms)
            .ifEmpty { (anchor.platforms + other.platforms).distinct() }
        val seenTags = HashSet<String>()
        val mergedTags = candidates
            .sortedBy { tagPriority(it.externalSource) }
            .flatMap { it.tags }
            .map { it.trim() }
            .filter { it.isNotEmpty() && seenTags.add(it.lowercase(Locale.ROOT)) }
            .take(8)

        return anchor.copy(
            developer = anchor.developer?.takeIf { it.isNotBlank() } ?: other.developer,
            summary = anchor.summary?.takeIf { it.isNotBlank() } ?: other.summary,
            iconUrl = bestIcon,
            releaseDateMillis = bestDate,
            platforms = mergedPlatforms,
            tags = mergedTags,
            license = anchor.license?.takeIf { it.isNotBlank() } ?: other.license,
            score = anchor.score ?: other.score,
            wikidataId = anchor.wikidataId ?: other.wikidataId,
            flathubId = anchor.flathubId ?: other.flathubId,
            appStoreId = anchor.appStoreId ?: other.appStoreId,
            aliases = (anchor.aliases + other.aliases).distinctBy { it.lowercase(Locale.ROOT) }
        )
    }

    private fun sourcePriority(source: String?): Int = when (ExternalSources.canonical(source)) {
        ExternalSources.WIKIDATA -> 0
        ExternalSources.FLATHUB -> 1
        ExternalSources.APP_STORE -> 2
        else -> 3
    }

    private fun iconPriority(source: String?): Int = when (ExternalSources.canonical(source)) {
        ExternalSources.FLATHUB -> 0
        ExternalSources.APP_STORE -> 1
        ExternalSources.WIKIDATA -> 2
        else -> 3
    }

    private fun tagPriority(source: String?): Int = when (ExternalSources.canonical(source)) {
        ExternalSources.FLATHUB -> 0
        ExternalSources.APP_STORE -> 1
        ExternalSources.WIKIDATA -> 2
        else -> 3
    }

    private fun releaseDatePriority(source: String?): Int = when (ExternalSources.canonical(source)) {
        ExternalSources.WIKIDATA -> 0
        ExternalSources.APP_STORE -> 1
        ExternalSources.FLATHUB -> 2
        else -> 3
    }

    private fun hasAnyHitContent(hit: SoftwareSearchResult): Boolean =
        hit.title.isNotBlank() && (
            !hit.developer.isNullOrBlank() ||
                !hit.summary.isNullOrBlank() ||
                !hit.iconUrl.isNullOrBlank() ||
                hit.platforms.isNotEmpty() ||
                !hit.license.isNullOrBlank() ||
                hit.score != null
            )

    private fun hitToDetails(hit: SoftwareSearchResult): SoftwareDetails {
        val devs = listOfNotNull(hit.developer?.trim()?.takeIf { it.isNotBlank() })
        return SoftwareDetails(
            externalId = hit.externalId,
            externalSource = hit.externalSource,
            title = hit.title,
            description = buildSoftwareDescriptionWithMetadata(
                body = hit.summary,
                developers = devs,
                publishers = emptyList(),
                license = hit.license,
                latestVersion = null,
                websiteUrl = null,
                wikipediaUrl = null
            ).takeIf { it.isNotBlank() },
            developers = devs,
            iconUrl = hit.iconUrl,
            releaseDateMillis = hit.releaseDateMillis,
            platforms = hit.platforms,
            tags = hit.tags,
            license = hit.license,
            score = hit.score,
            scoreSource = if (hit.score != null && ExternalSources.canonical(hit.externalSource) == ExternalSources.APP_STORE) {
                ExternalSources.APP_STORE
            } else {
                null
            },
            wikidataId = hit.wikidataId,
            flathubId = hit.flathubId,
            appStoreId = hit.appStoreId
        )
    }
}
