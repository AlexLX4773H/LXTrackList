package com.lx.tracklist.ui.edit

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.GameSeriesItem
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.remote.AniListNovelApiClient
import com.lx.tracklist.data.remote.GameApiConfig
import com.lx.tracklist.data.remote.GameMetadataManager
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.buildGameDescriptionWithMetadata
import com.lx.tracklist.data.remote.GoogleBooksApiClient
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.MusicMetadataManager
import com.lx.tracklist.data.remote.MusicSearchResult
import com.lx.tracklist.data.remote.OpenLibraryApiClient
import com.lx.tracklist.data.remote.TachiyomiResolverManager
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.TmdbConfig
import com.lx.tracklist.data.remote.TmdbMediaDetails
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

enum class ExternalDbSource(val displayName: String, val shortName: String) {
    MAL("MyAnimeList", "MAL"),
    MANGADEX("MangaDex", "MangaDex"),
    ANILIST("AniList", "AniList"),
    TMDB("The Movie Database (TMDB)", "TMDB"),
    GOOGLE_BOOKS("Google Books + Open Library", "Google Books + Open Library"),
    OPEN_LIBRARY("Open Library", "Open Library"),
    IGDB("IGDB", "IGDB"),
    RAWG("RAWG", "RAWG"),
    MUSICBRAINZ("Apple Music / MusicBrainz", "Apple Music / MusicBrainz")
}

internal sealed class ExternalLookupQuery {
    data class Title(val text: String) : ExternalLookupQuery()
    data class NumericId(val id: Long) : ExternalLookupQuery()
    data class MangaDexId(val uuid: String) : ExternalLookupQuery()
}

data class ExternalSyncUiState(
    val isSearching: Boolean = false,
    val query: String = "",
    val selectedSource: ExternalDbSource = ExternalDbSource.MAL,
    val malResults: List<JikanMediaDetails> = emptyList(),
    val tmdbResults: List<TmdbSearchResult> = emptyList(),
    val gameResults: List<GameSearchResult> = emptyList(),
    val musicResults: List<MusicSearchResult> = emptyList(),
    val errorMessage: String? = null,
    val successMessage: String? = null
)

data class AddEditUiState(
    val id: Long = 0L,
    val userId: Long = 0L,
    val title: String = "",
    val creator: String = "",
    val alternateTitles: List<String> = emptyList(),
    val alternateTitle: String = "",
    val mediaType: MediaType = MediaType.ANIME,
    val customCategory: String? = null,
    val subCategory: String? = null,
    val originalLanguage: String? = null,
    val status: MediaStatus = MediaStatus.WATCHING,
    val score: Int? = null,
    val externalScore: Float? = null,
    val externalScoreSource: String = "",
    val priority: Priority = Priority.MEDIUM,
    val coverImageUri: String = "",
    val isFavorite: Boolean = false,
    val isAdult: Boolean = false,
    val isExternallyTracked: Boolean = false,
    val rewatchCount: Int = 0,
    val isRewatching: Boolean = false,
    val externalId: String = "",
    val externalSource: String = "",
    val description: String = "",
    val userComments: String = "",
    val tags: String = "",
    val startDate: Long? = null,
    val finishDate: Long? = null,
    val airedStartDate: Long? = null,
    val airedEndDate: Long? = null,

    // Watch fields
    val currentEpisodes: Int = 0,
    val totalEpisodes: Int = 0,
    val airedEpisodes: Int = 0,
    val seasonNumber: Int = 1,
    val currentSeasons: Int = 1,
    val totalSeasons: Int = 1,
    val seasonEpisodes: List<Int> = emptyList(),
    val episodeLengthMinutes: Int? = null,
    val currentTimeSeconds: Int? = null,
    val isAiring: Boolean = false,

    // Read fields
    val trackingUnit: TrackingUnit = TrackingUnit.CHAPTERS,
    val currentVolumes: Int = 0,
    val totalVolumes: Int = 0,
    val currentChapters: Int = 0,
    val totalChapters: Int = 0,
    val airedChapters: Int = 0,
    val currentPages: Int = 0,
    val totalPages: Int = 0,

    // Movie fields
    val movieSeriesName: String = "",
    val movieSeriesNumber: Int? = null,
    val durationMinutes: Int? = null,
    val musicAlbumId: String? = null,

    // Game fields
    val gamePlatforms: String = "",
    val isGameFranchise: Boolean = false,
    val gameSeriesEntries: List<GameSeriesItem> = emptyList(),
    val gameProgressPercent: Int = 0,
    val customUnitLabel: String = "",
    val customUnitCurrent: Double = 0.0,
    val customUnitTotal: Double? = null,

    val startDateClearedByUser: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null
) {
    internal fun normalizedForDirtyCheck(): AddEditUiState = copy(
        startDateClearedByUser = false,
        isSaving = false,
        isSaved = false,
        errorMessage = null
    )

    val notes: String get() = description
    val runtimeMinutes: Int? get() = if (mediaType == MediaType.MOVIE) durationMinutes else null
    val trackDurationSeconds: Int? get() = if (mediaType == MediaType.MUSIC) durationMinutes else null
    val avgCompletionMinutes: Int? get() = if (mediaType == MediaType.GAME) durationMinutes else null
    val albumName: String get() = if (mediaType == MediaType.MUSIC) movieSeriesName else ""
    val trackNumber: Int? get() = if (mediaType == MediaType.MUSIC) movieSeriesNumber else null
}

class AddEditViewModel(
    private val repository: MediaRepository,
    private val entryId: Long?,
    private val initialMediaType: MediaType? = null,
    private val initialCustomCategory: String? = null,
    private val initialSubCategory: String? = null,
    private val initialStatus: MediaStatus? = null
) : ViewModel() {

    private fun createBlankUiState(): AddEditUiState {
        val startMediaType = initialMediaType ?: MediaType.ANIME
        val status = initialStatus ?: MediaStatus.WATCHING
        return AddEditUiState(
            userId = repository.activeUser.value.id,
            mediaType = startMediaType,
            customCategory = initialCustomCategory,
            subCategory = initialSubCategory,
            trackingUnit = defaultTrackingUnitFor(startMediaType),
            status = status,
            startDate = if (status == MediaStatus.WATCHING) todayStartTimestamp() else null,
            isSaving = false,
            isSaved = false,
            errorMessage = null
        )
    }

    private val _uiState = MutableStateFlow(createBlankUiState())
    val uiState: StateFlow<AddEditUiState> = _uiState.asStateFlow()

    private val _syncState = MutableStateFlow(
        ExternalSyncUiState(
            selectedSource = getDefaultSourceForType(initialMediaType ?: MediaType.ANIME)
        )
    )
    val syncState: StateFlow<ExternalSyncUiState> = _syncState.asStateFlow()

    private val _savedEvent = Channel<Unit>(Channel.BUFFERED)
    val savedEvent = _savedEvent.receiveAsFlow()

    private var originalEntry: MediaEntry? = null
    private var initialSnapshot: AddEditUiState = _uiState.value.normalizedForDirtyCheck()

    val customCategories = repository.customCategories

    val currentCategoryKey: String
        get() {
            val s = _uiState.value
            return s.customCategory ?: s.mediaType.name
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val subCategories: Flow<List<SubCategory>> = _uiState
        .map { it.customCategory ?: it.mediaType.name }
        .distinctUntilChanged()
        .flatMapLatest { key -> repository.getSubCategories(key) }

    init {
        loadEntry(entryId)
    }

    fun loadEntry(id: Long?) {
        if (id != null && id > 0) {
            viewModelScope.launch {
                val entry = repository.getEntryByIdSync(id)
                if (entry != null) {
                    originalEntry = entry
                    val altTitles = entry.getAlternateTitles()
                    _uiState.update {
                        it.copy(
                            id = entry.id,
                            userId = entry.userId,
                            title = entry.title,
                            creator = entry.creator ?: "",
                            alternateTitles = altTitles,
                            alternateTitle = entry.alternateTitle ?: "",
                            mediaType = entry.mediaType,
                            customCategory = entry.customCategory,
                            subCategory = entry.subCategory,
                            originalLanguage = entry.originalLanguage,
                            status = entry.status,
                            score = entry.normalizedScore(),
                            externalScore = entry.externalScore,
                            externalScoreSource = entry.externalScoreSource ?: "",
                            priority = entry.priority,
                            coverImageUri = entry.coverImageUri ?: "",
                            isFavorite = entry.isFavorite,
                            isAdult = entry.isAdultContent(),
                            isExternallyTracked = entry.isExternallyTracked,
                            rewatchCount = entry.rewatchCount,
                            isRewatching = entry.isRewatching,
                            externalId = entry.externalId ?: "",
                            externalSource = entry.externalSource ?: "",
                            description = entry.description ?: entry.notes ?: "",
                            userComments = entry.userComments ?: "",
                            tags = entry.tags ?: "",
                            startDate = entry.startDate,
                            startDateClearedByUser = false,
                            finishDate = entry.finishDate,
                            airedStartDate = entry.airedStartDate,
                            airedEndDate = entry.airedEndDate,
                            currentEpisodes = entry.currentEpisodes,
                            totalEpisodes = entry.totalEpisodes,
                            airedEpisodes = entry.airedEpisodes,
                            seasonNumber = entry.seasonNumber,
                            currentSeasons = entry.currentSeasons,
                            totalSeasons = entry.totalSeasons,
                            seasonEpisodes = if (entry.mediaType == MediaType.SHOW) entry.getSeasonEpisodes() else emptyList(),
                            episodeLengthMinutes = entry.episodeLengthMinutes,
                            currentTimeSeconds = entry.getEffectiveCurrentTimeSeconds(),
                            isAiring = entry.isAiring,
                            trackingUnit = TrackingUnit.sanitizeForMediaType(entry.trackingUnit, entry.mediaType),
                            currentVolumes = entry.currentVolumes,
                            totalVolumes = entry.totalVolumes,
                            currentChapters = entry.currentChapters,
                            totalChapters = entry.totalChapters,
                            airedChapters = entry.airedChapters,
                            currentPages = entry.currentPages,
                            totalPages = entry.totalPages,
                            movieSeriesName = entry.movieSeriesName ?: "",
                            movieSeriesNumber = entry.movieSeriesNumber,
                            durationMinutes = entry.durationMinutes,
                            musicAlbumId = entry.musicAlbumId,
                            gamePlatforms = entry.gamePlatforms ?: "",
                            isGameFranchise = entry.isGameFranchise,
                            gameSeriesEntries = entry.getGameSeriesEntries(),
                            gameProgressPercent = entry.gameProgressPercent,
                            customUnitLabel = entry.customUnitLabel ?: "",
                            customUnitCurrent = entry.customUnitCurrent,
                            customUnitTotal = entry.customUnitTotal.takeIf { it > 0.0 },
                            isSaving = false,
                            isSaved = false,
                            errorMessage = null
                        )
                    }
                    initialSnapshot = _uiState.value.normalizedForDirtyCheck()
                    val defaultSource = getDefaultSourceForType(entry.mediaType)
                    _syncState.update { it.copy(selectedSource = defaultSource) }
                }
            }
        } else {
            originalEntry = null
            _uiState.value = createBlankUiState()
            initialSnapshot = _uiState.value.normalizedForDirtyCheck()
        }
    }

    fun hasUnsavedChanges(): Boolean =
        !_uiState.value.isSaved && _uiState.value.normalizedForDirtyCheck() != initialSnapshot

    fun resetSavedState() {
        _uiState.update { it.copy(isSaving = false, isSaved = false) }
    }

    fun updateTitle(value: String) = _uiState.update { it.copy(title = value) }
    fun updateCreator(value: String) = _uiState.update { it.copy(creator = value) }
    fun addAlternateTitle(value: String = "") {
        _uiState.update { it.copy(alternateTitles = it.alternateTitles + value) }
    }
    fun updateAlternateTitle(index: Int, value: String) {
        _uiState.update { state ->
            val list = state.alternateTitles.toMutableList()
            if (index in list.indices) {
                list[index] = value
                state.copy(alternateTitles = list, alternateTitle = list.filter { it.isNotBlank() }.joinToString("\n"))
            } else {
                state
            }
        }
    }
    fun removeAlternateTitle(index: Int) {
        _uiState.update { state ->
            val list = state.alternateTitles.toMutableList()
            if (index in list.indices) {
                list.removeAt(index)
                state.copy(alternateTitles = list, alternateTitle = list.filter { it.isNotBlank() }.joinToString("\n"))
            } else {
                state
            }
        }
    }
    fun updateCustomCategory(name: String?) = _uiState.update { it.copy(customCategory = name, subCategory = null) }
    fun selectCategory(mediaType: MediaType, customCategory: String? = null, context: Context? = null) {
        val defaultSource = getDefaultSourceForType(mediaType, context)
        _syncState.update { it.copy(selectedSource = defaultSource) }
        _uiState.update { current ->
            applyCategorySwitch(current, mediaType, customCategory)
        }
    }

    fun updateSubCategory(name: String?) = _uiState.update { it.copy(subCategory = name?.trim()?.ifBlank { null }) }

    fun updateOriginalLanguage(languageCode: String?) = _uiState.update {
        it.copy(originalLanguage = languageCode?.trim()?.ifBlank { null })
    }

    fun addSubCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val key = currentCategoryKey
        viewModelScope.launch {
            repository.addSubCategory(key, trimmed)
            updateSubCategory(trimmed)
        }
    }
    fun updateStatus(value: MediaStatus) = _uiState.update { current ->
        val becameWatching = value == MediaStatus.WATCHING &&
            current.status != MediaStatus.WATCHING &&
            (originalEntry == null || originalEntry?.status != MediaStatus.WATCHING)
        if (becameWatching && current.startDate == null && !current.startDateClearedByUser) {
            current.copy(status = value, startDate = todayStartTimestamp())
        } else {
            current.copy(status = value)
        }
    }
    fun updateScore(value: Int?) = _uiState.update { it.copy(score = value?.takeIf { scoreVal -> scoreVal in 1..10 }) }
    fun updateExternalScore(value: Float?) = _uiState.update { it.copy(externalScore = value) }
    fun updateExternalScoreSource(value: String) = _uiState.update { it.copy(externalScoreSource = value) }
    fun updatePriority(value: Priority) = _uiState.update { it.copy(priority = value) }
    fun updateCoverUri(value: String) = _uiState.update { it.copy(coverImageUri = value) }
    fun updateIsFavorite(value: Boolean) = _uiState.update { it.copy(isFavorite = value) }
    fun updateIsAdult(value: Boolean) = _uiState.update { it.copy(isAdult = value) }
    fun updateIsExternallyTracked(value: Boolean) = _uiState.update { state ->
        if (!value || com.lx.tracklist.data.remote.mal.MalSyncManager.canBeExternallyTracked(
                state.mediaType,
                state.externalSource,
                state.externalId
            )
        ) {
            state.copy(isExternallyTracked = value)
        } else {
            state
        }
    }
    fun updateRewatchCount(value: Int) = _uiState.update { it.copy(rewatchCount = value.coerceAtLeast(0)) }
    fun updateIsRewatching(value: Boolean) = _uiState.update { it.copy(isRewatching = value) }
    fun updateExternalId(value: String) = _uiState.update { it.copy(externalId = value) }
    fun updateExternalSource(value: String) = _uiState.update { it.copy(externalSource = value) }
    fun updateDescription(value: String) = _uiState.update { it.copy(description = value) }
    fun updateUserComments(value: String) = _uiState.update { it.copy(userComments = value) }
    fun updateTags(value: String) = _uiState.update { it.copy(tags = value) }
    fun updateStartDate(value: Long?) = _uiState.update {
        it.copy(
            startDate = value,
            startDateClearedByUser = (value == null)
        )
    }
    fun updateFinishDate(value: Long?) = _uiState.update { it.copy(finishDate = value) }
    fun updateAiredStartDate(value: Long?) = _uiState.update { it.copy(airedStartDate = value) }
    fun updateAiredEndDate(value: Long?) = _uiState.update { it.copy(airedEndDate = value) }

    fun updateCurrentEpisodes(value: Int) = _uiState.update { it.copy(currentEpisodes = value) }
    fun updateTotalEpisodes(value: Int) = _uiState.update { it.copy(totalEpisodes = value) }
    fun updateAiredEpisodes(value: Int) = _uiState.update { it.copy(airedEpisodes = value) }
    fun updateCurrentSeasons(value: Int) = _uiState.update { it.copy(currentSeasons = value.coerceAtLeast(0)) }
    fun updateTotalSeasons(value: Int) = _uiState.update { it.copy(totalSeasons = value.coerceAtLeast(0)) }
    fun updateSeasonEpisodeCount(seasonIndex: Int, episodes: Int) = _uiState.update { state ->
        if (seasonIndex < 0) return@update state
        val targetSize = maxOf(state.totalSeasons.coerceAtLeast(1), state.seasonEpisodes.size, seasonIndex + 1)
        val updated = MutableList(targetSize) { idx -> state.seasonEpisodes.getOrElse(idx) { 0 } }
        updated[seasonIndex] = episodes.coerceAtLeast(0)
        val newSum = updated.sum()
        state.copy(
            seasonEpisodes = updated,
            totalEpisodes = if (newSum > 0) newSum else state.totalEpisodes
        )
    }
    fun updateEpisodeLengthMinutes(value: Int?) = _uiState.update { it.copy(episodeLengthMinutes = value) }
    fun updateCurrentTimeSeconds(value: Int?) = _uiState.update { it.copy(currentTimeSeconds = value?.takeIf { sec -> sec > 0 }) }
    fun updateIsAiring(value: Boolean) = _uiState.update { it.copy(isAiring = value) }

    fun updateTrackingUnit(value: TrackingUnit) = _uiState.update {
        it.copy(trackingUnit = TrackingUnit.sanitizeForMediaType(value, it.mediaType))
    }
    fun updateCurrentVolumes(value: Int) = _uiState.update { it.copy(currentVolumes = value) }
    fun updateTotalVolumes(value: Int) = _uiState.update { it.copy(totalVolumes = value) }
    fun updateCurrentChapters(value: Int) = _uiState.update { it.copy(currentChapters = value) }
    fun updateTotalChapters(value: Int) = _uiState.update { it.copy(totalChapters = value) }
    fun updateAiredChapters(value: Int) = _uiState.update { it.copy(airedChapters = value) }
    fun updateCurrentPages(value: Int) = _uiState.update { it.copy(currentPages = value) }
    fun updateTotalPages(value: Int) = _uiState.update { it.copy(totalPages = value) }

    fun updateMovieSeriesName(value: String) = _uiState.update { it.copy(movieSeriesName = value) }
    fun updateMovieSeriesNumber(value: Int?) = _uiState.update { it.copy(movieSeriesNumber = value) }
    fun updateDurationMinutes(value: Int?) = _uiState.update { it.copy(durationMinutes = value) }

    fun updateGamePlatforms(value: String) = _uiState.update { it.copy(gamePlatforms = value) }
    fun toggleGamePlatform(platform: String) {
        _uiState.update { state ->
            val currentList = MediaEntry.splitRawGamePlatforms(state.gamePlatforms).toMutableList()
            val hasExact = currentList.any { it.equals(platform, ignoreCase = true) }
            val hasMatchingToken = currentList.any {
                it.equals(platform, ignoreCase = true) ||
                    MediaEntry.canonicalizeGamePlatform(it).equals(platform, ignoreCase = true)
            }
            if (hasExact) {
                currentList.removeAll { it.equals(platform, ignoreCase = true) }
            } else if (hasMatchingToken) {
                currentList.removeAll {
                    MediaEntry.canonicalizeGamePlatform(it).equals(platform, ignoreCase = true)
                }
            } else {
                currentList.add(platform)
            }
            state.copy(gamePlatforms = currentList.joinToString(", "))
        }
    }
    fun updateGameProgressPercent(value: Int) = _uiState.update { it.copy(gameProgressPercent = value.coerceIn(0, 100)) }
    fun updateCustomUnitLabel(value: String) = _uiState.update { it.copy(customUnitLabel = value) }
    fun updateCustomUnitCurrent(value: Double) = _uiState.update { it.copy(customUnitCurrent = value.coerceAtLeast(0.0)) }
    fun updateCustomUnitTotal(value: Double?) = _uiState.update { it.copy(customUnitTotal = value?.takeIf { it > 0.0 }) }

    fun saveEntry() {
        val s = _uiState.value
        if (s.isSaving || s.isSaved) return
        if (s.title.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title cannot be empty") }
            return
        }

        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val entry = applyEdits(
                    original = originalEntry,
                    s = s,
                    activeUserId = repository.activeUser.value.id
                )

                if (entry.id == 0L) {
                    repository.insert(entry)
                } else {
                    repository.update(entry)
                }

                _uiState.update { it.copy(isSaving = false, isSaved = true, startDate = entry.startDate) }
                _savedEvent.send(Unit)
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, errorMessage = e.message ?: "Failed to save entry") }
            }
        }
    }

    fun searchExternalDb(query: String, source: ExternalDbSource, context: Context? = null) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) {
            _syncState.update {
                it.copy(
                    query = "",
                    malResults = emptyList(),
                    tmdbResults = emptyList(),
                    gameResults = emptyList(),
                    musicResults = emptyList(),
                    errorMessage = "Please enter a title or ID to search."
                )
            }
            return
        }

        _syncState.update {
            it.copy(
                isSearching = true,
                query = cleanQuery,
                selectedSource = source,
                errorMessage = null
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val lookup = parseExternalLookupQuery(cleanQuery)
                if (lookup !is ExternalLookupQuery.Title) {
                    searchExternalDbById(lookup, source, context)
                    return@launch
                }
                when (source) {
                    ExternalDbSource.MUSICBRAINZ -> {
                        val res = MusicMetadataManager.searchMusic(cleanQuery, limit = 20)
                        val list = res.getOrDefault(emptyList())
                        val err = res.exceptionOrNull()?.message
                        _syncState.update {
                            it.copy(
                                isSearching = false,
                                musicResults = list,
                                gameResults = emptyList(),
                                malResults = emptyList(),
                                tmdbResults = emptyList(),
                                errorMessage = if (list.isEmpty()) err ?: "No matches found on ${source.displayName} for '$cleanQuery'" else null
                            )
                        }
                    }
                    ExternalDbSource.IGDB, ExternalDbSource.RAWG -> {
                        if (context == null) {
                            _syncState.update {
                                it.copy(
                                    isSearching = false,
                                    gameResults = emptyList(),
                                    musicResults = emptyList(),
                                    malResults = emptyList(),
                                    tmdbResults = emptyList(),
                                    errorMessage = "Context required for game search."
                                )
                            }
                            return@launch
                        }
                        val res = GameMetadataManager.searchGames(context, cleanQuery, source = source.shortName, limit = 20)
                        val list = res.getOrDefault(emptyList())
                        val err = res.exceptionOrNull()?.message
                        _syncState.update {
                            it.copy(
                                isSearching = false,
                                gameResults = list,
                                musicResults = emptyList(),
                                malResults = emptyList(),
                                tmdbResults = emptyList(),
                                errorMessage = if (list.isEmpty()) err ?: "No matches found on ${source.displayName} for '$cleanQuery'" else null
                            )
                        }
                    }
                    ExternalDbSource.MAL -> {
                        val currentType = _uiState.value.mediaType
                        val isManga = currentType == MediaType.MANGA ||
                                currentType == MediaType.MANHWA ||
                                currentType == MediaType.BOOK
                        val subType = malSearchSubTypeFor(currentType)
                        val res = JikanApiClient.searchJikanMultiple(cleanQuery, isManga = isManga, subType = subType, limit = 20)
                        var items = res.getOrDefault(emptyList())
                        if (items.isEmpty() && subType == "manhwa") {
                            val fallback = JikanApiClient.searchJikanMultiple(cleanQuery, isManga = true, subType = null, limit = 20)
                            items = fallback.getOrDefault(emptyList())
                        }
                        _syncState.update {
                            it.copy(
                                isSearching = false,
                                malResults = items,
                                musicResults = emptyList(),
                                tmdbResults = emptyList(),
                                gameResults = emptyList(),
                                errorMessage = if (items.isEmpty()) "No matches found on ${source.displayName} for '$cleanQuery'" else null
                            )
                        }
                    }
                    ExternalDbSource.MANGADEX -> {
                        val isManhwa = _uiState.value.mediaType == MediaType.MANHWA
                        coroutineScope {
                            val mdDeferred = async { MangaDexApiClient.searchMangaMultiple(cleanQuery, isManhwa = isManhwa, limit = 20).getOrDefault(emptyList()) }
                            val aniDeferred = if (isManhwa) {
                                async { JikanApiClient.queryAniListMultiple(cleanQuery, isManga = true, subType = "manhwa", limit = 15).getOrDefault(emptyList()) }
                            } else {
                                async { emptyList<JikanMediaDetails>() }
                            }
                            val mdList = mdDeferred.await()
                            val aniList = aniDeferred.await()

                            val seen = mutableSetOf<String>()
                            val combined = mutableListOf<JikanMediaDetails>()
                            for (item in mdList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seen.add(key)) combined.add(item)
                            }
                            for (item in aniList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seen.add(key)) combined.add(item)
                            }

                            _syncState.update {
                                it.copy(
                                    isSearching = false,
                                    malResults = combined,
                                    musicResults = emptyList(),
                                    tmdbResults = emptyList(),
                                    gameResults = emptyList(),
                                    errorMessage = if (combined.isEmpty()) "No matches found on MangaDex / AniList for '$cleanQuery'" else null
                                )
                            }
                        }
                    }
                    ExternalDbSource.TMDB -> {
                        if (!TmdbConfig.isConfigured(context)) {
                            _syncState.update {
                                it.copy(
                                    isSearching = false,
                                    tmdbResults = emptyList(),
                                    musicResults = emptyList(),
                                    malResults = emptyList(),
                                    gameResults = emptyList(),
                                    errorMessage = "TMDB Read Access Token is not configured. Please add your token in Settings → External Sync Jobs → API Keys."
                                )
                            }
                            return@launch
                        }

                        val isTv = _uiState.value.mediaType == MediaType.SHOW

                        coroutineScope {
                            val tvDeferred = async { TmdbApiClient.searchTvMultiple(cleanQuery, context).getOrDefault(emptyList()) }
                            val moviesDeferred = async { TmdbApiClient.searchMoviesMultiple(cleanQuery, context).getOrDefault(emptyList()) }

                            val tvResults = tvDeferred.await()
                            val movieResults = moviesDeferred.await()

                            val finalResults = if (isTv) {
                                tvResults + movieResults
                            } else {
                                movieResults + tvResults
                            }

                            _syncState.update {
                                it.copy(
                                    isSearching = false,
                                    tmdbResults = finalResults,
                                    musicResults = emptyList(),
                                    malResults = emptyList(),
                                    gameResults = emptyList(),
                                    errorMessage = if (finalResults.isEmpty()) "No matches found on TMDB for '$cleanQuery'" else null
                                )
                            }
                        }
                    }
                    ExternalDbSource.GOOGLE_BOOKS -> {
                        coroutineScope {
                            val gbDeferred = async { GoogleBooksApiClient.searchBooks(cleanQuery, context, limit = 20).getOrDefault(emptyList()).map { it.toJikanMediaDetails() } }
                            val olDeferred = async { OpenLibraryApiClient.searchBooks(cleanQuery, limit = 20).getOrDefault(emptyList()).map { it.toJikanMediaDetails() } }

                            val gbResults = gbDeferred.await()
                            val olResults = olDeferred.await()

                            val seen = mutableSetOf<String>()
                            val combined = mutableListOf<JikanMediaDetails>()
                            for (item in gbResults) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seen.add(key)) combined.add(item)
                            }
                            for (item in olResults) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seen.add(key)) combined.add(item)
                            }

                            _syncState.update {
                                it.copy(
                                    isSearching = false,
                                    malResults = combined,
                                    musicResults = emptyList(),
                                    tmdbResults = emptyList(),
                                    gameResults = emptyList(),
                                    errorMessage = if (combined.isEmpty()) "No matches found on Google Books / Open Library for '$cleanQuery'" else null
                                )
                            }
                        }
                    }
                    ExternalDbSource.OPEN_LIBRARY -> {
                        val res = OpenLibraryApiClient.searchBooks(cleanQuery, limit = 20)
                        val items = res.getOrDefault(emptyList()).map { it.toJikanMediaDetails() }
                        _syncState.update {
                            it.copy(
                                isSearching = false,
                                malResults = items,
                                musicResults = emptyList(),
                                tmdbResults = emptyList(),
                                gameResults = emptyList(),
                                errorMessage = if (items.isEmpty()) "No matches found on Open Library for '$cleanQuery'" else null
                            )
                        }
                    }
                    ExternalDbSource.ANILIST -> {
                        val currentType = _uiState.value.mediaType
                        val res = when {
                            currentType == MediaType.BOOK -> {
                                AniListNovelApiClient.searchLightNovels(cleanQuery, limit = 20)
                            }
                            currentType == MediaType.MANHWA -> {
                                val krRes = JikanApiClient.queryAniListMultiple(cleanQuery, isManga = true, subType = "manhwa", limit = 20)
                                val krItems = krRes.getOrDefault(emptyList())
                                if (krItems.isNotEmpty()) {
                                    krRes
                                } else {
                                    JikanApiClient.queryAniListMultiple(cleanQuery, isManga = true, subType = null, limit = 20)
                                }
                            }
                            currentType == MediaType.MANGA -> {
                                JikanApiClient.queryAniListMultiple(cleanQuery, isManga = true, subType = null, limit = 20)
                            }
                            currentType == MediaType.ANIME || currentType == MediaType.MOVIE || currentType == MediaType.SHOW -> {
                                JikanApiClient.queryAniListMultiple(cleanQuery, isManga = false, subType = null, limit = 20)
                            }
                            else -> {
                                if (currentType.isReadType) {
                                    JikanApiClient.queryAniListMultiple(cleanQuery, isManga = true, subType = null, limit = 20)
                                } else {
                                    JikanApiClient.queryAniListMultiple(cleanQuery, isManga = false, subType = null, limit = 20)
                                }
                            }
                        }
                        val items = res.getOrDefault(emptyList())
                        _syncState.update {
                            it.copy(
                                isSearching = false,
                                malResults = items,
                                musicResults = emptyList(),
                                tmdbResults = emptyList(),
                                gameResults = emptyList(),
                                errorMessage = if (items.isEmpty()) "No matches found on AniList for '$cleanQuery'" else null
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _syncState.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = e.message ?: "An error occurred while searching."
                    )
                }
            }
        }
    }

    private suspend fun searchExternalDbById(
        lookup: ExternalLookupQuery,
        source: ExternalDbSource,
        context: Context?
    ) {
        val idLabel = when (lookup) {
            is ExternalLookupQuery.NumericId -> lookup.id.toString()
            is ExternalLookupQuery.MangaDexId -> lookup.uuid
            is ExternalLookupQuery.Title -> return
        }
        val missing = "No entry found on ${source.displayName} for ID $idLabel"
        fun publish(
            malResults: List<JikanMediaDetails> = emptyList(),
            tmdbResults: List<TmdbSearchResult> = emptyList(),
            gameResults: List<GameSearchResult> = emptyList(),
            errorMessage: String? = null
        ) {
            _syncState.update {
                it.copy(
                    isSearching = false,
                    malResults = malResults,
                    tmdbResults = tmdbResults,
                    gameResults = gameResults,
                    musicResults = emptyList(),
                    errorMessage = errorMessage
                )
            }
        }

        val numericId = (lookup as? ExternalLookupQuery.NumericId)?.id
        when (source) {
            ExternalDbSource.MAL -> {
                if (numericId == null) {
                    publish(errorMessage = missing)
                    return
                }
                val currentType = _uiState.value.mediaType
                val isManga = currentType == MediaType.MANGA ||
                    currentType == MediaType.MANHWA ||
                    currentType == MediaType.BOOK
                val details = JikanApiClient.fetchMediaDetails(
                    malId = numericId,
                    isManga = isManga,
                    title = null
                ).getOrNull()
                publish(
                    malResults = listOfNotNull(details),
                    errorMessage = if (details == null) missing else null
                )
            }
            ExternalDbSource.ANILIST -> {
                if (numericId == null) {
                    publish(errorMessage = missing)
                    return
                }
                val currentType = _uiState.value.mediaType
                val isManga = currentType == MediaType.MANGA ||
                    currentType == MediaType.MANHWA ||
                    currentType == MediaType.BOOK
                val details = JikanApiClient.queryAniListById(
                    aniListId = numericId,
                    isManga = isManga
                ).getOrNull()
                publish(
                    malResults = listOfNotNull(details),
                    errorMessage = if (details == null) missing else null
                )
            }
            ExternalDbSource.TMDB -> {
                if (!TmdbConfig.isConfigured(context)) {
                    publish(errorMessage = "TMDB Read Access Token is not configured. Please add your token in Settings → External Sync Jobs → API Keys.")
                    return
                }
                if (numericId == null) {
                    publish(errorMessage = missing)
                    return
                }
                val isTv = _uiState.value.mediaType == MediaType.SHOW
                val details = TmdbApiClient.fetchMediaDetails(
                    tmdbId = numericId,
                    isTv = isTv,
                    context = context
                ).getOrNull()
                val result = details?.let { media ->
                    TmdbSearchResult(
                        tmdbId = media.tmdbId,
                        title = media.title?.takeIf { it.isNotBlank() } ?: "TMDB #$numericId",
                        originalTitle = media.alternateTitle?.lineSequence()?.firstOrNull()?.trim(),
                        posterUrl = media.posterUrl,
                        backdropUrl = media.backdropUrl,
                        overview = media.synopsis,
                        releaseDate = media.airedStartDate,
                        voteAverage = media.externalScore,
                        isMovie = !isTv,
                        isAdult = media.isAdult,
                        originalLanguage = media.originalLanguage
                    )
                }
                publish(
                    tmdbResults = listOfNotNull(result),
                    errorMessage = if (result == null) missing else null
                )
            }
            ExternalDbSource.MANGADEX -> {
                val uuid = (lookup as? ExternalLookupQuery.MangaDexId)?.uuid
                if (uuid == null) {
                    publish(errorMessage = missing)
                    return
                }
                val details = MangaDexApiClient.fetchMangaDetails(uuid).getOrNull()
                publish(
                    malResults = listOfNotNull(details),
                    errorMessage = if (details == null) missing else null
                )
            }
            ExternalDbSource.IGDB, ExternalDbSource.RAWG -> {
                if (context == null) {
                    publish(errorMessage = "Context required for game search.")
                    return
                }
                if (numericId == null) {
                    publish(errorMessage = missing)
                    return
                }
                val details = GameMetadataManager.getGameDetails(
                    context = context,
                    externalId = numericId.toString(),
                    externalSource = source.shortName
                ).getOrNull()
                val result = details?.let { game ->
                    GameSearchResult(
                        externalId = game.externalId,
                        title = game.title,
                        alternateTitle = game.alternateTitles.joinToString("\n").takeIf { it.isNotBlank() },
                        coverUrl = game.coverUrl,
                        artworkUrl = game.artworkUrl,
                        releaseDateMillis = game.releaseDateMillis,
                        releaseYear = game.releaseYear,
                        platforms = game.platforms,
                        genres = game.genres,
                        developers = game.developers,
                        publishers = game.publishers,
                        score = game.rating,
                        externalSource = game.externalSource,
                        summary = game.summary,
                        collectionId = game.collectionId,
                        collectionName = game.collectionName,
                        completionTimeMinutes = game.completionTimeMinutes,
                        siteUrl = game.siteUrl,
                        isAdult = game.isAdult
                    )
                }
                publish(
                    gameResults = listOfNotNull(result),
                    errorMessage = if (result == null) missing else null
                )
            }
            ExternalDbSource.GOOGLE_BOOKS,
            ExternalDbSource.OPEN_LIBRARY,
            ExternalDbSource.MUSICBRAINZ -> publish(errorMessage = missing)
        }
    }

    fun applySelectedMalResult(item: JikanMediaDetails) {
        _uiState.update { current -> applyMalSelection(current, item, entryId) }
        val sourceLabel = resolveAppliedSourceDisplayName(item.sourceProvider, _syncState.value.selectedSource)
        _syncState.update { it.copy(successMessage = "Applied '${item.title}' from $sourceLabel!") }
    }

    internal fun applyMalSelection(
        current: AddEditUiState,
        item: JikanMediaDetails,
        entryId: Long?
    ): AddEditUiState {
            val isVideo = current.mediaType == MediaType.ANIME || current.mediaType == MediaType.MOVIE || current.mediaType == MediaType.SHOW
            val queryTitle = current.title.trim()
            val cleanedOriginalTitle = TachiyomiResolverManager.stripBracketedSuffixes(queryTitle).takeIf { it.isNotBlank() } ?: queryTitle
            val candidateTitle = item.title?.trim()?.takeIf { it.isNotBlank() }
            val targetTitle = if ((entryId != null && entryId > 0) || current.title.isNotBlank()) current.title else (candidateTitle ?: cleanedOriginalTitle)

            val storedAlts = (listOf(current.alternateTitle) + current.alternateTitles)
                .flatMap { it.split("\n") }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            val allAlts = JikanSyncManager.resolveSyncedAlternateTitles(
                entryTitle = targetTitle,
                currentAlternateTitle = storedAlts.joinToString("\n").takeIf { it.isNotBlank() },
                incomingTitle = item.title,
                incomingAlternateTitle = item.alternateTitle
            )

            // Preserve original Tachiyomi ID in description so future backup reimports match seamlessly
            val originalTachiId = current.externalId?.takeIf {
                !it.isNullOrBlank() && (current.externalSource?.contains("TACHIYOMI", ignoreCase = true) == true || it.startsWith("/"))
            }
            val tachiNoteMarker = if (originalTachiId != null) "[Tachiyomi ID: $originalTachiId]" else null
            val baseDesc = if (current.description.isBlank() && !item.synopsis.isNullOrBlank()) (item.synopsis ?: "") else current.description
            val finalDesc = if (tachiNoteMarker != null && !baseDesc.contains(tachiNoteMarker)) {
                if (baseDesc.isBlank()) tachiNoteMarker else "$baseDesc\n\n$tachiNoteMarker"
            } else baseDesc

            // Align media type if current is generic or incompatible
            val targetMediaType = if (!isVideo && (item.type.equals("TV", ignoreCase = true) || item.type.equals("Movie", ignoreCase = true))) {
                if (item.type.equals("Movie", ignoreCase = true)) MediaType.MOVIE else MediaType.ANIME
            } else if (item.type.equals("Manhwa", ignoreCase = true)) {
                MediaType.MANHWA
            } else if (item.type.equals("Book", ignoreCase = true)) {
                MediaType.BOOK
            } else {
                current.mediaType
            }

            val preferredRef = item.preferredExternalRef()
            val canonProvider = ExternalSources.canonical(item.sourceProvider)
            val externalSrc = preferredRef?.first ?: canonProvider ?: ExternalSources.MAL
            val scoreSrc = item.externalScoreSource?.let { ExternalSources.canonical(it) ?: it } ?: externalSrc

            val resolvedExtId = preferredRef?.second ?: current.externalId

            val isBookSource = targetMediaType == MediaType.BOOK ||
                    item.type.equals("Book", ignoreCase = true) ||
                    canonProvider == ExternalSources.GOOGLE_BOOKS ||
                    canonProvider == ExternalSources.OPEN_LIBRARY

            val hasPages = item.totalPages != null && item.totalPages > 0
            val hasVolumes = item.totalVolumes != null && item.totalVolumes > 0
            val hasChapters = item.totalChapters != null && item.totalChapters > 0

            val resolvedUnit = when {
                hasPages -> TrackingUnit.PAGES
                hasVolumes -> TrackingUnit.VOLUMES
                hasChapters -> TrackingUnit.CHAPTERS
                isBookSource -> TrackingUnit.PAGES
                else -> current.trackingUnit
            }

            val newTotalPages = if (hasPages) (item.totalPages ?: current.totalPages) else current.totalPages
            val newTotalVolumes = if (!isVideo && hasVolumes) (item.totalVolumes ?: current.totalVolumes) else current.totalVolumes
            val newTotalChapters = if (!isVideo && hasChapters) (item.totalChapters ?: current.totalChapters) else current.totalChapters

            val resolvedStartDate = item.airedStartDate ?: current.airedStartDate
            val resolvedEndDate = item.airedEndDate
                ?: if (isBookSource || item.isAiring == false) resolvedStartDate
                else current.airedEndDate

            val appliedTags = if (!item.tags.isNullOrBlank()) item.tags else current.tags
            return current.copy(
                title = targetTitle,
                alternateTitle = allAlts.joinToString("\n").ifBlank { current.alternateTitle },
                alternateTitles = allAlts,
                creator = item.authors?.takeIf { it.isNotBlank() } ?: current.creator,
                mediaType = targetMediaType,
                coverImageUri = item.posterUrl ?: current.coverImageUri,
                externalId = resolvedExtId,
                externalSource = externalSrc,
                externalScore = item.externalScore ?: current.externalScore,
                externalScoreSource = scoreSrc,
                description = finalDesc,
                tags = appliedTags,
                isAdult = JikanSyncManager.resolvedIsAdult(item.isAdult, appliedTags, targetMediaType),
                airedStartDate = resolvedStartDate,
                airedEndDate = resolvedEndDate,
                isAiring = if (isBookSource) false else (item.isAiring ?: current.isAiring),
                totalEpisodes = if (isVideo && item.totalEpisodes != null && item.totalEpisodes > 0 && current.totalEpisodes == 0) item.totalEpisodes else current.totalEpisodes,
                episodeLengthMinutes = if (isVideo && item.durationMinutes != null && item.durationMinutes > 0 && (current.episodeLengthMinutes == null || current.episodeLengthMinutes == 0)) item.durationMinutes else current.episodeLengthMinutes,
                durationMinutes = if (current.mediaType == MediaType.MOVIE && item.durationMinutes != null && item.durationMinutes > 0 && (current.durationMinutes == null || current.durationMinutes == 0)) item.durationMinutes else current.durationMinutes,
                totalChapters = newTotalChapters,
                airedChapters = if (!isVideo && item.airedChapters != null && item.airedChapters > 0 && current.airedChapters == 0) item.airedChapters else current.airedChapters,
                totalVolumes = newTotalVolumes,
                totalPages = newTotalPages,
                originalLanguage = item.originalLanguage ?: current.originalLanguage,
                trackingUnit = resolvedUnit
            )
    }

    fun applySelectedTmdbResult(item: TmdbSearchResult, context: Context? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val tmdbId = item.tmdbId
            val fullDetails = if (item.isMovie) {
                TmdbApiClient.fetchMovieDetails(tmdbId, context).getOrNull()
            } else {
                TmdbApiClient.fetchTvDetails(tmdbId, context).getOrNull()
            }

            withContext(Dispatchers.Main) {
                _uiState.update { current ->
                    applyTmdbSelection(current, item, fullDetails, entryId)
                }
                _syncState.update { it.copy(successMessage = "Applied '${item.title}' from TMDB!") }
            }
        }
    }

    internal fun applyTmdbSelectionToUiState(
        current: AddEditUiState,
        item: TmdbSearchResult,
        fullDetails: TmdbMediaDetails?
    ): AddEditUiState = applyTmdbSelection(current, item, fullDetails, entryId)

    fun applySelectedGameResult(item: GameSearchResult, context: Context? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val fullDetails = if (context != null) {
                GameMetadataManager.getGameDetails(
                    context = context,
                    externalId = item.externalId,
                    externalSource = item.externalSource,
                    title = item.title,
                    alternateTitle = item.alternateTitle,
                    releaseYear = item.releaseYear
                ).getOrNull()
            } else null

            withContext(Dispatchers.Main) {
                _uiState.update { current ->
                    val queryTitle = current.title.trim()
                    val cleanedOriginalTitle = TachiyomiResolverManager.stripBracketedSuffixes(queryTitle).takeIf { it.isNotBlank() } ?: queryTitle
                    val candidateTitle = (fullDetails?.title ?: item.title).trim().takeIf { it.isNotBlank() }
                    val targetTitle = if ((entryId != null && entryId > 0) || current.title.isNotBlank()) current.title else (candidateTitle ?: cleanedOriginalTitle)

                    val candidateAlts = mutableListOf<String>()
                    fullDetails?.alternateTitles?.forEach { line ->
                        val clean = line.trim()
                        if (clean.isNotBlank() && !clean.equals(targetTitle, ignoreCase = true)) {
                            candidateAlts.add(clean)
                        }
                    }
                    if (!item.alternateTitle.isNullOrBlank() && !item.alternateTitle.equals(targetTitle, ignoreCase = true)) {
                        candidateAlts.add(item.alternateTitle.trim())
                    }

                    val currentAlts = (current.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() } + current.alternateTitles
                    val extraAlts = (listOfNotNull(candidateTitle, cleanedOriginalTitle.takeIf { it != targetTitle }))
                        .filter { it.isNotBlank() && !it.equals(targetTitle, ignoreCase = true) }

                    val allAlts = (extraAlts + candidateAlts + currentAlts)
                        .distinct()
                        .filter { !it.equals(targetTitle, ignoreCase = true) }

                    val descWithMeta = fullDetails?.buildDescriptionWithMetadata()
                        ?: buildGameDescriptionWithMetadata(item.summary, item.developers, item.publishers)
                    val baseDesc = if (current.description.isBlank() && descWithMeta.isNotBlank()) {
                        descWithMeta
                    } else current.description

                    // Platforms
                    val remotePlatforms = (fullDetails?.platforms?.takeIf { it.isNotEmpty() } ?: item.platforms)
                    val mergedPlatforms = if (current.gamePlatforms.isBlank()) {
                        MediaEntry.formatGamePlatforms(remotePlatforms) ?: ""
                    } else {
                        val curList = MediaEntry.parseGamePlatforms(current.gamePlatforms).toMutableList()
                        remotePlatforms.forEach { p ->
                            if (!curList.any { it.equals(p, ignoreCase = true) }) curList.add(p)
                        }
                        MediaEntry.formatGamePlatforms(curList) ?: ""
                    }

                    val newScore = fullDetails?.rating ?: item.score ?: current.externalScore
                    val canonicalGameSrc = ExternalSources.canonical(item.externalSource, item.externalId) ?: item.externalSource
                    val scoreSrc = (fullDetails?.ratingSource ?: canonicalGameSrc).let { ExternalSources.canonical(it) ?: it }
                    val releaseDate = fullDetails?.releaseDateMillis ?: item.releaseDateMillis ?: current.airedStartDate

                    current.copy(
                        title = targetTitle,
                        alternateTitle = allAlts.joinToString("\n").takeIf { it.isNotBlank() } ?: current.alternateTitle,
                        alternateTitles = allAlts,
                        creator = (fullDetails?.developers?.firstOrNull() ?: item.developers.firstOrNull()) ?: current.creator,
                        mediaType = MediaType.GAME,
                        coverImageUri = fullDetails?.coverUrl ?: item.coverUrl ?: current.coverImageUri,
                        externalId = item.externalId,
                        externalSource = canonicalGameSrc,
                        externalScore = newScore,
                        externalScoreSource = scoreSrc,
                        description = baseDesc,
                        tags = (if (current.tags.isBlank()) {
                            val g = fullDetails?.genres ?: item.genres
                            if (g.isNotEmpty()) g.joinToString(", ") else current.tags
                        } else current.tags) ?: "",
                        isAdult = current.isAdult || (fullDetails?.isAdult == true) || item.isAdult || MediaEntry.hasAdultTag(
                            if (current.tags.isBlank()) (fullDetails?.genres ?: item.genres).joinToString(", ") else current.tags,
                            MediaType.GAME
                        ),
                        airedStartDate = releaseDate,
                        durationMinutes = fullDetails?.completionTimeMinutes ?: item.completionTimeMinutes ?: current.durationMinutes,
                        gamePlatforms = mergedPlatforms,
                        // DEAD-06: metadata sync never discards the user's franchise data
                        isGameFranchise = current.isGameFranchise,
                        gameSeriesEntries = current.gameSeriesEntries
                    )
                }
                val appliedLabel = resolveAppliedSourceDisplayName(item.externalSource, _syncState.value.selectedSource)
                _syncState.update { it.copy(successMessage = "Applied '${item.title}' from $appliedLabel!") }
            }
        }
    }

    fun applySelectedMusicResult(item: MusicSearchResult) {
        _uiState.update { current ->
            val queryTitle = current.title.trim()
            val candidateTitle = item.title.trim()
            val targetTitle = if ((entryId != null && entryId > 0) || current.title.isNotBlank()) current.title else candidateTitle.ifBlank { queryTitle }
            val currentAlts = (current.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() } + current.alternateTitles
            val extraAlts = if (candidateTitle.isNotBlank() && !candidateTitle.equals(targetTitle, ignoreCase = true)) {
                listOf(candidateTitle)
            } else emptyList()
            val allAlts = (extraAlts + currentAlts).distinct().filter { !it.equals(targetTitle, ignoreCase = true) }

            current.copy(
                title = targetTitle,
                alternateTitle = allAlts.joinToString("\n").takeIf { it.isNotBlank() } ?: current.alternateTitle,
                alternateTitles = allAlts,
                creator = item.artist.takeIf { it.isNotBlank() } ?: current.creator,
                movieSeriesName = item.albumName?.takeIf { it.isNotBlank() } ?: current.movieSeriesName,
                movieSeriesNumber = item.trackNumber ?: current.movieSeriesNumber,
                musicAlbumId = item.musicAlbumId ?: current.musicAlbumId,
                durationMinutes = item.durationSeconds ?: current.durationMinutes,
                coverImageUri = item.coverUrl?.takeIf { it.isNotBlank() } ?: current.coverImageUri,
                externalId = item.externalId,
                externalSource = item.externalSource,
                tags = if (current.tags.isBlank() && item.genres.isNotEmpty()) item.genres.joinToString(", ") else current.tags,
                airedStartDate = item.releaseDateMillis ?: current.airedStartDate,
                mediaType = MediaType.MUSIC
            )
        }
        val appliedLabel = resolveAppliedSourceDisplayName(item.externalSource, _syncState.value.selectedSource)
        _syncState.update { it.copy(successMessage = "Applied '${item.title}' from $appliedLabel!") }
    }

    fun clearSyncMessage() {
        _syncState.update { it.copy(successMessage = null) }
    }

    companion object {
        private val MAL_ID_IN_URL = Regex("(?i)myanimelist\\.net/(?:anime|manga)/(\\d+)")
        private val ANILIST_ID_IN_URL = Regex("(?i)anilist\\.co/(?:anime|manga)/(\\d+)")
        private val TMDB_ID_IN_URL = Regex("(?i)themoviedb\\.org/(?:movie|tv)/(\\d+)")

        internal fun parseExternalLookupQuery(raw: String): ExternalLookupQuery {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ExternalLookupQuery.Title(trimmed)
            trimmed.toLongOrNull()?.takeIf { it > 0L }?.let { return ExternalLookupQuery.NumericId(it) }
            JikanSyncManager.extractMangaDexUuid(trimmed)?.let { return ExternalLookupQuery.MangaDexId(it) }
            val fromUrl = MAL_ID_IN_URL.find(trimmed)
                ?: ANILIST_ID_IN_URL.find(trimmed)
                ?: TMDB_ID_IN_URL.find(trimmed)
            fromUrl?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }?.let {
                return ExternalLookupQuery.NumericId(it)
            }
            return ExternalLookupQuery.Title(trimmed)
        }

        fun malSearchSubTypeFor(mediaType: MediaType): String? = when (mediaType) {
            MediaType.MANHWA -> "manhwa"
            MediaType.BOOK -> "lightnovel"
            else -> null
        }

        fun externalSyncSourcesFor(mediaType: MediaType): List<ExternalDbSource> = when {
            mediaType == MediaType.MUSIC -> listOf(ExternalDbSource.MUSICBRAINZ)
            mediaType == MediaType.GAME -> listOf(ExternalDbSource.IGDB, ExternalDbSource.RAWG)
            mediaType == MediaType.MANHWA -> listOf(
                ExternalDbSource.MANGADEX,
                ExternalDbSource.ANILIST,
                ExternalDbSource.MAL
            )
            mediaType == MediaType.MANGA -> listOf(
                ExternalDbSource.MAL,
                ExternalDbSource.MANGADEX,
                ExternalDbSource.ANILIST
            )
            mediaType == MediaType.ANIME -> listOf(
                ExternalDbSource.MAL,
                ExternalDbSource.ANILIST,
                ExternalDbSource.TMDB
            )
            mediaType == MediaType.MOVIE || mediaType == MediaType.SHOW -> listOf(
                ExternalDbSource.TMDB
            )
            mediaType == MediaType.BOOK -> listOf(
                ExternalDbSource.GOOGLE_BOOKS,
                ExternalDbSource.OPEN_LIBRARY,
                ExternalDbSource.ANILIST,
                ExternalDbSource.MAL
            )
            mediaType.isReadType -> listOf(
                ExternalDbSource.MANGADEX,
                ExternalDbSource.ANILIST,
                ExternalDbSource.MAL
            )
            else -> listOf(
                ExternalDbSource.MAL,
                ExternalDbSource.ANILIST,
                ExternalDbSource.TMDB
            )
        }

        fun resolveAppliedSourceDisplayName(
            rawProvider: String?,
            selectedSource: ExternalDbSource
        ): String {
            return when (ExternalSources.canonical(rawProvider)) {
                ExternalSources.MAL -> ExternalDbSource.MAL.displayName
                ExternalSources.ANILIST -> ExternalDbSource.ANILIST.displayName
                ExternalSources.MANGADEX -> ExternalDbSource.MANGADEX.displayName
                ExternalSources.TMDB -> ExternalDbSource.TMDB.shortName
                ExternalSources.GOOGLE_BOOKS -> ExternalSources.GOOGLE_BOOKS
                ExternalSources.OPEN_LIBRARY -> ExternalDbSource.OPEN_LIBRARY.displayName
                ExternalSources.IGDB -> ExternalDbSource.IGDB.displayName
                ExternalSources.RAWG -> ExternalDbSource.RAWG.displayName
                ExternalSources.APPLE_MUSIC -> ExternalSources.APPLE_MUSIC
                ExternalSources.MUSICBRAINZ -> ExternalSources.MUSICBRAINZ
                ExternalSources.KITSU -> ExternalSources.KITSU
                else -> rawProvider?.trim()?.takeIf { it.isNotBlank() } ?: selectedSource.displayName
            }
        }

        fun getDefaultSourceForType(
            mediaType: MediaType,
            context: Context? = null,
            isIgdbConfigured: Boolean = GameApiConfig.isIgdbConfigured(context),
            isRawgConfigured: Boolean = GameApiConfig.isRawgConfigured(context)
        ): ExternalDbSource = when {
            mediaType == MediaType.MUSIC -> ExternalDbSource.MUSICBRAINZ
            mediaType == MediaType.GAME -> if (!isIgdbConfigured && isRawgConfigured) {
                ExternalDbSource.RAWG
            } else {
                ExternalDbSource.IGDB
            }
            mediaType == MediaType.MANHWA -> ExternalDbSource.MANGADEX
            mediaType == MediaType.BOOK -> ExternalDbSource.GOOGLE_BOOKS
            mediaType == MediaType.MOVIE || mediaType == MediaType.SHOW -> ExternalDbSource.TMDB
            else -> ExternalDbSource.MAL
        }

        fun todayStartTimestamp(): Long = com.lx.tracklist.util.DateFormats.localTodayAsUtcDateMillis()
    }
}

data class FieldParseResult<T>(
    val value: T?,
    val error: String? = null
) {
    val isValid: Boolean get() = error == null
}

/**
 * Pure input parsers and formatters for Add/Edit text fields so raw typing is preserved until
 * commit (IME Done, focus loss, or Save) and invalid inputs surface clear validation errors.
 */
object AddEditInputParsers {

    private val DURATION_WORDS_REGEX = Regex(
        """^\s*(?:(\d+)\s*(?:h|hr|hrs|hour|hours)\b)?\s*(?:(\d+)\s*(?:m|min|mins|minute|minutes)\b)?\s*(?:(\d+)\s*(?:s|sec|secs|second|seconds)\b)?\s*$"""
    )

    fun parseMusicDurationSeconds(input: String): FieldParseResult<Int?> {
        val clean = input.trim()
        if (clean.isEmpty()) return FieldParseResult(null, null)

        if (clean.contains(':')) {
            val parts = clean.split(':')
            if (parts.size != 2) {
                return FieldParseResult(null, "Use m:ss (e.g. 3:05) or seconds")
            }
            val m = parts[0].trim().toIntOrNull()
            val s = parts[1].trim().toIntOrNull()
            if (m == null || s == null || m < 0) {
                return FieldParseResult(null, "Use m:ss (e.g. 3:05) or seconds")
            }
            if (s !in 0..59) {
                return FieldParseResult(null, "Seconds must be between 0 and 59")
            }
            val total = m * 60 + s
            return FieldParseResult(total.takeIf { it > 0 }, null)
        }

        val secs = clean.toIntOrNull()
        if (secs == null || secs < 0) {
            return FieldParseResult(null, "Enter seconds (e.g. 225) or m:ss (e.g. 3:05)")
        }
        return FieldParseResult(secs.takeIf { it > 0 }, null)
    }

    fun formatMusicDurationSeconds(seconds: Int?): String {
        return if (seconds != null && seconds > 0) MediaEntry.formatMusicDuration(seconds) else ""
    }

    /**
     * Parses watch position input into exact total seconds (`null` when blank or zero).
     * Accepts plain minutes (`15`), `m:ss` (`11:11`, `0:45`), `h:mm:ss` (`1:15:10`),
     * or unit tokens (`1h 15m 20s`, `45s`).
     */
    fun parsePlaybackTimeSeconds(input: String): FieldParseResult<Int?> {
        val clean = input.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return FieldParseResult(null, null)

        if (clean.contains(':')) {
            val parts = clean.split(':')
            return when (parts.size) {
                2 -> {
                    val m = parts[0].trim().toLongOrNull()
                    val s = parts[1].trim().toLongOrNull()
                    if (m == null || s == null || m < 0L) {
                        FieldParseResult(null, "Use minutes, m:ss (e.g. 12:30), or 1h 15m 20s")
                    } else if (s !in 0L..59L) {
                        FieldParseResult(null, "Seconds must be between 0 and 59")
                    } else {
                        val total = m * 60L + s
                        if (total > Int.MAX_VALUE) {
                            FieldParseResult(null, "Watch position is too large")
                        } else {
                            FieldParseResult(total.toInt().takeIf { it > 0 }, null)
                        }
                    }
                }
                3 -> {
                    val h = parts[0].trim().toLongOrNull()
                    val m = parts[1].trim().toLongOrNull()
                    val s = parts[2].trim().toLongOrNull()
                    if (h == null || m == null || s == null || h < 0L) {
                        FieldParseResult(null, "Use minutes, h:mm:ss, or 1h 15m 20s")
                    } else if (m !in 0L..59L || s !in 0L..59L) {
                        FieldParseResult(null, "Minutes and seconds must be 0–59")
                    } else {
                        val total = h * 3600L + m * 60L + s
                        if (total > Int.MAX_VALUE) {
                            FieldParseResult(null, "Watch position is too large")
                        } else {
                            FieldParseResult(total.toInt().takeIf { it > 0 }, null)
                        }
                    }
                }
                else -> FieldParseResult(null, "Use minutes (15), m:ss (12:30), or 1h 15m 20s")
            }
        }

        val wordsMatch = DURATION_WORDS_REGEX.matchEntire(clean)
        if (wordsMatch != null && (
                wordsMatch.groupValues[1].isNotEmpty() ||
                    wordsMatch.groupValues[2].isNotEmpty() ||
                    wordsMatch.groupValues[3].isNotEmpty()
                )
        ) {
            val rawH = wordsMatch.groupValues[1]
            val rawM = wordsMatch.groupValues[2]
            val rawS = wordsMatch.groupValues[3]
            val h = rawH.takeIf { it.isNotEmpty() }?.toLongOrNull()
            val m = rawM.takeIf { it.isNotEmpty() }?.toLongOrNull()
            val s = rawS.takeIf { it.isNotEmpty() }?.toLongOrNull()
            if ((rawH.isNotEmpty() && h == null) ||
                (rawM.isNotEmpty() && m == null) ||
                (rawS.isNotEmpty() && s == null)
            ) {
                return FieldParseResult(null, "Use minutes (15), m:ss (12:30), or 1h 15m 20s")
            }
            if (h != null && m != null && m !in 0L..59L) {
                return FieldParseResult(null, "Minutes must be 0–59 when hours are included")
            }
            if ((h != null || m != null) && s != null && s !in 0L..59L) {
                return FieldParseResult(null, "Seconds must be between 0 and 59")
            }
            val total = (h ?: 0L) * 3600L + (m ?: 0L) * 60L + (s ?: 0L)
            if (total > Int.MAX_VALUE) {
                return FieldParseResult(null, "Watch position is too large")
            }
            return FieldParseResult(total.toInt().takeIf { it > 0 }, null)
        }

        val direct = clean.toLongOrNull()
        if (direct == null || direct < 0L) {
            return FieldParseResult(null, "Use minutes (15), m:ss (12:30), or 1h 15m 20s")
        }
        val total = direct * 60L
        if (total > Int.MAX_VALUE) {
            return FieldParseResult(null, "Watch position is too large")
        }
        return FieldParseResult(total.toInt().takeIf { it > 0 }, null)
    }

    /** Formats watch position in seconds cleanly for editing: whole minutes as `"15"`, with seconds as `"11:11"` or `"1:15:10"`. */
    fun formatPlaybackSeconds(seconds: Int?): String {
        if (seconds == null || seconds <= 0) return ""
        val h = seconds / 3600
        val rem = seconds % 3600
        val m = rem / 60
        val s = rem % 60
        return when {
            s == 0 -> (seconds / 60).toString()
            h > 0 -> "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
            else -> "${seconds / 60}:${s.toString().padStart(2, '0')}"
        }
    }

    fun parseGameHoursToMinutes(input: String): FieldParseResult<Int?> {
        val clean = input.trim().replace(',', '.')
        if (clean.isEmpty()) return FieldParseResult(null, null)

        val hours = clean.toDoubleOrNull()
        if (hours == null || hours.isNaN() || hours.isInfinite() || hours < 0.0) {
            return FieldParseResult(null, "Enter hours ≥ 0 (e.g. 10.5)")
        }
        val mins = (hours * 60.0).roundToInt()
        return FieldParseResult(mins.takeIf { it > 0 }, null)
    }

    fun formatMinutesAsHours(totalMinutes: Int?): String {
        if (totalMinutes == null || totalMinutes <= 0) return ""
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return if (m == 0) h.toString() else String.format(Locale.US, "%.2f", totalMinutes.toDouble() / 60.0).trimEnd('0').trimEnd('.')
    }

    fun externalScoreRangeForSource(scoreSource: String?): ClosedFloatingPointRange<Float> {
        val normalized = scoreSource?.trim()?.lowercase(Locale.US).orEmpty()
        return when {
            normalized == "metacritic" ||
                normalized == "rotten tomatoes" ||
                normalized == "opencritic" -> 0f..100f
            else -> 0f..10f
        }
    }

    fun parseExternalScore(input: String, scoreSource: String?): FieldParseResult<Float?> {
        val clean = input.trim().replace(',', '.')
        if (clean.isEmpty()) return FieldParseResult(null, null)

        val range = externalScoreRangeForSource(scoreSource)
        val maxInt = range.endInclusive.toInt()
        val parsed = clean.toFloatOrNull()
        if (parsed == null || parsed.isNaN() || parsed.isInfinite()) {
            return FieldParseResult(null, "Enter a valid number (0–$maxInt)")
        }
        if (parsed < range.start || parsed > range.endInclusive) {
            return FieldParseResult(null, "Score must be 0–$maxInt for ${scoreSource?.ifBlank { "default" } ?: "default"}")
        }
        return FieldParseResult(parsed, null)
    }

    fun formatEditableScore(score: Float?): String {
        if (score == null || score < 0f) return ""
        return if (score % 1.0f == 0.0f) {
            score.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", score).trimEnd('0').trimEnd('.')
        }
    }
}

/**
 * Builds the [MediaEntry] to persist from the Add/Edit form state [s].
 * When [original] is non-null, preserves all non-form metadata (`createdAt`, `broadcastTime`,
 * `nextAiringEpoch`, `relatedEntriesJson`, `isGameFranchise`, `gameSeriesEntriesJson`,
 * `lastMetadataSyncAt`) via `original.copy(...)`.
 */
fun defaultTrackingUnitFor(mediaType: MediaType): TrackingUnit = when (mediaType) {
    MediaType.GAME -> TrackingUnit.PERCENTAGE
    else -> TrackingUnit.CHAPTERS
}

fun applyCategorySwitch(
    current: AddEditUiState,
    targetMediaType: MediaType,
    targetCustomCategory: String? = null
): AddEditUiState {
    if (current.mediaType == targetMediaType) {
        return current.copy(
            customCategory = targetCustomCategory,
            subCategory = null
        )
    }
    val oldType = current.mediaType
    val nextDurationMinutes = when {
        oldType == MediaType.MOVIE && targetMediaType == MediaType.MUSIC ->
            current.runtimeMinutes?.takeIf { it > 0 }?.let { it * 60 }
        oldType == MediaType.MUSIC && targetMediaType == MediaType.MOVIE ->
            current.trackDurationSeconds?.takeIf { it > 0 }?.let { (it / 60).takeIf { mins -> mins > 0 } }
        else -> null
    }
    val keepWatchFields = targetMediaType == MediaType.ANIME || targetMediaType == MediaType.SHOW
    val keepPlaybackTime = keepWatchFields || targetMediaType == MediaType.MOVIE
    val isGameTarget = targetMediaType == MediaType.GAME
    val isMusicTarget = targetMediaType == MediaType.MUSIC

    return current.copy(
        mediaType = targetMediaType,
        customCategory = targetCustomCategory,
        subCategory = null,
        trackingUnit = defaultTrackingUnitFor(targetMediaType),
        durationMinutes = nextDurationMinutes,
        episodeLengthMinutes = if (keepWatchFields) current.episodeLengthMinutes else null,
        currentTimeSeconds = if (keepPlaybackTime) current.currentTimeSeconds else null,
        seasonNumber = if (targetMediaType == MediaType.SHOW) current.seasonNumber else 1,
        currentSeasons = if (targetMediaType == MediaType.SHOW) current.currentSeasons else 1,
        totalSeasons = if (targetMediaType == MediaType.SHOW) current.totalSeasons else 1,
        seasonEpisodes = if (targetMediaType == MediaType.SHOW) current.seasonEpisodes else emptyList(),
        movieSeriesName = "",
        movieSeriesNumber = null,
        musicAlbumId = if (isMusicTarget) current.musicAlbumId else null,
        gamePlatforms = if (isGameTarget) current.gamePlatforms else "",
        isGameFranchise = if (isGameTarget) current.isGameFranchise else false,
        gameSeriesEntries = if (isGameTarget) current.gameSeriesEntries else emptyList(),
        gameProgressPercent = if (isGameTarget) current.gameProgressPercent else 0,
        customUnitLabel = if (isGameTarget) current.customUnitLabel else "",
        customUnitCurrent = if (isGameTarget) current.customUnitCurrent else 0.0,
        customUnitTotal = if (isGameTarget) current.customUnitTotal else null
    )
}

fun describeCategorySwitchChanges(
    current: AddEditUiState,
    targetMediaType: MediaType
): List<String> = buildList {
    if (!current.subCategory.isNullOrBlank()) {
        add("Subcategory (${current.subCategory}) will reset")
    }
    val oldType = current.mediaType
    if (oldType == targetMediaType) return@buildList

    val movieRuntime = current.runtimeMinutes?.takeIf { it > 0 }
    val trackSeconds = current.trackDurationSeconds?.takeIf { it > 0 }
    val avgCompletion = current.avgCompletionMinutes?.takeIf { it > 0 }

    when {
        oldType == MediaType.MOVIE && targetMediaType == MediaType.MUSIC && movieRuntime != null ->
            add("Movie runtime ($movieRuntime min) converts to Track Duration (${AddEditInputParsers.formatMusicDurationSeconds(movieRuntime * 60)})")
        oldType == MediaType.MUSIC && targetMediaType == MediaType.MOVIE && trackSeconds != null ->
            add("Track duration (${AddEditInputParsers.formatMusicDurationSeconds(trackSeconds)}) converts to Movie Runtime (${trackSeconds / 60} min)")
        movieRuntime != null ->
            add("Movie runtime will clear")
        trackSeconds != null ->
            add("Track duration will clear")
        avgCompletion != null ->
            add("Avg completion time will clear")
    }

    if (oldType == MediaType.GAME) {
        if (current.gamePlatforms.isNotBlank()) add("Platforms will clear")
        if (current.trackingUnit != defaultTrackingUnitFor(targetMediaType) ||
            current.gameProgressPercent > 0 ||
            current.customUnitCurrent > 0.0 ||
            current.customUnitLabel.isNotBlank()
        ) {
            add("Game tracking unit & progress will reset")
        }
        if (current.isGameFranchise || current.gameSeriesEntries.isNotEmpty()) {
            add("Game franchise data will clear")
        }
    } else if (targetMediaType == MediaType.GAME && current.trackingUnit != TrackingUnit.PERCENTAGE) {
        add("Tracking unit resets to Percentage")
    } else if (oldType.isReadType && current.trackingUnit != defaultTrackingUnitFor(targetMediaType)) {
        add("Tracking unit (${current.trackingUnit.displayName}) resets to ${defaultTrackingUnitFor(targetMediaType).displayName}")
    }

    if (oldType == MediaType.MUSIC && (current.albumName.isNotBlank() || current.trackNumber != null || !current.musicAlbumId.isNullOrBlank())) {
        add("Album name, Track #, and Music album link will clear")
    }
    if (oldType == MediaType.MOVIE && (current.movieSeriesName.isNotBlank() || current.movieSeriesNumber != null)) {
        add("Movie series name & # will clear")
    }
    if (oldType == MediaType.SHOW && (current.seasonEpisodes.isNotEmpty() || current.totalSeasons > 1 || current.currentSeasons > 1)) {
        add("Season breakdown will reset")
    }
    if ((current.currentTimeSeconds ?: 0) > 0 && targetMediaType !in listOf(MediaType.ANIME, MediaType.SHOW, MediaType.MOVIE)) {
        add("Playback position will clear")
    }
}

fun applyEdits(
    original: MediaEntry?,
    s: AddEditUiState,
    activeUserId: Long = s.userId,
    now: Long = System.currentTimeMillis()
): MediaEntry {
    val formattedAltTitle = MediaEntry.formatAlternateTitles(
        if (s.alternateTitles.isNotEmpty()) s.alternateTitles
        else if (s.alternateTitle.isNotBlank()) listOf(s.alternateTitle)
        else emptyList()
    )
    val statusChangedToWatching = original != null &&
        original.status != MediaStatus.WATCHING &&
        s.status == MediaStatus.WATCHING
    val effectiveStartDate = if (statusChangedToWatching && s.startDate == null && !s.startDateClearedByUser) {
        AddEditViewModel.todayStartTimestamp()
    } else {
        s.startDate
    }
    val effectiveUserId = if (s.userId > 0L) s.userId else activeUserId
    val effectiveSeasonEpisodesJson = if (s.mediaType == MediaType.SHOW) {
        val sliced = s.seasonEpisodes.take(s.totalSeasons.coerceAtLeast(1))
        MediaEntry.formatSeasonEpisodes(sliced)
    } else {
        null
    }

    val customCat = s.customCategory?.trim()?.ifBlank { null }
    val subCat = s.subCategory?.trim()?.ifBlank { null }
    val origLang = s.originalLanguage?.trim()?.ifBlank { null }
    val isSingleReleaseDateType = s.mediaType == MediaType.MOVIE || s.mediaType == MediaType.GAME || s.mediaType == MediaType.MUSIC
    val resolvedAiredEndDate = if (isSingleReleaseDateType) null else s.airedEndDate
    val resolvedIsAiring = if (isSingleReleaseDateType) false else s.isAiring
    val extId = s.externalId.trim().ifBlank { null }
    val rawExtSrc = s.externalSource.trim().ifBlank { null }
    val extSrc = rawExtSrc?.let { ExternalSources.canonical(it, extId) ?: it }
    val rawScoreSrc = s.externalScoreSource.trim().ifBlank { null }
    val extScoreSrc = rawScoreSrc?.let { ExternalSources.canonical(it) ?: it }
    val coverUri = s.coverImageUri.trim().ifBlank { null }
    val desc = s.description.trim().ifBlank { null }
    val comments = s.userComments.trim().ifBlank { null }
    val tagsVal = s.tags.trim().ifBlank { null }
    val curSeasons = s.currentSeasons.coerceAtLeast(1)
    val totSeasons = s.totalSeasons.coerceAtLeast(1)
    val curTimeSeconds = if (s.mediaType == MediaType.ANIME || s.mediaType == MediaType.SHOW || s.mediaType == MediaType.MOVIE) {
        s.currentTimeSeconds?.takeIf { it > 0 }
    } else {
        null
    }
    val curTime = curTimeSeconds?.let { (it / 60).takeIf { mins -> mins > 0 } }
    val movSeriesName = s.movieSeriesName.trim().ifBlank { null }
    val creatorVal = s.creator.trim().ifBlank { null }
    val albumId = s.musicAlbumId?.trim()?.ifBlank { null }
    val platforms = s.gamePlatforms.trim().ifBlank { null }
    val gamePct = s.gameProgressPercent.coerceIn(0, 100)
    val unitLabel = s.customUnitLabel.trim().ifBlank { null }
    val unitCur = s.customUnitCurrent.coerceAtLeast(0.0)
    val unitTotal = s.customUnitTotal?.takeIf { it > 0.0 } ?: 0.0
    val effectiveTrackingUnit = TrackingUnit.sanitizeForMediaType(s.trackingUnit, s.mediaType)

    return original?.copy(
        userId = effectiveUserId,
        title = s.title.trim(),
        alternateTitle = formattedAltTitle,
        mediaType = s.mediaType,
        customCategory = customCat,
        subCategory = subCat,
        originalLanguage = origLang,
        status = s.status,
        score = s.score?.takeIf { it in 1..10 },
        externalScore = s.externalScore,
        externalScoreSource = extScoreSrc,
        priority = s.priority,
        coverImageUri = coverUri,
        isFavorite = s.isFavorite,
        isAdult = s.isAdult,
        isExternallyTracked = s.isExternallyTracked,
        rewatchCount = s.rewatchCount,
        isRewatching = s.isRewatching,
        externalId = extId,
        externalSource = extSrc,
        description = desc,
        userComments = comments,
        tags = tagsVal,
        startDate = effectiveStartDate,
        finishDate = s.finishDate,
        airedStartDate = s.airedStartDate,
        airedEndDate = resolvedAiredEndDate,
        currentEpisodes = s.currentEpisodes,
        totalEpisodes = s.totalEpisodes,
        airedEpisodes = s.airedEpisodes,
        seasonNumber = s.seasonNumber,
        currentSeasons = curSeasons,
        totalSeasons = totSeasons,
        seasonEpisodesJson = effectiveSeasonEpisodesJson,
        episodeLengthMinutes = s.episodeLengthMinutes,
        currentTimeMinutes = curTime,
        currentTimeSeconds = curTimeSeconds,
        isAiring = resolvedIsAiring,
        trackingUnit = effectiveTrackingUnit,
        currentVolumes = s.currentVolumes,
        totalVolumes = s.totalVolumes,
        currentChapters = s.currentChapters,
        totalChapters = s.totalChapters,
        airedChapters = s.airedChapters,
        currentPages = s.currentPages,
        totalPages = s.totalPages,
        movieSeriesName = movSeriesName,
        movieSeriesNumber = s.movieSeriesNumber,
        durationMinutes = s.durationMinutes,
        creator = creatorVal,
        musicAlbumId = albumId,
        gamePlatforms = platforms,
        gameProgressPercent = gamePct,
        customUnitLabel = unitLabel,
        customUnitCurrent = unitCur,
        customUnitTotal = unitTotal,
        updatedAt = now
    ) ?: MediaEntry(
        id = s.id,
        userId = effectiveUserId,
        title = s.title.trim(),
        alternateTitle = formattedAltTitle,
        mediaType = s.mediaType,
        customCategory = customCat,
        subCategory = subCat,
        originalLanguage = origLang,
        status = s.status,
        score = s.score?.takeIf { it in 1..10 },
        externalScore = s.externalScore,
        externalScoreSource = extScoreSrc,
        priority = s.priority,
        coverImageUri = coverUri,
        isFavorite = s.isFavorite,
        isAdult = s.isAdult,
        isExternallyTracked = s.isExternallyTracked,
        rewatchCount = s.rewatchCount,
        isRewatching = s.isRewatching,
        externalId = extId,
        externalSource = extSrc,
        description = desc,
        userComments = comments,
        tags = tagsVal,
        startDate = effectiveStartDate,
        finishDate = s.finishDate,
        airedStartDate = s.airedStartDate,
        airedEndDate = resolvedAiredEndDate,
        currentEpisodes = s.currentEpisodes,
        totalEpisodes = s.totalEpisodes,
        airedEpisodes = s.airedEpisodes,
        seasonNumber = s.seasonNumber,
        currentSeasons = curSeasons,
        totalSeasons = totSeasons,
        seasonEpisodesJson = effectiveSeasonEpisodesJson,
        episodeLengthMinutes = s.episodeLengthMinutes,
        currentTimeMinutes = curTime,
        currentTimeSeconds = curTimeSeconds,
        isAiring = resolvedIsAiring,
        trackingUnit = effectiveTrackingUnit,
        currentVolumes = s.currentVolumes,
        totalVolumes = s.totalVolumes,
        currentChapters = s.currentChapters,
        totalChapters = s.totalChapters,
        airedChapters = s.airedChapters,
        currentPages = s.currentPages,
        totalPages = s.totalPages,
        movieSeriesName = movSeriesName,
        movieSeriesNumber = s.movieSeriesNumber,
        durationMinutes = s.durationMinutes,
        creator = creatorVal,
        musicAlbumId = albumId,
        gamePlatforms = platforms,
        isGameFranchise = false,
        gameSeriesEntriesJson = null,
        gameProgressPercent = gamePct,
        customUnitLabel = unitLabel,
        customUnitCurrent = unitCur,
        customUnitTotal = unitTotal,
        updatedAt = now
    )
}

internal fun applyTmdbSelection(
    current: AddEditUiState,
    item: TmdbSearchResult,
    fullDetails: TmdbMediaDetails?,
    entryId: Long? = null
): AddEditUiState {
    val isMovie = item.isMovie
    val queryTitle = current.title.trim()
    val cleanedOriginalTitle = TachiyomiResolverManager.stripBracketedSuffixes(queryTitle).takeIf { it.isNotBlank() } ?: queryTitle
    val candidateTitle = (fullDetails?.title ?: item.title).trim().takeIf { it.isNotBlank() }
    val targetTitle = if ((entryId != null && entryId > 0) || current.title.isNotBlank()) current.title else (candidateTitle ?: cleanedOriginalTitle)

    val candidateAlts = mutableListOf<String>()
    fullDetails?.alternateTitle?.split("\n")?.forEach { line ->
        val clean = line.trim()
        if (clean.isNotBlank() && !clean.equals(targetTitle, ignoreCase = true)) {
            candidateAlts.add(clean)
        }
    }
    if (!item.originalTitle.isNullOrBlank() && !item.originalTitle.equals(targetTitle, ignoreCase = true)) {
        candidateAlts.add(item.originalTitle.trim())
    }

    val currentAlts = (current.alternateTitle?.split("\n") ?: emptyList()).map { it.trim() }.filter { it.isNotBlank() } + current.alternateTitles
    val extraAlts = (listOfNotNull(candidateTitle, cleanedOriginalTitle.takeIf { it != targetTitle }))
        .filter { it.isNotBlank() && !it.equals(targetTitle, ignoreCase = true) }

    val allAlts = (extraAlts + candidateAlts + currentAlts)
        .distinct()
        .filter { !it.equals(targetTitle, ignoreCase = true) }

    // Only re-type between MOVIE and SHOW; applying TMDB metadata to ANIME keeps MediaType.ANIME.
    val targetMediaType = if (current.mediaType == MediaType.MOVIE || current.mediaType == MediaType.SHOW) {
        if (isMovie) MediaType.MOVIE else MediaType.SHOW
    } else {
        current.mediaType
    }
    val descWithMeta = fullDetails?.buildDescriptionWithMetadata() ?: item.overview
    val baseDesc = if (current.description.isBlank() && !descWithMeta.isNullOrBlank()) {
        descWithMeta
    } else current.description

    val duration = if (isMovie) {
        if (fullDetails?.durationMinutes != null && fullDetails.durationMinutes > 0) fullDetails.durationMinutes else current.durationMinutes
    } else current.durationMinutes

    val epLength = if (!isMovie || targetMediaType == MediaType.ANIME) {
        if (fullDetails?.durationMinutes != null && fullDetails.durationMinutes > 0) fullDetails.durationMinutes else current.episodeLengthMinutes
    } else current.episodeLengthMinutes

    val (pairedTmdbScore, pairedTmdbScoreSrc) = com.lx.tracklist.data.remote.SyncJobReadiness.resolveScorePair(
        existingScore = current.externalScore,
        existingScoreSource = current.externalScoreSource,
        incomingScore = fullDetails?.externalScore ?: item.voteAverage,
        incomingScoreSource = ExternalSources.TMDB,
        forceRefresh = true
    )

    return current.copy(
        title = targetTitle,
        alternateTitle = allAlts.joinToString("\n").takeIf { it.isNotBlank() } ?: current.alternateTitle,
        alternateTitles = allAlts,
        creator = fullDetails?.resolveCreatorFor(!isMovie) ?: current.creator,
        mediaType = targetMediaType,
        coverImageUri = fullDetails?.posterUrl ?: item.posterUrl ?: item.backdropUrl ?: current.coverImageUri,
        externalId = item.tmdbId.toString(),
        externalSource = ExternalSources.TMDB,
        externalScore = pairedTmdbScore,
        externalScoreSource = pairedTmdbScoreSrc ?: "",
        description = baseDesc,
        tags = (if (current.tags.isBlank() && !fullDetails?.tags.isNullOrBlank()) fullDetails?.tags else current.tags) ?: "",
        isAdult = current.isAdult || (fullDetails?.isAdult == true) || item.isAdult || MediaEntry.hasAdultTag(
            if (current.tags.isBlank() && !fullDetails?.tags.isNullOrBlank()) fullDetails?.tags else current.tags,
            targetMediaType
        ),
        airedStartDate = fullDetails?.airedStartDate ?: item.releaseDate ?: current.airedStartDate,
        airedEndDate = if (targetMediaType == MediaType.MOVIE) null else (fullDetails?.airedEndDate ?: current.airedEndDate),
        isAiring = if (targetMediaType == MediaType.MOVIE) false else (fullDetails?.isAiring ?: current.isAiring),
        durationMinutes = duration,
        episodeLengthMinutes = epLength,
        totalEpisodes = if (!isMovie && fullDetails?.totalEpisodes != null && fullDetails.totalEpisodes > 0 && (current.totalEpisodes == 0 || ((fullDetails.totalSeasons ?: 0) > 1 && current.totalEpisodes <= 1))) fullDetails.totalEpisodes else current.totalEpisodes,
        totalSeasons = if (targetMediaType == MediaType.SHOW && fullDetails?.totalSeasons != null && fullDetails.totalSeasons > 0 && current.totalSeasons <= 1) fullDetails.totalSeasons else current.totalSeasons,
        originalLanguage = fullDetails?.originalLanguage ?: item.originalLanguage ?: current.originalLanguage,
        seasonEpisodes = if (targetMediaType == MediaType.SHOW && !fullDetails?.seasonEpisodes.isNullOrEmpty() && current.seasonEpisodes.all { it <= 0 }) {
            fullDetails.seasonEpisodes.orEmpty()
        } else current.seasonEpisodes
    )
}

class AddEditViewModelFactory(
    private val repository: MediaRepository,
    private val entryId: Long?,
    private val initialMediaType: MediaType? = null,
    private val initialCustomCategory: String? = null,
    private val initialSubCategory: String? = null,
    private val initialStatus: MediaStatus? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AddEditViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AddEditViewModel(
                repository = repository,
                entryId = entryId,
                initialMediaType = initialMediaType,
                initialCustomCategory = initialCustomCategory,
                initialSubCategory = initialSubCategory,
                initialStatus = initialStatus
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
