package com.lx.tracklist.data.remote

import android.content.Context
import android.util.Log
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.lx.tracklist.LXApplication
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.local.SyncJobLogs
import com.lx.tracklist.data.local.SyncLogDiff
import com.lx.tracklist.data.local.SyncLogOutcome
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SoftwarePlatforms
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal class MinSpacingGate(
    private val minSpacingMs: Long,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleeper: suspend (Long) -> Unit = { delay(it) }
) {
    private val mutex = Mutex()
    private var lastStartedAtMs: Long? = null

    suspend fun await() {
        mutex.withLock {
            val prev = lastStartedAtMs
            if (prev != null && minSpacingMs > 0L) {
                val waitMs = (prev + minSpacingMs - clock()).coerceAtLeast(0L)
                if (waitMs > 0L) {
                    sleeper(waitMs)
                }
            }
            lastStartedAtMs = clock()
        }
    }
}

data class SoftwareSyncProgress(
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

object SoftwareSyncManager {
    private const val TAG = "SoftwareSync"
    private const val APP_STORE_SYNC_DELAY_MS = 3_000L

    private val _syncState = MutableStateFlow(SoftwareSyncProgress())
    val syncState: StateFlow<SoftwareSyncProgress> = _syncState.asStateFlow()
    val progress: StateFlow<SoftwareSyncProgress> get() = syncState

    private val _lastResult = MutableStateFlow<SyncResult?>(null)
    val lastResult: StateFlow<SyncResult?> = _lastResult.asStateFlow()

    private var syncJob: Job? = null
    private val cancelNotified = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isEligibleMediaForSoftware(mediaType: MediaType): Boolean =
        mediaType == MediaType.SOFTWARE

    fun isSoftwareSource(entry: MediaEntry): Boolean {
        if (SyncRouter.jobFor(entry) != SyncJob.SOFTWARE) return false
        val rawSrc = (entry.externalSource ?: entry.foreignDatabaseSource)?.trim()
        val canonSrc = ExternalSources.canonical(rawSrc, entry.externalId ?: entry.foreignDatabaseId)
        return canonSrc == null ||
            canonSrc == ExternalSources.WIKIDATA ||
            canonSrc == ExternalSources.FLATHUB ||
            canonSrc == ExternalSources.APP_STORE
    }

    fun needsSync(
        entry: MediaEntry,
        forceRefresh: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val extId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()
        val missingCover = entry.coverImageUri.isNullOrBlank()
        val missingCreator = entry.creator.isNullOrBlank()
        val missingDescription = entry.description.isNullOrBlank()
        return SyncJobReadiness.evaluateNeedsSync(
            entry = entry,
            forceRefresh = forceRefresh,
            hasValidId = !extId.isNullOrBlank(),
            missingEssentialField = missingCover || missingCreator || missingDescription,
            now = now
        )
    }

    /**
     * Merges [details] into [entry] while preserving user tracking fields (status, score,
     * hours used/total, personal dates, comments, favorites, categories, and title).
     */
    fun applySyncedSoftwareDetails(
        entry: MediaEntry,
        details: SoftwareDetails,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false,
        isCoverBroken: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): MediaEntry {
        val existingId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()?.takeIf { it.isNotBlank() }
        val existingCanonical = ExternalSources.canonical(entry.externalSource, existingId)
        val detailsCanonical = ExternalSources.canonical(details.externalSource, details.externalId)
            ?: details.externalSource

        val devs = details.developers.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val devStr = devs.joinToString(", ").takeIf { it.isNotBlank() }

        val seenTags = HashSet<String>()
        val tagsStr = details.tags
            .map { it.trim() }
            .filter { it.isNotEmpty() && seenTags.add(it.lowercase(Locale.ROOT)) }
            .take(8)
            .joinToString(", ")
            .takeIf { it.isNotBlank() }

        val wikiFromDetails = details.description
            ?.lines()
            ?.firstOrNull { it.trim().startsWith("Wikipedia:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: entry.softwareWikipediaUrl()

        val websiteForDesc = details.websiteUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: entry.softwareWebsiteUrl()

        val formattedDesc = buildSoftwareDescriptionWithMetadata(
            body = details.description,
            developers = devs,
            publishers = details.publishers,
            license = details.license,
            latestVersion = details.latestVersion,
            websiteUrl = websiteForDesc,
            wikipediaUrl = wikiFromDetails
        ).takeIf { it.isNotBlank() }

        val existingPlatforms = MediaEntry.splitRawGamePlatforms(entry.gamePlatforms).toMutableList()
        details.platforms.forEach { raw ->
            val clean = SoftwarePlatforms.canonicalize(raw)
            if (!clean.isNullOrBlank() && existingPlatforms.none { it.equals(clean, ignoreCase = true) }) {
                existingPlatforms.add(clean)
            }
        }
        val mergedPlatforms = existingPlatforms.joinToString(", ").takeIf { it.isNotBlank() } ?: entry.gamePlatforms

        val incoming = IncomingMetadata(
            title = details.title,
            alternateTitles = details.alternateTitles,
            coverUrl = details.iconUrl,
            creator = devStr,
            tags = tagsStr,
            description = formattedDesc,
            airedStartDate = details.releaseDateMillis,
            score = details.score,
            scoreSource = details.scoreSource ?: if (details.score != null) detailsCanonical else null
        )
        val policy = MergePolicy(
            overwrite = forceRefresh,
            repairOnTitleMatch = false,
            isCoverBroken = isCoverBroken,
            replaceCustomCovers = replaceCustomCovers
        )

        val keepExistingId = !existingId.isNullOrBlank() && existingCanonical != null
        val resolvedId = if (keepExistingId) existingId else details.externalId.takeIf { it.isNotBlank() } ?: existingId
        val resolvedSource = if (keepExistingId) existingCanonical else detailsCanonical

        return MetadataMerge.merge(entry, incoming, policy, now).copy(
            externalId = resolvedId,
            externalSource = resolvedSource,
            gamePlatforms = mergedPlatforms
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
        replaceCustomCovers: Boolean = false,
        appStoreGate: MinSpacingGate = MinSpacingGate(APP_STORE_SYNC_DELAY_MS)
    ): Pair<Result<MediaEntry>, Boolean> {
        val detailsRes = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(
            entry = entry,
            skipIdLookup = false,
            beforeAppStoreRequest = { appStoreGate.await() }
        )
        val details = detailsRes.getOrElse { return Pair(Result.failure(it), false) }
            ?: return Pair(
                Result.failure(IllegalStateException("No matching software metadata found for \"${entry.title}\"")),
                false
            )

        val latest = repository.getEntryByIdSync(entry.id) ?: entry
        val isCoverBroken = FailedCoverTracker.isEntryCoverBroken(latest)
        val updated = applySyncedSoftwareDetails(
            entry = latest,
            details = details,
            forceRefresh = forceRefresh,
            replaceCustomCovers = replaceCustomCovers,
            isCoverBroken = isCoverBroken,
            now = System.currentTimeMillis()
        )

        val coverUri = updated.coverImageUri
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

        val hasChanges = SyncJobReadiness.hasMetadataChanges(latest, updated)
        repository.updateMetadataOnly(updated)
        return Pair(Result.success(updated), hasChanges)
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

        synchronized(this) {
            if (_syncState.value.isRunning) {
                if (_syncState.value.profileId == effectiveProfileId) {
                    return
                } else {
                    cancelSync(context)
                }
            }

            cancelNotified.set(false)
            _syncState.value = SoftwareSyncProgress(
                isRunning = true,
                profileId = effectiveProfileId,
                profileName = effectiveProfileName,
                statusMessage = if (!forceRefresh) "Checking software icons & metadata..." else "Preparing software sync..."
            )

            syncJob = scope.launch {
                SyncForegroundService.start(context, effectiveProfileName)
                NotificationHelper.initNotificationChannels(context)
                val runLog = SyncJobLogs.start(
                    job = SyncJob.SOFTWARE,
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

                    val softwareEntries = pool.filter { isSoftwareSource(it) && it.title.isNotBlank() }

                    val hasExplicitTargets = targetEntryIds != null
                    val effectiveForce = forceRefresh || hasExplicitTargets

                    if (!effectiveForce && softwareEntries.isNotEmpty()) {
                        _syncState.update { it.copy(statusMessage = "Checking app icons...") }
                        FailedCoverTracker.probeBrokenCovers(softwareEntries, context)
                    }

                    val targetEntries = SyncJobReadiness.selectEntriesToSync(
                        pool = softwareEntries,
                        hasExplicitTargets = hasExplicitTargets,
                        needsSyncPredicate = { needsSync(it, forceRefresh) }
                    )
                    runLog.note(
                        if (targetEntryIds != null) "Eligible: ${targetEntries.size} of ${targetEntryIds.size} selected entries"
                        else "Eligible: ${targetEntries.size} of ${softwareEntries.size} software entries"
                    )
                    if (targetEntries.isEmpty()) {
                        val msg = if (softwareEntries.isEmpty()) {
                            "No software entries found to sync."
                        } else {
                            "All ${softwareEntries.size} software entries already have metadata."
                        }
                        _syncState.value = SoftwareSyncProgress(
                            isRunning = false,
                            profileId = effectiveProfileId,
                            profileName = effectiveProfileName,
                            isCompleted = true,
                            statusMessage = msg
                        )
                        _lastResult.value = SyncJobReadiness.buildSyncResult(emptyOrInfoMessage = msg)
                        runLog.finish(_lastResult.value)
                        NotificationHelper.showSoftwareSyncComplete(
                            context = context,
                            completed = 0,
                            total = 0,
                            updated = 0,
                            failed = 0,
                            lastError = if (softwareEntries.isEmpty()) msg else null,
                            isCancelled = false,
                            profileName = effectiveProfileName
                        )
                        return@launch
                    }

                    _syncState.value = SoftwareSyncProgress(
                        isRunning = true,
                        profileId = effectiveProfileId,
                        profileName = effectiveProfileName,
                        totalCount = targetEntries.size,
                        pendingCount = targetEntries.size,
                        statusMessage = if (forceRefresh) {
                            "Re-fetching all ${targetEntries.size} software entries..."
                        } else {
                            "Syncing ${targetEntries.size} software entries..."
                        }
                    )

                    var completed = 0
                    var updated = 0
                    var failed = 0
                    var lastError: String? = null
                    val appStoreGate = MinSpacingGate(APP_STORE_SYNC_DELAY_MS)

                    for (entry in targetEntries) {
                        coroutineContext.ensureActive()

                        _syncState.update {
                            it.copy(
                                currentTitle = entry.title,
                                completedCount = completed,
                                pendingCount = targetEntries.size - completed
                            )
                        }

                        val (res, hasChanges) = syncSingleEntryWithOutcome(
                            context = context,
                            entry = entry,
                            repository = repository,
                            forceRefresh = effectiveForce,
                            replaceCustomCovers = replaceCustomCovers,
                            appStoreGate = appStoreGate
                        )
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
                                failed == 0 -> "Synced $updated software entries"
                                else -> "Synced $updated software entries ($failed failed)"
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
                        NotificationHelper.showSoftwareSyncComplete(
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
                        NotificationHelper.showSoftwareSyncComplete(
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
                    Log.e(TAG, "Library software sync error", e)
                    val snap = _syncState.value
                    _syncState.update { it.copy(isRunning = false, isCompleted = true, lastErrorMessage = e.message) }
                    _lastResult.value = SyncResult(
                        finishedAt = System.currentTimeMillis(),
                        updated = snap.updatedCount,
                        failed = snap.failedCount,
                        message = e.message ?: "Software sync error",
                        isError = true
                    )
                    runLog.finish(_lastResult.value)
                    NotificationHelper.showSoftwareSyncComplete(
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
                NotificationHelper.showSoftwareSyncComplete(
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
