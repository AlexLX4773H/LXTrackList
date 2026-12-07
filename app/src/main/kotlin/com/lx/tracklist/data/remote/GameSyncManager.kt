package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.google.gson.Gson
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.MetadataMergeRules
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class GameSyncProgress(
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

object GameSyncManager {
    private const val TAG = "GameSync"
    private val gson = Gson()

    private val _syncState = MutableStateFlow(GameSyncProgress())
    val syncState: StateFlow<GameSyncProgress> = _syncState.asStateFlow()

    private val _lastResult = MutableStateFlow<SyncResult?>(null)
    val lastResult: StateFlow<SyncResult?> = _lastResult.asStateFlow()

    private var syncJob: Job? = null
    private val cancelNotified = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isEligibleMediaForGame(mediaType: MediaType): Boolean {
        return mediaType == MediaType.GAME
    }

    fun isGameSource(entry: MediaEntry): Boolean {
        if (SyncRouter.jobFor(entry) != SyncJob.GAMES) return false
        val rawSrc = (entry.externalSource ?: entry.foreignDatabaseSource)?.trim()
        val canonSrc = ExternalSources.canonical(rawSrc, entry.externalId ?: entry.foreignDatabaseId)
        return canonSrc == null || canonSrc == ExternalSources.IGDB || canonSrc == ExternalSources.RAWG
    }

    fun needsSync(
        entry: MediaEntry,
        forceRefresh: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val extId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()
        val missingCover = entry.coverImageUri.isNullOrBlank()
        val missingPlatforms = entry.gamePlatforms.isNullOrBlank()
        val missingDescription = entry.description.isNullOrBlank()
        val missingCreator = entry.creator.isNullOrBlank()
        val missingTags = entry.tags.isNullOrBlank()
        return SyncJobReadiness.evaluateNeedsSync(
            entry = entry,
            forceRefresh = forceRefresh,
            hasValidId = !extId.isNullOrBlank(),
            missingEssentialField = missingCover || missingPlatforms || missingDescription || missingCreator || missingTags,
            now = now
        )
    }

    suspend fun syncSingleEntry(
        context: Context,
        entry: MediaEntry,
        repository: MediaRepository,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ): Result<MediaEntry> = syncSingleEntryWithOutcome(context, entry, repository, forceRefresh, replaceCustomCovers).first

    internal suspend fun syncSingleEntryWithOutcome(
        context: Context,
        entry: MediaEntry,
        repository: MediaRepository,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false
    ): Pair<Result<MediaEntry>, Boolean> {
        val extId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()
        val extSource = (entry.externalSource ?: entry.foreignDatabaseSource)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { ExternalSources.canonical(it, extId) ?: it }
            ?: ExternalSources.IGDB
        val releaseYear = entry.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }

        val detailsResult = if (!extId.isNullOrBlank()) {
            GameMetadataManager.getGameDetails(
                context = context,
                externalId = extId,
                externalSource = extSource,
                title = entry.title,
                alternateTitle = entry.alternateTitle,
                releaseYear = releaseYear
            )
        } else {
            // Search by title
            val searchRes = GameMetadataManager.searchGames(context, entry.title, limit = 5)
            val candidates = searchRes.getOrNull().orEmpty()
            val match = candidates.firstOrNull {
                GameMetadataManager.isConfidentGameMatch(entry.title, it, entry.alternateTitle, releaseYear)
            } ?: candidates.firstOrNull()
            if (match != null) {
                GameMetadataManager.getGameDetails(
                    context = context,
                    externalId = match.externalId,
                    externalSource = match.externalSource,
                    title = match.title,
                    alternateTitle = match.alternateTitle,
                    releaseYear = match.releaseYear
                )
            } else {
                Result.failure(NoSuchElementException("No metadata match found for '${entry.title}'"))
            }
        }

        val details = detailsResult.getOrElse { return Pair(Result.failure(it), false) }

        val latest = repository.getEntryByIdSync(entry.id) ?: entry

        val relatedJson = if (details.relatedItems.isNotEmpty()) {
            gson.toJson(details.relatedItems)
        } else {
            latest.relatedEntriesJson
        }

        val isCoverBroken = FailedCoverTracker.isEntryCoverBroken(latest)
        val incomingCover = details.coverUrl?.takeIf { it.isNotBlank() }
            ?: details.steamAppId?.takeIf { it.isNotBlank() }?.let { GameMetadataManager.getSteamCdnPosterUrl(it) }
        val coverUri = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = latest.coverImageUri,
            incomingUri = incomingCover,
            isCoverBroken = isCoverBroken,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers
        )

        if (coverUri != latest.coverImageUri && !coverUri.isNullOrBlank()) {
            FailedCoverTracker.markSuccess(latest.id, coverUri)
            try {
                val loader = Coil.imageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(coverUri)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
                loader.enqueue(req)
            } catch (_: Exception) {}
        }

        val platformsStr = if (details.platforms.isNotEmpty() && (latest.gamePlatforms.isNullOrBlank() || forceRefresh)) {
            details.platforms.joinToString(", ")
        } else {
            latest.gamePlatforms
        }

        val updated = applySyncedGameDetails(
            entry = latest,
            details = details,
            coverUri = coverUri,
            platformsStr = platformsStr,
            relatedJson = relatedJson,
            forceRefresh = forceRefresh
        )

        val hasChanges = SyncJobReadiness.hasMetadataChanges(latest, updated)
        repository.updateMetadataOnly(updated)
        return Pair(Result.success(updated), hasChanges)
    }

    internal fun applySyncedGameDetails(
        entry: MediaEntry,
        details: GameDetails,
        coverUri: String? = details.coverUrl ?: entry.coverImageUri,
        platformsStr: String? = if (details.platforms.isNotEmpty() && (entry.gamePlatforms.isNullOrBlank())) details.platforms.joinToString(", ") else entry.gamePlatforms,
        relatedJson: String? = entry.relatedEntriesJson,
        forceRefresh: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): MediaEntry {
        val existingId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()?.takeIf { it.isNotBlank() }
        val existingCanonical = ExternalSources.canonical(entry.externalSource, existingId)
        val detailsCanonical = ExternalSources.canonical(details.externalSource) ?: details.externalSource
        val keepExistingRef = existingId != null &&
            existingCanonical != null &&
            existingCanonical != detailsCanonical
        val resolvedExtId = if (keepExistingRef) existingId else details.externalId
        val resolvedExtSource = if (keepExistingRef) existingCanonical else detailsCanonical

        val (pairedScore, pairedScoreSource) = SyncJobReadiness.resolveScorePair(
            existingScore = entry.externalScore,
            existingScoreSource = entry.externalScoreSource,
            incomingScore = details.rating,
            incomingScoreSource = details.ratingSource,
            forceRefresh = forceRefresh
        )

        val candidateCreator = (details.developers.firstOrNull { it.isNotBlank() }
            ?: details.publishers.firstOrNull { it.isNotBlank() })?.trim()
        val newCreator = if ((entry.creator.isNullOrBlank() || forceRefresh) && !candidateCreator.isNullOrBlank()) {
            candidateCreator
        } else {
            entry.creator
        }

        val currentAlts = (entry.alternateTitle?.split("\n") ?: emptyList())
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val remoteAlts = (listOf(details.title) + details.alternateTitles)
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(entry.title, ignoreCase = true) }
        val newAlternateTitle = when {
            entry.alternateTitle.isNullOrBlank() ->
                remoteAlts.distinct().joinToString("\n").takeIf { it.isNotBlank() }
            forceRefresh ->
                (currentAlts + remoteAlts).distinct().joinToString("\n").takeIf { it.isNotBlank() }
                    ?: entry.alternateTitle
            else -> entry.alternateTitle
        }

        val newTags = if ((entry.tags.isNullOrBlank() || forceRefresh) && details.genres.isNotEmpty()) details.genres.joinToString(", ") else entry.tags
        val newIsAdult = MetadataMergeRules.resolveAdultFlag(
            currentIsAdult = entry.isAdult,
            incomingIsAdult = details.isAdult,
            appliedTags = newTags,
            mediaType = entry.mediaType,
            confirmedMatch = false
        )

        return entry.copy(
            externalId = resolvedExtId,
            externalSource = resolvedExtSource,
            creator = newCreator,
            alternateTitle = newAlternateTitle,
            externalScore = pairedScore,
            externalScoreSource = pairedScoreSource,
            coverImageUri = coverUri,
            gamePlatforms = platformsStr,
            relatedEntriesJson = relatedJson,
            durationMinutes = if (entry.durationMinutes == null || entry.durationMinutes == 0 || forceRefresh) {
                details.completionTimeMinutes ?: entry.durationMinutes
            } else entry.durationMinutes,
            airedStartDate = if (forceRefresh && details.releaseDateMillis != null) details.releaseDateMillis else (entry.airedStartDate ?: details.releaseDateMillis),
            description = if (entry.description.isNullOrBlank() || forceRefresh) {
                details.buildDescriptionWithMetadata().takeIf { it.isNotBlank() } ?: entry.description
            } else entry.description,
            tags = newTags,
            isAdult = newIsAdult,
            lastMetadataSyncAt = now,
            updatedAt = now
        )
    }

    fun syncLibrary(
        context: Context,
        repository: MediaRepository,
        profileId: Long? = null,
        profileName: String? = null,
        forceRefresh: Boolean = false,
        targetEntryIds: Set<Long>? = null,
        replaceCustomCovers: Boolean = false
    ) {
        val effectiveProfileId = profileId ?: repository.activeUser.value.id
        val effectiveProfileName = profileName ?: repository.activeUser.value.name

        if (!GameApiConfig.isIgdbConfigured(context) && !GameApiConfig.isRawgConfigured(context)) {
            if (_syncState.value.isRunning) return
            val missingMsg = "Neither IGDB nor RAWG credentials are configured. Add an API key in Settings → External Sync Jobs → API Keys."
            _syncState.value = GameSyncProgress(
                isCompleted = true,
                profileId = effectiveProfileId,
                profileName = effectiveProfileName,
                statusMessage = "Game API keys missing",
                lastErrorMessage = missingMsg
            )
            _lastResult.value = SyncJobReadiness.buildSyncResult(lastError = missingMsg)
            NotificationHelper.showGameSyncComplete(
                context = context,
                completed = 0,
                total = 0,
                updated = 0,
                failed = 0,
                lastError = missingMsg,
                isCancelled = false,
                profileName = effectiveProfileName
            )
            return
        }

        synchronized(this) {
            if (_syncState.value.isRunning) {
                if (_syncState.value.profileId == effectiveProfileId) {
                    return
                } else {
                    cancelSync(context)
                }
            }
            cancelNotified.set(false)
            _syncState.value = GameSyncProgress(
                isRunning = true,
                profileId = effectiveProfileId,
                profileName = effectiveProfileName,
                statusMessage = "Preparing game sync..."
            )
        }

        syncJob = scope.launch {
            SyncForegroundService.start(context, effectiveProfileName)
            NotificationHelper.initNotificationChannels(context)
            try {
                val allEntries = repository.getAllEntriesForUserSync(effectiveProfileId)
                val hasExplicitTargets = targetEntryIds != null
                val effectiveForce = forceRefresh || hasExplicitTargets

                val gamePool = allEntries.filter {
                    isGameSource(it) && (targetEntryIds == null || targetEntryIds.contains(it.id))
                }
                val targetEntries = SyncJobReadiness.selectEntriesToSync(
                    pool = gamePool,
                    hasExplicitTargets = hasExplicitTargets,
                    needsSyncPredicate = { needsSync(it, forceRefresh) }
                )
                if (targetEntries.isEmpty()) {
                    val msg = if (gamePool.isEmpty()) {
                        "No game entries to sync"
                    } else {
                        "All ${gamePool.size} game entries are already up to date."
                    }
                    _syncState.value = GameSyncProgress(
                        isRunning = false,
                        profileId = effectiveProfileId,
                        profileName = effectiveProfileName,
                        isCompleted = true,
                        statusMessage = msg
                    )
                    _lastResult.value = SyncJobReadiness.buildSyncResult(emptyOrInfoMessage = msg)
                    NotificationHelper.showGameSyncComplete(
                        context = context,
                        completed = 0,
                        total = 0,
                        updated = 0,
                        failed = 0,
                        lastError = null,
                        isCancelled = false,
                        profileName = effectiveProfileName,
                        emptyMessage = msg
                    )
                    return@launch
                }

                _syncState.update {
                    it.copy(
                        totalCount = targetEntries.size,
                        pendingCount = targetEntries.size,
                        statusMessage = "Syncing ${targetEntries.size} games..."
                    )
                }

                var completed = 0
                var updated = 0
                var failed = 0
                var lastError: String? = null

                for (entry in targetEntries) {
                    coroutineContext.ensureActive()
                    _syncState.update {
                        it.copy(
                            currentTitle = entry.title,
                            completedCount = completed,
                            pendingCount = targetEntries.size - completed
                        )
                    }

                    val (res, hasChanges) = syncSingleEntryWithOutcome(context, entry, repository, effectiveForce, replaceCustomCovers)
                    if (res.isSuccess) {
                        if (hasChanges) updated++
                    } else {
                        failed++
                        lastError = res.exceptionOrNull()?.message ?: lastError ?: "Failed to sync '${entry.title}'"
                    }

                    completed++
                    _syncState.update {
                        it.copy(
                            completedCount = completed,
                            pendingCount = targetEntries.size - completed,
                            updatedCount = updated,
                            failedCount = failed,
                            lastErrorMessage = lastError
                        )
                    }
                }

                _syncState.update {
                    it.copy(
                        isRunning = false,
                        isCompleted = true,
                        lastErrorMessage = lastError,
                        statusMessage = if (failed == 0) "Synced $updated games" else "Synced $updated games ($failed failed)"
                    )
                }

                _lastResult.value = SyncJobReadiness.buildSyncResult(
                    updated = updated,
                    failed = failed,
                    total = targetEntries.size,
                    lastError = lastError
                )
                NotificationHelper.showGameSyncComplete(
                    context = context,
                    completed = completed,
                    total = targetEntries.size,
                    updated = updated,
                    failed = failed,
                    lastError = lastError,
                    isCancelled = false,
                    profileName = effectiveProfileName
                )
            } catch (e: CancellationException) {
                val snap = _syncState.value
                _syncState.update { it.copy(isRunning = false, statusMessage = "Sync canceled") }
                _lastResult.value = SyncJobReadiness.buildSyncResult(
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    total = snap.totalCount,
                    isCancelled = true
                )
                if (cancelNotified.compareAndSet(false, true)) {
                    NotificationHelper.showGameSyncComplete(
                        context = context,
                        completed = snap.completedCount,
                        total = snap.totalCount,
                        updated = snap.updatedCount,
                        failed = snap.failedCount,
                        lastError = "Sync canceled",
                        isCancelled = true,
                        profileName = effectiveProfileName
                    )
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Library game sync error", e)
                val snap = _syncState.value
                _syncState.update { it.copy(isRunning = false, lastErrorMessage = e.message) }
                _lastResult.value = SyncResult(
                    finishedAt = System.currentTimeMillis(),
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    message = e.message ?: "Game sync error",
                    isError = true
                )
                NotificationHelper.showGameSyncComplete(
                    context = context,
                    completed = _syncState.value.completedCount,
                    total = _syncState.value.totalCount,
                    updated = _syncState.value.updatedCount,
                    failed = _syncState.value.failedCount,
                    lastError = e.message,
                    isCancelled = false,
                    profileName = effectiveProfileName
                )
            } finally {
                SyncForegroundService.checkAndStop(context)
            }
        }
    }

    fun cancelSync(context: Context? = null) {
        val job = syncJob
        syncJob = null
        val snap = _syncState.value
        val wasRunning = snap.isRunning || job?.isActive == true
        job?.cancel()
        if (!wasRunning) return

        _syncState.update { it.copy(isRunning = false, statusMessage = "Sync canceled") }
        _lastResult.value = SyncJobReadiness.buildSyncResult(
            updated = snap.updatedCount,
            failed = snap.failedCount,
            total = snap.totalCount,
            isCancelled = true
        )
        if (context != null) {
            if (cancelNotified.compareAndSet(false, true)) {
                NotificationHelper.showGameSyncComplete(
                    context = context,
                    completed = snap.completedCount,
                    total = snap.totalCount,
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    lastError = "Sync canceled",
                    isCancelled = true,
                    profileName = snap.profileName
                )
            }
            SyncForegroundService.checkAndStop(context)
        }
    }
}
