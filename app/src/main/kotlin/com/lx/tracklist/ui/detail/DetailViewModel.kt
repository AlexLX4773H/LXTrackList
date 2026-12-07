package com.lx.tracklist.ui.detail

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.remote.BookMetadataManager
import com.lx.tracklist.data.remote.BookSyncManager
import com.lx.tracklist.data.remote.GameMetadataManager
import com.lx.tracklist.data.remote.GoogleBooksApiClient
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.KitsuApiClient
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.MusicMetadataManager
import com.lx.tracklist.data.remote.OpenLibraryApiClient
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncRouter
import com.lx.tracklist.data.remote.TachiyomiResolverManager
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.mal.MalSyncManager
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.max

enum class DetailRefreshProvider {
    TMDB,
    MAL,
    ANILIST,
    MANGADEX,
    KITSU,
    BOOKS,
    GAMES,
    MUSIC,
    RESOLVE_IDS
}

data class DetailRefreshPlan(
    val provider: DetailRefreshProvider,
    val canonicalSource: String?,
    val externalId: String?,
    val hasValidId: Boolean,
    val isFindingAndLinking: Boolean,
    val sourceDisplayName: String
)

class DetailViewModel(
    private val repository: MediaRepository,
    private val entryId: Long
) : ViewModel() {

    val entry: StateFlow<MediaEntry?> = repository.getEntryById(entryId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val activeUser: StateFlow<UserProfile> = repository.activeUser

    val customCategories: StateFlow<List<CustomCategory>> = repository.customCategories
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _rawRelatedEntries = MutableStateFlow<List<RelatedMediaItem>>(emptyList())
    private val _isLoadingRelated = MutableStateFlow(false)
    val isLoadingRelated: StateFlow<Boolean> = _isLoadingRelated.asStateFlow()

    private val _relatedErrorMessage = MutableStateFlow<String?>(null)
    val relatedErrorMessage: StateFlow<String?> = _relatedErrorMessage.asStateFlow()

    private val _isRefreshingMetadata = MutableStateFlow(false)
    val isRefreshingMetadata: StateFlow<Boolean> = _isRefreshingMetadata.asStateFlow()

    private val _metadataRefreshMessage = MutableStateFlow<String?>(null)
    val metadataRefreshMessage: StateFlow<String?> = _metadataRefreshMessage.asStateFlow()

    fun clearRefreshMessage() {
        _metadataRefreshMessage.value = null
    }

    private val _isPushingToExternalTracker = MutableStateFlow(false)
    val isPushingToExternalTracker: StateFlow<Boolean> = _isPushingToExternalTracker.asStateFlow()

    private val _isFetchingFromExternalTracker = MutableStateFlow(false)
    val isFetchingFromExternalTracker: StateFlow<Boolean> = _isFetchingFromExternalTracker.asStateFlow()

    private val _externalSyncMessage = MutableStateFlow<String?>(null)
    val externalSyncMessage: StateFlow<String?> = _externalSyncMessage.asStateFlow()

    fun clearExternalSyncMessage() {
        _externalSyncMessage.value = null
    }

    fun pushToExternalTracker(context: Context) {
        val cur = entry.value ?: return
        if (_isPushingToExternalTracker.value || _isFetchingFromExternalTracker.value) return

        viewModelScope.launch(Dispatchers.IO) {
            _isPushingToExternalTracker.value = true
            try {
                if (!cur.isExternallyTracked) {
                    _externalSyncMessage.value = "External tracking is off for this entry. Enable it first."
                    return@launch
                }
                if (!MalSyncManager.canBeExternallyTracked(cur)) {
                    _externalSyncMessage.value = "Missing valid MyAnimeList ID."
                    return@launch
                }
                val result = MalSyncManager.pushUpdateSync(context, cur, force = true)
                if (result.isSuccess) {
                    _externalSyncMessage.value = "Successfully pushed to MyAnimeList!"
                } else {
                    val ex = result.exceptionOrNull()
                    _externalSyncMessage.value = "MAL sync failed: ${ex?.message ?: "Unknown error"}"
                }
            } catch (e: Exception) {
                _externalSyncMessage.value = "MAL sync error: ${e.message}"
            } finally {
                _isPushingToExternalTracker.value = false
            }
        }
    }

    fun fetchFromExternalTracker(context: Context) {
        val cur = entry.value ?: return
        if (_isFetchingFromExternalTracker.value || _isPushingToExternalTracker.value) return

        viewModelScope.launch(Dispatchers.IO) {
            _isFetchingFromExternalTracker.value = true
            try {
                if (!cur.isExternallyTracked) {
                    _externalSyncMessage.value = "External tracking is off for this entry. Enable it first."
                    return@launch
                }
                if (!MalSyncManager.canBeExternallyTracked(cur)) {
                    _externalSyncMessage.value = "Missing valid MyAnimeList ID."
                    return@launch
                }
                val result = MalSyncManager.pullSingleEntrySync(context, cur, repository)
                if (result.isSuccess) {
                    val updated = result.getOrThrow()
                    val progressStr = when (updated.mediaType) {
                        MediaType.ANIME -> "Ep ${updated.currentEpisodes}"
                        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> "Ch ${updated.currentChapters}"
                        else -> ""
                    }
                    val msg = if (progressStr.isNotBlank()) {
                        "Fetched from MyAnimeList: ${updated.status.getDisplayLabel(updated.mediaType)} ($progressStr)"
                    } else {
                        "Successfully fetched from MyAnimeList!"
                    }
                    _externalSyncMessage.value = msg
                } else {
                    val ex = result.exceptionOrNull()
                    _externalSyncMessage.value = "MAL fetch failed: ${ex?.message ?: "Unknown error"}"
                }
            } catch (e: Exception) {
                _externalSyncMessage.value = "MAL fetch error: ${e.message}"
            } finally {
                _isFetchingFromExternalTracker.value = false
            }
        }
    }

    val relatedEntries: StateFlow<List<RelatedMediaItem>> = combine(
        _rawRelatedEntries,
        repository.getAllEntries()
    ) { related, allEntries ->
        related.map { item ->
            val match = allEntries.firstOrNull { entry ->
                entry.matchesExternal(
                    candidateExternalId = item.externalId,
                    candidateExternalSource = item.externalSource,
                    candidateTitle = item.title,
                    candidateMediaType = item.mediaType,
                    candidateReleaseYear = item.releaseYear
                )
            }
            item.copy(
                inLibraryEntryId = match?.id,
                inLibraryStatus = match?.status
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private var loadedForEntryId: Long? = null
    private var checkedDurationForEntryId: Long? = null
    private var loadRelatedJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            entry.collect { currentEntry ->
                if (currentEntry != null) {
                    val localRelated = currentEntry.getRelatedMediaItems()
                    if (localRelated.isNotEmpty() && _rawRelatedEntries.value.isEmpty()) {
                        _rawRelatedEntries.value = localRelated
                    }
                    val willFetchRelatedForGame = currentEntry.mediaType == MediaType.GAME &&
                        loadedForEntryId != currentEntry.id &&
                        shouldFetchRelatedOnVisit(
                            entry = currentEntry,
                            force = false,
                            lastCheckedMs = getLastRelatedCheckAt(currentEntry.id)
                        )
                    if (loadedForEntryId != currentEntry.id) {
                        loadRelatedEntries(currentEntry)
                    }
                    if (!willFetchRelatedForGame) {
                        checkAndFetchMissingGameCompletionTime(currentEntry)
                    }
                }
            }
        }
    }

    fun checkAndFetchMissingGameCompletionTime(cur: MediaEntry) {
        if (!shouldFetchGameCompletionTime(cur, getLastGameCompletionCheckAt(cur.id))) return
        if (checkedDurationForEntryId == cur.id) return
        checkedDurationForEntryId = cur.id

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val appContext = resolveRelatedLoadContext(null) ?: return@launch
                if (!com.lx.tracklist.data.remote.GameApiConfig.isIgdbConfigured(appContext) &&
                    !com.lx.tracklist.data.remote.GameApiConfig.isRawgConfigured(appContext)
                ) {
                    return@launch
                }
                var lookupCompleted = false
                val gameId = cur.externalId?.takeIf { it.isNotBlank() } ?: run {
                    val searchRes = GameMetadataManager.searchGames(appContext, cur.title, limit = 1)
                    if (searchRes.isSuccess) {
                        val foundId = searchRes.getOrNull()?.firstOrNull()?.externalId
                        if (foundId.isNullOrBlank() && cur.title.isNotBlank()) {
                            lookupCompleted = true
                        }
                        foundId
                    } else {
                        null
                    }
                }
                if (!gameId.isNullOrBlank()) {
                    val detailsRes = GameMetadataManager.getGameDetails(
                        context = appContext,
                        externalId = gameId,
                        externalSource = cur.externalSource,
                        title = cur.title,
                        alternateTitle = cur.alternateTitle,
                        releaseYear = cur.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }
                    )
                    if (detailsRes.isSuccess) {
                        lookupCompleted = true
                        val compMinutes = detailsRes.getOrNull()?.completionTimeMinutes
                        if (compMinutes != null && compMinutes > 0) {
                            val latest = repository.getEntryByIdSync(cur.id) ?: cur
                            val updated = latest.copy(
                                durationMinutes = compMinutes,
                                updatedAt = System.currentTimeMillis()
                            )
                            repository.updateMetadataOnly(updated)
                        }
                    }
                }
                if (lookupCompleted) {
                    recordGameCompletionChecked(cur.id)
                }
            } catch (e: Exception) {
                android.util.Log.w("DetailViewModel", "Could not auto-fetch game completion time: ${e.message}")
            }
        }
    }

    private fun isAnimeOrManga(cur: MediaEntry): Boolean {
        return when (resolveDetailRefreshPlan(cur).provider) {
            DetailRefreshProvider.MAL,
            DetailRefreshProvider.ANILIST,
            DetailRefreshProvider.MANGADEX,
            DetailRefreshProvider.KITSU,
            DetailRefreshProvider.RESOLVE_IDS -> true
            else -> false
        }
    }

    private fun applyRefreshedRelatedItems(updated: MediaEntry, items: List<RelatedMediaItem>) {
        val filtered = filterSelfRelated(updated, items)
        loadedForEntryId = updated.id
        _rawRelatedEntries.value = filtered
        _isLoadingRelated.value = false
        _relatedErrorMessage.value = null
        recordRelatedChecked(updated.id)
    }

    fun loadRelatedEntries(cur: MediaEntry, context: Context? = null, force: Boolean = false) {
        if (!force && loadedForEntryId == cur.id && (_rawRelatedEntries.value.isNotEmpty() || _isLoadingRelated.value)) return
        loadedForEntryId = cur.id

        val localRelated = cur.getRelatedMediaItems()
        if (!shouldFetchRelatedOnVisit(cur, force = force, lastCheckedMs = getLastRelatedCheckAt(cur.id))) {
            _rawRelatedEntries.value = localRelated
            _isLoadingRelated.value = false
            _relatedErrorMessage.value = null
            return
        }

        _isLoadingRelated.value = true
        _relatedErrorMessage.value = null

        loadRelatedJob?.cancel()
        loadRelatedJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val effectiveContext = resolveRelatedLoadContext(context)
                val plan = resolveDetailRefreshPlan(cur)
                val isBook = plan.provider == DetailRefreshProvider.BOOKS || cur.mediaType == MediaType.BOOK
                val isMusic = plan.provider == DetailRefreshProvider.MUSIC || cur.mediaType == MediaType.MUSIC
                val isGame = plan.provider == DetailRefreshProvider.GAMES || cur.mediaType == MediaType.GAME
                val isManga = (cur.mediaType == MediaType.MANGA || cur.mediaType == MediaType.MANHWA) && !isBook
                var extId = cur.externalId?.toLongOrNull()

                if (!isBook && !isMusic && !isGame && !plan.hasValidId && cur.title.isNotBlank()) {
                    if (plan.provider == DetailRefreshProvider.TMDB && effectiveContext != null) {
                        val expectedYear = cur.airedStartDate?.let { MediaEntry.extractYearFromMillis(it)?.toIntOrNull() }
                        val tmdbRes = if (cur.mediaType == MediaType.MOVIE) {
                            TmdbApiClient.searchMovieByTitle(cur.title, effectiveContext, expectedYear = expectedYear).getOrNull()
                        } else {
                            TmdbApiClient.searchTvByTitle(cur.title, effectiveContext, expectedYear = expectedYear).getOrNull()
                        }
                        extId = tmdbRes?.tmdbId
                    } else if (plan.provider == DetailRefreshProvider.MAL || plan.provider == DetailRefreshProvider.RESOLVE_IDS) {
                        val jikanRes = JikanApiClient.searchJikanMultiple(cur.title, isManga, limit = 1).getOrNull()
                        extId = jikanRes?.firstOrNull()?.malId
                    }
                }

                var fetchAttempted = true
                val fetchResult: Result<List<RelatedMediaItem>> = when (plan.provider) {
                    DetailRefreshProvider.MUSIC -> MusicMetadataManager.fetchRelatedAlbumTracks(cur)
                    DetailRefreshProvider.GAMES -> {
                        if (effectiveContext == null) {
                            fetchAttempted = false
                            Result.failure(IllegalStateException("Context unavailable for game lookup"))
                        } else if (!com.lx.tracklist.data.remote.GameApiConfig.isIgdbConfigured(effectiveContext) &&
                            !com.lx.tracklist.data.remote.GameApiConfig.isRawgConfigured(effectiveContext)
                        ) {
                            fetchAttempted = false
                            Result.success(emptyList())
                        } else {
                            val curYear = cur.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }
                            val explicitGameId = cur.externalId?.trim()?.takeIf { it.isNotBlank() }
                            var resolvedGameId: String? = explicitGameId
                            var searchFailure: Throwable? = null
                            if (resolvedGameId == null && cur.title.isNotBlank()) {
                                val sRes = GameMetadataManager.searchGames(effectiveContext, cur.title, limit = 1)
                                if (sRes.isFailure) {
                                    searchFailure = sRes.exceptionOrNull()
                                } else {
                                    resolvedGameId = sRes.getOrNull()?.firstOrNull()?.externalId
                                }
                            }
                            if (searchFailure != null) {
                                Result.failure(searchFailure)
                            } else if (resolvedGameId != null) {
                                val dRes = GameMetadataManager.getGameDetails(
                                    context = effectiveContext,
                                    externalId = resolvedGameId,
                                    externalSource = cur.externalSource,
                                    title = cur.title,
                                    alternateTitle = cur.alternateTitle,
                                    releaseYear = curYear
                                )
                                if (dRes.isSuccess) {
                                    val gameDetails = dRes.getOrNull()
                                    val compMinutes = gameDetails?.completionTimeMinutes
                                    if (compMinutes != null && compMinutes > 0 && (cur.durationMinutes ?: 0) <= 0) {
                                        val latest = repository.getEntryByIdSync(cur.id) ?: cur
                                        if ((latest.durationMinutes ?: 0) <= 0) {
                                            repository.updateMetadataOnly(
                                                latest.copy(
                                                    durationMinutes = compMinutes,
                                                    updatedAt = System.currentTimeMillis()
                                                )
                                            )
                                        }
                                    }
                                    recordGameCompletionChecked(cur.id)
                                    Result.success(gameDetails?.relatedItems ?: emptyList())
                                } else {
                                    Result.failure(dRes.exceptionOrNull() ?: Exception("Game lookup failed"))
                                }
                            } else {
                                fetchAttempted = cur.title.isNotBlank()
                                if (fetchAttempted) {
                                    recordGameCompletionChecked(cur.id)
                                }
                                Result.success(emptyList())
                            }
                        }
                    }
                    DetailRefreshProvider.BOOKS -> {
                        if (effectiveContext == null && !cur.isLightNovel()) {
                            fetchAttempted = false
                        }
                        BookMetadataManager.fetchRelatedBooks(cur, effectiveContext)
                    }
                    DetailRefreshProvider.TMDB -> {
                        if (extId != null) {
                            TmdbApiClient.fetchRelatedEntries(extId, isTv = cur.mediaType == MediaType.SHOW, effectiveContext)
                        } else {
                            fetchAttempted = effectiveContext != null &&
                                com.lx.tracklist.data.remote.TmdbConfig.isConfigured(effectiveContext) &&
                                cur.title.isNotBlank()
                            Result.success(emptyList())
                        }
                    }
                    DetailRefreshProvider.MAL,
                    DetailRefreshProvider.ANILIST,
                    DetailRefreshProvider.MANGADEX,
                    DetailRefreshProvider.KITSU,
                    DetailRefreshProvider.RESOLVE_IDS -> {
                        JikanApiClient.fetchRelatedEntries(
                            malId = extId,
                            isManga = isManga,
                            title = cur.title,
                            externalSource = cur.externalSource,
                            externalId = cur.externalId
                        )
                    }
                }

                if (fetchResult.isSuccess) {
                    val filtered = filterSelfRelated(cur, fetchResult.getOrDefault(emptyList()))
                    _rawRelatedEntries.value = filtered
                    _relatedErrorMessage.value = null

                    if (shouldPersistRelatedJson(filtered, fetchAttempted, fetchSucceeded = true)) {
                        val json = com.google.gson.Gson().toJson(filtered)
                        val latest = repository.getEntryByIdSync(cur.id) ?: return@launch
                        if (json != latest.relatedEntriesJson) {
                            repository.updateMetadataOnly(latest.copy(relatedEntriesJson = json, updatedAt = System.currentTimeMillis()))
                        }
                    }
                    if (fetchAttempted) {
                        recordRelatedChecked(cur.id)
                    }
                } else {
                    if (isNotFoundError(fetchResult.exceptionOrNull())) {
                        handleRelatedNotFound(cur.id)
                    } else {
                        _relatedErrorMessage.value = "Couldn't load related entries. Retry?"
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (isNotFoundError(e)) {
                    handleRelatedNotFound(cur.id)
                } else {
                    _relatedErrorMessage.value = "Couldn't load related entries (${e.localizedMessage ?: "network error"}). Retry?"
                }
            } finally {
                _isLoadingRelated.value = false
            }
        }
    }

    private fun isNotFoundError(t: Throwable?): Boolean =
        t is com.lx.tracklist.data.remote.NotFoundException ||
            t is com.lx.tracklist.data.remote.TmdbNotFoundException ||
            t?.message?.contains("not found", ignoreCase = true) == true ||
            t?.message?.contains("404", ignoreCase = true) == true

    private suspend fun handleRelatedNotFound(entryId: Long) {
        _rawRelatedEntries.value = emptyList()
        _relatedErrorMessage.value = null
        val latest = repository.getEntryByIdSync(entryId)
        if (latest != null && latest.relatedEntriesJson != "[]") {
            repository.updateMetadataOnly(latest.copy(relatedEntriesJson = "[]", updatedAt = System.currentTimeMillis()))
        }
        recordRelatedChecked(entryId)
    }

    fun retryLoadRelatedEntries(context: Context? = null) {
        val cur = entry.value ?: return
        _rawRelatedEntries.value = emptyList()
        _relatedErrorMessage.value = null
        loadRelatedEntries(cur.copy(relatedEntriesJson = null), context, force = true)
    }

    suspend fun addRelatedToLibrary(item: RelatedMediaItem, status: MediaStatus, context: Context? = null): Result<Long> {
        return try {
            val targetUserId = entry.value?.userId ?: repository.activeUser.value.id
            val id = repository.addRelatedItem(item, status, context, targetUserId = targetUserId)
            if (id <= 0L) {
                Result.failure(IllegalStateException("Could not save entry"))
            } else {
                Result.success(id)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private val _isDeleted = MutableStateFlow(false)
    val isDeleted: StateFlow<Boolean> = _isDeleted

    private val _deletedEvent = Channel<Unit>(Channel.BUFFERED)
    val deletedEvent = _deletedEvent.receiveAsFlow()

    fun resetDeletedState() {
        _isDeleted.value = false
    }

    fun increment(andChangeStatusTo: MediaStatus? = null) {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.incrementProgress(cur, andChangeStatusTo)
        }
    }

    fun decrement() {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.update(cur.decrementProgress())
        }
    }

    fun setProgress(newProgress: Int) {
        setProgress(newProgress.toDouble())
    }

    fun setProgress(newProgress: Double) {
        val cur = entry.value ?: return
        val clampedInt = max(0, newProgress.toInt())
        if (cur.hasSeasonEpisodeTracking()) {
            setShowProgress(cur.currentSeasons, clampedInt)
            return
        }
        viewModelScope.launch {
            repository.update(applySetProgress(cur, newProgress))
        }
    }

    fun setShowProgress(season: Int, episode: Int) {
        val cur = entry.value ?: return
        if (cur.mediaType != MediaType.SHOW) {
            setProgress(episode)
            return
        }
        val effectiveSeasons = cur.getEffectiveTotalSeasons()
        val targetSeason = season.coerceIn(1, effectiveSeasons)
        val targetEp = max(0, episode)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val isDone = if (cur.hasSeasonEpisodeTracking()) {
                val seasonTotal = cur.getTotalEpisodesForSeason(targetSeason)
                targetSeason >= effectiveSeasons && seasonTotal > 0 && targetEp >= seasonTotal
            } else {
                cur.totalEpisodes > 0 && targetEp >= cur.totalEpisodes && targetSeason >= cur.totalSeasons
            }
            val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
            val updated = cur.copy(
                currentSeasons = targetSeason,
                currentEpisodes = targetEp,
                currentTimeMinutes = null,
                currentTimeSeconds = null,
                status = newStatus,
                finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                updatedAt = now
            )
            repository.update(updated)
        }
    }

    fun toggleFavorite() {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.toggleFavorite(cur)
        }
    }

    fun setExternalTracking(isExternallyTracked: Boolean) {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.setExternalTracking(cur, isExternallyTracked)
        }
    }

    fun updateStatus(newStatus: MediaStatus) {
        val cur = entry.value ?: return
        if (cur.status == newStatus) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val todayStart = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis

            val newStartDate = if (newStatus == MediaStatus.WATCHING && cur.startDate == null) {
                todayStart
            } else {
                cur.startDate
            }

            val newFinishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) {
                todayStart
            } else {
                cur.finishDate
            }

            val updated = cur.copy(
                status = newStatus,
                startDate = newStartDate,
                finishDate = newFinishDate,
                updatedAt = now
            )
            repository.update(updated)
        }
    }

    fun updateScore(newScore: Int?) {
        val cur = entry.value ?: return
        val normalized = newScore?.takeIf { it in 1..10 }
        viewModelScope.launch {
            val updated = cur.copy(score = normalized, updatedAt = System.currentTimeMillis())
            repository.update(updated)
        }
    }

    fun startRewatch() {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.update(applyStartRewatch(cur))
        }
    }

    fun finishRewatch() {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.update(applyFinishRewatch(cur))
        }
    }

    fun cancelRewatch() {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.update(applyCancelRewatch(cur))
        }
    }

    fun deleteEntry() {
        val cur = entry.value ?: return
        viewModelScope.launch {
            repository.delete(cur)
            _isDeleted.value = true
            _deletedEvent.send(Unit)
        }
    }

    fun refreshMetadataFromExternalSource(context: Context, forceReLink: Boolean = false) {
        val cur = entry.value ?: return
        if (_isRefreshingMetadata.value) return

        val plan = resolveDetailRefreshPlan(cur)

        viewModelScope.launch(Dispatchers.IO) {
            _isRefreshingMetadata.value = true
            try {
                if (plan.provider == DetailRefreshProvider.MUSIC) {
                    val match = MusicMetadataManager.resolveMusicMetadataForSync(cur, skipIdLookup = forceReLink).getOrNull()

                    if (match != null) {
                        val now = System.currentTimeMillis()
                        val latest = repository.getEntryByIdSync(cur.id) ?: cur
                        val candidateTitle = match.title.trim()
                        val currentAlts = (latest.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
                        val mergedAlts = if (candidateTitle.isNotBlank() && !candidateTitle.equals(latest.title, ignoreCase = true) && !currentAlts.any { it.equals(candidateTitle, ignoreCase = true) }) {
                            currentAlts + candidateTitle
                        } else {
                            currentAlts
                        }
                        val (preservedId, preservedSource) = resolveRefAfterRefresh(
                            existing = latest,
                            candidateId = match.externalId.takeIf { it.isNotBlank() },
                            candidateSource = match.externalSource.takeIf { it.isNotBlank() },
                            forceReLink = forceReLink
                        )
                        val updated = latest.copy(
                            title = latest.title,
                            externalId = preservedId,
                            externalSource = ExternalSources.canonical(preservedSource, preservedId) ?: preservedSource,
                            creator = match.artist.takeIf { it.isNotBlank() } ?: latest.creator,
                            movieSeriesName = match.albumName?.takeIf { it.isNotBlank() } ?: latest.movieSeriesName,
                            movieSeriesNumber = match.trackNumber ?: latest.movieSeriesNumber,
                            musicAlbumId = match.musicAlbumId?.takeIf { it.isNotBlank() } ?: latest.musicAlbumId,
                            coverImageUri = (match.coverUrl ?: match.albumCoverUrl)?.takeIf { it.isNotBlank() } ?: latest.coverImageUri,
                            durationMinutes = match.durationSeconds ?: latest.durationMinutes,
                            tags = match.genres.joinToString(", ").takeIf { it.isNotBlank() } ?: latest.tags,
                            description = latest.description?.takeIf { it.isNotBlank() } ?: match.albumName?.takeIf { it.isNotBlank() }?.let { "Album: $it" },
                            airedStartDate = match.releaseDateMillis ?: latest.airedStartDate,
                            airedEndDate = null,
                            originalLanguage = com.lx.tracklist.ui.search.OriginalLanguageRegistry.resolveFillIfBlank(latest.originalLanguage, match.originalLanguage),
                            alternateTitle = capAlternateTitles(mergedAlts).joinToString("\n").takeIf { it.isNotBlank() } ?: latest.alternateTitle,
                            updatedAt = now
                        )
                        val changed = repository.updateMetadataOnly(updated)
                        _metadataRefreshMessage.value = detailRefreshResultMessage(changed, "${match.externalSource} (${match.title})")
                        loadRelatedEntries(updated, context, force = true)
                        return@launch
                    } else {
                        _metadataRefreshMessage.value = "No matching music track found for \"${cur.title}\""
                        return@launch
                    }
                }

                if (plan.provider == DetailRefreshProvider.GAMES) {
                    val gameId = if (forceReLink) null else cur.externalId ?: run {
                        val sRes = GameMetadataManager.searchGames(context, cur.title, limit = 1)
                        sRes.getOrNull()?.firstOrNull()?.externalId
                    }
                    if (gameId.isNullOrBlank()) {
                        _metadataRefreshMessage.value = "No matching game found for \"${cur.title}\""
                        return@launch
                    }

                    val curYear = cur.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }
                    val detailsRes = GameMetadataManager.getGameDetails(
                        context = context,
                        externalId = gameId,
                        externalSource = cur.externalSource,
                        title = cur.title,
                        alternateTitle = cur.alternateTitle,
                        releaseYear = curYear
                    )
                    val details = detailsRes.getOrNull()
                    if (details != null) {
                        val now = System.currentTimeMillis()
                        val latest = repository.getEntryByIdSync(cur.id) ?: cur
                        val candidateTitle = details.title.trim()
                        val currentAlts = (latest.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
                        val gameAlts = details.alternateTitles.map { it.trim() }.filter { it.isNotBlank() }
                        val allCandidates = (listOf(candidateTitle) + gameAlts).filter { it.isNotBlank() && !it.equals(latest.title, ignoreCase = true) }
                        val mergedAlts = (currentAlts + allCandidates).distinct()

                        val remotePlatforms = details.platforms
                        val mergedPlatforms = if (latest.gamePlatforms.isNullOrBlank()) {
                            MediaEntry.formatGamePlatforms(remotePlatforms)
                        } else {
                            val curList = latest.getGamePlatformList().toMutableList()
                            remotePlatforms.forEach { p ->
                                if (!curList.any { it.equals(p, ignoreCase = true) }) curList.add(p)
                            }
                            MediaEntry.formatGamePlatforms(curList)
                        }

                        val latestCanonical = ExternalSources.canonical(latest.externalSource, latest.externalId)
                        val detailsCanonical = ExternalSources.canonical(details.externalSource) ?: details.externalSource
                        val keepLatestRef = !forceReLink &&
                            !latest.externalId.isNullOrBlank() &&
                            latestCanonical != null &&
                            latestCanonical != detailsCanonical

                        val filteredGameRelated = filterSelfRelated(latest, details.relatedItems)
                        val (pairedGameScore, pairedGameScoreSrc) = com.lx.tracklist.data.remote.SyncJobReadiness.resolveScorePair(
                            existingScore = latest.externalScore,
                            existingScoreSource = latest.externalScoreSource,
                            incomingScore = details.rating,
                            incomingScoreSource = details.ratingSource,
                            forceRefresh = true
                        )
                        val updated = latest.copy(
                            title = latest.title,
                            externalId = if (keepLatestRef) latest.externalId else details.externalId,
                            externalSource = if (keepLatestRef) latestCanonical else detailsCanonical,
                            creator = details.developers.firstOrNull()?.takeIf { it.isNotBlank() }
                                ?: details.publishers.firstOrNull()?.takeIf { it.isNotBlank() }
                                ?: latest.creator,
                            coverImageUri = details.coverUrl ?: latest.coverImageUri,
                            alternateTitle = capAlternateTitles(mergedAlts).joinToString("\n").takeIf { it.isNotBlank() } ?: latest.alternateTitle,
                            airedStartDate = details.releaseDateMillis ?: latest.airedStartDate,
                            externalScore = pairedGameScore,
                            externalScoreSource = pairedGameScoreSrc,
                            tags = if (details.genres.isNotEmpty()) details.genres.joinToString(", ") else latest.tags,
                            isAdult = latest.isAdult || details.isAdult || MediaEntry.hasAdultTag(
                                if (details.genres.isNotEmpty()) details.genres.joinToString(", ") else latest.tags,
                                latest.mediaType
                            ),
                            description = details.buildDescriptionWithMetadata().takeIf { it.isNotBlank() } ?: latest.description,
                            durationMinutes = details.completionTimeMinutes ?: latest.durationMinutes,
                            gamePlatforms = mergedPlatforms,
                            relatedEntriesJson = com.google.gson.Gson().toJson(filteredGameRelated),
                            updatedAt = now
                        )
                        val changed = repository.updateMetadataOnly(updated)
                        _metadataRefreshMessage.value = detailRefreshResultMessage(changed, "${details.externalSource} (${details.title})")
                        applyRefreshedRelatedItems(updated, filteredGameRelated)
                        recordGameCompletionChecked(updated.id)
                        return@launch
                    } else {
                        val errMsg = detailsRes.exceptionOrNull()?.message ?: "Failed to fetch game details"
                        _metadataRefreshMessage.value = errMsg
                        return@launch
                    }
                }

                if (plan.provider == DetailRefreshProvider.BOOKS) {
                    val isLightNovel = cur.isLightNovel()
                    val cleanExtId = cur.externalId?.removePrefix("/works/")?.removePrefix("/")?.trim()
                    val canonSrc = ExternalSources.canonical(cur.externalSource, cleanExtId)
                    var bookDetails: com.lx.tracklist.data.remote.BookDetails? = null
                    var prefetchedBookRelated: List<RelatedMediaItem>? = null

                    if (isLightNovel) {
                        val numericId = cleanExtId?.toLongOrNull()?.takeIf { it > 0 }
                        val directLnItem = when {
                            !forceReLink && canonSrc == ExternalSources.MAL && numericId != null ->
                                JikanApiClient.fetchMediaDetails(malId = numericId, isManga = true, title = cur.title).getOrNull()
                            !forceReLink && canonSrc == ExternalSources.ANILIST && numericId != null ->
                                JikanApiClient.queryAniListById(aniListId = numericId, isManga = true).getOrNull()
                            else -> null
                        }
                        val lnItem = directLnItem ?: if (BookSyncManager.shouldAttemptBookTitleFallback(cur, forceReLink)) {
                            val lnResult = BookMetadataManager.searchLightNovels(cur.title, limit = 5)
                            lnResult.getOrNull()?.firstOrNull {
                                TachiyomiResolverManager.isConfidentExactMatch(cur.title, it.title, it.alternateTitle, cur.alternateTitle)
                            } ?: lnResult.getOrNull()?.firstOrNull()
                        } else {
                            null
                        }
                        if (lnItem != null) {
                            prefetchedBookRelated = lnItem.relatedMedia
                            val ref = lnItem.preferredExternalRef()
                            bookDetails = com.lx.tracklist.data.remote.BookDetails(
                                id = ref?.second ?: cur.externalId.orEmpty(),
                                title = lnItem.title ?: cur.title,
                                subtitle = lnItem.alternateTitle,
                                authors = lnItem.authors?.split(",")?.map { it.trim() } ?: emptyList(),
                                publishedDate = lnItem.airedStartDate?.let {
                                    com.lx.tracklist.util.DateFormats.formatIsoDateOnly(it)
                                },
                                description = lnItem.synopsis,
                                pageCount = lnItem.totalPages,
                                totalChapters = lnItem.totalChapters,
                                totalVolumes = lnItem.totalVolumes,
                                coverUrl = lnItem.posterUrl,
                                categories = lnItem.tags?.split(",")?.map { it.trim() } ?: emptyList(),
                                averageScore = lnItem.externalScore,
                                sourceProvider = ref?.first ?: (ExternalSources.canonical(lnItem.sourceProvider) ?: ExternalSources.ANILIST),
                                language = lnItem.originalLanguage,
                                scoreSource = lnItem.externalScoreSource ?: ExternalSources.ANILIST,
                                isAdult = lnItem.isAdult == true
                            )
                        }
                    }

                    if (bookDetails == null && !isLightNovel) {
                        // 1. Direct ID lookup strictly scoped to the canonical source
                        if (canonSrc == ExternalSources.GOOGLE_BOOKS && !cleanExtId.isNullOrBlank()) {
                            bookDetails = GoogleBooksApiClient.fetchVolumeDetails(cleanExtId, context).getOrNull()
                        } else if (canonSrc == ExternalSources.OPEN_LIBRARY && !cleanExtId.isNullOrBlank()) {
                            bookDetails = OpenLibraryApiClient.fetchWorkDetails(cleanExtId).getOrNull()
                        }

                        // 2. Direct ID fallback only if source was unassigned
                        if (bookDetails == null && canonSrc == null && !cleanExtId.isNullOrBlank()) {
                            bookDetails = GoogleBooksApiClient.fetchVolumeDetails(cleanExtId, context).getOrNull()
                                ?: OpenLibraryApiClient.fetchWorkDetails(cleanExtId).getOrNull()
                        }

                        // 3 & 4. ISBN and title fallback ONLY when the entry has no valid ID (or forceReLink)
                        if (bookDetails == null && BookSyncManager.shouldAttemptBookTitleFallback(cur, forceReLink)) {
                            val isbnFromDesc = (cur.description ?: cur.notes)?.let { Regex("(?i)ISBN:\\s*([0-9Xx-]+)").find(it)?.groupValues?.get(1)?.replace("-", "")?.trim() }
                            if (!isbnFromDesc.isNullOrBlank()) {
                                coroutineScope {
                                    val googleAsync = async { GoogleBooksApiClient.searchByIsbn(isbnFromDesc, context).getOrNull() }
                                    val openLibAsync = async { OpenLibraryApiClient.searchByIsbn(isbnFromDesc).getOrNull() }
                                    bookDetails = googleAsync.await() ?: openLibAsync.await()
                                }
                            }

                            if (bookDetails == null && cur.title.isNotBlank()) {
                                bookDetails = BookMetadataManager.searchBooks(cur.title, context, limit = 1).getOrNull()?.firstOrNull()
                            }
                        }
                    }

                    if (bookDetails != null) {
                        val now = System.currentTimeMillis()
                        val latest = repository.getEntryByIdSync(cur.id) ?: cur
                        val candidateTitle = bookDetails.title.trim()
                        val candidateSubtitle = bookDetails.subtitle?.trim().orEmpty()
                        val currentAlts = (latest.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
                        val candidates = listOf(candidateTitle, candidateSubtitle).filter { it.isNotBlank() && !it.equals(latest.title, ignoreCase = true) }
                        val mergedAlts = (currentAlts + candidates).distinct()

                        val publishEpoch = bookDetails.publishedDate?.let { dateStr ->
                            com.lx.tracklist.util.DateFormats.parseFlexibleDateOnly(dateStr)
                        }
                        val targetUnit = BookSyncManager.resolveUpdatedBookTrackingUnit(latest, bookDetails)
                        val preferredRef = bookDetails.preferredExternalRef()
                        val (resolvedBookId, resolvedBookSource) = resolveRefAfterRefresh(
                            existing = latest,
                            candidateId = preferredRef?.second ?: bookDetails.id.takeIf { it.isNotBlank() },
                            candidateSource = preferredRef?.first ?: ExternalSources.canonical(bookDetails.sourceProvider) ?: bookDetails.sourceProvider,
                            forceReLink = forceReLink
                        )
                        val filteredBookRelated = prefetchedBookRelated?.let { filterSelfRelated(latest, it) }?.takeIf { it.isNotEmpty() }
                        val (pairedBookScore, pairedBookScoreSrc) = com.lx.tracklist.data.remote.SyncJobReadiness.resolveScorePair(
                            existingScore = latest.externalScore,
                            existingScoreSource = latest.externalScoreSource,
                            incomingScore = bookDetails.averageScore,
                            incomingScoreSource = bookDetails.scoreSource ?: bookDetails.sourceProvider,
                            forceRefresh = true
                        )
                        val updated = latest.copy(
                            title = latest.title,
                            coverImageUri = if (!bookDetails.coverUrl.isNullOrBlank()) bookDetails.coverUrl else latest.coverImageUri,
                            creator = bookDetails.authorString.takeIf { it.isNotBlank() } ?: latest.creator,
                            alternateTitle = capAlternateTitles(mergedAlts).joinToString("\n").takeIf { it.isNotBlank() } ?: latest.alternateTitle,
                            totalPages = if (bookDetails.pageCount != null && bookDetails.pageCount > 0) bookDetails.pageCount else latest.totalPages,
                            totalVolumes = if (bookDetails.totalVolumes != null && bookDetails.totalVolumes > 0) bookDetails.totalVolumes else latest.totalVolumes,
                            totalChapters = if (bookDetails.totalChapters != null && bookDetails.totalChapters > 0) bookDetails.totalChapters else latest.totalChapters,
                            trackingUnit = targetUnit,
                            airedStartDate = publishEpoch ?: latest.airedStartDate,
                            airedEndDate = publishEpoch ?: latest.airedEndDate ?: latest.airedStartDate,
                            externalScore = pairedBookScore,
                            externalScoreSource = pairedBookScoreSrc,
                            tags = bookDetails.buildTagsString().takeIf { it.isNotBlank() } ?: latest.tags,
                            isAdult = latest.isAdult || bookDetails.isAdult || MediaEntry.hasAdultTag(
                                bookDetails.buildTagsString().takeIf { it.isNotBlank() } ?: latest.tags,
                                latest.mediaType
                            ),
                            description = (bookDetails.buildDescriptionWithMetadata()).takeIf { it.isNotBlank() } ?: (latest.description ?: latest.notes),
                            userComments = latest.userComments,
                            originalLanguage = com.lx.tracklist.ui.search.OriginalLanguageRegistry.resolveFillIfBlank(latest.originalLanguage, bookDetails.language),
                            externalId = resolvedBookId,
                            externalSource = resolvedBookSource,
                            relatedEntriesJson = filteredBookRelated?.let { com.google.gson.Gson().toJson(it) },
                            updatedAt = now
                        )
                        val changed = repository.updateMetadataOnly(updated)
                        _metadataRefreshMessage.value = detailRefreshResultMessage(changed, "${bookDetails.sourceProvider} (${bookDetails.title})")
                        if (shouldSkipRelatedFetchAfterRefresh(updated, filteredBookRelated)) {
                            applyRefreshedRelatedItems(updated, filteredBookRelated.orEmpty())
                        } else {
                            loadRelatedEntries(updated, context, force = true)
                        }
                        return@launch
                    } else {
                        _metadataRefreshMessage.value = "No metadata returned from external book databases."
                        return@launch
                    }
                }

                val isTachiyomi = JikanSyncManager.isTachiyomiSource(cur)
                if (plan.provider == DetailRefreshProvider.RESOLVE_IDS || forceReLink) {
                    val outcome = TachiyomiResolverManager.matchAndResolveEntry(
                        entry = cur,
                        repository = repository,
                        context = context,
                        skipExistingIdCheck = forceReLink
                    )
                    when (outcome) {
                        is TachiyomiResolverManager.ResolutionOutcome.Success -> {
                            val r = outcome.report
                            _metadataRefreshMessage.value = "Resolved & linked to ${r.resolvedSource} (#${r.resolvedExternalId}): ${r.resolvedTitle}"
                            return@launch
                        }
                        is TachiyomiResolverManager.ResolutionOutcome.Skipped -> {
                            if (isTachiyomi || plan.provider == DetailRefreshProvider.RESOLVE_IDS || forceReLink) {
                                _metadataRefreshMessage.value = "No confident exact match found for \"${cur.title}\""
                                return@launch
                            }
                        }
                        is TachiyomiResolverManager.ResolutionOutcome.Failed -> {
                            if (isTachiyomi || plan.provider == DetailRefreshProvider.RESOLVE_IDS || forceReLink) {
                                _metadataRefreshMessage.value = "Failed to resolve: ${outcome.report.errorMessage}"
                                return@launch
                            }
                        }
                    }
                }

                suspend fun attemptFallbackResolution(failurePrefix: String) {
                    if (!forceReLink && plan.hasValidId) {
                        _metadataRefreshMessage.value = failurePrefix
                        return
                    }
                    val fallbackOutcome = TachiyomiResolverManager.matchAndResolveEntry(
                        entry = cur,
                        repository = repository,
                        context = context,
                        skipExistingIdCheck = true
                    )
                    when (fallbackOutcome) {
                        is TachiyomiResolverManager.ResolutionOutcome.Success -> {
                            val r = fallbackOutcome.report
                            _metadataRefreshMessage.value = "Resolved via fallback to ${r.resolvedSource} (#${r.resolvedExternalId}): ${r.resolvedTitle}"
                        }
                        is TachiyomiResolverManager.ResolutionOutcome.Skipped -> {
                            _metadataRefreshMessage.value = failurePrefix
                        }
                        is TachiyomiResolverManager.ResolutionOutcome.Failed -> {
                            _metadataRefreshMessage.value = "$failurePrefix (${fallbackOutcome.report.errorMessage})"
                        }
                    }
                }

                val extIdStr = if (forceReLink) "" else cur.externalId?.trim().orEmpty()
                val isManga = JikanSyncManager.isMangaType(cur.mediaType)
                val extId = extIdStr.toLongOrNull()

                if (plan.provider == DetailRefreshProvider.TMDB) {
                    // TMDB for Movie / Show (and TMDB-sourced Anime)
                    val isTv = cur.mediaType == MediaType.SHOW
                    val expectedYear = cur.airedStartDate?.let { MediaEntry.extractYearFromMillis(it)?.toIntOrNull() }
                    val result = if (extId != null && extId > 0) {
                        TmdbApiClient.fetchMediaDetails(tmdbId = extId, isTv = isTv, context = context)
                    } else {
                        TmdbApiClient.searchMediaDetailsByTitle(title = cur.title, isTv = isTv, context = context, expectedYear = expectedYear)
                    }

                    if (result.isSuccess) {
                        val details = result.getOrNull()
                        if (details != null) {
                            val now = System.currentTimeMillis()
                            val latest = repository.getEntryByIdSync(cur.id) ?: cur
                            val candidateTitle = details.title?.trim().orEmpty()
                            val candidateAlts = details.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                            val currentAlts = (latest.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
                            val allCandidates = (listOf(candidateTitle) + candidateAlts).filter { it.isNotBlank() && !it.equals(latest.title, ignoreCase = true) }
                            val mergedAlts = if (forceReLink) {
                                allCandidates.distinct()
                            } else {
                                (currentAlts + allCandidates).distinct()
                            }

                            val filteredTmdbRelated = details.relatedItems?.let { filterSelfRelated(latest, it) }
                            val hasCollectionHint = latest.mediaType == MediaType.MOVIE && !details.movieSeriesName.isNullOrBlank()
                            val skipTmdbAfterRefresh = shouldSkipRelatedFetchAfterRefresh(
                                entry = latest,
                                writtenRelatedItems = filteredTmdbRelated,
                                hasCollectionHint = hasCollectionHint
                            )
                            val relatedJson = when {
                                !filteredTmdbRelated.isNullOrEmpty() -> com.google.gson.Gson().toJson(filteredTmdbRelated)
                                skipTmdbAfterRefresh -> "[]"
                                else -> latest.relatedEntriesJson
                            }
                            val seriesName = if (latest.mediaType == MediaType.MOVIE && !details.movieSeriesName.isNullOrBlank()) details.movieSeriesName else latest.movieSeriesName
                            val seriesNumber = if (latest.mediaType == MediaType.MOVIE && (details.movieSeriesNumber ?: 0) > 0) details.movieSeriesNumber else latest.movieSeriesNumber
                            val (finalExtId, finalExtSource) = resolveRefAfterRefresh(
                                existing = latest,
                                candidateId = details.tmdbId.toString(),
                                candidateSource = ExternalSources.TMDB,
                                forceReLink = forceReLink
                            )

                            val (pairedTmdbScore, pairedTmdbScoreSrc) = com.lx.tracklist.data.remote.SyncJobReadiness.resolveScorePair(
                                existingScore = latest.externalScore,
                                existingScoreSource = latest.externalScoreSource,
                                incomingScore = details.externalScore,
                                incomingScoreSource = ExternalSources.TMDB,
                                forceRefresh = true
                            )
                            val updated = latest.copy(
                                title = latest.title,
                                externalId = finalExtId,
                                externalSource = finalExtSource,
                                creator = details.resolveCreatorFor(isTv) ?: latest.creator,
                                coverImageUri = if (!details.posterUrl.isNullOrBlank()) details.posterUrl else latest.coverImageUri,
                                alternateTitle = capAlternateTitles(mergedAlts).joinToString("\n").takeIf { it.isNotBlank() } ?: latest.alternateTitle,
                                totalEpisodes = if (isTv && details.totalEpisodes != null && details.totalEpisodes > 0) details.totalEpisodes else if (isTv) latest.totalEpisodes else 0,
                                airedEpisodes = if (isTv && details.airedEpisodes != null && details.airedEpisodes > 0) details.airedEpisodes else latest.airedEpisodes,
                                nextAiringEpoch = if (isTv) {
                                    if (details.isAiring == false) null else (details.nextAiringEpoch ?: latest.nextAiringEpoch)
                                } else {
                                    latest.nextAiringEpoch
                                },
                                totalSeasons = if (isTv && details.totalSeasons != null && details.totalSeasons > 0) details.totalSeasons else if (isTv) latest.totalSeasons else 1,
                                seasonEpisodesJson = if (latest.mediaType == MediaType.SHOW && details.seasonEpisodes != null) {
                                    MediaEntry.formatSeasonEpisodes(details.seasonEpisodes) ?: latest.seasonEpisodesJson
                                } else {
                                    latest.seasonEpisodesJson
                                },
                                durationMinutes = if (details.durationMinutes != null && details.durationMinutes > 0) details.durationMinutes else latest.durationMinutes,
                                episodeLengthMinutes = if (isTv && details.durationMinutes != null && details.durationMinutes > 0) details.durationMinutes else if (isTv) latest.episodeLengthMinutes else null,
                                airedStartDate = details.airedStartDate ?: latest.airedStartDate,
                                airedEndDate = if (latest.mediaType == MediaType.MOVIE || details.isAiring == true) null else (details.airedEndDate ?: latest.airedEndDate),
                                externalScore = pairedTmdbScore,
                                externalScoreSource = pairedTmdbScoreSrc,
                                tags = if (!details.tags.isNullOrBlank()) details.tags else latest.tags,
                                isAdult = latest.isAdult || details.isAdult || MediaEntry.hasAdultTag(
                                    if (!details.tags.isNullOrBlank()) details.tags else latest.tags,
                                    latest.mediaType
                                ),
                                description = details.buildDescriptionWithMetadata().takeIf { it.isNotBlank() } ?: (latest.description ?: latest.notes),
                                userComments = latest.userComments,
                                isAiring = details.isAiring ?: latest.isAiring,
                                relatedEntriesJson = relatedJson,
                                movieSeriesName = seriesName,
                                movieSeriesNumber = seriesNumber,
                                originalLanguage = com.lx.tracklist.ui.search.OriginalLanguageRegistry.resolveFillIfBlank(latest.originalLanguage, details.originalLanguage),
                                updatedAt = now
                            )
                            val changed = repository.updateMetadataOnly(updated)
                            _metadataRefreshMessage.value = detailRefreshResultMessage(changed, "${finalExtSource ?: "TMDB"} (TMDB #${details.tmdbId})")
                            if (skipTmdbAfterRefresh) {
                                applyRefreshedRelatedItems(updated, filteredTmdbRelated.orEmpty())
                            } else {
                                loadRelatedEntries(updated, context, force = true)
                            }
                        } else {
                            attemptFallbackResolution("No metadata returned from The Movie Database")
                        }
                    } else {
                        val err = result.exceptionOrNull()
                        attemptFallbackResolution("Failed to refresh from TMDB: ${err?.message ?: err?.localizedMessage ?: "Unknown error"}")
                    }
                } else {
                    val isManhwa = cur.mediaType == MediaType.MANHWA
                    val result = when (plan.provider) {
                        DetailRefreshProvider.MANGADEX -> {
                            if (extIdStr.isNotBlank()) {
                                MangaDexApiClient.fetchMangaDetails(extIdStr)
                            } else {
                                MangaDexApiClient.searchMangaDetailsByTitle(cur.title, isManhwa = isManhwa)
                            }
                        }
                        DetailRefreshProvider.ANILIST -> {
                            if (extId != null && extId > 0) {
                                JikanApiClient.queryAniListById(aniListId = extId, isManga = isManga)
                            } else {
                                JikanApiClient.searchMediaDetailsByTitle(title = cur.title, isManga = isManga, isManhwa = isManhwa)
                            }
                        }
                        DetailRefreshProvider.KITSU -> {
                            if (extIdStr.isNotBlank()) {
                                KitsuApiClient.fetchDetailsById(extIdStr, isAnime = !isManga)
                            } else if (isManga) {
                                KitsuApiClient.searchMangaDetailsByTitle(cur.title)
                            } else {
                                KitsuApiClient.searchAnimeDetailsByTitle(cur.title)
                            }
                        }
                        else -> {
                            // MAL / unlinked Jikan path: always honor existing numeric MAL ID first (even for Manhwa).
                            if (extId != null && extId > 0) {
                                JikanApiClient.fetchMediaDetails(malId = extId, isManga = isManga, title = cur.title, isManhwa = isManhwa)
                            } else if (isManhwa && cur.title.isNotBlank()) {
                                MangaDexApiClient.searchMangaDetailsByTitle(cur.title, isManhwa = true)
                            } else {
                                JikanApiClient.searchMediaDetailsByTitle(title = cur.title, isManga = isManga, isManhwa = isManhwa)
                            }
                        }
                    }

                    if (result.isSuccess) {
                        val details = result.getOrNull()
                        if (details != null) {
                            val now = System.currentTimeMillis()
                            val latest = repository.getEntryByIdSync(cur.id) ?: cur
                            val candidateTitle = details.title?.trim().orEmpty()
                            val candidateAlts = details.alternateTitle?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                            val currentAlts = (latest.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() }
                            val allCandidates = (listOf(candidateTitle) + candidateAlts).filter { it.isNotBlank() && !it.equals(latest.title, ignoreCase = true) }
                            val mergedAlts = (currentAlts + allCandidates).distinct()

                            val preferredRef = details.preferredExternalRef()
                            val (newExtId, resolvedSource) = resolveRefAfterRefresh(
                                existing = latest,
                                candidateId = preferredRef?.second,
                                candidateSource = preferredRef?.first ?: ExternalSources.canonical(details.sourceProvider),
                                forceReLink = forceReLink
                            )
                            val resolvedTotalEpisodes = if (details.totalEpisodes != null && details.totalEpisodes > 0) details.totalEpisodes else latest.totalEpisodes
                            val resolvedStartDate = details.airedStartDate ?: latest.airedStartDate
                            val resolvedIsAiring = details.isAiring ?: latest.isAiring
                            val resolvedAiring = JikanSyncManager.resolveAiringMetadata(
                                latest = latest,
                                details = details,
                                resolvedTotalEpisodes = resolvedTotalEpisodes,
                                resolvedStartDate = resolvedStartDate,
                                resolvedIsAiring = resolvedIsAiring,
                                now = now
                            )
                            val newAiredEpisodes = resolvedAiring.airedEpisodes
                            val newBroadcastTime = resolvedAiring.broadcastTime
                            val newNextAiringEpoch = resolvedAiring.nextAiringEpoch

                            val filteredAnimeRelated = details.relatedMedia?.let { filterSelfRelated(latest, it) }
                            val skipAnimeAfterRefresh = shouldSkipRelatedFetchAfterRefresh(latest, filteredAnimeRelated)
                            val relatedJson = if (!filteredAnimeRelated.isNullOrEmpty()) {
                                com.google.gson.Gson().toJson(filteredAnimeRelated)
                            } else {
                                latest.relatedEntriesJson
                            }

                            val (pairedJikanScore, pairedJikanScoreSrc) = com.lx.tracklist.data.remote.SyncJobReadiness.resolveScorePair(
                                existingScore = latest.externalScore,
                                existingScoreSource = latest.externalScoreSource,
                                incomingScore = details.externalScore,
                                incomingScoreSource = details.externalScoreSource ?: resolvedSource,
                                forceRefresh = true
                            )
                            val updated = latest.copy(
                                title = latest.title,
                                externalId = newExtId,
                                externalSource = resolvedSource,
                                creator = details.authors?.takeIf { it.isNotBlank() } ?: latest.creator,
                                coverImageUri = if (!details.posterUrl.isNullOrBlank()) details.posterUrl else latest.coverImageUri,
                                alternateTitle = capAlternateTitles(mergedAlts).joinToString("\n").takeIf { it.isNotBlank() } ?: latest.alternateTitle,
                                totalEpisodes = if (details.totalEpisodes != null && details.totalEpisodes > 0) details.totalEpisodes else latest.totalEpisodes,
                                totalChapters = if (details.totalChapters != null && details.totalChapters > 0) details.totalChapters else latest.totalChapters,
                                totalVolumes = if (details.totalVolumes != null && details.totalVolumes > 0) details.totalVolumes else latest.totalVolumes,
                                airedEpisodes = newAiredEpisodes,
                                broadcastTime = newBroadcastTime,
                                nextAiringEpoch = newNextAiringEpoch,
                                episodeLengthMinutes = if (details.durationMinutes != null && details.durationMinutes > 0) details.durationMinutes else latest.episodeLengthMinutes,
                                durationMinutes = if (details.durationMinutes != null && details.durationMinutes > 0) details.durationMinutes else latest.durationMinutes,
                                airedStartDate = details.airedStartDate ?: latest.airedStartDate,
                                airedEndDate = if (details.isAiring == true) null else (details.airedEndDate ?: latest.airedEndDate),
                                externalScore = pairedJikanScore,
                                externalScoreSource = pairedJikanScoreSrc,
                                tags = if (!details.tags.isNullOrBlank()) details.tags else latest.tags,
                                isAdult = latest.isAdult || (details.isAdult == true) || MediaEntry.hasAdultTag(
                                    if (!details.tags.isNullOrBlank()) details.tags else latest.tags,
                                    latest.mediaType
                                ),
                                description = if (!details.synopsis.isNullOrBlank()) details.synopsis else (latest.description ?: latest.notes),
                                userComments = latest.userComments,
                                isAiring = details.isAiring ?: latest.isAiring,
                                relatedEntriesJson = relatedJson,
                                originalLanguage = com.lx.tracklist.ui.search.OriginalLanguageRegistry.resolveFillIfBlank(latest.originalLanguage, details.originalLanguage),
                                updatedAt = now
                            )
                            val changed = repository.updateMetadataOnly(updated)
                            _metadataRefreshMessage.value = detailRefreshResultMessage(changed, "${resolvedSource ?: plan.sourceDisplayName} (#${newExtId ?: ""})")
                            if (skipAnimeAfterRefresh) {
                                applyRefreshedRelatedItems(updated, filteredAnimeRelated.orEmpty())
                            } else {
                                loadRelatedEntries(updated, context, force = true)
                            }
                        } else {
                            attemptFallbackResolution("No metadata returned from ${plan.sourceDisplayName}")
                        }
                    } else {
                        val err = result.exceptionOrNull()
                        attemptFallbackResolution("Failed to refresh from ${plan.sourceDisplayName}: ${err?.message ?: err?.localizedMessage ?: "Unknown error"}")
                    }
                }
            } catch (e: Exception) {
                _metadataRefreshMessage.value = "Error refreshing metadata: ${e.message ?: e.localizedMessage ?: "Unknown error"}"
            } finally {
                _isRefreshingMetadata.value = false
            }
        }
    }

    fun updateCoverImage(coverUrl: String) {
        val cur = entry.value ?: return
        viewModelScope.launch {
            val latest = repository.getEntryByIdSync(cur.id) ?: cur
            val updated = latest.copy(
                coverImageUri = coverUrl,
                updatedAt = System.currentTimeMillis()
            )
            repository.updateMetadataOnly(updated)
            _metadataRefreshMessage.value = "Cover image updated"
        }
    }

    companion object {
        /** Updates primary tracked progress using the shared unit selection rule (`effectivePrimaryReadingUnit()` for reading types). */
        internal fun applySetProgress(
            cur: MediaEntry,
            newProgress: Double,
            now: Long = System.currentTimeMillis()
        ): MediaEntry {
            val clampedInt = max(0, newProgress.toInt())
            val clampedDouble = max(0.0, newProgress)
            return when (cur.mediaType) {
                MediaType.ANIME, MediaType.SHOW -> {
                    val isDone = cur.totalEpisodes > 0 && clampedInt >= cur.totalEpisodes
                    val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                    cur.copy(
                        currentEpisodes = clampedInt,
                        currentTimeMinutes = null,
                        currentTimeSeconds = null,
                        status = newStatus,
                        finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                        updatedAt = now
                    )
                }
                MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                    when (cur.effectivePrimaryReadingUnit()) {
                        TrackingUnit.VOLUMES -> {
                            val isDone = cur.totalVolumes > 0 && clampedInt >= cur.totalVolumes
                            val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                            cur.copy(
                                currentVolumes = clampedInt,
                                status = newStatus,
                                finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                                updatedAt = now
                            )
                        }
                        TrackingUnit.PAGES -> {
                            val isDone = cur.totalPages > 0 && clampedInt >= cur.totalPages
                            val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                            cur.copy(
                                currentPages = clampedInt,
                                status = newStatus,
                                finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                                updatedAt = now
                            )
                        }
                        else -> {
                            val isDone = cur.totalChapters > 0 && clampedInt >= cur.totalChapters
                            val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                            cur.copy(
                                currentChapters = clampedInt,
                                status = newStatus,
                                finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                                updatedAt = now
                            )
                        }
                    }
                }
                MediaType.MOVIE, MediaType.MUSIC -> {
                    val isDone = clampedInt > 0
                    val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                    cur.copy(
                        status = newStatus,
                        finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                        updatedAt = now
                    )
                }
                MediaType.GAME -> {
                    if (cur.effectiveGameTrackingUnit() == TrackingUnit.PERCENTAGE) {
                        val isDone = clampedInt >= 100
                        val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                        cur.copy(
                            trackingUnit = TrackingUnit.PERCENTAGE,
                            gameProgressPercent = clampedInt.coerceIn(0, 100),
                            status = newStatus,
                            finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                            updatedAt = now
                        )
                    } else {
                        val effTotal = cur.getEffectiveCustomUnitTotal()
                        val isDone = effTotal > 0.0 && clampedDouble >= effTotal
                        val newStatus = if (isDone) MediaStatus.COMPLETED else cur.status
                        cur.copy(
                            customUnitCurrent = clampedDouble,
                            status = newStatus,
                            finishDate = if (newStatus == MediaStatus.COMPLETED && cur.finishDate == null) now else cur.finishDate,
                            updatedAt = now
                        )
                    }
                }
            }
        }

        internal fun resolveRelatedLoadContext(explicitContext: Context?): Context? =
            explicitContext ?: try {
                com.lx.tracklist.LXApplication.instance
            } catch (_: Throwable) {
                null
            }

        /** Returns true only when persisting [items] (especially empty `"[]"`) reflects a completed fetch. */
        internal fun shouldPersistRelatedJson(
            items: List<RelatedMediaItem>,
            fetchAttempted: Boolean,
            fetchSucceeded: Boolean
        ): Boolean = items.isNotEmpty() || (fetchAttempted && fetchSucceeded)

        internal const val DETAIL_CHECK_TTL_MS = 7L * 24 * 60 * 60 * 1000L
        private const val DETAIL_CHECK_PREFS = "lx_detail_fetch_cache"
        private const val KEY_RELATED_CHECK_PREFIX = "related_"
        private const val KEY_GAME_TIME_CHECK_PREFIX = "game_time_"
        private val relatedCheckTimestamps = java.util.concurrent.ConcurrentHashMap<Long, Long>()
        private val gameCompletionCheckTimestamps = java.util.concurrent.ConcurrentHashMap<Long, Long>()

        private fun detailCheckPrefsOrNull(): android.content.SharedPreferences? = try {
            com.lx.tracklist.LXApplication.instance.getSharedPreferences(DETAIL_CHECK_PREFS, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }

        internal fun isDetailCheckFresh(
            lastCheckedMs: Long?,
            now: Long = System.currentTimeMillis(),
            ttlMs: Long = DETAIL_CHECK_TTL_MS
        ): Boolean = lastCheckedMs != null && lastCheckedMs > 0L && now >= lastCheckedMs && (now - lastCheckedMs) < ttlMs

        internal fun getLastRelatedCheckAt(entryId: Long): Long? {
            relatedCheckTimestamps[entryId]?.let { return it }
            val stored = detailCheckPrefsOrNull()
                ?.getLong("$KEY_RELATED_CHECK_PREFIX$entryId", -1L)
                ?.takeIf { it > 0L }
            if (stored != null) {
                relatedCheckTimestamps[entryId] = stored
            }
            return stored
        }

        internal fun recordRelatedChecked(entryId: Long, now: Long = System.currentTimeMillis()) {
            relatedCheckTimestamps[entryId] = now
            detailCheckPrefsOrNull()?.edit()?.putLong("$KEY_RELATED_CHECK_PREFIX$entryId", now)?.apply()
        }

        internal fun getLastGameCompletionCheckAt(entryId: Long): Long? {
            gameCompletionCheckTimestamps[entryId]?.let { return it }
            val stored = detailCheckPrefsOrNull()
                ?.getLong("$KEY_GAME_TIME_CHECK_PREFIX$entryId", -1L)
                ?.takeIf { it > 0L }
            if (stored != null) {
                gameCompletionCheckTimestamps[entryId] = stored
            }
            return stored
        }

        internal fun recordGameCompletionChecked(entryId: Long, now: Long = System.currentTimeMillis()) {
            gameCompletionCheckTimestamps[entryId] = now
            detailCheckPrefsOrNull()?.edit()?.putLong("$KEY_GAME_TIME_CHECK_PREFIX$entryId", now)?.apply()
        }

        internal fun clearDetailFetchCacheForTest(entryId: Long? = null) {
            val prefs = detailCheckPrefsOrNull()
            if (entryId == null) {
                relatedCheckTimestamps.clear()
                gameCompletionCheckTimestamps.clear()
                prefs?.edit()?.clear()?.apply()
            } else {
                relatedCheckTimestamps.remove(entryId)
                gameCompletionCheckTimestamps.remove(entryId)
                prefs?.edit()
                    ?.remove("$KEY_RELATED_CHECK_PREFIX$entryId")
                    ?.remove("$KEY_GAME_TIME_CHECK_PREFIX$entryId")
                    ?.apply()
            }
        }

        internal fun shouldFetchRelatedOnVisit(
            entry: MediaEntry,
            force: Boolean,
            lastCheckedMs: Long?,
            now: Long = System.currentTimeMillis()
        ): Boolean {
            if (force) return true
            if (entry.getRelatedMediaItems().isNotEmpty()) return false
            return !isDetailCheckFresh(lastCheckedMs, now)
        }

        internal fun shouldFetchGameCompletionTime(
            entry: MediaEntry,
            lastCheckedMs: Long?,
            now: Long = System.currentTimeMillis()
        ): Boolean {
            if (entry.mediaType != MediaType.GAME) return false
            if ((entry.durationMinutes ?: 0) > 0) return false
            return !isDetailCheckFresh(lastCheckedMs, now)
        }

        internal fun shouldSkipRelatedFetchAfterRefresh(
            entry: MediaEntry,
            writtenRelatedItems: List<RelatedMediaItem>?,
            hasCollectionHint: Boolean = false
        ): Boolean {
            if (!writtenRelatedItems.isNullOrEmpty()) return true
            val provider = resolveDetailRefreshPlan(entry).provider
            return when (provider) {
                DetailRefreshProvider.GAMES -> true
                DetailRefreshProvider.TMDB -> entry.mediaType == MediaType.SHOW || !hasCollectionHint
                else -> false
            }
        }

        internal fun filterSelfRelated(
            cur: MediaEntry,
            items: List<RelatedMediaItem>
        ): List<RelatedMediaItem> = items.filterNot { item ->
            cur.matchesExternal(
                candidateExternalId = item.externalId,
                candidateExternalSource = item.externalSource,
                candidateTitle = item.title,
                candidateMediaType = item.mediaType,
                candidateReleaseYear = item.releaseYear
            )
        }

        internal data class RewatchSnapshot(
            val status: MediaStatus,
            val currentSeasons: Int,
            val currentEpisodes: Int,
            val currentTimeMinutes: Int?,
            val currentTimeSeconds: Int? = null,
            val currentChapters: Int,
            val currentVolumes: Int,
            val currentPages: Int,
            val gameProgressPercent: Int,
            val customUnitCurrent: Double,
            val startDate: Long?,
            val finishDate: Long?
        )

        private const val REWATCH_SNAPSHOT_PREFS = "lx_rewatch_snapshots"
        private val rewatchSnapshots = java.util.concurrent.ConcurrentHashMap<Long, RewatchSnapshot>()
        private val snapshotGson = com.google.gson.Gson()

        private fun rewatchPrefsOrNull(): android.content.SharedPreferences? = try {
            com.lx.tracklist.LXApplication.instance.getSharedPreferences(REWATCH_SNAPSHOT_PREFS, Context.MODE_PRIVATE)
        } catch (_: Throwable) {
            null
        }

        private fun saveRewatchSnapshot(entry: MediaEntry) {
            val snapshot = RewatchSnapshot(
                status = entry.status,
                currentSeasons = entry.currentSeasons,
                currentEpisodes = entry.currentEpisodes,
                currentTimeMinutes = entry.currentTimeMinutes,
                currentTimeSeconds = entry.getEffectiveCurrentTimeSeconds(),
                currentChapters = entry.currentChapters,
                currentVolumes = entry.currentVolumes,
                currentPages = entry.currentPages,
                gameProgressPercent = entry.gameProgressPercent,
                customUnitCurrent = entry.customUnitCurrent,
                startDate = entry.startDate,
                finishDate = entry.finishDate
            )
            rewatchSnapshots[entry.id] = snapshot
            rewatchPrefsOrNull()?.edit()?.putString(entry.id.toString(), snapshotGson.toJson(snapshot))?.apply()
        }

        private fun consumeRewatchSnapshot(entryId: Long): RewatchSnapshot? {
            val mem = rewatchSnapshots.remove(entryId)
            val prefs = rewatchPrefsOrNull()
            val stored = if (mem == null && prefs != null) {
                prefs.getString(entryId.toString(), null)?.let { json ->
                    try {
                        snapshotGson.fromJson(json, RewatchSnapshot::class.java)
                    } catch (_: Exception) {
                        null
                    }
                }
            } else null
            prefs?.edit()?.remove(entryId.toString())?.apply()
            return mem ?: stored
        }

        internal fun clearRewatchSnapshot(entryId: Long) {
            rewatchSnapshots.remove(entryId)
            rewatchPrefsOrNull()?.edit()?.remove(entryId.toString())?.apply()
        }

        /** Fills all tracked progress units (including pages and custom units) to their known totals. */
        internal fun fillCompletedProgressTotals(cur: MediaEntry): MediaEntry {
            val targetSeason = if (cur.mediaType == MediaType.SHOW) {
                cur.getEffectiveTotalSeasons()
            } else {
                cur.currentSeasons
            }
            val targetEpisodes = if (cur.hasSeasonEpisodeTracking()) {
                val lastSeasonEps = cur.getTotalEpisodesForSeason(targetSeason)
                if (lastSeasonEps > 0) lastSeasonEps else cur.currentEpisodes
            } else {
                if (cur.totalEpisodes > 0) cur.totalEpisodes else cur.currentEpisodes
            }
            val effCustomTotal = cur.getEffectiveCustomUnitTotal()
            return cur.copy(
                currentSeasons = targetSeason,
                currentEpisodes = targetEpisodes,
                currentTimeMinutes = null,
                currentTimeSeconds = null,
                currentChapters = if (cur.totalChapters > 0) cur.totalChapters else cur.currentChapters,
                currentVolumes = if (cur.totalVolumes > 0) cur.totalVolumes else cur.currentVolumes,
                currentPages = if (cur.totalPages > 0) cur.totalPages else cur.currentPages,
                gameProgressPercent = if (cur.mediaType == MediaType.GAME) 100 else cur.gameProgressPercent,
                customUnitCurrent = if (cur.mediaType == MediaType.GAME && effCustomTotal > 0.0) effCustomTotal else cur.customUnitCurrent
            )
        }

        internal fun applyStartRewatch(cur: MediaEntry, now: Long = System.currentTimeMillis()): MediaEntry {
            saveRewatchSnapshot(cur)
            return cur.copy(
                isRewatching = true,
                status = MediaStatus.WATCHING,
                currentSeasons = 1,
                currentEpisodes = 0,
                currentTimeMinutes = null,
                currentTimeSeconds = null,
                currentChapters = 0,
                currentVolumes = 0,
                currentPages = 0,
                gameProgressPercent = 0,
                customUnitCurrent = 0.0,
                updatedAt = now
            )
        }

        internal fun applyFinishRewatch(cur: MediaEntry, now: Long = System.currentTimeMillis()): MediaEntry {
            clearRewatchSnapshot(cur.id)
            return fillCompletedProgressTotals(cur).copy(
                isRewatching = false,
                rewatchCount = cur.rewatchCount + 1,
                status = MediaStatus.COMPLETED,
                finishDate = cur.finishDate ?: now,
                updatedAt = now
            )
        }

        internal fun applyCancelRewatch(cur: MediaEntry, now: Long = System.currentTimeMillis()): MediaEntry {
            val snapshot = consumeRewatchSnapshot(cur.id)
            return if (snapshot != null) {
                cur.copy(
                    isRewatching = false,
                    status = snapshot.status,
                    currentSeasons = snapshot.currentSeasons,
                    currentEpisodes = snapshot.currentEpisodes,
                    currentTimeMinutes = snapshot.currentTimeMinutes,
                    currentTimeSeconds = snapshot.currentTimeSeconds ?: snapshot.currentTimeMinutes?.takeIf { it > 0 }?.let { it * 60 },
                    currentChapters = snapshot.currentChapters,
                    currentVolumes = snapshot.currentVolumes,
                    currentPages = snapshot.currentPages,
                    gameProgressPercent = snapshot.gameProgressPercent,
                    customUnitCurrent = snapshot.customUnitCurrent,
                    startDate = snapshot.startDate,
                    finishDate = snapshot.finishDate,
                    updatedAt = now
                )
            } else {
                fillCompletedProgressTotals(cur).copy(
                    isRewatching = false,
                    status = MediaStatus.COMPLETED,
                    updatedAt = now
                )
            }
        }

        /**
         * Single deterministic routing decision for Detail screen Refresh, related-item lookup,
         * and the Refresh confirm dialog. Canonical `externalSource` takes precedence over
         * category/type heuristics; unlinked entries fall back to [SyncRouter.jobFor].
         */
        fun resolveDetailRefreshPlan(entry: MediaEntry): DetailRefreshPlan {
            val extId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()?.takeIf { it.isNotBlank() }
            val canonicalSrc = ExternalSources.canonical(entry.externalSource ?: entry.foreignDatabaseSource, extId)
            val isTachiyomi = canonicalSrc == ExternalSources.TACHIYOMI || JikanSyncManager.isTachiyomiSource(entry)
            val hasValidId = !isTachiyomi && !extId.isNullOrBlank() && JikanSyncManager.hasValidExternalId(entry)

            if (isTachiyomi) {
                return DetailRefreshPlan(
                    provider = DetailRefreshProvider.RESOLVE_IDS,
                    canonicalSource = canonicalSrc,
                    externalId = extId,
                    hasValidId = false,
                    isFindingAndLinking = true,
                    sourceDisplayName = "MAL / MangaDex / AniList / Kitsu"
                )
            }

            if (hasValidId && canonicalSrc != null) {
                val explicitProvider = when (canonicalSrc) {
                    ExternalSources.TMDB -> DetailRefreshProvider.TMDB
                    ExternalSources.MAL -> DetailRefreshProvider.MAL
                    ExternalSources.ANILIST -> DetailRefreshProvider.ANILIST
                    ExternalSources.MANGADEX -> DetailRefreshProvider.MANGADEX
                    ExternalSources.KITSU -> DetailRefreshProvider.KITSU
                    ExternalSources.GOOGLE_BOOKS, ExternalSources.OPEN_LIBRARY -> DetailRefreshProvider.BOOKS
                    ExternalSources.IGDB, ExternalSources.RAWG -> DetailRefreshProvider.GAMES
                    ExternalSources.APPLE_MUSIC, ExternalSources.MUSICBRAINZ -> DetailRefreshProvider.MUSIC
                    else -> null
                }
                if (explicitProvider != null) {
                    val label = when (explicitProvider) {
                        DetailRefreshProvider.TMDB -> "The Movie Database (TMDB)"
                        DetailRefreshProvider.MAL -> "MyAnimeList (MAL)"
                        else -> canonicalSrc
                    }
                    return DetailRefreshPlan(
                        provider = explicitProvider,
                        canonicalSource = canonicalSrc,
                        externalId = extId,
                        hasValidId = true,
                        isFindingAndLinking = TachiyomiResolverManager.isEligibleForResolution(entry),
                        sourceDisplayName = label
                    )
                }
            }

            val job = SyncRouter.jobFor(entry)
            val provider = when (job) {
                SyncJob.TMDB -> DetailRefreshProvider.TMDB
                SyncJob.JIKAN, SyncJob.MAL_ACCOUNT -> DetailRefreshProvider.MAL
                SyncJob.BOOKS -> DetailRefreshProvider.BOOKS
                SyncJob.GAMES -> DetailRefreshProvider.GAMES
                SyncJob.MUSIC -> DetailRefreshProvider.MUSIC
                SyncJob.RESOLVE_IDS -> DetailRefreshProvider.RESOLVE_IDS
            }
            val label = when (provider) {
                DetailRefreshProvider.TMDB -> "The Movie Database (TMDB)"
                DetailRefreshProvider.MAL -> if (entry.mediaType == MediaType.MANHWA) {
                    "MangaDex / AniList / MAL"
                } else {
                    "MyAnimeList (MAL)"
                }
                DetailRefreshProvider.BOOKS -> if (entry.isLightNovel()) {
                    "AniList / MAL (Light Novels)"
                } else {
                    "Google Books / Open Library"
                }
                DetailRefreshProvider.GAMES -> "IGDB / RAWG"
                DetailRefreshProvider.MUSIC -> "Apple Music / iTunes / MusicBrainz"
                DetailRefreshProvider.RESOLVE_IDS -> "MAL / MangaDex / AniList / Kitsu"
                DetailRefreshProvider.ANILIST -> ExternalSources.ANILIST
                DetailRefreshProvider.MANGADEX -> ExternalSources.MANGADEX
                DetailRefreshProvider.KITSU -> ExternalSources.KITSU
            }
            val needsLink = !hasValidId || TachiyomiResolverManager.isEligibleForResolution(entry)
            return DetailRefreshPlan(
                provider = provider,
                canonicalSource = canonicalSrc,
                externalId = extId,
                hasValidId = hasValidId,
                isFindingAndLinking = needsLink,
                sourceDisplayName = label
            )
        }

        /**
         * Preserves an entry's valid existing external reference unless [forceReLink] is explicitly
         * requested by the user or no valid reference was stored yet.
         */
        internal fun resolveRefAfterRefresh(
            existing: MediaEntry,
            candidateId: String?,
            candidateSource: String?,
            forceReLink: Boolean
        ): Pair<String?, String?> {
            val existingId = (existing.externalId ?: existing.foreignDatabaseId)?.trim()?.takeIf { it.isNotBlank() }
            val existingCanonical = ExternalSources.canonical(existing.externalSource ?: existing.foreignDatabaseSource, existingId)
            val hasValidExisting = !JikanSyncManager.isTachiyomiSource(existing) &&
                existingId != null &&
                JikanSyncManager.hasValidExternalId(existing)

            if (!forceReLink && hasValidExisting && existingCanonical != null) {
                return existingId to existingCanonical
            }
            val normalizedCandidateSrc = candidateSource?.let { ExternalSources.canonical(it) ?: it }
            return (candidateId?.takeIf { it.isNotBlank() } ?: existingId) to (normalizedCandidateSrc ?: existingCanonical)
        }
    }
}

class DetailViewModelFactory(
    private val repository: MediaRepository,
    private val entryId: Long
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DetailViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return DetailViewModel(repository, entryId) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

/** Result line for a manual Detail refresh; [changed] is false when the source returned identical data. */
internal fun detailRefreshResultMessage(changed: Boolean, sourceLabel: String): String =
    if (changed) "Metadata refreshed from $sourceLabel" else "Already up to date: no changes from $sourceLabel"

internal fun capAlternateTitles(titles: List<String>, maxCount: Int = 10): List<String> {
    if (maxCount <= 0) return emptyList()
    val seen = LinkedHashSet<String>()
    val result = ArrayList<String>(minOf(titles.size, maxCount))
    for (raw in titles) {
        val clean = raw.trim()
        if (clean.isEmpty()) continue
        if (seen.add(clean.lowercase())) {
            result.add(clean)
            if (result.size >= maxCount) break
        }
    }
    return result
}
