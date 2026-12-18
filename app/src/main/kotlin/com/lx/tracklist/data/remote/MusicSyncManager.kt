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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

data class MusicSyncProgress(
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

object MusicSyncManager {
    private const val TAG = "MusicSync"
    private val gson = Gson()

    private val _syncState = MutableStateFlow(MusicSyncProgress())
    val syncState: StateFlow<MusicSyncProgress> = _syncState.asStateFlow()

    private val _lastResult = MutableStateFlow<SyncResult?>(null)
    val lastResult: StateFlow<SyncResult?> = _lastResult.asStateFlow()

    private var syncJob: Job? = null
    private val cancelNotified = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isEligibleMediaForMusic(mediaType: MediaType): Boolean {
        return mediaType == MediaType.MUSIC
    }

    fun isMusicSource(entry: MediaEntry): Boolean {
        if (SyncRouter.jobFor(entry) != SyncJob.MUSIC) return false
        val rawSrc = (entry.externalSource ?: entry.foreignDatabaseSource)?.trim()
        val canonSrc = ExternalSources.canonical(rawSrc, entry.externalId ?: entry.foreignDatabaseId)
        return canonSrc == null ||
            canonSrc == ExternalSources.APPLE_MUSIC ||
            canonSrc == ExternalSources.MUSICBRAINZ
    }

    fun needsSync(
        entry: MediaEntry,
        forceRefresh: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val extId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()
        val missingCover = entry.coverImageUri.isNullOrBlank()
        val missingArtist = entry.creator.isNullOrBlank()
        val missingDuration = entry.durationMinutes == null || entry.durationMinutes <= 0
        return SyncJobReadiness.evaluateNeedsSync(
            entry = entry,
            forceRefresh = forceRefresh,
            hasValidId = !extId.isNullOrBlank(),
            missingEssentialField = missingCover || missingArtist || missingDuration,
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
        val matchResult = MusicMetadataManager.resolveMusicMetadataForSync(
            entry = entry,
            skipIdLookup = false
        )
        val match = matchResult.getOrElse { return Pair(Result.failure(it), false) }

        val effectiveAlbumName = match.albumName?.takeIf { it.isNotBlank() } ?: entry.movieSeriesName
        val effectiveAlbumId = match.musicAlbumId?.takeIf { it.isNotBlank() } ?: entry.musicAlbumId
        val effectiveExtId = match.externalId.takeIf { it.isNotBlank() } ?: entry.externalId
        val effectiveExtSource = com.lx.tracklist.data.model.ExternalSources.canonical(match.externalSource, effectiveExtId)
            ?: com.lx.tracklist.data.model.ExternalSources.canonical(entry.externalSource, effectiveExtId)
            ?: entry.externalSource

        val relatedRes = MusicMetadataManager.fetchRelatedAlbumTracks(
            title = entry.title.ifBlank { match.title },
            artist = match.artist.takeIf { it.isNotBlank() } ?: entry.creator,
            albumName = effectiveAlbumName,
            musicAlbumId = effectiveAlbumId,
            externalId = effectiveExtId,
            externalSource = effectiveExtSource
        )

        val latest = repository.getEntryByIdSync(entry.id) ?: entry

        val relatedJson = if (relatedRes.isSuccess) {
            val relatedItems = relatedRes.getOrDefault(emptyList()).filter { item ->
                !latest.matchesExternal(
                    candidateExternalId = item.externalId,
                    candidateExternalSource = item.externalSource,
                    candidateTitle = item.title,
                    candidateMediaType = item.mediaType,
                    candidateReleaseYear = item.releaseYear
                )
            }
            if (relatedItems.isNotEmpty() || forceRefresh || latest.relatedEntriesJson.isNullOrBlank()) {
                gson.toJson(relatedItems)
            } else {
                latest.relatedEntriesJson
            }
        } else {
            latest.relatedEntriesJson
        }

        val initialRemoteCover = (match.coverUrl ?: match.albumCoverUrl)?.takeIf { it.isNotBlank() }
        val isCoverBroken = FailedCoverTracker.isEntryCoverBroken(latest)
        val remoteCover = resolveRemoteCoverWithFallback(
            latest = latest,
            match = match,
            initialRemoteCover = initialRemoteCover,
            isCoverBroken = isCoverBroken,
            replaceCustomCovers = replaceCustomCovers
        )
        val coverUri = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = latest.coverImageUri,
            incomingUri = remoteCover,
            isCoverBroken = isCoverBroken,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers,
            isCoverLocked = latest.isCoverLocked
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

        val candidateTitle = match.title.trim()
        val currentAlts = (latest.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
        val mergedAlts = if (candidateTitle.isNotBlank() && !candidateTitle.equals(latest.title, ignoreCase = true) && !currentAlts.any { it.equals(candidateTitle, ignoreCase = true) }) {
            currentAlts + candidateTitle
        } else {
            currentAlts
        }

        val remoteTags = match.genres.joinToString(", ").takeIf { it.isNotBlank() }
        val newTags = if (latest.tags.isNullOrBlank() || forceRefresh) {
            remoteTags ?: latest.tags
        } else {
            latest.tags
        }

        val newArtist = if (latest.creator.isNullOrBlank() || forceRefresh) {
            match.artist.takeIf { it.isNotBlank() } ?: latest.creator
        } else {
            latest.creator
        }

        val newAlbum = if (latest.movieSeriesName.isNullOrBlank() || forceRefresh) {
            effectiveAlbumName
        } else {
            latest.movieSeriesName
        }

        val newAlbumId = if (latest.musicAlbumId.isNullOrBlank() || forceRefresh) {
            effectiveAlbumId
        } else {
            latest.musicAlbumId
        }

        val newTrackNumber = if (latest.movieSeriesNumber == null || latest.movieSeriesNumber <= 0 || forceRefresh) {
            match.trackNumber ?: latest.movieSeriesNumber
        } else {
            latest.movieSeriesNumber
        }

        val newDuration = if (latest.durationMinutes == null || latest.durationMinutes <= 0 || forceRefresh) {
            match.durationSeconds ?: latest.durationMinutes
        } else {
            latest.durationMinutes
        }

        val newAiredDate = if (latest.airedStartDate == null || forceRefresh) {
            match.releaseDateMillis ?: latest.airedStartDate
        } else {
            latest.airedStartDate
        }

        val normalizedLang = com.lx.tracklist.ui.search.OriginalLanguageRegistry.normalizeToIso6391(match.originalLanguage)
        val newLanguage = if (latest.originalLanguage.isNullOrBlank() && !normalizedLang.isNullOrBlank()) {
            normalizedLang
        } else {
            latest.originalLanguage
        }

        val newDescription = if (latest.description.isNullOrBlank() && !newAlbum.isNullOrBlank()) {
            "Album: $newAlbum"
        } else {
            latest.description
        }

        val now = System.currentTimeMillis()
        val updated = latest.copy(
            title = latest.title,
            externalId = effectiveExtId,
            externalSource = effectiveExtSource,
            creator = newArtist,
            movieSeriesName = newAlbum,
            movieSeriesNumber = newTrackNumber,
            musicAlbumId = newAlbumId,
            coverImageUri = coverUri,
            durationMinutes = newDuration,
            tags = newTags,
            description = newDescription,
            airedStartDate = newAiredDate,
            airedEndDate = newAiredDate ?: latest.airedEndDate,
            originalLanguage = newLanguage,
            alternateTitle = mergedAlts.joinToString("\n").takeIf { it.isNotBlank() } ?: latest.alternateTitle,
            relatedEntriesJson = relatedJson,
            lastMetadataSyncAt = now,
            updatedAt = now
        )

        val hasChanges = SyncJobReadiness.hasMetadataChanges(latest, updated)
        repository.updateMetadataOnly(updated)
        return Pair(Result.success(updated), hasChanges)
    }

    internal suspend fun resolveRemoteCoverWithFallback(
        latest: MediaEntry,
        match: MusicSearchResult,
        initialRemoteCover: String?,
        isCoverBroken: Boolean,
        replaceCustomCovers: Boolean,
        coverResolver: suspend (artist: String, title: String, existingCoverUrl: String?) -> String? = MusicMetadataManager::resolveCoverUrl
    ): String? {
        val keepCustomCoverWithoutLookup = SyncJobReadiness.isUserPickedCover(latest.coverImageUri) &&
            !replaceCustomCovers &&
            !isCoverBroken
        if (keepCustomCoverWithoutLookup || (latest.isCoverLocked && !latest.coverImageUri.isNullOrBlank())) {
            return initialRemoteCover
        }
        val needsFallback = initialRemoteCover == null ||
            initialRemoteCover.contains("coverartarchive.org", ignoreCase = true) ||
            (isCoverBroken && initialRemoteCover == latest.coverImageUri)
        if (!needsFallback) {
            return initialRemoteCover
        }
        val coverArtist = match.artist.takeIf { it.isNotBlank() } ?: latest.creator.orEmpty()
        val coverTitle = latest.title.takeIf { it.isNotBlank() } ?: match.title
        val fallbackCandidate = if (isCoverBroken && initialRemoteCover == latest.coverImageUri) {
            null
        } else {
            initialRemoteCover
        }
        return coverResolver(coverArtist, coverTitle, fallbackCandidate)?.takeIf { it.isNotBlank() }
            ?: initialRemoteCover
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

        if (_syncState.value.isRunning) {
            if (_syncState.value.profileId == effectiveProfileId) {
                return
            } else {
                cancelSync(context)
            }
        }

        cancelNotified.set(false)
        _syncState.value = MusicSyncProgress(
            isRunning = true,
            profileId = effectiveProfileId,
            profileName = effectiveProfileName,
            statusMessage = if (!forceRefresh) "Checking music covers & metadata..." else "Preparing music sync..."
        )

        syncJob = scope.launch {
            SyncForegroundService.start(context, effectiveProfileName)
            NotificationHelper.initNotificationChannels(context)
            val runLog = SyncJobLogs.start(
                job = SyncJob.MUSIC,
                mode = SyncJobLogs.modeLabel(forceRefresh, replaceCustomCovers, targetEntryIds?.size),
                profileName = effectiveProfileName
            )
            try {
                val allEntries = repository.getAllEntriesForUserSync(effectiveProfileId)
                val pool = if (targetEntryIds != null) {
                    allEntries.filter { targetEntryIds.contains(it.id) }
                } else {
                    allEntries
                }

                val musicEntries = pool.filter { isMusicSource(it) && it.title.isNotBlank() }

                val hasExplicitTargets = targetEntryIds != null
                val effectiveForce = forceRefresh || hasExplicitTargets

                if (!effectiveForce && musicEntries.isNotEmpty()) {
                    _syncState.update { it.copy(statusMessage = "Checking cover images...") }
                    FailedCoverTracker.probeBrokenCovers(musicEntries, context)
                }

                val targetEntries = SyncJobReadiness.selectEntriesToSync(
                    pool = musicEntries,
                    hasExplicitTargets = hasExplicitTargets,
                    needsSyncPredicate = { needsSync(it, forceRefresh) }
                )
                runLog.note(
                    if (targetEntryIds != null) "Eligible: ${targetEntries.size} of ${targetEntryIds.size} selected entries"
                    else "Eligible: ${targetEntries.size} of ${musicEntries.size} music entries"
                )
                if (targetEntries.isEmpty()) {
                    val msg = if (musicEntries.isEmpty()) {
                        "No music entries found to sync."
                    } else {
                        "All ${musicEntries.size} music entries already have metadata & related tracks."
                    }
                    _syncState.value = MusicSyncProgress(
                        isRunning = false,
                        profileId = effectiveProfileId,
                        profileName = effectiveProfileName,
                        isCompleted = true,
                        statusMessage = msg
                    )
                    _lastResult.value = SyncJobReadiness.buildSyncResult(emptyOrInfoMessage = msg)
                    runLog.finish(_lastResult.value)
                    NotificationHelper.showMusicSyncComplete(
                        context = context,
                        completed = 0,
                        total = 0,
                        updated = 0,
                        failed = 0,
                        lastError = if (musicEntries.isEmpty()) msg else null,
                        isCancelled = false,
                        profileName = effectiveProfileName
                    )
                    return@launch
                }

                _syncState.value = MusicSyncProgress(
                    isRunning = true,
                    profileId = effectiveProfileId,
                    profileName = effectiveProfileName,
                    totalCount = targetEntries.size,
                    pendingCount = targetEntries.size,
                    statusMessage = if (forceRefresh) {
                        "Re-fetching all ${targetEntries.size} music tracks..."
                    } else {
                        "Syncing ${targetEntries.size} music tracks..."
                    }
                )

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
                    val synced = res.getOrNull()
                    when {
                        synced == null -> runLog.entry(entry, SyncLogOutcome.FAILED, res.exceptionOrNull()?.message)
                        hasChanges -> runLog.entry(entry, SyncLogOutcome.UPDATED, SyncLogDiff.describe(entry, synced))
                        else -> runLog.entry(entry, SyncLogOutcome.UNCHANGED)
                    }
                    if (res.isSuccess) {
                        if (hasChanges) updated++
                    } else {
                        failed++
                        lastError = res.exceptionOrNull()?.message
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

                val isCancelled = !coroutineContext.isActive
                _syncState.update {
                    it.copy(
                        isRunning = false,
                        isCompleted = true,
                        statusMessage = when {
                            isCancelled -> "Sync canceled ($completed/${targetEntries.size} processed, $updated updated)"
                            failed == 0 -> "Synced $updated music tracks"
                            else -> "Synced $updated tracks ($failed failed)"
                        }
                    )
                }

                _lastResult.value = SyncJobReadiness.buildSyncResult(
                    updated = updated,
                    failed = failed,
                    total = targetEntries.size,
                    lastError = lastError,
                    isCancelled = isCancelled
                )
                runLog.finish(_lastResult.value)
                if (!isCancelled || cancelNotified.compareAndSet(false, true)) {
                    NotificationHelper.showMusicSyncComplete(
                        context = context,
                        completed = completed,
                        total = targetEntries.size,
                        updated = updated,
                        failed = failed,
                        lastError = lastError,
                        isCancelled = isCancelled,
                        profileName = effectiveProfileName
                    )
                }
            } catch (e: CancellationException) {
                runLog.finish(SyncJobReadiness.buildSyncResult(isCancelled = true))
                val snap = _syncState.value
                _syncState.update { it.copy(isRunning = false, isCompleted = true, statusMessage = "Sync canceled") }
                _lastResult.value = SyncJobReadiness.buildSyncResult(
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    total = snap.totalCount,
                    isCancelled = true
                )
                if (cancelNotified.compareAndSet(false, true)) {
                    NotificationHelper.showMusicSyncComplete(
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
                Log.e(TAG, "Library music sync error", e)
                val snap = _syncState.value
                _syncState.update { it.copy(isRunning = false, isCompleted = true, lastErrorMessage = e.message) }
                _lastResult.value = SyncResult(
                    finishedAt = System.currentTimeMillis(),
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    message = e.message ?: "Music sync error",
                    isError = true
                )
                runLog.finish(_lastResult.value)
                NotificationHelper.showMusicSyncComplete(
                    context = context,
                    completed = snap.completedCount,
                    total = snap.totalCount,
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    lastError = e.message,
                    isCancelled = false,
                    profileName = effectiveProfileName
                )
            } finally {
                runLog.finish(null)
                SyncForegroundService.checkAndStop(context)
            }
        }
    }

    fun cancelSync(context: Context? = null) {
        val job = syncJob
        syncJob = null
        val wasRunning = _syncState.value.isRunning || job?.isActive == true
        val snap = _syncState.value
        job?.cancel()
        if (!wasRunning) return

        _syncState.update { it.copy(isRunning = false, isCompleted = true, statusMessage = "Sync canceled") }
        _lastResult.value = SyncJobReadiness.buildSyncResult(
            updated = snap.updatedCount,
            failed = snap.failedCount,
            total = snap.totalCount,
            isCancelled = true
        )
        val ctx = context ?: runCatching { LXApplication.instance }.getOrNull()
        if (ctx != null) {
            if (cancelNotified.compareAndSet(false, true)) {
                NotificationHelper.showMusicSyncComplete(
                    context = ctx,
                    completed = snap.completedCount,
                    total = snap.totalCount,
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    lastError = "Canceled by user",
                    isCancelled = true,
                    profileName = snap.profileName
                )
            }
            SyncForegroundService.checkAndStop(ctx)
        }
    }
}
