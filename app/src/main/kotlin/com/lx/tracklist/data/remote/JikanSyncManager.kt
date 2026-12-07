package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.google.gson.Gson
import com.lx.tracklist.LXApplication
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private data class JikanSyncItemResult(
    val hasChanges: Boolean,
    val isSuccess: Boolean,
    val errorMessage: String? = null,
    val isRateLimit: Boolean = false
)

data class JikanSyncProgress(
    val isRunning: Boolean = false,
    val profileId: Long? = null,
    val profileName: String? = null,
    val currentTitle: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val updatedCount: Int = 0,
    val failedCount: Int = 0,
    val lastErrorMessage: String? = null,
    val statusMessage: String? = null,
    val isCompleted: Boolean = false
) {
    val progressFraction: Float
        get() = if (totalCount > 0) (completedCount.toFloat() / totalCount).coerceIn(0f, 1f) else 0f
}

object JikanSyncManager {

    private const val TAG = "JikanSync"
    private val gson = Gson()

    private val _syncState = MutableStateFlow(JikanSyncProgress())
    val syncState: StateFlow<JikanSyncProgress> = _syncState.asStateFlow()

    private val _lastResult = MutableStateFlow<SyncResult?>(null)
    val lastResult: StateFlow<SyncResult?> = _lastResult.asStateFlow()

    private var syncJob: Job? = null
    private val cancelNotified = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isEligibleMediaForMal(mediaType: MediaType): Boolean {
        return mediaType == MediaType.ANIME ||
               mediaType == MediaType.MANGA ||
               mediaType == MediaType.MANHWA
    }

    fun isTachiyomiSource(entry: MediaEntry): Boolean {
        val src = (entry.externalSource ?: entry.foreignDatabaseSource)?.trim() ?: ""
        val extId = (entry.externalId ?: entry.foreignDatabaseId)?.trim() ?: ""
        return src.equals("TACHIYOMI", ignoreCase = true) ||
               src.contains("tachiyomi", ignoreCase = true) ||
               extId.startsWith("/manga/", ignoreCase = true) ||
               extId.startsWith("manga/", ignoreCase = true)
    }

    fun hasValidExternalId(entry: MediaEntry): Boolean {
        if (isTachiyomiSource(entry)) return false
        val src = (entry.externalSource ?: entry.foreignDatabaseSource)?.trim() ?: ""
        val rawId = (entry.externalId ?: entry.foreignDatabaseId)?.trim() ?: return false
        val isBook = src.equals("Google Books", ignoreCase = true) ||
                     src.equals("Open Library", ignoreCase = true) ||
                     entry.mediaType == MediaType.BOOK
        val id = if (src.equals("Open Library", ignoreCase = true) || isBook) {
            rawId.removePrefix("/works/").removePrefix("/").trim()
        } else {
            rawId
        }
        if (id.isBlank() || id.startsWith("/")) return false
        val canonSrc = ExternalSources.canonical(src, id)
        if (canonSrc == ExternalSources.MAL || canonSrc == ExternalSources.ANILIST) {
            return id.toLongOrNull() != null
        }
        if (canonSrc == ExternalSources.MANGADEX) {
            return id.length >= 32
        }
        if (canonSrc == ExternalSources.KITSU) {
            return id.isNotBlank()
        }
        if (canonSrc == ExternalSources.MUSICBRAINZ ||
            canonSrc == ExternalSources.APPLE_MUSIC ||
            entry.mediaType == MediaType.MUSIC
        ) {
            return id.isNotBlank()
        }
        if (isBook) {
            return id.isNotBlank()
        }
        return id.toLongOrNull() != null
    }

    fun extractMangaDexUuid(urlOrId: String): String? {
        val uuidRegex = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        return uuidRegex.find(urlOrId)?.value
    }

    fun extractNumericMalId(urlOrId: String): Long? {
        val trimmed = urlOrId.trim()
        trimmed.toLongOrNull()?.let { return it }
        val malPattern = Regex("(?:myanimelist\\.net/(?:manga|anime)/|/manga/|/anime/)(\\d+)")
        return malPattern.find(trimmed)?.groupValues?.get(1)?.toLongOrNull()
    }

    fun isMalSource(entry: MediaEntry): Boolean {
        if (SyncRouter.jobFor(entry) != SyncJob.JIKAN) return false
        if (!isEligibleMediaForMal(entry.mediaType) && entry.mediaType != MediaType.MOVIE && entry.mediaType != MediaType.SHOW) {
            return false
        }

        val rawSrc = entry.externalSource ?: entry.foreignDatabaseSource
        val rawId = entry.externalId ?: entry.foreignDatabaseId
        val canonicalSrc = ExternalSources.canonical(rawSrc, rawId)

        if (entry.mediaType == MediaType.MOVIE || entry.mediaType == MediaType.SHOW) {
            return canonicalSrc == ExternalSources.MAL || canonicalSrc == ExternalSources.ANILIST
        }

        return canonicalSrc == null ||
            canonicalSrc == ExternalSources.MAL ||
            canonicalSrc == ExternalSources.MANGADEX ||
            canonicalSrc == ExternalSources.ANILIST ||
            canonicalSrc == ExternalSources.KITSU
    }

    fun isMangaType(mediaType: MediaType): Boolean {
        return mediaType == MediaType.MANGA || mediaType == MediaType.MANHWA || mediaType == MediaType.BOOK
    }

    internal fun needsSync(
        entry: MediaEntry,
        forceRefresh: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (isTachiyomiSource(entry)) return false
        val isVideo = entry.mediaType == MediaType.ANIME || entry.mediaType == MediaType.MOVIE || entry.mediaType == MediaType.SHOW
        val missingCover = entry.coverImageUri.isNullOrBlank()
        val missingDescription = entry.description.isNullOrBlank()
        val missingTotalUnit = when {
            entry.mediaType == MediaType.MOVIE -> entry.durationMinutes == null || entry.durationMinutes <= 0
            isVideo -> entry.totalEpisodes <= 0 || entry.episodeLengthMinutes == null || entry.episodeLengthMinutes <= 0
            else -> entry.totalChapters <= 0
        }
        return SyncJobReadiness.evaluateNeedsSync(
            entry = entry,
            forceRefresh = forceRefresh,
            hasValidId = hasValidExternalId(entry),
            missingEssentialField = missingCover || missingDescription || missingTotalUnit,
            now = now
        )
    }

    fun startSync(
        context: Context,
        repository: MediaRepository,
        forceRefresh: Boolean = false,
        targetEntryIds: Set<Long>? = null,
        targetProfileId: Long? = null,
        targetProfileName: String? = null,
        replaceCustomCovers: Boolean = false
    ) {
        val profileId = targetProfileId ?: repository.activeUser.value.id
        val profileName = targetProfileName ?: repository.activeUser.value.name

        if (_syncState.value.isRunning) {
            if (_syncState.value.profileId == profileId) {
                return
            } else {
                cancelSync(context)
            }
        }

        cancelNotified.set(false)
        _syncState.update {
            it.copy(
                isRunning = true,
                profileId = profileId,
                profileName = profileName,
                totalCount = 0,
                completedCount = 0,
                pendingCount = 0,
                updatedCount = 0,
                failedCount = 0,
                lastErrorMessage = null,
                currentTitle = "",
                statusMessage = if (!forceRefresh) "Checking cover images..." else "Preparing sync...",
                isCompleted = false
            )
        }

        syncJob = scope.launch {
            SyncForegroundService.start(context, profileName)
            NotificationHelper.initNotificationChannels(context)
            try {

            // Find eligible entries strictly for this profile
            val allEntries = repository.getAllEntriesForUserSync(profileId)
            val entriesPool = if (targetEntryIds != null) {
                allEntries.filter { targetEntryIds.contains(it.id) }
            } else {
                allEntries
            }

            val malEntries = entriesPool.filter { isMalSource(it) && it.title.isNotBlank() }

            // Probe covers for broken image URLs so "Fetch Missing" picks them up
            if (!forceRefresh) {
                _syncState.update {
                    it.copy(
                        profileId = profileId,
                        profileName = profileName,
                        statusMessage = "Checking cover images..."
                    )
                }
                FailedCoverTracker.probeBrokenCovers(malEntries, context)
            }

            val eligible = if (targetEntryIds != null) malEntries else malEntries.filter { needsSync(it, forceRefresh) }

            val total = eligible.size
            if (total == 0) {
                val msg = if (targetEntryIds != null) {
                    if (entriesPool.isEmpty()) {
                        "Selected entries not found."
                    } else if (malEntries.isEmpty()) {
                        "Selected entries are not eligible for MAL sync."
                    } else {
                        "Selected entries already have posters & details."
                    }
                } else {
                    if (malEntries.isEmpty()) {
                        "No eligible anime, manga, or manhwa entries found to sync."
                    } else {
                        "All ${malEntries.size} entries already have MAL IDs, posters & details."
                    }
                }
                _syncState.update {
                    it.copy(
                        isRunning = false,
                        profileId = profileId,
                        profileName = profileName,
                        totalCount = 0,
                        completedCount = 0,
                        pendingCount = 0,
                        updatedCount = 0,
                        failedCount = 0,
                        currentTitle = "",
                        statusMessage = null,
                        isCompleted = true
                    )
                }
                _lastResult.value = SyncJobReadiness.buildSyncResult(emptyOrInfoMessage = msg)
                NotificationHelper.showJikanSyncComplete(
                    context = context,
                    completed = 0,
                    total = 0,
                    updated = 0,
                    failed = 0,
                    lastError = msg,
                    isCancelled = false,
                    profileName = profileName
                )
                SyncForegroundService.checkAndStop(context)
                return@launch
            }

            val startMsg = if (targetEntryIds != null) {
                "Starting sync for $total selected entries..."
            } else {
                "Starting sync for $total MAL entries..."
            }
            _syncState.update {
                it.copy(
                    isRunning = true,
                    profileId = profileId,
                    profileName = profileName,
                    totalCount = total,
                    completedCount = 0,
                    pendingCount = total,
                    updatedCount = 0,
                    failedCount = 0,
                    lastErrorMessage = null,
                    currentTitle = "",
                    statusMessage = startMsg,
                    isCompleted = false
                )
            }

            var completed = 0
            var updated = 0
            var failed = 0
            var lastError: String? = null

            var currentBatchSize = 2
            val minBatchSize = 1
            val maxBatchSize = 3
            var interBatchDelayMs = 350L
            var consecutiveCleanBatches = 0
            val mutex = Mutex()
            val activeTitles = ConcurrentHashMap.newKeySet<String>()

            var index = 0
            while (index < eligible.size) {
                coroutineContext.ensureActive()
                val batchSize = currentBatchSize.coerceIn(minBatchSize, maxBatchSize)
                val chunk = eligible.subList(index, minOf(index + batchSize, eligible.size))

                val chunkTitles = chunk.joinToString(", ") { it.title }
                _syncState.update {
                    it.copy(
                        profileId = profileId,
                        profileName = profileName,
                        currentTitle = if (chunk.size == 1) chunk[0].title else "${chunk.size} syncing: ${chunkTitles.take(50)}...",
                        statusMessage = "Syncing ${chunk.size} items in parallel..."
                    )
                }

                var hadRateLimit = false

                coroutineScope {
                    chunk.mapIndexed { chunkIdx, entry ->
                        async {
                            coroutineContext.ensureActive()
                            if (chunkIdx > 0) delay(chunkIdx * 250L)
                            activeTitles.add(entry.title)
                            try {
                                val outcome = syncSingleEntry(
                                    context = context,
                                    repository = repository,
                                    entry = entry,
                                    profileId = profileId,
                                    forceRefresh = forceRefresh,
                                    replaceCustomCovers = replaceCustomCovers
                                )
                                activeTitles.remove(entry.title)
                                val currentFetching = activeTitles.firstOrNull() ?: entry.title
                                mutex.withLock {
                                    completed++
                                    if (outcome.isSuccess) {
                                        if (outcome.hasChanges) updated++
                                    } else {
                                        failed++
                                        lastError = outcome.errorMessage
                                        if (outcome.isRateLimit) hadRateLimit = true
                                    }
                                    val pending = total - completed
                                    _syncState.update {
                                        it.copy(
                                            completedCount = completed,
                                            pendingCount = pending,
                                            updatedCount = updated,
                                            failedCount = failed,
                                            lastErrorMessage = lastError,
                                            currentTitle = currentFetching,
                                            statusMessage = "Synced $completed / $total ($updated updated${if (failed > 0) ", $failed failed" else ""})"
                                        )
                                    }
                                }
                            } catch (e: CancellationException) {
                                activeTitles.remove(entry.title)
                                throw e
                            } catch (e: Exception) {
                                activeTitles.remove(entry.title)
                                val currentFetching = activeTitles.firstOrNull() ?: entry.title
                                val err = e.message ?: "Unknown error"
                                mutex.withLock {
                                    completed++
                                    failed++
                                    lastError = err
                                    if (err.contains("429", ignoreCase = true)) hadRateLimit = true
                                    val pending = total - completed
                                    _syncState.update {
                                        it.copy(
                                            completedCount = completed,
                                            pendingCount = pending,
                                            updatedCount = updated,
                                            failedCount = failed,
                                            lastErrorMessage = lastError,
                                            currentTitle = currentFetching
                                        )
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }

                index += chunk.size

                if (hadRateLimit) {
                    currentBatchSize = (currentBatchSize - 1).coerceAtLeast(minBatchSize)
                    interBatchDelayMs = (interBatchDelayMs + 300L).coerceAtMost(1500L)
                    consecutiveCleanBatches = 0
                    Log.w(TAG, "Rate limit hit during batch. Reduced batch size to $currentBatchSize, delay to ${interBatchDelayMs}ms")
                    delay(1500L)
                } else {
                    consecutiveCleanBatches++
                    if (consecutiveCleanBatches >= 2 && currentBatchSize < maxBatchSize) {
                        currentBatchSize++
                        interBatchDelayMs = (interBatchDelayMs - 50L).coerceAtLeast(100L)
                        consecutiveCleanBatches = 0
                    }
                    if (interBatchDelayMs > 0 && index < eligible.size) {
                        delay(interBatchDelayMs)
                    }
                }
            }

            val isCancelled = !coroutineContext.isActive
            _syncState.update {
                it.copy(
                    isRunning = false,
                    profileId = profileId,
                    profileName = profileName,
                    currentTitle = "",
                    statusMessage = null,
                    isCompleted = true
                )
            }

            _lastResult.value = SyncJobReadiness.buildSyncResult(
                updated = updated,
                failed = failed,
                total = total,
                lastError = lastError,
                isCancelled = isCancelled
            )
            if (!isCancelled || cancelNotified.compareAndSet(false, true)) {
                NotificationHelper.showJikanSyncComplete(
                    context = context,
                    completed = completed,
                    total = total,
                    updated = updated,
                    failed = failed,
                    lastError = lastError,
                    isCancelled = isCancelled,
                    profileName = profileName
                )
            }
            } catch (e: CancellationException) {
                val wasRunning = _syncState.value.isRunning
                val snap = _syncState.value
                _syncState.update {
                    it.copy(
                        isRunning = false,
                        profileId = null,
                        profileName = null,
                        currentTitle = "",
                        statusMessage = null,
                        isCompleted = false
                    )
                }
                if (wasRunning) {
                    _lastResult.value = SyncJobReadiness.buildSyncResult(
                        updated = snap.updatedCount,
                        failed = snap.failedCount,
                        total = snap.totalCount,
                        isCancelled = true
                    )
                    if (cancelNotified.compareAndSet(false, true)) {
                        NotificationHelper.showJikanSyncComplete(
                            context = context,
                            completed = snap.completedCount,
                            total = snap.totalCount,
                            updated = snap.updatedCount,
                            failed = snap.failedCount,
                            lastError = null,
                            isCancelled = true,
                            profileName = profileName
                        )
                    }
                }
                throw e
            } finally {
                SyncForegroundService.checkAndStop(context)
            }
        }
    }

    internal enum class JikanLookupKind {
        MANGADEX_ID,
        ANILIST_ID,
        KITSU_ID,
        MAL_ID,
        TITLE_SEARCH
    }

    internal data class JikanLookupPlan(
        val kind: JikanLookupKind,
        val idOrTitle: String
    )

    /**
     * Resolves the authoritative primary lookup strategy from the entry's stored external ID/source
     * so linked Anime/Manga/Manhwa always query by their stored ID before any title fallback.
     */
    internal fun resolveStoredLookupPlan(entry: MediaEntry): JikanLookupPlan {
        val extIdStr = (entry.externalId ?: entry.foreignDatabaseId)?.trim().orEmpty()
        val extSrcRaw = entry.externalSource ?: entry.foreignDatabaseSource
        val canonicalSrc = ExternalSources.canonical(extSrcRaw, extIdStr)
        val detectedMdUuid = extIdStr.takeIf { it.isNotBlank() }?.let { extractMangaDexUuid(it) }

        if ((canonicalSrc == ExternalSources.MANGADEX && extIdStr.isNotBlank()) || detectedMdUuid != null) {
            return JikanLookupPlan(JikanLookupKind.MANGADEX_ID, detectedMdUuid ?: extIdStr)
        }
        if (canonicalSrc == ExternalSources.ANILIST) {
            val aniId = extIdStr.toLongOrNull()?.takeIf { it > 0L }
            if (aniId != null) {
                return JikanLookupPlan(JikanLookupKind.ANILIST_ID, aniId.toString())
            }
        }
        if (canonicalSrc == ExternalSources.KITSU && extIdStr.isNotBlank()) {
            return JikanLookupPlan(JikanLookupKind.KITSU_ID, extIdStr)
        }
        if (canonicalSrc == null || canonicalSrc == ExternalSources.MAL) {
            val malId = extIdStr.toLongOrNull()?.takeIf { it > 0L }
            if (malId != null) {
                return JikanLookupPlan(JikanLookupKind.MAL_ID, malId.toString())
            }
        }
        return JikanLookupPlan(JikanLookupKind.TITLE_SEARCH, entry.title)
    }

    private suspend fun syncSingleEntry(
        context: Context,
        repository: MediaRepository,
        entry: MediaEntry,
        profileId: Long,
        forceRefresh: Boolean,
        replaceCustomCovers: Boolean = false
    ): JikanSyncItemResult {
        val isManga = isMangaType(entry.mediaType)
        val isManhwa = entry.mediaType == MediaType.MANHWA
        val plan = resolveStoredLookupPlan(entry)
        val aniListId = if (plan.kind == JikanLookupKind.ANILIST_ID) plan.idOrTitle.toLongOrNull() else null
        val malId = if (plan.kind == JikanLookupKind.MAL_ID) plan.idOrTitle.toLongOrNull() else null

        suspend fun fetchPrimary(): Result<JikanMediaDetails> = when (plan.kind) {
            JikanLookupKind.MANGADEX_ID ->
                MangaDexApiClient.fetchMangaDetails(plan.idOrTitle)
            JikanLookupKind.ANILIST_ID ->
                JikanApiClient.queryAniListById(aniListId = plan.idOrTitle.toLong(), isManga = isManga)
            JikanLookupKind.KITSU_ID ->
                KitsuApiClient.fetchDetailsById(plan.idOrTitle, isAnime = !isManga)
            JikanLookupKind.MAL_ID -> {
                val id = plan.idOrTitle.toLong()
                if (entry.isAiring && !isManga) {
                    val aniRes = JikanApiClient.queryAniList(malId = id, isManga = false)
                    if (aniRes.isSuccess) aniRes else JikanApiClient.fetchMediaDetails(malId = id, isManga = false, title = entry.title, isManhwa = false)
                } else {
                    JikanApiClient.fetchMediaDetails(malId = id, isManga = isManga, title = entry.title, isManhwa = isManhwa)
                }
            }
            JikanLookupKind.TITLE_SEARCH ->
                JikanApiClient.searchMediaDetailsByTitle(title = entry.title, isManga = isManga, isManhwa = isManhwa)
        }

        var usedFallbackResolution = false
        var detailsResult: Result<JikanMediaDetails> = fetchPrimary()

        if (detailsResult.isFailure && (detailsResult.exceptionOrNull() is RateLimitException || detailsResult.exceptionOrNull()?.message?.contains("429") == true)) {
            delay(1500L)
            detailsResult = fetchPrimary()
        }

        if (detailsResult.isFailure && plan.kind != JikanLookupKind.TITLE_SEARCH) {
            val titleRes = JikanApiClient.searchMediaDetailsByTitle(
                title = entry.title,
                isManga = isManga,
                isManhwa = isManhwa
            )
            if (titleRes.isSuccess) {
                detailsResult = titleRes
                usedFallbackResolution = true
            }
        }

        if (detailsResult.isFailure) {
            val descAniIds = TachiyomiResolverManager.extractAniListIdsFromDescription(entry.description, preferManga = isManga)
                .filter { it != aniListId }
            for (descId in descAniIds) {
                val res = JikanApiClient.queryAniListById(aniListId = descId, isManga = isManga)
                if (res.isSuccess) {
                    detailsResult = res
                    usedFallbackResolution = true
                    break
                }
            }
        }

        if (detailsResult.isFailure) {
            val altTitles = TachiyomiResolverManager.getCombinedAlternateTitles(entry)
            for (alt in altTitles.take(3)) {
                val res = JikanApiClient.searchMediaDetailsByTitle(
                    title = alt,
                    isManga = isManga,
                    isManhwa = isManhwa
                )
                if (res.isSuccess) {
                    detailsResult = res
                    usedFallbackResolution = true
                    break
                }
            }
        }

        if (detailsResult.isSuccess) {
            val details = detailsResult.getOrNull()
            try {
                Log.d(TAG, "Successfully resolved entry '${entry.title}' (malId=${details?.malId}): poster=${details?.posterUrl}, duration=${details?.durationMinutes}, provider=${details?.sourceProvider}")
            } catch (_: RuntimeException) {}
            if (details != null) {
                var candidateExtId: String? = entry.externalId
                var candidateExtSource: String? = entry.externalSource
                val needsInitialExternalId = candidateExtId.isNullOrBlank() || !hasValidExternalId(entry)
                if (needsInitialExternalId) {
                    val ref = details.preferredExternalRef()
                    if (ref != null) {
                        candidateExtSource = ref.first
                        candidateExtId = ref.second
                    } else if (ExternalSources.canonical(details.sourceProvider) == ExternalSources.MANGADEX) {
                        val mdId = details.url?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                        if (!mdId.isNullOrBlank()) {
                            candidateExtId = mdId
                            candidateExtSource = ExternalSources.MANGADEX
                        }
                    }
                }

                val fetchedRelatedJson = if ((entry.relatedEntriesJson.isNullOrBlank() || forceRefresh) && candidateExtId != null) {
                    if (!details.relatedMedia.isNullOrEmpty()) {
                        gson.toJson(details.relatedMedia)
                    } else {
                        val targetId = candidateExtId.toLongOrNull()
                        if (targetId != null || !candidateExtSource.isNullOrBlank()) {
                            val relRes = JikanApiClient.fetchRelatedEntries(
                                malId = targetId,
                                isManga = isMangaType(entry.mediaType),
                                title = entry.title,
                                externalSource = candidateExtSource,
                                externalId = candidateExtId
                            )
                            val relList = relRes.getOrNull()
                            if (!relList.isNullOrEmpty()) gson.toJson(relList) else null
                        } else null
                    }
                } else {
                    null
                }

                // BUG-17: Re-read latest row right before merging so concurrent user edits survive sync.
                val latest = repository.getEntryByIdSync(entry.id) ?: entry
                val isCoverBroken = FailedCoverTracker.isEntryCoverBroken(latest)
                val (updatedEntry, hasChanges) = applyJikanMetadataToFresh(
                    latest = latest,
                    details = details,
                    usedFallbackResolution = usedFallbackResolution,
                    isCoverBroken = isCoverBroken,
                    fetchedRelatedJson = fetchedRelatedJson,
                    forceRefresh = forceRefresh,
                    replaceCustomCovers = replaceCustomCovers
                )

                if (hasChanges && updatedEntry.coverImageUri != latest.coverImageUri && !updatedEntry.coverImageUri.isNullOrBlank()) {
                    FailedCoverTracker.markSuccess(latest.id, updatedEntry.coverImageUri)
                    try {
                        val imageLoader = Coil.imageLoader(context)
                        val request = ImageRequest.Builder(context)
                            .data(updatedEntry.coverImageUri)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                        imageLoader.enqueue(request)
                    } catch (_: Exception) {}
                }
                val effectiveUserId = if (updatedEntry.userId == 0L) profileId else updatedEntry.userId
                repository.updateMetadataOnly(updatedEntry.copy(userId = effectiveUserId))
                return JikanSyncItemResult(hasChanges = hasChanges, isSuccess = true)
            }
        }

        val err = detailsResult.exceptionOrNull()?.message ?: "Unknown error"
        try {
            Log.e(TAG, "Failed to sync entry ${entry.title} (malId=$malId): $err", detailsResult.exceptionOrNull())
        } catch (_: RuntimeException) {}
        val isRateLimit = detailsResult.exceptionOrNull() is RateLimitException || err.contains("429", ignoreCase = true)
        return JikanSyncItemResult(hasChanges = false, isSuccess = false, errorMessage = err, isRateLimit = isRateLimit)
    }

    internal fun applyJikanMetadataToFresh(
        latest: MediaEntry,
        details: JikanMediaDetails,
        usedFallbackResolution: Boolean = false,
        isCoverBroken: Boolean = false,
        fetchedRelatedJson: String? = null,
        forceRefresh: Boolean = false,
        now: Long = System.currentTimeMillis(),
        replaceCustomCovers: Boolean = false
    ): Pair<MediaEntry, Boolean> {
        var hasChanges = false
        var finalCoverUri: String? = latest.coverImageUri
        var finalExternalId: String? = latest.externalId
        var finalExternalSource: String? = latest.externalSource
        val isManga = isMangaType(latest.mediaType)

        // JOB-13: Never overwrite a valid stored external ID/source even when fallback details are used.
        val needsNewExternalId = finalExternalId.isNullOrBlank() || !hasValidExternalId(latest)
        if (needsNewExternalId) {
            val ref = details.preferredExternalRef()
            if (ref != null) {
                if (ref.first != latest.externalSource || ref.second != latest.externalId) {
                    finalExternalSource = ref.first
                    finalExternalId = ref.second
                    hasChanges = true
                }
            } else if (ExternalSources.canonical(details.sourceProvider) == ExternalSources.MANGADEX) {
                val mdId = details.url?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                if (!mdId.isNullOrBlank() && (mdId != latest.externalId || ExternalSources.MANGADEX != latest.externalSource)) {
                    finalExternalId = mdId
                    finalExternalSource = ExternalSources.MANGADEX
                    hasChanges = true
                }
            }
        } else {
            val canonicalLatestSource = ExternalSources.canonical(latest.externalSource, finalExternalId)
            if (canonicalLatestSource != null && canonicalLatestSource != latest.externalSource) {
                finalExternalSource = canonicalLatestSource
                hasChanges = true
            }
        }

        val resolvedPoster = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = latest.coverImageUri,
            incomingUri = details.posterUrl,
            isCoverBroken = isCoverBroken,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers
        )
        if (resolvedPoster != latest.coverImageUri && !resolvedPoster.isNullOrBlank()) {
            finalCoverUri = resolvedPoster
            hasChanges = true
        }

        val newEpisodeLength = if (latest.mediaType != MediaType.MOVIE && !isManga) {
            if (details.durationMinutes != null && details.durationMinutes > 0 &&
                (latest.episodeLengthMinutes == null || latest.episodeLengthMinutes == 0 || forceRefresh) &&
                details.durationMinutes != latest.episodeLengthMinutes
            ) {
                hasChanges = true
                details.durationMinutes
            } else {
                latest.episodeLengthMinutes
            }
        } else {
            latest.episodeLengthMinutes
        }

        val newDurationMinutes = if (latest.mediaType == MediaType.MOVIE) {
            if (details.durationMinutes != null && details.durationMinutes > 0 &&
                (latest.durationMinutes == null || latest.durationMinutes == 0 || forceRefresh) &&
                details.durationMinutes != latest.durationMinutes
            ) {
                hasChanges = true
                details.durationMinutes
            } else {
                latest.durationMinutes
            }
        } else {
            latest.durationMinutes
        }

        val newTotalEpisodes = if (!isManga && latest.mediaType != MediaType.MOVIE) {
            if (details.totalEpisodes != null && details.totalEpisodes > 0 &&
                (latest.totalEpisodes == 0 || forceRefresh) &&
                details.totalEpisodes != latest.totalEpisodes
            ) {
                hasChanges = true
                details.totalEpisodes
            } else {
                latest.totalEpisodes
            }
        } else {
            latest.totalEpisodes
        }

        val isEntryAiring = details.isAiring ?: latest.isAiring

        val newTotalChapters = if (isManga) {
            if (details.totalChapters != null && details.totalChapters > 0 &&
                (latest.totalChapters == 0 || forceRefresh || isEntryAiring) &&
                details.totalChapters != latest.totalChapters
            ) {
                hasChanges = true
                details.totalChapters
            } else {
                latest.totalChapters
            }
        } else {
            latest.totalChapters
        }

        val newAiredChapters = if (isManga) {
            val cand = details.airedChapters ?: if (isEntryAiring && details.totalChapters != null && details.totalChapters > 0) details.totalChapters else null
            if (cand != null && cand > 0 && cand != latest.airedChapters) {
                hasChanges = true
                cand
            } else {
                latest.airedChapters
            }
        } else {
            latest.airedChapters
        }

        val newTotalVolumes = if (isManga) {
            if (details.totalVolumes != null && details.totalVolumes > 0 &&
                (latest.totalVolumes == 0 || forceRefresh) &&
                details.totalVolumes != latest.totalVolumes
            ) {
                hasChanges = true
                details.totalVolumes
            } else {
                latest.totalVolumes
            }
        } else {
            latest.totalVolumes
        }

        val newAiredStartDate = if (details.airedStartDate != null &&
            (latest.airedStartDate == null || forceRefresh) &&
            details.airedStartDate != latest.airedStartDate
        ) {
            hasChanges = true
            details.airedStartDate
        } else {
            latest.airedStartDate
        }

        val newAiredEndDate = if (details.airedEndDate != null &&
            (latest.airedEndDate == null || forceRefresh) &&
            details.airedEndDate != latest.airedEndDate
        ) {
            hasChanges = true
            details.airedEndDate
        } else {
            latest.airedEndDate
        }

        val titleMatches = !details.title.isNullOrBlank() && TachiyomiResolverManager.isConfidentExactMatch(
            latest.title,
            details.title,
            details.alternateTitle,
            entryAltTitles = null
        )
        val resolvedAlternate = if (titleMatches) {
            resolveSyncedAlternateTitles(
                entryTitle = latest.title,
                currentAlternateTitle = latest.alternateTitle,
                incomingTitle = details.title,
                incomingAlternateTitle = details.alternateTitle
            ).joinToString("\n").takeIf { it.isNotBlank() }
        } else {
            null
        }
        val newAlternateTitle = when {
            titleMatches && resolvedAlternate != null && resolvedAlternate != latest.alternateTitle -> {
                hasChanges = true
                resolvedAlternate
            }
            !titleMatches && !details.alternateTitle.isNullOrBlank() &&
                (latest.alternateTitle.isNullOrBlank() || forceRefresh) &&
                details.alternateTitle != latest.alternateTitle -> {
                hasChanges = true
                details.alternateTitle
            }
            else -> latest.alternateTitle
        }

        val newTags = if (!details.tags.isNullOrBlank() &&
            (latest.tags.isNullOrBlank() || forceRefresh || titleMatches) &&
            details.tags != latest.tags
        ) {
            hasChanges = true
            details.tags
        } else {
            latest.tags
        }

        val curDesc = latest.description
        val newDescription = if (!details.synopsis.isNullOrBlank() &&
            (curDesc.isNullOrBlank() || forceRefresh) &&
            details.synopsis != curDesc
        ) {
            hasChanges = true
            details.synopsis
        } else {
            curDesc
        }

        val newIsAiring = if (details.isAiring != null && details.isAiring != latest.isAiring) {
            hasChanges = true
            details.isAiring
        } else {
            latest.isAiring
        }

        val candidateScoreSource = details.externalScoreSource?.let { ExternalSources.canonical(it) ?: it }
            ?: ExternalSources.MAL
        val (newExternalScore, newExternalScoreSource) = SyncJobReadiness.resolveScorePair(
            existingScore = latest.externalScore,
            existingScoreSource = latest.externalScoreSource,
            incomingScore = details.externalScore,
            incomingScoreSource = candidateScoreSource,
            forceRefresh = forceRefresh
        )
        if (newExternalScore != latest.externalScore || newExternalScoreSource != latest.externalScoreSource) {
            hasChanges = true
        }

        val candidateRelatedJson = when {
            !details.relatedMedia.isNullOrEmpty() -> gson.toJson(details.relatedMedia)
            !fetchedRelatedJson.isNullOrBlank() -> fetchedRelatedJson
            else -> null
        }
        val newRelatedJson = if ((latest.relatedEntriesJson.isNullOrBlank() || forceRefresh) &&
            !candidateRelatedJson.isNullOrBlank() &&
            candidateRelatedJson != latest.relatedEntriesJson
        ) {
            hasChanges = true
            candidateRelatedJson
        } else {
            latest.relatedEntriesJson
        }

        val resolvedAiring = resolveAiringMetadata(
            latest = latest,
            details = details,
            resolvedTotalEpisodes = newTotalEpisodes,
            resolvedStartDate = newAiredStartDate,
            resolvedIsAiring = newIsAiring,
            now = now
        )
        val newAiredEpisodes = resolvedAiring.airedEpisodes
        if (newAiredEpisodes != latest.airedEpisodes) hasChanges = true

        val newBroadcastTime = resolvedAiring.broadcastTime
        if (newBroadcastTime != latest.broadcastTime) hasChanges = true

        val newNextAiringEpoch = resolvedAiring.nextAiringEpoch
        if (newNextAiringEpoch != latest.nextAiringEpoch) hasChanges = true

        val normalizedLang = com.lx.tracklist.ui.search.OriginalLanguageRegistry.normalizeToIso6391(details.originalLanguage)
        val newOriginalLanguage = if (latest.originalLanguage.isNullOrBlank() && !normalizedLang.isNullOrBlank()) {
            hasChanges = true
            normalizedLang
        } else latest.originalLanguage

        val newCreator = if (!details.authors.isNullOrBlank() && (latest.creator.isNullOrBlank() || forceRefresh || titleMatches) && details.authors != latest.creator) {
            hasChanges = true
            details.authors
        } else latest.creator

        val newIsAdult = resolvedIsAdult(details.isAdult, newTags, latest.mediaType)
        if (newIsAdult != latest.isAdult) hasChanges = true

        val updatedEntry = latest.copy(
            creator = newCreator,
            coverImageUri = finalCoverUri ?: latest.coverImageUri,
            episodeLengthMinutes = newEpisodeLength,
            durationMinutes = newDurationMinutes,
            totalEpisodes = newTotalEpisodes,
            airedEpisodes = newAiredEpisodes,
            airedChapters = newAiredChapters,
            broadcastTime = newBroadcastTime,
            nextAiringEpoch = newNextAiringEpoch,
            totalChapters = newTotalChapters,
            totalVolumes = newTotalVolumes,
            airedStartDate = newAiredStartDate,
            airedEndDate = newAiredEndDate,
            alternateTitle = newAlternateTitle,
            tags = newTags,
            isAdult = newIsAdult,
            description = newDescription,
            isAiring = newIsAiring,
            externalScore = newExternalScore,
            externalScoreSource = newExternalScoreSource?.let { ExternalSources.canonical(it) ?: it },
            externalId = finalExternalId,
            externalSource = (finalExternalSource ?: latest.externalSource)?.let { ExternalSources.canonical(it, finalExternalId) ?: it },
            relatedEntriesJson = newRelatedJson,
            originalLanguage = newOriginalLanguage,
            lastMetadataSyncAt = now,
            updatedAt = now
        )
        return updatedEntry to hasChanges
    }

    /**
     * Incoming metadata replaces a latched 18+ flag. Adult tags on the tags actually written
     * still count, so a Hentai genre stays 18+ and a Comedy refresh of a poisoned row does not.
     */
    internal fun resolvedIsAdult(incomingIsAdult: Boolean?, appliedTags: String?, mediaType: MediaType): Boolean {
        return incomingIsAdult == true || MediaEntry.hasAdultTag(appliedTags, mediaType)
    }

    /**
     * When [incomingTitle] matches the entry, keep only that record's titles. Otherwise union,
     * so a shared MAL id cannot leave the other work's name behind after a correct refresh.
     */
    internal fun resolveSyncedAlternateTitles(
        entryTitle: String,
        currentAlternateTitle: String?,
        incomingTitle: String?,
        incomingAlternateTitle: String?
    ): List<String> {
        val current = currentAlternateTitle
            ?.split("\n")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        val incoming = LinkedHashSet<String>()
        val primary = incomingTitle?.trim().orEmpty()
        if (primary.isNotBlank() && !primary.equals(entryTitle, ignoreCase = true)) {
            incoming.add(primary)
        }
        incomingAlternateTitle?.split("\n")?.forEach { line ->
            val clean = line.trim()
            if (clean.isNotBlank() && !clean.equals(entryTitle, ignoreCase = true)) {
                incoming.add(clean)
            }
        }
        val matches = primary.isNotBlank() && TachiyomiResolverManager.isConfidentExactMatch(
            entryTitle,
            primary,
            incomingAlternateTitle,
            entryAltTitles = null
        )
        return if (matches && incoming.isNotEmpty()) incoming.toList() else (current + incoming).distinct()
    }

    internal data class ResolvedAiringMetadata(
        val airedEpisodes: Int,
        val broadcastTime: String?,
        val nextAiringEpoch: Long?
    )

    /**
     * Detects stored `airedEpisodes` values that match the legacy uncapped weekly projection
     * `(now - airedStartDate) / 7d + 1` on unknown-total entries (26+ weeks), distinguishing
     * them from smaller manual user edits (e.g. 8).
     */
    internal fun isLikelyUncappedWeeklyEstimateBug(
        storedAiredEpisodes: Int,
        airedStartDate: Long?,
        totalEpisodes: Int,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (storedAiredEpisodes <= 0 || totalEpisodes > 0) return false
        if (airedStartDate == null || airedStartDate <= 0L || now < airedStartDate) return false
        val weeks = ((now - airedStartDate) / MediaEntry.WEEKLY_INTERVAL_MS).toInt() + 1
        if (weeks < 26) return false
        val minMatch = (weeks - 8).coerceAtLeast(26)
        return storedAiredEpisodes in minMatch..(weeks + 1)
    }

    internal fun resolveAiringMetadata(
        latest: MediaEntry,
        details: JikanMediaDetails,
        resolvedTotalEpisodes: Int,
        resolvedStartDate: Long?,
        resolvedIsAiring: Boolean,
        now: Long = System.currentTimeMillis()
    ): ResolvedAiringMetadata {
        val newBroadcastTime = if (!details.broadcastTime.isNullOrBlank()) {
            details.broadcastTime
        } else if (!resolvedIsAiring) {
            null
        } else {
            latest.broadcastTime
        }

        val newNextAiringEpoch = when {
            !resolvedIsAiring -> null
            details.nextAiringEpoch != null -> details.nextAiringEpoch
            details.isAiring == true && details.broadcastTime.isNullOrBlank() && latest.broadcastTime.isNullOrBlank() -> null
            else -> latest.nextAiringEpoch
        }

        val clearLegacyUncappedEstimate = details.isAiring == true &&
            details.airedEpisodes == null &&
            details.nextAiringEpoch == null &&
            details.broadcastTime.isNullOrBlank() &&
            isLikelyUncappedWeeklyEstimateBug(
                storedAiredEpisodes = latest.airedEpisodes,
                airedStartDate = resolvedStartDate,
                totalEpisodes = resolvedTotalEpisodes,
                now = now
            )

        val newAiredEpisodes = when {
            details.airedEpisodes != null && details.airedEpisodes > 0 -> details.airedEpisodes
            clearLegacyUncappedEstimate -> 0
            latest.mediaType == MediaType.ANIME && resolvedIsAiring -> {
                val effective = latest.copy(
                    airedStartDate = resolvedStartDate,
                    totalEpisodes = resolvedTotalEpisodes,
                    isAiring = resolvedIsAiring,
                    broadcastTime = newBroadcastTime,
                    nextAiringEpoch = newNextAiringEpoch
                ).getEffectiveAiredEpisodes(now = now)
                if (effective > 0) effective else latest.airedEpisodes
            }
            else -> latest.airedEpisodes
        }

        return ResolvedAiringMetadata(
            airedEpisodes = newAiredEpisodes,
            broadcastTime = newBroadcastTime,
            nextAiringEpoch = newNextAiringEpoch
        )
    }

    fun cancelSync(context: Context? = null) {
        val wasRunning = _syncState.value.isRunning
        val profileName = _syncState.value.profileName
        val completed = _syncState.value.completedCount
        val total = _syncState.value.totalCount
        val updated = _syncState.value.updatedCount
        val failed = _syncState.value.failedCount
        syncJob?.cancel()
        syncJob = null
        _syncState.update {
            it.copy(
                isRunning = false,
                profileId = null,
                profileName = null,
                currentTitle = "",
                statusMessage = null,
                isCompleted = false
            )
        }
        if (wasRunning) {
            _lastResult.value = SyncJobReadiness.buildSyncResult(
                updated = updated,
                failed = failed,
                total = total,
                isCancelled = true
            )
            val ctx = context ?: runCatching { LXApplication.instance }.getOrNull()
            if (ctx != null) {
                if (cancelNotified.compareAndSet(false, true)) {
                    NotificationHelper.showJikanSyncComplete(
                        context = ctx,
                        completed = completed,
                        total = total,
                        updated = updated,
                        failed = failed,
                        lastError = null,
                        isCancelled = true,
                        profileName = profileName
                    )
                }
                SyncForegroundService.checkAndStop(ctx)
            }
        }
    }
}
