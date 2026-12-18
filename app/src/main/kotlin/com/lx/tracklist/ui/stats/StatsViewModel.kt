package com.lx.tracklist.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.effectiveMediaType
import com.lx.tracklist.data.model.isValidScore
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class ScoreDistributionData(
    val categoryName: String,
    val scoredCount: Int,
    val meanScore: Double,
    val distribution: Map<Int, Int>, // score (1..10) -> count
    val maxFrequency: Int,
    val totalCategoryEntries: Int
)

data class CategoryStatSummary(
    val categoryKey: String,
    val displayName: String,
    val isAll: Boolean = false,
    val isVideo: Boolean,
    val isMovie: Boolean = false,
    val isShow: Boolean = false,
    val isGame: Boolean = false,
    val isMusic: Boolean = false,
    val isSoftware: Boolean = false,
    val daysSpent: Double,
    val daysRemaining: Double = 0.0,
    val meanScore: Double,
    val scoredCount: Int,
    val totalEntries: Int,
    val rewatchedCount: Int,
    val statusCounts: Map<MediaStatus, Int>,
    val episodesCount: Int,
    val chaptersCount: Int,
    val volumesCount: Int,
    val pagesCount: Int = 0,
    val seasonsCount: Int = 0,
    val moviesWatchedCount: Int = 0,
    val tracksListenedCount: Int = 0,
    val hoursPlayed: Double = 0.0,
    val listeningHours: Double = 0.0,
    val hoursUsed: Double = 0.0,
    val favoritesCount: Int
) {
    fun getStatusLabel(status: MediaStatus): String {
        if (isAll) return status.getNeutralLabel()
        val representativeType = when {
            isSoftware -> MediaType.SOFTWARE
            isMusic -> MediaType.MUSIC
            isGame -> MediaType.GAME
            isVideo -> MediaType.ANIME
            else -> MediaType.MANGA
        }
        return status.getDisplayLabel(representativeType)
    }
}

const val STATS_CUSTOM_KEY_PREFIX = "custom:"

/** Builds a non-colliding Stats chip key for a custom category. */
fun customStatsKey(name: String): String = "$STATS_CUSTOM_KEY_PREFIX$name"

internal fun parseCustomStatsName(categoryKey: String?): String? =
    categoryKey?.takeIf { it.startsWith(STATS_CUSTOM_KEY_PREFIX) }
        ?.removePrefix(STATS_CUSTOM_KEY_PREFIX)

private fun findStandardMediaType(categoryKey: String?): MediaType? {
    if (categoryKey.isNullOrBlank() || categoryKey.startsWith(STATS_CUSTOM_KEY_PREFIX)) return null
    return MediaType.entries.firstOrNull { it.name.equals(categoryKey, ignoreCase = true) }
}

fun belongsToBuiltInCategoryBucket(
    entry: MediaEntry,
    targetType: MediaType,
    activeCustomNamesLower: Set<String>
): Boolean {
    if (entry.mediaType != targetType) return false
    val customName = entry.customCategory?.trim()?.takeIf { it.isNotEmpty() } ?: return true
    return customName.lowercase() !in activeCustomNamesLower
}

internal fun computeSoftwareHoursUsed(entries: List<MediaEntry>): Double =
    entries.filter { it.mediaType == MediaType.SOFTWARE }
        .sumOf { it.calculateSpentTimeMinutes() } / 60.0

internal fun summaryFor(
    mediaType: MediaType,
    entries: List<MediaEntry> = emptyList()
): CategoryStatSummary = calculateCategoryStatSummary(entries, mediaType.name, emptyList())

fun calculateBuiltInCategoryCounts(
    entries: List<MediaEntry>,
    customCategories: List<CustomCategory>
): Map<MediaType, Int> {
    val activeCustomNamesLower = customCategories.map { it.name.trim().lowercase() }.toSet()
    return MediaType.entries.associateWith { cat ->
        entries.count { belongsToBuiltInCategoryBucket(it, cat, activeCustomNamesLower) }
    }
}

fun countEntriesForCustomCategory(
    entries: List<MediaEntry>,
    customCategoryName: String
): Int {
    val cleanTarget = customCategoryName.trim()
    return entries.count {
        it.customCategory?.trim()?.equals(cleanTarget, ignoreCase = true) == true
    }
}

fun calculateCategoryStatSummary(
    entries: List<MediaEntry>,
    categoryKey: String,
    customCategories: List<CustomCategory>
): CategoryStatSummary {
    val explicitCustomName = parseCustomStatsName(categoryKey)
    val standardType = findStandardMediaType(categoryKey)
    val isAll = categoryKey.equals("ALL", ignoreCase = true)
    val activeCustomNamesLower = customCategories.map { it.name.trim().lowercase() }.toSet()

    val filteredEntries = when {
        isAll -> entries
        explicitCustomName != null -> {
            val cleanCustom = explicitCustomName.trim()
            entries.filter { it.customCategory?.trim()?.equals(cleanCustom, ignoreCase = true) == true }
        }
        standardType != null -> {
            entries.filter { belongsToBuiltInCategoryBucket(it, standardType, activeCustomNamesLower) }
        }
        else -> {
            val cleanKey = categoryKey.trim()
            entries.filter { it.customCategory?.trim()?.equals(cleanKey, ignoreCase = true) == true }
        }
    }

    val total = filteredEntries.size
    val statusMap = MediaStatus.entries.associateWith { st ->
        filteredEntries.count { it.status == st }
    }

    val scored = filteredEntries.filter { it.score.isValidScore() }
    val mean = if (scored.isNotEmpty()) scored.map { it.score!! }.average() else 0.0

    val rewatch = filteredEntries.sumOf { it.rewatchCount }
    val episodes = filteredEntries
        .filter { it.mediaType == MediaType.ANIME || it.mediaType == MediaType.SHOW }
        .sumOf { it.totalConsumedEpisodes() }
    val chapters = filteredEntries
        .filter { it.mediaType == MediaType.MANGA || it.mediaType == MediaType.MANHWA || it.mediaType == MediaType.BOOK }
        .sumOf { it.totalConsumedChapters() }
    val volumes = filteredEntries
        .filter { it.mediaType == MediaType.MANGA || it.mediaType == MediaType.MANHWA || it.mediaType == MediaType.BOOK }
        .sumOf { it.totalConsumedVolumes() }
    val pages = filteredEntries
        .filter { it.mediaType == MediaType.MANGA || it.mediaType == MediaType.MANHWA || it.mediaType == MediaType.BOOK }
        .sumOf { it.totalConsumedPages() }
    val seasons = filteredEntries
        .filter { it.mediaType == MediaType.SHOW }
        .sumOf { it.currentSeasons.coerceAtLeast(0) }
    val moviesWatched = filteredEntries
        .filter { it.mediaType == MediaType.MOVIE }
        .sumOf { it.totalConsumedCycles() }
    val tracksListened = filteredEntries
        .filter { it.mediaType == MediaType.MUSIC }
        .sumOf { it.totalConsumedCycles() }
    val hoursPlayed = filteredEntries
        .filter { it.mediaType == MediaType.GAME }
        .sumOf { it.calculateSpentTimeMinutes() } / 60.0
    val listeningHours = filteredEntries
        .filter { it.mediaType == MediaType.MUSIC }
        .sumOf { it.calculateSpentTimeMinutes() } / 60.0
    val hoursUsed = computeSoftwareHoursUsed(filteredEntries)
    val favs = filteredEntries.count { it.isFavorite }

    val customNameLookup = explicitCustomName ?: if (standardType == null && !isAll) categoryKey else null
    val customCategory = customNameLookup?.let { name ->
        customCategories.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
    val customEffectiveType = customCategory?.effectiveMediaType()

    val isVideo = when {
        isAll -> episodes >= chapters
        customNameLookup != null -> {
            if (customEffectiveType != null) {
                customEffectiveType == MediaType.ANIME || customEffectiveType == MediaType.SHOW || customEffectiveType == MediaType.MOVIE
            } else {
                customCategory?.isWatchType ?: true
            }
        }
        standardType != null -> standardType == MediaType.ANIME || standardType == MediaType.SHOW || standardType == MediaType.MOVIE
        else -> true
    }

    val isGame = when {
        isAll -> false
        customNameLookup != null -> {
            customEffectiveType == MediaType.GAME ||
                (customEffectiveType == null && (customNameLookup.equals(MediaType.GAME.name, ignoreCase = true) || customNameLookup.equals("Games", ignoreCase = true)))
        }
        standardType != null -> standardType == MediaType.GAME
        else -> false
    }

    val isMusic = when {
        isAll -> false
        customNameLookup != null -> {
            customEffectiveType == MediaType.MUSIC ||
                (customEffectiveType == null && customNameLookup.equals(MediaType.MUSIC.name, ignoreCase = true))
        }
        standardType != null -> standardType == MediaType.MUSIC
        else -> false
    }

    val isSoftware = when {
        isAll -> false
        customNameLookup != null -> {
            customEffectiveType == MediaType.SOFTWARE ||
                (customEffectiveType == null && customNameLookup.equals(MediaType.SOFTWARE.name, ignoreCase = true))
        }
        standardType != null -> standardType == MediaType.SOFTWARE
        else -> false
    }

    val isMovie = when {
        standardType != null -> standardType == MediaType.MOVIE
        customCategory != null -> customCategory.effectiveMediaType() == MediaType.MOVIE
        else -> false
    }

    val isShow = when {
        standardType != null -> standardType == MediaType.SHOW
        customCategory != null -> customCategory.effectiveMediaType() == MediaType.SHOW
        else -> false
    }

    var totalMinutes = 0.0
    var remainingMinutes = 0.0

    filteredEntries.forEach { entry ->
        totalMinutes += entry.calculateSpentTimeMinutes()
        remainingMinutes += entry.calculateRemainingTimeMinutes()
    }
    val days = totalMinutes / 1440.0
    val daysRem = remainingMinutes / 1440.0

    val displayName = when {
        isAll -> "All Categories"
        customNameLookup != null -> customCategory?.name ?: customNameLookup
        standardType != null -> standardType.displayName
        else -> categoryKey
    }

    return CategoryStatSummary(
        categoryKey = categoryKey,
        displayName = displayName,
        isAll = isAll,
        isVideo = isVideo,
        isMovie = isMovie,
        isShow = isShow,
        isGame = isGame,
        isMusic = isMusic,
        isSoftware = isSoftware,
        daysSpent = days,
        daysRemaining = daysRem,
        meanScore = mean,
        scoredCount = scored.size,
        totalEntries = total,
        rewatchedCount = rewatch,
        statusCounts = statusMap,
        episodesCount = episodes,
        chaptersCount = chapters,
        volumesCount = volumes,
        pagesCount = pages,
        seasonsCount = seasons,
        moviesWatchedCount = moviesWatched,
        tracksListenedCount = tracksListened,
        hoursPlayed = hoursPlayed,
        listeningHours = listeningHours,
        hoursUsed = hoursUsed,
        favoritesCount = favs
    )
}

fun calculateScoreDistribution(
    entries: List<MediaEntry>,
    categoryKey: String? = null,
    completedOnly: Boolean = false
): ScoreDistributionData {
    val explicitCustomName = parseCustomStatsName(categoryKey)
    val standardType = findStandardMediaType(categoryKey)
    val isAll = categoryKey == null || categoryKey.equals("ALL", ignoreCase = true)

    val categoryFiltered = when {
        isAll -> entries
        explicitCustomName != null -> {
            entries.filter { entry ->
                entry.customCategory != null && entry.customCategory.equals(explicitCustomName, ignoreCase = true)
            }
        }
        standardType != null -> {
            entries.filter { entry ->
                entry.mediaType == standardType && entry.customCategory == null
            }
        }
        else -> {
            entries.filter { entry ->
                entry.customCategory != null && entry.customCategory.equals(categoryKey, ignoreCase = true)
            }
        }
    }

    val targetEntries = if (completedOnly) {
        categoryFiltered.filter { it.status == MediaStatus.COMPLETED }
    } else {
        categoryFiltered
    }

    val scored = targetEntries.filter { it.score.isValidScore() }
    val scoredCount = scored.size
    val mean = if (scoredCount > 0) scored.map { it.score!! }.average() else 0.0

    val dist = (1..10).associateWith { 0 }.toMutableMap()
    scored.forEach { entry ->
        val s = entry.score!!
        dist[s] = (dist[s] ?: 0) + 1
    }

    val maxFreq = dist.values.maxOrNull() ?: 0

    return ScoreDistributionData(
        categoryName = explicitCustomName ?: categoryKey ?: "All",
        scoredCount = scoredCount,
        meanScore = mean,
        distribution = dist,
        maxFrequency = maxFreq,
        totalCategoryEntries = targetEntries.size
    )
}

fun getScoreLabel(score: Int): String = when (score) {
    10 -> "Masterpiece"
    9 -> "Great"
    8 -> "Very Good"
    7 -> "Good"
    6 -> "Fine"
    5 -> "Average"
    4 -> "Bad"
    3 -> "Very Bad"
    2 -> "Horrible"
    1 -> "Appalling"
    else -> ""
}

data class StatsUiState(
    val totalEntries: Int = 0,
    val completedCount: Int = 0,
    val averageScore: Double = 0.0,
    val totalFavorites: Int = 0,
    val categoryCounts: Map<MediaType, Int> = emptyMap(),
    val statusCounts: Map<MediaStatus, Int> = emptyMap(),
    val totalEpisodesWatched: Int = 0,
    val totalChaptersRead: Int = 0,
    val totalVolumesRead: Int = 0,
    val totalPagesRead: Int = 0,
    val totalHoursPlayed: Double = 0.0,
    val totalListeningHours: Double = 0.0,
    val totalMoviesWatched: Int = 0,
    val categorySummaries: Map<String, CategoryStatSummary> = emptyMap(),
    val allEntries: List<MediaEntry> = emptyList(),
    val customCategories: List<CustomCategory> = emptyList()
)

internal fun buildCategoryStatSummaries(
    entries: List<MediaEntry>,
    customCategories: List<CustomCategory>
): Map<String, CategoryStatSummary> = buildMap {
    put("ALL", calculateCategoryStatSummary(entries, "ALL", customCategories))
    MediaType.entries.forEach { type ->
        put(type.name, calculateCategoryStatSummary(entries, type.name, customCategories))
    }
    customCategories.forEach { customCat ->
        val key = customStatsKey(customCat.name)
        put(key, calculateCategoryStatSummary(entries, key, customCategories))
    }
}

class StatsViewModel(private val repository: MediaRepository) : ViewModel() {

    val uiState: StateFlow<StatsUiState> = repository.activeUserMediaSnapshot()
        .map { snapshot ->
            val entries = snapshot.entries
            val customCats = snapshot.customCategories
        val total = entries.size
        val completed = entries.count { it.status == MediaStatus.COMPLETED }
        val favs = entries.count { it.isFavorite }

        val scoredEntries = entries.filter { it.score.isValidScore() }
        val avgScore = if (scoredEntries.isNotEmpty()) {
            scoredEntries.map { it.score!! }.average()
        } else 0.0

        val catCounts = calculateBuiltInCategoryCounts(entries, customCats)

        val stCounts = MediaStatus.entries.associateWith { st ->
            entries.count { it.status == st }
        }

        val totalEp = entries
            .filter { it.mediaType == MediaType.ANIME || it.mediaType == MediaType.SHOW }
            .sumOf { it.totalConsumedEpisodes() }
        val totalCh = entries
            .filter { it.mediaType == MediaType.MANGA || it.mediaType == MediaType.MANHWA || it.mediaType == MediaType.BOOK }
            .sumOf { it.totalConsumedChapters() }
        val totalVol = entries
            .filter { it.mediaType == MediaType.MANGA || it.mediaType == MediaType.MANHWA || it.mediaType == MediaType.BOOK }
            .sumOf { it.totalConsumedVolumes() }
        val totalPg = entries
            .filter { it.mediaType == MediaType.MANGA || it.mediaType == MediaType.MANHWA || it.mediaType == MediaType.BOOK }
            .sumOf { it.totalConsumedPages() }
        val totalHrsPlayed = entries
            .filter { it.mediaType == MediaType.GAME }
            .sumOf { it.calculateSpentTimeMinutes() } / 60.0
        val totalListenHrs = entries
            .filter { it.mediaType == MediaType.MUSIC }
            .sumOf { it.calculateSpentTimeMinutes() } / 60.0
        val totalMovies = entries
            .filter { it.mediaType == MediaType.MOVIE }
            .sumOf { it.totalConsumedCycles() }

        val precomputedSummaries = buildCategoryStatSummaries(entries, customCats)

        StatsUiState(
            totalEntries = total,
            completedCount = completed,
            averageScore = avgScore,
            totalFavorites = favs,
            categoryCounts = catCounts,
            statusCounts = stCounts,
            totalEpisodesWatched = totalEp,
            totalChaptersRead = totalCh,
            totalVolumesRead = totalVol,
            totalPagesRead = totalPg,
            totalHoursPlayed = totalHrsPlayed,
            totalListeningHours = totalListenHrs,
            totalMoviesWatched = totalMovies,
            categorySummaries = precomputedSummaries,
            allEntries = entries,
            customCategories = customCats
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StatsUiState()
    )
}

class StatsViewModelFactory(private val repository: MediaRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StatsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return StatsViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
