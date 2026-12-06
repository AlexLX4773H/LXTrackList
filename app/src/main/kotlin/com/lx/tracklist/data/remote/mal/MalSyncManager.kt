package com.lx.tracklist.data.remote.mal

import android.content.Context
import android.util.Log
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.repository.ConflictStrategy
import com.lx.tracklist.data.remote.SyncJobReadiness
import com.lx.tracklist.data.remote.SyncResult
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class MalSyncProgress(
    val isRunning: Boolean = false,
    val profileId: Long? = null,
    val currentTitle: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val updatedCount: Int = 0,
    val failedCount: Int = 0,
    val statusMessage: String? = null,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalCount > 0) (completedCount.toFloat() / totalCount).coerceIn(0f, 1f) else 0f
}

object MalSyncManager {

    private const val TAG = "MalSyncManager"
    private const val PUSH_SPACING_MS = 1_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pullJob: Job? = null

    internal var pushDelayMs: Long = PUSH_SPACING_MS
    internal var customPushDispatcher: (suspend (Context?, MediaEntry) -> Result<Unit>)? = null

    private data class MalPushRequest(
        val context: Context?,
        val entry: MediaEntry
    )

    private val pushChannel = Channel<MalPushRequest>(Channel.UNLIMITED)

    init {
        // BUG-18: Serialize background MAL pushes with spacing to avoid burst PATCH calls & rate limits.
        scope.launch {
            var lastFinishedAtMs = 0L
            for (request in pushChannel) {
                val remainingDelay = pushDelayMs - (System.currentTimeMillis() - lastFinishedAtMs)
                if (lastFinishedAtMs > 0L && remainingDelay > 0L) {
                    delay(remainingDelay)
                }
                try {
                    val targetContext = try {
                        request.context?.applicationContext ?: request.context
                    } catch (_: RuntimeException) {
                        request.context
                    }
                    val custom = customPushDispatcher
                    if (custom != null) {
                        custom(targetContext, request.entry)
                    } else if (targetContext != null) {
                        pushUpdateSync(targetContext, request.entry)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    try {
                        Log.w(TAG, "Background push to MAL failed for entry: ${request.entry.title}", e)
                    } catch (_: RuntimeException) {}
                }
                lastFinishedAtMs = System.currentTimeMillis()
            }
        }
    }

    private val _syncState = MutableStateFlow(MalSyncProgress())
    val syncState: StateFlow<MalSyncProgress> = _syncState.asStateFlow()

    private val _lastResult = MutableStateFlow<SyncResult?>(null)
    val lastResult: StateFlow<SyncResult?> = _lastResult.asStateFlow()

    /**
     * Checks if a media entry is structurally eligible to be linked with MyAnimeList.
     */
    fun canBeExternallyTracked(
        mediaType: MediaType,
        externalSource: String?,
        externalId: String?
    ): Boolean {
        val src = externalSource?.trim()?.uppercase(Locale.US)
        val hasMalSource = src == "MAL" || src == "MYANIMELIST"
        val hasValidId = !externalId.isNullOrBlank() && externalId.trim().toLongOrNull() != null
        val isSupportedType = mediaType == MediaType.ANIME ||
                              mediaType == MediaType.MANGA ||
                              mediaType == MediaType.MANHWA ||
                              (mediaType == MediaType.BOOK && hasMalSource)
        return hasMalSource && hasValidId && isSupportedType
    }

    fun canBeExternallyTracked(entry: MediaEntry): Boolean =
        canBeExternallyTracked(entry.mediaType, entry.externalSource, entry.externalId)

    /**
     * Checks if a media entry is enabled and eligible to be pushed to MyAnimeList.
     * By default entries are not synced; they must be explicitly added to External Tracking.
     */
    fun isEligibleForMalSync(entry: MediaEntry): Boolean {
        return entry.isExternallyTracked && canBeExternallyTracked(entry)
    }

    data class BatchExternalTrackingPartition(
        val eligibleIds: List<Long>,
        val skippedCount: Int
    )

    fun partitionBatchExternalTracking(
        entries: List<MediaEntry>,
        enable: Boolean
    ): BatchExternalTrackingPartition {
        if (!enable) {
            return BatchExternalTrackingPartition(
                eligibleIds = entries.map { it.id },
                skippedCount = 0
            )
        }
        val eligibleIds = entries.filter { canBeExternallyTracked(it) }.map { it.id }
        return BatchExternalTrackingPartition(
            eligibleIds = eligibleIds,
            skippedCount = (entries.size - eligibleIds.size).coerceAtLeast(0)
        )
    }

    fun formatBatchExternalTrackingMessage(
        updatedCount: Int,
        skippedCount: Int,
        enable: Boolean
    ): String {
        if (!enable) {
            val noun = if (updatedCount == 1) "entry" else "entries"
            return "Tracking disabled for $updatedCount $noun"
        }
        return if (skippedCount > 0) {
            "Tracking enabled for $updatedCount • $skippedCount skipped (not linked to MAL)"
        } else {
            val noun = if (updatedCount == 1) "entry" else "entries"
            "Tracking enabled for $updatedCount $noun"
        }
    }

    /**
     * Enqueues a local entry update (progress, score, status, rewatch) to push sequentially to MyAnimeList.
     */
    fun pushUpdateInBackground(context: Context, entry: MediaEntry) {
        enqueuePush(context, entry)
    }

    internal fun enqueuePush(context: Context?, entry: MediaEntry) {
        if (!isEligibleForMalSync(entry)) return
        pushChannel.trySend(MalPushRequest(context, entry))
    }

    /**
     * Suspended push of a single entry to MyAnimeList.
     * When [force] is true, pushes even if automatic background sync is turned off in settings.
     */
    suspend fun pushUpdateSync(
        context: Context,
        entry: MediaEntry,
        force: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val tokenStore = MalTokenStore(context)
        val userId = if (entry.userId > 0L) entry.userId else null
        if (userId == null) {
            val msg = "Cannot push to MAL: entry '${entry.title}' has no valid profile userId assigned"
            Log.w(TAG, msg)
            return@withContext if (force) Result.failure(Exception(msg)) else Result.success(Unit)
        }

        if (!tokenStore.isLoggedIn(userId)) {
            val msg = "MyAnimeList account is not connected for this profile."
            return@withContext if (force) Result.failure(Exception(msg)) else Result.success(Unit)
        }

        if (!force && !tokenStore.isAutoSyncEnabled(userId)) {
            return@withContext Result.success(Unit) // Auto-sync disabled for background triggers
        }

        val malId = entry.externalId?.toLongOrNull()
        if (malId == null) {
            val msg = "Entry has no valid numeric MyAnimeList ID."
            return@withContext if (force) Result.failure(Exception(msg)) else Result.success(Unit)
        }

        when (entry.mediaType) {
            MediaType.ANIME -> {
                val malStatus = mapStatusToMal(entry.status, isAnime = true)
                val result = MalApiClient.updateAnimeStatus(
                    context = context,
                    userId = userId,
                    malAnimeId = malId,
                    status = malStatus,
                    numWatchedEpisodes = entry.currentEpisodes,
                    score = entry.score,
                    isRewatching = entry.isRewatching,
                    numTimesRewatched = entry.rewatchCount
                )
                if (result.isSuccess) {
                    Log.d(TAG, "Successfully synced anime '${entry.title}' (Ep ${entry.currentEpisodes}) to MAL")
                    tokenStore.setLastSyncTimestamp(userId, System.currentTimeMillis())
                    Result.success(Unit)
                } else {
                    Result.failure(result.exceptionOrNull() ?: Exception("Unknown MAL anime update error"))
                }
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                val malStatus = mapStatusToMal(entry.status, isAnime = false)
                val result = MalApiClient.updateMangaStatus(
                    context = context,
                    userId = userId,
                    malMangaId = malId,
                    status = malStatus,
                    numVolumesRead = entry.currentVolumes,
                    numChaptersRead = entry.currentChapters,
                    score = entry.score,
                    isRereading = entry.isRewatching,
                    numTimesReread = entry.rewatchCount
                )
                if (result.isSuccess) {
                    Log.d(TAG, "Successfully synced manga '${entry.title}' (Ch ${entry.currentChapters}) to MAL")
                    tokenStore.setLastSyncTimestamp(userId, System.currentTimeMillis())
                    Result.success(Unit)
                } else {
                    Result.failure(result.exceptionOrNull() ?: Exception("Unknown MAL manga update error"))
                }
            }
            else -> Result.success(Unit)
        }
    }

    /**
     * Pulls the user's status for a single media entry from MyAnimeList and updates the local entry in repository.
     */
    suspend fun pullSingleEntrySync(
        context: Context,
        entry: MediaEntry,
        repository: MediaRepository
    ): Result<MediaEntry> = withContext(Dispatchers.IO) {
        val tokenStore = MalTokenStore(context)
        val userId = if (entry.userId > 0L) entry.userId else null
        if (userId == null) {
            return@withContext Result.failure(Exception("No valid profile assigned to entry '${entry.title}'"))
        }

        if (!tokenStore.isLoggedIn(userId)) {
            return@withContext Result.failure(Exception("MyAnimeList account is not connected for this profile."))
        }

        val malId = entry.externalId?.toLongOrNull()
            ?: return@withContext Result.failure(Exception("Entry '${entry.title}' has no valid MyAnimeList ID."))

        when (entry.mediaType) {
            MediaType.ANIME -> {
                val res = MalApiClient.getAnimeUserStatus(context, userId, malId)
                if (res.isFailure) {
                    return@withContext Result.failure(res.exceptionOrNull() ?: Exception("Failed to fetch anime status from MAL"))
                }
                val details = res.getOrThrow()
                val listStatus = details.myListStatus
                    ?: return@withContext Result.failure(Exception("Entry is not on your MyAnimeList list yet."))

                val latest = repository.getEntryByIdSync(entry.id) ?: entry
                val updatedEntry = latest.copy(
                    title = latest.title,
                    status = mapMalStatusToLx(listStatus.status),
                    score = listStatus.score?.takeIf { it > 0 } ?: latest.score,
                    currentEpisodes = listStatus.numEpisodesWatched,
                    totalEpisodes = if (details.numEpisodes > 0) details.numEpisodes else latest.totalEpisodes,
                    isRewatching = listStatus.isRewatching,
                    rewatchCount = listStatus.numTimesRewatched,
                    updatedAt = System.currentTimeMillis()
                )
                repository.updateMetadataOnly(updatedEntry)
                Result.success(updatedEntry)
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                val res = MalApiClient.getMangaUserStatus(context, userId, malId)
                if (res.isFailure) {
                    return@withContext Result.failure(res.exceptionOrNull() ?: Exception("Failed to fetch manga status from MAL"))
                }
                val details = res.getOrThrow()
                val listStatus = details.myListStatus
                    ?: return@withContext Result.failure(Exception("Entry is not on your MyAnimeList list yet."))

                val latest = repository.getEntryByIdSync(entry.id) ?: entry
                val updatedEntry = latest.copy(
                    title = latest.title,
                    status = mapMalStatusToLx(listStatus.status),
                    score = listStatus.score?.takeIf { it > 0 } ?: latest.score,
                    currentVolumes = listStatus.numVolumesRead,
                    currentChapters = listStatus.numChaptersRead,
                    totalVolumes = if (details.numVolumes > 0) details.numVolumes else latest.totalVolumes,
                    totalChapters = if (details.numChapters > 0) details.numChapters else latest.totalChapters,
                    isRewatching = listStatus.isRereading,
                    rewatchCount = listStatus.numTimesReread,
                    updatedAt = System.currentTimeMillis()
                )
                repository.updateMetadataOnly(updatedEntry)
                Result.success(updatedEntry)
            }
            else -> Result.failure(Exception("Unsupported media type for MyAnimeList tracking"))
        }
    }

    /**
     * Map LX MediaStatus to MAL string status.
     */
    private fun mapStatusToMal(status: MediaStatus, isAnime: Boolean): String {
        return when (status) {
            MediaStatus.WATCHING -> if (isAnime) "watching" else "reading"
            MediaStatus.COMPLETED -> "completed"
            MediaStatus.ON_HOLD -> "on_hold"
            MediaStatus.DROPPED -> "dropped"
            MediaStatus.PLAN_TO_WATCH -> if (isAnime) "plan_to_watch" else "plan_to_read"
        }
    }

    /**
     * Map MAL string status to LX MediaStatus.
     */
    private fun mapMalStatusToLx(statusStr: String?): MediaStatus {
        return when (statusStr?.trim()?.lowercase(Locale.US)) {
            "watching", "reading" -> MediaStatus.WATCHING
            "completed" -> MediaStatus.COMPLETED
            "on_hold" -> MediaStatus.ON_HOLD
            "dropped" -> MediaStatus.DROPPED
            "plan_to_watch", "plan_to_read" -> MediaStatus.PLAN_TO_WATCH
            else -> MediaStatus.WATCHING
        }
    }

    /**
     * Pulls the user's full anime & manga list from MyAnimeList and imports/merges it into local DB.
     */
    fun startFullPull(
        context: Context,
        userId: Long,
        repository: MediaRepository,
        strategy: ConflictStrategy = repository.getConflictStrategy(userId)
    ) {
        synchronized(this) {
            if (_syncState.value.isRunning) {
                if (_syncState.value.profileId == userId) {
                    return
                } else {
                    cancelSync(context)
                }
            }
            _syncState.value = MalSyncProgress(
                isRunning = true,
                profileId = userId,
                statusMessage = "Connecting to MyAnimeList..."
            )
        }

        pullJob = scope.launch {
            val activeProfileName = repository.activeUser.value.takeIf { it.id == userId }?.name
            com.lx.tracklist.data.remote.SyncForegroundService.start(context, activeProfileName)
            try {

                val pulledEntries = mutableListOf<MediaEntry>()
                var animeCount = 0
                var mangaCount = 0

                // 1. Fetch Anime list
                _syncState.update { it.copy(statusMessage = "Fetching anime list from MyAnimeList...") }
                var offset = 0
                val limit = 100
                var hasMore = true

                while (hasMore) {
                    coroutineContext.ensureActive()
                    val animeResponse = MalApiClient.getUserAnimeList(
                        context = context,
                        userId = userId,
                        offset = offset,
                        limit = limit
                    ).getOrThrow()

                    val items = animeResponse.data ?: emptyList()
                    animeCount += items.size
                    for (item in items) {
                        pulledEntries.add(mapMalAnimeItemToEntry(item, userId))
                    }

                    val nextUrl = animeResponse.paging?.next
                    if (items.isEmpty() || nextUrl.isNullOrBlank()) {
                        hasMore = false
                    } else {
                        val nextOffset = nextUrl.substringAfter("offset=", "").substringBefore("&").toIntOrNull()
                        offset = nextOffset ?: (offset + limit)
                    }
                }

                // 2. Fetch Manga list
                _syncState.update { it.copy(statusMessage = "Fetching manga list from MyAnimeList...") }
                offset = 0
                hasMore = true

                while (hasMore) {
                    coroutineContext.ensureActive()
                    val mangaResponse = MalApiClient.getUserMangaList(
                        context = context,
                        userId = userId,
                        offset = offset,
                        limit = limit
                    ).getOrThrow()

                    val items = mangaResponse.data ?: emptyList()
                    mangaCount += items.size
                    for (item in items) {
                        pulledEntries.add(mapMalMangaItemToEntry(item, userId))
                    }

                    val nextUrl = mangaResponse.paging?.next
                    if (items.isEmpty() || nextUrl.isNullOrBlank()) {
                        hasMore = false
                    } else {
                        val nextOffset = nextUrl.substringAfter("offset=", "").substringBefore("&").toIntOrNull()
                        offset = nextOffset ?: (offset + limit)
                    }
                }

                // 3. Import / Merge into local Room DB
                _syncState.update {
                    it.copy(
                        totalCount = pulledEntries.size,
                        statusMessage = "Importing ${pulledEntries.size} entries into your library..."
                    )
                }

                val (inserted, updated) = repository.importEntries(
                    entries = pulledEntries,
                    strategy = strategy,
                    targetUserId = userId,
                    isAuthoritativePull = true
                )

                MalTokenStore(context).setLastSyncTimestamp(userId, System.currentTimeMillis())

                val breakdown = buildString {
                    append("Synced ${pulledEntries.size} titles")
                    if (mangaCount > 0 && animeCount > 0) {
                        append(" ($mangaCount manga, $animeCount anime)")
                    } else if (mangaCount > 0) {
                        append(" ($mangaCount manga)")
                    } else if (animeCount > 0) {
                        append(" ($animeCount anime)")
                    }
                    append(": $inserted added, $updated updated")
                }

                _syncState.value = MalSyncProgress(
                    isRunning = false,
                    isCompleted = true,
                    completedCount = pulledEntries.size,
                    totalCount = pulledEntries.size,
                    pendingCount = 0,
                    updatedCount = inserted + updated,
                    failedCount = 0,
                    statusMessage = breakdown
                )
                val activeProfileName = repository.activeUser.value.takeIf { it.id == userId }?.name
                _lastResult.value = SyncResult(
                    finishedAt = System.currentTimeMillis(),
                    updated = inserted + updated,
                    failed = 0,
                    skipped = 0,
                    message = breakdown
                )
                com.lx.tracklist.util.NotificationHelper.showMalAccountSyncComplete(
                    context = context,
                    totalCount = pulledEntries.size,
                    summaryMessage = breakdown,
                    profileName = activeProfileName
                )
            } catch (e: CancellationException) {
                val snap = _syncState.value
                val activeProfileName = repository.activeUser.value.takeIf { it.id == userId }?.name
                _syncState.value = MalSyncProgress(isRunning = false, statusMessage = "Sync canceled")
                _lastResult.value = SyncJobReadiness.buildSyncResult(
                    updated = snap.updatedCount,
                    failed = snap.failedCount,
                    total = snap.totalCount,
                    isCancelled = true
                )
                com.lx.tracklist.util.NotificationHelper.showMalAccountSyncComplete(
                    context = context,
                    totalCount = snap.totalCount,
                    isCancelled = true,
                    profileName = activeProfileName
                )
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "MAL full sync failed", e)
                val msg = e.message ?: "Failed to pull data from MyAnimeList"
                val activeProfileName = repository.activeUser.value.takeIf { it.id == userId }?.name
                _syncState.value = MalSyncProgress(
                    isRunning = false,
                    errorMessage = msg
                )
                _lastResult.value = SyncResult(
                    finishedAt = System.currentTimeMillis(),
                    message = msg,
                    isError = true
                )
                com.lx.tracklist.util.NotificationHelper.showMalAccountSyncComplete(
                    context = context,
                    totalCount = 0,
                    errorMessage = msg,
                    profileName = activeProfileName
                )
            } finally {
                com.lx.tracklist.data.remote.SyncForegroundService.checkAndStop(context)
            }
        }
    }

    fun cancelSync(context: Context? = null) {
        val job = pullJob
        pullJob = null
        val wasRunning = _syncState.value.isRunning || job?.isActive == true
        job?.cancel()
        if (!wasRunning) return
        _syncState.value = MalSyncProgress(isRunning = false, statusMessage = "Sync canceled")
        _lastResult.value = SyncJobReadiness.buildSyncResult(isCancelled = true)
        val ctx = context ?: runCatching { com.lx.tracklist.LXApplication.instance }.getOrNull()
        if (ctx != null) {
            com.lx.tracklist.data.remote.SyncForegroundService.checkAndStop(ctx)
        }
    }

    /**
     * Maps a MAL v2 anime-list item into a local [MediaEntry].
     * Anime movies stay `MediaType.ANIME` (so MAL live tracking remains supported)
     * and receive the `"Movie"` tag when missing.
     */
    internal fun mapMalAnimeItemToEntry(item: MalAnimeListItem, userId: Long): MediaEntry {
        val node = item.node
        val listStatus = item.listStatus
        val baseTags = node.genres?.map { it.name.trim() }?.filter { it.isNotBlank() }.orEmpty()
        val isMovie = node.mediaType.equals("movie", ignoreCase = true)
        val allTags = if (isMovie && baseTags.none { it.equals("Movie", ignoreCase = true) }) {
            listOf("Movie") + baseTags
        } else {
            baseTags
        }
        val avgEpMinutes = node.averageEpisodeDuration?.takeIf { it > 0 }?.let {
            ((it + 30) / 60).coerceAtLeast(1)
        }
        val studiosStr = node.studios
            ?.mapNotNull { it.name.trim().takeIf { name -> name.isNotBlank() } }
            ?.distinct()
            ?.joinToString(", ")
            ?.takeIf { it.isNotBlank() }

        return MediaEntry(
            userId = userId,
            title = node.title,
            alternateTitle = formatMalAlternativeTitles(node.alternativeTitles, node.title),
            creator = studiosStr,
            mediaType = MediaType.ANIME,
            status = mapMalStatusToLx(listStatus?.status),
            score = listStatus?.score?.takeIf { it > 0 },
            externalScore = node.mean,
            externalScoreSource = if (node.mean != null) ExternalSources.MAL else null,
            externalId = node.id.toString(),
            externalSource = ExternalSources.MAL,
            isExternallyTracked = true,
            coverImageUri = node.mainPicture?.large ?: node.mainPicture?.medium,
            currentEpisodes = listStatus?.numEpisodesWatched ?: 0,
            totalEpisodes = node.numEpisodes,
            episodeLengthMinutes = avgEpMinutes,
            isAiring = node.status.equals("currently_airing", ignoreCase = true),
            isRewatching = listStatus?.isRewatching ?: false,
            rewatchCount = listStatus?.numTimesRewatched ?: 0,
            description = node.synopsis,
            tags = allTags.joinToString(", ").takeIf { it.isNotBlank() },
            isAdult = MediaEntry.hasAdultTag(allTags.joinToString(", "), MediaType.ANIME),
            airedStartDate = parseMalDateToMillis(node.startDate),
            airedEndDate = parseMalDateToMillis(node.endDate)
        )
    }

    /**
     * Maps a MAL v2 manga-list item into a local [MediaEntry], mapping:
     * - `manhwa` / `oel` -> `MediaType.MANHWA`
     * - `light_novel` / `novel` -> `MediaType.BOOK` + `"Light Novel"` subcategory
     * - all other manga types -> `MediaType.MANGA`
     */
    internal fun mapMalMangaItemToEntry(item: MalMangaListItem, userId: Long): MediaEntry {
        val node = item.node
        val listStatus = item.listStatus
        val normalizedType = node.mediaType?.trim()?.lowercase(Locale.ROOT)
        val isLightNovel = MediaEntry.isLightNovelTypeToken(node.mediaType)
        val targetMediaType = when {
            isLightNovel -> MediaType.BOOK
            normalizedType == "manhwa" || normalizedType == "oel" -> MediaType.MANHWA
            else -> MediaType.MANGA
        }
        val targetUnit = if (node.numVolumes > 0 && node.numChapters <= 0) {
            TrackingUnit.VOLUMES
        } else {
            TrackingUnit.CHAPTERS
        }
        return MediaEntry(
            userId = userId,
            title = node.title,
            alternateTitle = formatMalAlternativeTitles(node.alternativeTitles, node.title),
            creator = formatMalAuthors(node.authors),
            mediaType = targetMediaType,
            subCategory = if (isLightNovel) "Light Novel" else null,
            status = mapMalStatusToLx(listStatus?.status),
            score = listStatus?.score?.takeIf { it > 0 },
            externalScore = node.mean,
            externalScoreSource = if (node.mean != null) ExternalSources.MAL else null,
            externalId = node.id.toString(),
            externalSource = ExternalSources.MAL,
            isExternallyTracked = true,
            coverImageUri = node.mainPicture?.large ?: node.mainPicture?.medium,
            currentVolumes = listStatus?.numVolumesRead ?: 0,
            totalVolumes = node.numVolumes,
            currentChapters = listStatus?.numChaptersRead ?: 0,
            totalChapters = node.numChapters,
            trackingUnit = targetUnit,
            isAiring = node.status.equals("currently_publishing", ignoreCase = true),
            isRewatching = listStatus?.isRereading ?: false,
            rewatchCount = listStatus?.numTimesReread ?: 0,
            description = node.synopsis,
            tags = node.genres?.joinToString(", ") { it.name },
            isAdult = MediaEntry.hasAdultTag(node.genres?.joinToString(", ") { it.name }, targetMediaType),
            airedStartDate = parseMalDateToMillis(node.startDate),
            airedEndDate = parseMalDateToMillis(node.endDate)
        )
    }

    private fun formatMalAlternativeTitles(
        alts: MalAlternativeTitles?,
        primaryTitle: String
    ): String? {
        if (alts == null) return null
        return (listOfNotNull(alts.en, alts.ja) + alts.synonyms.orEmpty())
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(primaryTitle, ignoreCase = true) }
            .distinct()
            .joinToString("\n")
            .takeIf { it.isNotBlank() }
    }

    private fun formatMalAuthors(authors: List<MalAuthorEdge>?): String? {
        if (authors.isNullOrEmpty()) return null
        return authors.mapNotNull { edge ->
            val person = edge.node ?: return@mapNotNull null
            listOfNotNull(
                person.firstName?.trim()?.takeIf { it.isNotBlank() },
                person.lastName?.trim()?.takeIf { it.isNotBlank() }
            ).joinToString(" ").trim().takeIf { it.isNotBlank() }
        }.distinct().joinToString(", ").takeIf { it.isNotBlank() }
    }

    private fun parseMalDateToMillis(dateStr: String?): Long? {
        if (dateStr.isNullOrBlank()) return null
        val trimmed = dateStr.trim()
        val patterns = listOf("yyyy-MM-dd", "yyyy-MM", "yyyy")
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = sdf.parse(trimmed)
                if (date != null) return date.time
            } catch (_: Exception) {}
        }
        return null
    }
}

