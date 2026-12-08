package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.google.gson.Gson
import com.lx.tracklist.LXApplication
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.local.SyncJobLogs
import com.lx.tracklist.data.local.SyncLogDiff
import com.lx.tracklist.data.local.SyncLogOutcome
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.MetadataMergeRules
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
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
import java.util.concurrent.atomic.AtomicBoolean

private data class TmdbSyncItemResult(
    val hasChanges: Boolean,
    val isSuccess: Boolean,
    val errorMessage: String? = null,
    val isRateLimit: Boolean = false,
    /** What the sync changed, for the run log. */
    val changes: String? = null
)

data class TmdbSyncProgress(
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

object TmdbSyncManager {

    private const val TAG = "TmdbSync"
    private val gson = Gson()

    private val _syncState = MutableStateFlow(TmdbSyncProgress())
    val syncState: StateFlow<TmdbSyncProgress> = _syncState.asStateFlow()

    private val _lastResult = MutableStateFlow<SyncResult?>(null)
    val lastResult: StateFlow<SyncResult?> = _lastResult.asStateFlow()

    private var syncJob: Job? = null
    private val cancelNotified = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isEligibleMediaForTmdb(mediaType: MediaType): Boolean {
        return mediaType == MediaType.MOVIE || mediaType == MediaType.SHOW
    }

    fun isTmdbSource(entry: MediaEntry): Boolean {
        return SyncRouter.jobFor(entry) == SyncJob.TMDB
    }

    internal fun needsSync(
        entry: MediaEntry,
        forceRefresh: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val tmdbId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()?.toLongOrNull()
        val isMovie = entry.mediaType == MediaType.MOVIE
        val missingCover = entry.coverImageUri.isNullOrBlank()
        val missingDescription = entry.description.isNullOrBlank()
        val missingTotalUnit = if (isMovie) {
            entry.durationMinutes == null || entry.durationMinutes <= 0
        } else {
            entry.totalEpisodes <= 0 ||
                entry.episodeLengthMinutes == null ||
                entry.episodeLengthMinutes <= 0 ||
                (entry.mediaType == MediaType.SHOW && !entry.hasSeasonEpisodeTracking())
        }
        return SyncJobReadiness.evaluateNeedsSync(
            entry = entry,
            forceRefresh = forceRefresh,
            hasValidId = tmdbId != null,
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

        if (!TmdbConfig.isConfigured(context)) {
            _syncState.update {
                it.copy(
                    isRunning = false,
                    profileId = profileId,
                    profileName = profileName,
                    lastErrorMessage = "TMDB API credentials are missing. Add an API key in Settings → External Sync Jobs → API Keys.",
                    statusMessage = "TMDB API token missing",
                    isCompleted = true
                )
            }
            _lastResult.value = SyncJobReadiness.buildSyncResult(
                lastError = "TMDB API credentials are missing. Add an API key in Settings → External Sync Jobs → API Keys."
            )
            val missingKeyResult = _lastResult.value
            scope.launch {
                SyncJobLogs.start(SyncJob.TMDB, SyncJobLogs.modeLabel(forceRefresh, replaceCustomCovers, targetEntryIds?.size), profileName)
                    .finish(missingKeyResult)
            }
            NotificationHelper.showTmdbSyncComplete(
                context = context,
                completed = 0,
                total = 0,
                updated = 0,
                failed = 0,
                lastError = "TMDB Read Access Token is not configured. Add an API key in Settings → External Sync Jobs → API Keys.",
                isCancelled = false,
                profileName = profileName
            )
            return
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
            val runLog = SyncJobLogs.start(
                job = SyncJob.TMDB,
                mode = SyncJobLogs.modeLabel(forceRefresh, replaceCustomCovers, targetEntryIds?.size),
                profileName = profileName
            )
            try {

            val allEntries = repository.getAllEntriesForUserSync(profileId)
            val entriesPool = if (targetEntryIds != null) {
                allEntries.filter { targetEntryIds.contains(it.id) }
            } else {
                allEntries
            }

            val tmdbEntries = entriesPool.filter { isTmdbSource(it) && it.title.isNotBlank() }

            // Probe covers for broken image URLs so "Fetch Missing" picks them up
            if (!forceRefresh) {
                _syncState.update {
                    it.copy(
                        profileId = profileId,
                        profileName = profileName,
                        statusMessage = "Checking cover images..."
                    )
                }
                FailedCoverTracker.probeBrokenCovers(tmdbEntries, context)
            }

            val eligible = if (targetEntryIds != null) tmdbEntries else tmdbEntries.filter { needsSync(it, forceRefresh) }

            val total = eligible.size
            runLog.note(
                if (targetEntryIds != null) "Eligible: $total of ${targetEntryIds.size} selected entries"
                else "Eligible: $total of ${tmdbEntries.size} movie, TV and TMDB-linked anime entries"
            )
            if (total == 0) {
                val msg = if (targetEntryIds != null) {
                    if (entriesPool.isEmpty()) {
                        "Selected entries not found."
                    } else if (tmdbEntries.isEmpty()) {
                        "Selected entries are not eligible for TMDB sync (Movies, TV Shows, or TMDB-linked Anime)."
                    } else {
                        "Selected entries already have posters & details from TMDB."
                    }
                } else {
                    if (tmdbEntries.isEmpty()) {
                        "No eligible movie, TV show, or TMDB-linked anime entries found to sync."
                    } else {
                        "All ${tmdbEntries.size} movie & TV entries already have TMDB posters and details."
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
                runLog.finish(_lastResult.value)
                NotificationHelper.showTmdbSyncComplete(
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
                "Starting TMDB sync for $total selected entries..."
            } else {
                "Starting TMDB sync for $total entries..."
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

            var currentBatchSize = 4
            val minBatchSize = 1
            val maxBatchSize = 6
            var interBatchDelayMs = 150L
            var consecutiveCleanBatches = 0
            val mutex = Mutex()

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
                        statusMessage = "Syncing ${chunk.size} movies/shows in parallel..."
                    )
                }

                var hadRateLimit = false

                coroutineScope {
                    chunk.map { entry ->
                        async {
                            coroutineContext.ensureActive()
                            try {
                                val outcome = syncSingleEntry(
                                    context = context,
                                    repository = repository,
                                    entry = entry,
                                    profileId = profileId,
                                    forceRefresh = forceRefresh,
                                    replaceCustomCovers = replaceCustomCovers
                                )
                                when {
                                    !outcome.isSuccess -> runLog.entry(entry, SyncLogOutcome.FAILED, outcome.errorMessage)
                                    outcome.hasChanges -> runLog.entry(entry, SyncLogOutcome.UPDATED, outcome.changes)
                                    else -> runLog.entry(entry, SyncLogOutcome.UNCHANGED)
                                }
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
                                            currentTitle = entry.title,
                                            statusMessage = "Synced $completed / $total ($updated updated${if (failed > 0) ", $failed failed" else ""})"
                                        )
                                    }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                val err = e.message ?: "Unknown error"
                                runLog.entry(entry, SyncLogOutcome.FAILED, err)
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
                                            currentTitle = entry.title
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
                    interBatchDelayMs = (interBatchDelayMs + 200L).coerceAtMost(1000L)
                    consecutiveCleanBatches = 0
                    Log.w(TAG, "TMDB rate limit hit. Reduced batch size to $currentBatchSize, delay to ${interBatchDelayMs}ms")
                    delay(1200L)
                } else {
                    consecutiveCleanBatches++
                    if (consecutiveCleanBatches >= 2 && currentBatchSize < maxBatchSize) {
                        currentBatchSize++
                        interBatchDelayMs = (interBatchDelayMs - 30L).coerceAtLeast(80L)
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
            runLog.finish(_lastResult.value)
            if (!isCancelled || cancelNotified.compareAndSet(false, true)) {
                NotificationHelper.showTmdbSyncComplete(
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
                runLog.finish(SyncJobReadiness.buildSyncResult(isCancelled = true))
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
                        NotificationHelper.showTmdbSyncComplete(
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
                runLog.finish(null)
                SyncForegroundService.checkAndStop(context)
            }
        }
    }

    private suspend fun syncSingleEntry(
        context: Context,
        repository: MediaRepository,
        entry: MediaEntry,
        profileId: Long,
        forceRefresh: Boolean,
        replaceCustomCovers: Boolean = false
    ): TmdbSyncItemResult {
        val tmdbId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()?.toLongOrNull()
        val inferredTvForAnime = entry.totalSeasons > 1 ||
            entry.totalEpisodes > 1 ||
            entry.episodeLengthMinutes != null ||
            (entry.durationMinutes ?: 0) == 0
        var isTv = when (entry.mediaType) {
            MediaType.SHOW -> true
            MediaType.MOVIE -> false
            MediaType.ANIME -> inferredTvForAnime
            else -> false
        }

        val expectedYear = entry.airedStartDate?.let { MediaEntry.extractYearFromMillis(it)?.toIntOrNull() }
        var detailsResult = if (tmdbId != null) {
            TmdbApiClient.fetchMediaDetails(tmdbId = tmdbId, isTv = isTv, context = context)
        } else {
            TmdbApiClient.searchMediaDetailsByTitle(title = entry.title, isTv = isTv, context = context, expectedYear = expectedYear)
        }

        if (entry.mediaType == MediaType.ANIME && tmdbId != null &&
            detailsResult.isFailure && detailsResult.exceptionOrNull() is TmdbNotFoundException
        ) {
            isTv = !isTv
            detailsResult = TmdbApiClient.fetchMediaDetails(tmdbId = tmdbId, isTv = isTv, context = context)
        }

        if (detailsResult.isFailure && detailsResult.exceptionOrNull() is TmdbRateLimitException) {
            delay(1500L)
            detailsResult = if (tmdbId != null) {
                TmdbApiClient.fetchMediaDetails(tmdbId = tmdbId, isTv = isTv, context = context)
            } else {
                TmdbApiClient.searchMediaDetailsByTitle(title = entry.title, isTv = isTv, context = context, expectedYear = expectedYear)
            }
        }

        if (detailsResult.isSuccess) {
            val details = detailsResult.getOrNull()
            Log.d(TAG, "Successfully resolved entry '${entry.title}' (tmdbId=${details?.tmdbId}): poster=${details?.posterUrl}, duration=${details?.durationMinutes}")
            if (details != null) {
                val candidateExternalId = if (tmdbId == null && details.tmdbId > 0) {
                    details.tmdbId.toString()
                } else {
                    entry.externalId
                }

                val fetchedRelatedJson = if (entry.relatedEntriesJson.isNullOrBlank() || forceRefresh) {
                    if (!details.relatedItems.isNullOrEmpty()) {
                        gson.toJson(details.relatedItems)
                    } else {
                        val targetTmdbId = candidateExternalId?.toLongOrNull()
                        if (targetTmdbId != null) {
                            val relRes = TmdbApiClient.fetchRelatedEntries(targetTmdbId, isTv = isTv, context = context)
                            val relList = relRes.getOrNull()
                            if (!relList.isNullOrEmpty()) gson.toJson(relList) else null
                        } else null
                    }
                } else {
                    null
                }

                // BUG-17: Re-read latest row right before merging so concurrent user edits survive sync.
                val latest = repository.getEntryByIdSync(entry.id) ?: entry
                val latestTmdbIdMissing = (latest.externalId ?: latest.foreignDatabaseId)?.trim()?.toLongOrNull() == null
                val isCoverBroken = FailedCoverTracker.isEntryCoverBroken(latest)
                val (updatedEntry, hasChanges) = applyTmdbMetadataToFresh(
                    latest = latest,
                    details = details,
                    tmdbIdWasMissing = latestTmdbIdMissing,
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
                return TmdbSyncItemResult(
                    hasChanges = hasChanges,
                    isSuccess = true,
                    changes = SyncLogDiff.describe(latest, updatedEntry)
                )
            }
        }

        val err = detailsResult.exceptionOrNull()?.message ?: "Unknown error"
        Log.e(TAG, "Failed to sync entry ${entry.title} (tmdbId=$tmdbId): $err", detailsResult.exceptionOrNull())
        val isRateLimit = detailsResult.exceptionOrNull() is TmdbRateLimitException || err.contains("429", ignoreCase = true)
        return TmdbSyncItemResult(hasChanges = false, isSuccess = false, errorMessage = err, isRateLimit = isRateLimit)
    }

    /** Merges [details] into [latest] through [MetadataMerge]; returns the entry and whether metadata changed. */
    internal fun applyTmdbMetadataToFresh(
        latest: MediaEntry,
        details: TmdbMediaDetails,
        tmdbIdWasMissing: Boolean = (latest.externalId ?: latest.foreignDatabaseId).isNullOrBlank(),
        isCoverBroken: Boolean = false,
        fetchedRelatedJson: String? = null,
        forceRefresh: Boolean = false,
        now: Long = System.currentTimeMillis(),
        replaceCustomCovers: Boolean = false
    ): Pair<MediaEntry, Boolean> {
        val isTv = when (latest.mediaType) {
            MediaType.SHOW -> true
            MediaType.MOVIE -> false
            MediaType.ANIME -> details.type.equals("TV", ignoreCase = true) ||
                (!details.type.equals("Movie", ignoreCase = true) && (
                    latest.totalSeasons > 1 ||
                    latest.totalEpisodes > 1 ||
                    latest.episodeLengthMinutes != null ||
                    (latest.durationMinutes ?: 0) == 0
                ))
            else -> false
        }
        val isMovieLike = !isTv && (latest.mediaType == MediaType.MOVIE || latest.mediaType == MediaType.ANIME)
        val isShowLike = isTv && (latest.mediaType == MediaType.SHOW || latest.mediaType == MediaType.ANIME)

        val policy = MergePolicy(
            overwrite = forceRefresh,
            isCoverBroken = isCoverBroken,
            replaceCustomCovers = replaceCustomCovers
        )
        val base = MetadataMerge.merge(latest, details.toIncomingMetadata(isTv, fetchedRelatedJson), policy, now)
        val fill = forceRefresh
        val duration = details.durationMinutes?.takeIf { it > 0 }

        val totalEpisodes = if (isShowLike) {
            val placeholderCount = latest.totalEpisodes == 0 || (latest.totalSeasons > 1 && latest.totalEpisodes <= 1)
            MetadataMerge.fillOrOverwrite(latest.totalEpisodes, details.totalEpisodes?.takeIf { it > 0 }, fill, placeholderCount)
        } else latest.totalEpisodes

        val airedEpisodes = when {
            !isShowLike -> latest.airedEpisodes
            details.airedEpisodes != null && details.airedEpisodes > 0 -> details.airedEpisodes
            base.isAiring -> latest.copy(
                airedStartDate = base.airedStartDate,
                totalEpisodes = totalEpisodes,
                isAiring = true,
                nextAiringEpoch = details.nextAiringEpoch ?: latest.nextAiringEpoch
            ).getEffectiveAiredEpisodes(now = now).takeIf { it > 0 } ?: latest.airedEpisodes
            else -> latest.airedEpisodes
        }

        // A finished show has no next episode; an airing one keeps its last known time until TMDB sends one.
        val nextAiring = if (base.isAiring) details.nextAiringEpoch else null
        val nextAiringEpoch = if (isShowLike && (nextAiring != null || !base.isAiring)) nextAiring else latest.nextAiringEpoch

        val merged = base.copy(
            durationMinutes = if (isMovieLike) {
                MetadataMerge.fillOrOverwrite(latest.durationMinutes, duration, fill, latest.durationMinutes == null || latest.durationMinutes == 0)
            } else latest.durationMinutes,
            episodeLengthMinutes = if (isShowLike) {
                MetadataMerge.fillOrOverwrite(latest.episodeLengthMinutes, duration, fill, latest.episodeLengthMinutes == null || latest.episodeLengthMinutes == 0)
            } else latest.episodeLengthMinutes,
            totalEpisodes = totalEpisodes,
            airedEpisodes = airedEpisodes,
            nextAiringEpoch = nextAiringEpoch,
            totalSeasons = if (isShowLike) {
                MetadataMerge.fillOrOverwrite(latest.totalSeasons, details.totalSeasons?.takeIf { it > 0 }, fill, latest.totalSeasons <= 1)
            } else latest.totalSeasons,
            seasonEpisodesJson = if (isShowLike) {
                MetadataMerge.fillOrOverwrite(
                    latest.seasonEpisodesJson,
                    details.seasonEpisodes?.let { MediaEntry.formatSeasonEpisodes(it) },
                    fill,
                    !latest.hasSeasonEpisodeTracking()
                )
            } else latest.seasonEpisodesJson,
            movieSeriesName = if (isMovieLike) {
                MetadataMerge.fillOrOverwrite(latest.movieSeriesName, details.movieSeriesName?.takeIf { it.isNotBlank() }, fill, latest.movieSeriesName.isNullOrBlank())
            } else latest.movieSeriesName,
            movieSeriesNumber = if (isMovieLike) {
                MetadataMerge.fillOrOverwrite(
                    latest.movieSeriesNumber,
                    details.movieSeriesNumber?.takeIf { it > 0 },
                    fill,
                    latest.movieSeriesNumber == null || latest.movieSeriesNumber <= 0
                )
            } else latest.movieSeriesNumber,
            externalId = if (tmdbIdWasMissing && details.tmdbId > 0) details.tmdbId.toString() else latest.externalId,
            externalSource = if (tmdbIdWasMissing && details.tmdbId > 0) ExternalSources.TMDB else latest.externalSource
        )
        return merged to SyncJobReadiness.hasMetadataChanges(latest, merged)
    }

    private fun TmdbMediaDetails.toIncomingMetadata(isTv: Boolean, fetchedRelatedJson: String?) = IncomingMetadata(
        title = title,
        alternateTitles = MetadataMergeRules.splitTitleLines(alternateTitle),
        coverUrl = posterUrl,
        creator = resolveCreatorFor(isTv),
        tags = tags,
        isAdult = isAdult,
        description = buildDescriptionWithMetadata().takeIf { it.isNotBlank() } ?: synopsis,
        airedStartDate = airedStartDate,
        airedEndDate = airedEndDate,
        isAiring = isAiring,
        score = externalScore,
        scoreSource = externalScoreSource,
        relatedEntriesJson = relatedItems?.takeIf { it.isNotEmpty() }?.let(gson::toJson) ?: fetchedRelatedJson,
        originalLanguage = OriginalLanguageRegistry.normalizeToIso6391(originalLanguage)
    )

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
                    NotificationHelper.showTmdbSyncComplete(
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

