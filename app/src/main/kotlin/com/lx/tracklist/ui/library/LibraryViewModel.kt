package com.lx.tracklist.ui.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lx.tracklist.data.local.FailedCoverTracker
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.effectiveMediaTypeFor
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.remote.BookSyncManager
import com.lx.tracklist.data.remote.GameSyncManager
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.MusicSyncManager
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncRouter
import com.lx.tracklist.data.remote.TachiyomiResolverManager
import com.lx.tracklist.data.remote.TmdbSyncManager
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.ui.search.GamePlatformRegistry
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Shared sort-label builder used across both [LibrarySortOption] and Home [SortOption] (WRD-07).
 * Computes category-aware FND-02 repeat/time labels or neutral All-category labels.
 */
internal fun resolveSharedSortDisplayLabel(
    sortKey: String,
    defaultDisplayName: String,
    mediaType: com.lx.tracklist.data.model.MediaType?,
    customCategoryTitle: String? = null,
    customCategories: List<com.lx.tracklist.data.model.CustomCategory> = emptyList()
): String {
    val resolvedMediaType = if (customCategoryTitle != null) {
        customCategories.effectiveMediaTypeFor(customCategoryTitle) ?: mediaType
    } else mediaType

    return when (sortKey) {
        "REWATCH_DESC" -> resolvedMediaType?.let { "Most ${it.repeatedLabel()}" } ?: "Most Repeated"
        "TIME_SPENT_DESC" -> resolvedMediaType?.let { "Most Time ${it.consumeVerbPast()}" } ?: "Most Time Spent"
        "TIME_REMAINING_DESC" -> resolvedMediaType?.let { "Most Time to ${it.consumeVerb()}" } ?: "Most Time Remaining"
        else -> defaultDisplayName
    }
}

enum class LibrarySortOption(val displayName: String) {
    RECENTLY_UPDATED("Recently Updated"),
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    SCORE_DESC("Highest Score"),
    SCORE_ASC("Lowest Score"),
    PROGRESS_DESC("Highest Progress"),
    PROGRESS_ASC("Lowest Progress"),
    REWATCH_DESC("Most Repeated"),
    TIME_SPENT_DESC("Most Time Spent"),
    TIME_REMAINING_DESC("Most Time Remaining");

    fun getDisplayLabel(
        mediaType: com.lx.tracklist.data.model.MediaType?,
        customCategoryTitle: String? = null,
        customCategories: List<com.lx.tracklist.data.model.CustomCategory> = emptyList()
    ): String = resolveSharedSortDisplayLabel(
        sortKey = name,
        defaultDisplayName = displayName,
        mediaType = mediaType,
        customCategoryTitle = customCategoryTitle,
        customCategories = customCategories
    )
}

enum class TagSelectionState {
    UNSELECTED,
    INCLUDED,
    EXCLUDED
}

enum class InclusionFilterOption {
    ALL,
    INCLUDE_ONLY,
    EXCLUDE;

    fun next(): InclusionFilterOption = when (this) {
        ALL -> INCLUDE_ONLY
        INCLUDE_ONLY -> EXCLUDE
        EXCLUDE -> ALL
    }
}

enum class AiringFilterOption {
    ALL,
    AIRING_ONLY,
    NYA_ONLY,
    EXCLUDE;

    fun next(): AiringFilterOption = when (this) {
        ALL -> AIRING_ONLY
        AIRING_ONLY -> NYA_ONLY
        NYA_ONLY -> EXCLUDE
        EXCLUDE -> ALL
    }

    fun nextFor(category: MediaType?): AiringFilterOption =
        if (category != null && !category.supportsOngoingAiringFilter()) {
            when (this) {
                ALL, AIRING_ONLY -> NYA_ONLY
                NYA_ONLY -> EXCLUDE
                EXCLUDE -> ALL
            }
        } else {
            next()
        }
}

internal fun MediaType.supportsOngoingAiringFilter(): Boolean =
    this != MediaType.MOVIE && this != MediaType.GAME && this != MediaType.MUSIC

internal data class AiringFilterUiCopy(
    val title: String,
    val subtitle: String,
    val pillLabel: String,
    val badgeLabel: String?
)

internal fun resolveAiringFilterCopy(
    category: MediaType?,
    state: AiringFilterOption
): AiringFilterUiCopy = when (category) {
    MediaType.ANIME, MediaType.SHOW -> when (state) {
        AiringFilterOption.ALL -> AiringFilterUiCopy(
            title = "Airing / Not Yet Aired",
            subtitle = "Tap: Only Airing → Only Not Yet Aired → Finished → Off",
            pillLabel = "",
            badgeLabel = null
        )
        AiringFilterOption.AIRING_ONLY -> AiringFilterUiCopy(
            title = "Airing / Not Yet Aired",
            subtitle = "Showing Only Currently Airing",
            pillLabel = "Only",
            badgeLabel = "+Airing"
        )
        AiringFilterOption.NYA_ONLY -> AiringFilterUiCopy(
            title = "Airing / Not Yet Aired",
            subtitle = "Showing Only Not Yet Aired",
            pillLabel = "NYA",
            badgeLabel = "+NYA"
        )
        AiringFilterOption.EXCLUDE -> AiringFilterUiCopy(
            title = "Airing / Not Yet Aired",
            subtitle = "Showing Only Finished",
            pillLabel = "Finished",
            badgeLabel = "Finished"
        )
    }
    MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> when (state) {
        AiringFilterOption.ALL -> AiringFilterUiCopy(
            title = "Publishing / Not Yet Published",
            subtitle = "Tap: Only Publishing → Only Not Yet Published → Finished → Off",
            pillLabel = "",
            badgeLabel = null
        )
        AiringFilterOption.AIRING_ONLY -> AiringFilterUiCopy(
            title = "Publishing / Not Yet Published",
            subtitle = "Showing Only Currently Publishing",
            pillLabel = "Only",
            badgeLabel = "+Publishing"
        )
        AiringFilterOption.NYA_ONLY -> AiringFilterUiCopy(
            title = "Publishing / Not Yet Published",
            subtitle = "Showing Only Not Yet Published",
            pillLabel = "NYP",
            badgeLabel = "+NYP"
        )
        AiringFilterOption.EXCLUDE -> AiringFilterUiCopy(
            title = "Publishing / Not Yet Published",
            subtitle = "Showing Only Finished",
            pillLabel = "Finished",
            badgeLabel = "Finished"
        )
    }
    MediaType.MOVIE, MediaType.GAME, MediaType.MUSIC -> when (state) {
        AiringFilterOption.ALL -> AiringFilterUiCopy(
            title = "Unreleased / Released",
            subtitle = "Tap: Only Unreleased → Only Released → Off",
            pillLabel = "",
            badgeLabel = null
        )
        AiringFilterOption.AIRING_ONLY -> AiringFilterUiCopy(
            title = "Unreleased / Released",
            subtitle = "Showing Only Ongoing",
            pillLabel = "Only",
            badgeLabel = "+Ongoing"
        )
        AiringFilterOption.NYA_ONLY -> AiringFilterUiCopy(
            title = "Unreleased / Released",
            subtitle = "Showing Only Unreleased",
            pillLabel = "Unreleased",
            badgeLabel = "+Unreleased"
        )
        AiringFilterOption.EXCLUDE -> AiringFilterUiCopy(
            title = "Unreleased / Released",
            subtitle = "Showing Only Released",
            pillLabel = "Released",
            badgeLabel = "Released"
        )
    }
    null -> when (state) {
        AiringFilterOption.ALL -> AiringFilterUiCopy(
            title = "Ongoing / Unreleased",
            subtitle = "Tap: Only Ongoing → Only Unreleased → Finished → Off",
            pillLabel = "",
            badgeLabel = null
        )
        AiringFilterOption.AIRING_ONLY -> AiringFilterUiCopy(
            title = "Ongoing / Unreleased",
            subtitle = "Showing Only Ongoing",
            pillLabel = "Ongoing",
            badgeLabel = "+Ongoing"
        )
        AiringFilterOption.NYA_ONLY -> AiringFilterUiCopy(
            title = "Ongoing / Unreleased",
            subtitle = "Showing Only Unreleased",
            pillLabel = "Unreleased",
            badgeLabel = "+Unreleased"
        )
        AiringFilterOption.EXCLUDE -> AiringFilterUiCopy(
            title = "Ongoing / Unreleased",
            subtitle = "Showing Only Finished",
            pillLabel = "Finished",
            badgeLabel = "Finished"
        )
    }
}

enum class CoverImageFilterOption {
    ALL,
    HAS_COVER,
    BROKEN_COVER,
    NO_COVER;

    fun next(): CoverImageFilterOption = when (this) {
        ALL -> HAS_COVER
        HAS_COVER -> BROKEN_COVER
        BROKEN_COVER -> NO_COVER
        NO_COVER -> ALL
    }
}

data class LibraryUiState(
    val entries: List<MediaEntry> = emptyList(),
    val allUserEntries: List<MediaEntry> = emptyList(),
    val searchQuery: String = "",
    val selectedCategoryFilter: MediaType? = null,
    val selectedCustomCategoryFilter: String? = null,
    val selectedSubCategoryFilter: String? = null,
    val selectedStatusFilter: MediaStatus? = null,
    val minScore: Int? = null,
    val onlyUnrated: Boolean = false,
    val includedTags: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val includedPlatforms: Set<String> = emptySet(),
    val excludedPlatforms: Set<String> = emptySet(),
    val includedLanguages: Set<String> = emptySet(),
    val availableTags: List<String> = emptyList(),
    val tagCounts: Map<String, Int> = emptyMap(),
    val favoritesFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val rewatchingFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val airingFilter: AiringFilterOption = AiringFilterOption.ALL,
    val externalTrackingFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val validExternalIdFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val coverImageFilter: CoverImageFilterOption = CoverImageFilterOption.ALL,
    val selectedSort: LibrarySortOption = LibrarySortOption.RECENTLY_UPDATED,
    val totalCount: Int = 0,
    val selectedIds: Set<Long> = emptySet(),
    val isSelectionModeExplicit: Boolean = false,
    val customCategories: List<CustomCategory> = emptyList(),
    val subCategories: List<SubCategory> = emptyList(),
    val isFilterSheetOpen: Boolean = false,
    val isSortMenuOpen: Boolean = false,
    val activeFilterCount: Int = 0
) {
    val isSelectionMode: Boolean get() = isSelectionModeExplicit || selectedIds.isNotEmpty()
    val onlyFavorites: Boolean get() = favoritesFilter == InclusionFilterOption.INCLUDE_ONLY
    val onlyRewatching: Boolean get() = rewatchingFilter == InclusionFilterOption.INCLUDE_ONLY
    val onlyAiring: Boolean get() = airingFilter == AiringFilterOption.AIRING_ONLY
    val onlyNya: Boolean get() = airingFilter == AiringFilterOption.NYA_ONLY
    val onlyExternallyTracked: Boolean get() = externalTrackingFilter == InclusionFilterOption.INCLUDE_ONLY
    val onlyNotExternallyTracked: Boolean get() = externalTrackingFilter == InclusionFilterOption.EXCLUDE
    val onlyValidExternalId: Boolean get() = validExternalIdFilter == InclusionFilterOption.INCLUDE_ONLY
    val onlyWithoutValidExternalId: Boolean get() = validExternalIdFilter == InclusionFilterOption.EXCLUDE

    fun getTagState(tag: String): TagSelectionState {
        val clean = tag.trim()
        return when {
            includedTags.any { it.equals(clean, ignoreCase = true) } -> TagSelectionState.INCLUDED
            excludedTags.any { it.equals(clean, ignoreCase = true) } -> TagSelectionState.EXCLUDED
            else -> TagSelectionState.UNSELECTED
        }
    }

    fun getPlatformState(platform: String): TagSelectionState {
        val clean = platform.trim()
        return when {
            includedPlatforms.any { it.equals(clean, ignoreCase = true) } -> TagSelectionState.INCLUDED
            excludedPlatforms.any { it.equals(clean, ignoreCase = true) } -> TagSelectionState.EXCLUDED
            else -> TagSelectionState.UNSELECTED
        }
    }
}

internal data class LibraryFilterState(
    val query: String = "",
    val categoryFilter: MediaType? = null,
    val customCategoryFilter: String? = null,
    val subCategoryFilter: String? = null,
    val statusFilter: MediaStatus? = null,
    val minScore: Int? = null,
    val onlyUnrated: Boolean = false,
    val includedTags: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val includedPlatforms: Set<String> = emptySet(),
    val excludedPlatforms: Set<String> = emptySet(),
    val includedLanguages: Set<String> = emptySet(),
    val favoritesFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val rewatchingFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val airingFilter: AiringFilterOption = AiringFilterOption.ALL,
    val externalTrackingFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val validExternalIdFilter: InclusionFilterOption = InclusionFilterOption.ALL,
    val coverImageFilter: CoverImageFilterOption = CoverImageFilterOption.ALL,
    val sortOption: LibrarySortOption = LibrarySortOption.RECENTLY_UPDATED,
    val selectedIds: Set<Long> = emptySet(),
    val isSelectionModeExplicit: Boolean = false,
    val isFilterSheetOpen: Boolean = false,
    val isSortMenuOpen: Boolean = false
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (categoryFilter != null) count++
            if (customCategoryFilter != null) count++
            if (subCategoryFilter != null) count++
            if (statusFilter != null) count++
            if (minScore != null || onlyUnrated) count++
            if (includedTags.isNotEmpty() || excludedTags.isNotEmpty()) count++
            if (includedPlatforms.isNotEmpty() || excludedPlatforms.isNotEmpty()) count++
            if (includedLanguages.isNotEmpty()) count++
            if (favoritesFilter != InclusionFilterOption.ALL) count++
            if (rewatchingFilter != InclusionFilterOption.ALL) count++
            if (airingFilter != AiringFilterOption.ALL) count++
            if (externalTrackingFilter != InclusionFilterOption.ALL) count++
            if (validExternalIdFilter != InclusionFilterOption.ALL) count++
            if (coverImageFilter != CoverImageFilterOption.ALL) count++
            return count
        }
}

/**
 * Updates built-in category filter while keeping built-in/custom category filters mutually exclusive
 * and clearing any stale subcategory filter when the category changes (PAR-14).
 */
internal fun LibraryFilterState.withCategorySelection(category: MediaType?): LibraryFilterState {
    val categoryChanged = categoryFilter != category || (category != null && customCategoryFilter != null)
    val resetAiring = category != null && !category.supportsOngoingAiringFilter() && airingFilter == AiringFilterOption.AIRING_ONLY
    return copy(
        categoryFilter = category,
        customCategoryFilter = if (category != null) null else customCategoryFilter,
        subCategoryFilter = if (categoryChanged) null else subCategoryFilter,
        airingFilter = if (resetAiring) AiringFilterOption.ALL else airingFilter
    )
}

/**
 * Updates custom category filter while keeping built-in/custom category filters mutually exclusive
 * and clearing any stale subcategory filter when the category changes (PAR-14).
 */
internal fun LibraryFilterState.withCustomCategorySelection(
    customCat: String?,
    customCategories: List<CustomCategory> = emptyList()
): LibraryFilterState {
    val customChanged = !customCategoryFilter.equals(customCat, ignoreCase = true) ||
        (customCat != null && categoryFilter != null)
    val effective = customCat?.let { name -> customCategories.effectiveMediaTypeFor(name) }
    val resetAiring = effective != null && !effective.supportsOngoingAiringFilter() && airingFilter == AiringFilterOption.AIRING_ONLY
    return copy(
        categoryFilter = if (customCat != null) null else categoryFilter,
        customCategoryFilter = customCat,
        subCategoryFilter = if (customChanged) null else subCategoryFilter,
        airingFilter = if (resetAiring) AiringFilterOption.ALL else airingFilter
    )
}

internal fun filterLibraryEntries(
    entries: List<MediaEntry>,
    filter: LibraryFilterState,
    failedCoverIds: Set<Long> = emptySet()
): List<MediaEntry> {
    var list = entries

    if (filter.categoryFilter != null) {
        list = list.filter { it.mediaType == filter.categoryFilter }
    }
    if (filter.customCategoryFilter != null) {
        list = list.filter { it.customCategory.equals(filter.customCategoryFilter, ignoreCase = true) }
    }
    if (filter.subCategoryFilter != null) {
        list = list.filter { it.subCategory.equals(filter.subCategoryFilter, ignoreCase = true) }
    }
    if (filter.statusFilter != null) {
        list = list.filter { it.status == filter.statusFilter }
    }

    when (filter.favoritesFilter) {
        InclusionFilterOption.ALL -> { /* no-op */ }
        InclusionFilterOption.INCLUDE_ONLY -> list = list.filter { it.isFavorite }
        InclusionFilterOption.EXCLUDE -> list = list.filter { !it.isFavorite }
    }

    when (filter.rewatchingFilter) {
        InclusionFilterOption.ALL -> { /* no-op */ }
        InclusionFilterOption.INCLUDE_ONLY -> list = list.filter { it.isRewatching }
        InclusionFilterOption.EXCLUDE -> list = list.filter { !it.isRewatching }
    }

    when (filter.airingFilter) {
        AiringFilterOption.ALL -> { /* no-op */ }
        AiringFilterOption.AIRING_ONLY -> list = list.filter { it.isAiring && !it.isNotYetAiredOrPublished }
        AiringFilterOption.NYA_ONLY -> list = list.filter { it.isNotYetAiredOrPublished }
        AiringFilterOption.EXCLUDE -> list = list.filter { !it.isAiring && !it.isNotYetAiredOrPublished }
    }

    when (filter.externalTrackingFilter) {
        InclusionFilterOption.ALL -> { /* no-op */ }
        InclusionFilterOption.INCLUDE_ONLY -> list = list.filter { it.isExternallyTracked }
        InclusionFilterOption.EXCLUDE -> list = list.filter { !it.isExternallyTracked }
    }

    when (filter.validExternalIdFilter) {
        InclusionFilterOption.ALL -> { /* no-op */ }
        InclusionFilterOption.INCLUDE_ONLY -> list = list.filter { JikanSyncManager.hasValidExternalId(it) }
        InclusionFilterOption.EXCLUDE -> list = list.filter { !JikanSyncManager.hasValidExternalId(it) }
    }

    when (filter.coverImageFilter) {
        CoverImageFilterOption.ALL -> { /* no-op */ }
        CoverImageFilterOption.HAS_COVER -> list = list.filter { !it.coverImageUri.isNullOrBlank() }
        CoverImageFilterOption.BROKEN_COVER -> list = list.filter { entry ->
            val url = entry.coverImageUri?.trim()
            !url.isNullOrBlank() && (
                failedCoverIds.contains(entry.id) ||
                FailedCoverTracker.isUrlBroken(url)
            )
        }
        CoverImageFilterOption.NO_COVER -> list = list.filter { it.coverImageUri.isNullOrBlank() }
    }

    if (filter.includedTags.isNotEmpty()) {
        list = list.filter { entry ->
            val entryTags = entry.getTagList()
            filter.includedTags.all { inc ->
                entryTags.any { it.equals(inc, ignoreCase = true) }
            }
        }
    }
    if (filter.excludedTags.isNotEmpty()) {
        list = list.filter { entry ->
            val entryTags = entry.getTagList()
            filter.excludedTags.none { exc ->
                entryTags.any { it.equals(exc, ignoreCase = true) }
            }
        }
    }

    // Platform filters apply only to GAME entries; non-GAME entries pass through.
    if (filter.includedPlatforms.isNotEmpty()) {
        list = list.filter { entry ->
            if (entry.mediaType == MediaType.GAME) {
                GamePlatformRegistry.matchesAnyLibraryPlatform(filter.includedPlatforms, entry.getGamePlatformList())
            } else {
                true
            }
        }
    }
    if (filter.excludedPlatforms.isNotEmpty()) {
        list = list.filter { entry ->
            if (entry.mediaType == MediaType.GAME) {
                !GamePlatformRegistry.isLibraryExcluded(filter.excludedPlatforms, entry.getGamePlatformList())
            } else {
                true
            }
        }
    }

    // Language filter applies across all categories using stored originalLanguage;
    // entries with no stored language do not match an include filter (PAR-11).
    if (filter.includedLanguages.isNotEmpty()) {
        list = list.filter { entry ->
            OriginalLanguageRegistry.matchesAny(
                filter.includedLanguages,
                entry.originalLanguage?.trim()?.takeIf { it.isNotBlank() }
            )
        }
    }

    if (filter.onlyUnrated) {
        list = list.filter { it.normalizedScore() == null }
    } else if (filter.minScore != null) {
        list = list.filter { (it.normalizedScore() ?: 0) >= filter.minScore }
    }

    val trimmedQuery = filter.query.trim()
    if (trimmedQuery.isNotEmpty()) {
        list = list.filter {
            it.title.contains(trimmedQuery, ignoreCase = true) ||
                it.getAlternateTitles().any { alt -> alt.contains(trimmedQuery, ignoreCase = true) } ||
                (it.tags?.contains(trimmedQuery, ignoreCase = true) == true) ||
                (it.creator?.contains(trimmedQuery, ignoreCase = true) == true) ||
                (it.movieSeriesName?.contains(trimmedQuery, ignoreCase = true) == true)
        }
    }

    return list
}

internal fun sortLibraryEntries(
    list: List<MediaEntry>,
    sortOption: LibrarySortOption
): List<MediaEntry> = when (sortOption) {
    LibrarySortOption.RECENTLY_UPDATED -> list.sortedByDescending { it.updatedAt }
    LibrarySortOption.TITLE_ASC -> list.sortedBy { it.title.lowercase() }
    LibrarySortOption.TITLE_DESC -> list.sortedByDescending { it.title.lowercase() }
    LibrarySortOption.SCORE_DESC -> list.sortedWith(
        compareByDescending<MediaEntry> { it.normalizedScore() ?: -1 }.thenByDescending { it.updatedAt }
    )
    LibrarySortOption.SCORE_ASC -> list.sortedWith(
        compareBy<MediaEntry> { it.normalizedScore() ?: 99 }.thenByDescending { it.updatedAt }
    )
    LibrarySortOption.PROGRESS_DESC -> list.sortedByDescending { it.progressFraction }
    LibrarySortOption.PROGRESS_ASC -> list.sortedBy { it.progressFraction }
    LibrarySortOption.REWATCH_DESC -> list.sortedByDescending { it.rewatchCount }
    LibrarySortOption.TIME_SPENT_DESC -> list.sortedWith(
        compareByDescending<MediaEntry> { it.calculateSpentTimeMinutes() }.thenByDescending { it.updatedAt }
    )
    LibrarySortOption.TIME_REMAINING_DESC -> list.sortedWith(
        compareByDescending<MediaEntry> { it.calculateRemainingTimeMinutes() }.thenByDescending { it.updatedAt }
    )
}

internal fun filterBatchSubCategories(
    subCategories: List<SubCategory>,
    selectedEntries: List<MediaEntry>
): List<SubCategory> {
    if (selectedEntries.isEmpty()) return emptyList()
    val selectedKeys = selectedEntries.map { entry ->
        entry.customCategory?.trim()?.takeIf { it.isNotBlank() } ?: entry.mediaType.name
    }
    return subCategories
        .filter { sub -> selectedKeys.any { key -> key.equals(sub.categoryKey, ignoreCase = true) } }
        .distinctBy { "${it.categoryKey.lowercase(Locale.ROOT)}::${it.name.lowercase(Locale.ROOT)}" }
        .sortedWith(compareBy({ it.categoryKey.lowercase(Locale.ROOT) }, { it.name.lowercase(Locale.ROOT) }))
}

internal fun formatSubCategoryKeyLabel(categoryKey: String): String {
    return MediaType.entries.firstOrNull { it.name.equals(categoryKey, ignoreCase = true) }?.displayName
        ?: categoryKey
}

internal fun formatPlatformsBadgeLabel(includedCount: Int, excludedCount: Int): String {
    val parts = listOfNotNull(
        "+$includedCount".takeIf { includedCount > 0 },
        "−$excludedCount".takeIf { excludedCount > 0 }
    )
    return "Platforms ${parts.joinToString(" / ")}"
}

internal fun formatLanguagesBadgeLabel(languages: Set<String>): String {
    return "Language: ${languages.joinToString(", ")}"
}

/** Visual tone for removable filter badges in the Library strip and filter sheet. */
enum class FilterBadgeTone {
    INCLUDE,
    EXCLUDE,
    WARNING
}

/** Label and explicit color tone for a single Library filter badge. */
data class FilterBadgeSpec(
    val label: String,
    val tone: FilterBadgeTone
)

internal fun formatSubcategoryBadgeLabel(subCategory: String): String = "Subcategory: $subCategory"

internal fun formatScoreBadgeLabel(minScore: Int): String = "★ $minScore+"

internal fun formatTagBadgeLabel(tag: String, excluded: Boolean = false): String =
    if (excluded) "-$tag" else "+$tag"

internal fun resolveExternalTrackingBadgeSpec(option: InclusionFilterOption): FilterBadgeSpec? = when (option) {
    InclusionFilterOption.ALL -> null
    InclusionFilterOption.INCLUDE_ONLY -> FilterBadgeSpec("+Tracked", FilterBadgeTone.INCLUDE)
    InclusionFilterOption.EXCLUDE -> FilterBadgeSpec("+Untracked", FilterBadgeTone.WARNING)
}

internal fun resolveValidExternalIdBadgeSpec(option: InclusionFilterOption): FilterBadgeSpec? = when (option) {
    InclusionFilterOption.ALL -> null
    InclusionFilterOption.INCLUDE_ONLY -> FilterBadgeSpec("+Valid ID", FilterBadgeTone.INCLUDE)
    InclusionFilterOption.EXCLUDE -> FilterBadgeSpec("-Valid ID", FilterBadgeTone.EXCLUDE)
}

internal fun resolveCoverImageBadgeSpec(option: CoverImageFilterOption): FilterBadgeSpec? = when (option) {
    CoverImageFilterOption.ALL -> null
    CoverImageFilterOption.HAS_COVER -> FilterBadgeSpec("+Has Cover", FilterBadgeTone.INCLUDE)
    CoverImageFilterOption.BROKEN_COVER -> FilterBadgeSpec("+Broken Cover", FilterBadgeTone.WARNING)
    CoverImageFilterOption.NO_COVER -> FilterBadgeSpec("+No Cover", FilterBadgeTone.WARNING)
}

/** Resets every active Library filter and clears [LibraryFilterState.query]. */
internal fun LibraryFilterState.resetAll(): LibraryFilterState = copy(
    query = "",
    categoryFilter = null,
    customCategoryFilter = null,
    subCategoryFilter = null,
    statusFilter = null,
    minScore = null,
    onlyUnrated = false,
    includedTags = emptySet(),
    excludedTags = emptySet(),
    includedPlatforms = emptySet(),
    excludedPlatforms = emptySet(),
    includedLanguages = emptySet(),
    favoritesFilter = InclusionFilterOption.ALL,
    rewatchingFilter = InclusionFilterOption.ALL,
    airingFilter = AiringFilterOption.ALL,
    externalTrackingFilter = InclusionFilterOption.ALL,
    validExternalIdFilter = InclusionFilterOption.ALL,
    coverImageFilter = CoverImageFilterOption.ALL
)

/** Empty-state message and recovery button visibility for Library grid empty results. */
internal data class LibraryEmptyStateCopy(
    val message: String,
    val showClearSearch: Boolean,
    val showResetFilters: Boolean
)

/**
 * Formats WRD-15 Library empty-state copy so search-only misses show `No results for “<query>”`
 * with a `Clear Search` action instead of dead-ending on filter wording.
 */
internal fun resolveLibraryEmptyStateCopy(
    searchQuery: String,
    activeFilterCount: Int
): LibraryEmptyStateCopy {
    val trimmed = searchQuery.trim()
    val hasQuery = trimmed.isNotEmpty()
    val hasFilters = activeFilterCount > 0
    val message = when {
        hasQuery && hasFilters -> "No results for \u201C$trimmed\u201D with current filters"
        hasQuery -> "No results for \u201C$trimmed\u201D"
        hasFilters -> "No media matches the current filters"
        else -> "No library entries found"
    }
    return LibraryEmptyStateCopy(
        message = message,
        showClearSearch = hasQuery,
        showResetFilters = hasFilters
    )
}

/**
 * Resolves the category-aware display label for [status] in Library filters/badges, falling back
 * to [MediaStatus.getNeutralLabel] when viewing "All" categories.
 */
internal fun resolveLibraryStatusLabel(
    status: MediaStatus,
    selectedCategory: MediaType?,
    selectedCustomCategory: String?,
    customCategories: List<CustomCategory>
): String {
    val activeType = selectedCategory
        ?: selectedCustomCategory?.let { customCategories.effectiveMediaTypeFor(it) }
    return activeType?.let { status.getDisplayLabel(it) } ?: status.getNeutralLabel()
}

class LibraryViewModel(private val repository: MediaRepository) : ViewModel() {

    private val _filterState = MutableStateFlow(LibraryFilterState())

    private val _batchFeedbackMessage = MutableStateFlow<String?>(null)
    val batchFeedbackMessage: StateFlow<String?> = _batchFeedbackMessage.asStateFlow()

    fun clearBatchFeedback() {
        _batchFeedbackMessage.value = null
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        _filterState,
        repository.getAllEntries(),
        repository.customCategories,
        repository.allSubCategories,
        FailedCoverTracker.failedEntryIds
    ) { filter, allEntries, customCats, subCats, failedCoverIds ->
        // Distinct available tags and tag counts across all user entries
        val allAvailableTags = allEntries
            .flatMap { it.getTagList() }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedWith(String.CASE_INSENSITIVE_ORDER)

        val tagCounts = allAvailableTags.associateWith { tag ->
            allEntries.count { entry ->
                entry.getTagList().any { it.equals(tag, ignoreCase = true) }
            }
        }

        var list = filterLibraryEntries(allEntries, filter, failedCoverIds)

        // 8. Sorting
        val sortedList = sortLibraryEntries(list, filter.sortOption)

        LibraryUiState(
            entries = sortedList,
            allUserEntries = allEntries,
            searchQuery = filter.query,
            selectedCategoryFilter = filter.categoryFilter,
            selectedCustomCategoryFilter = filter.customCategoryFilter,
            selectedSubCategoryFilter = filter.subCategoryFilter,
            selectedStatusFilter = filter.statusFilter,
            minScore = filter.minScore,
            onlyUnrated = filter.onlyUnrated,
            includedTags = filter.includedTags,
            excludedTags = filter.excludedTags,
            includedPlatforms = filter.includedPlatforms,
            excludedPlatforms = filter.excludedPlatforms,
            includedLanguages = filter.includedLanguages,
            availableTags = allAvailableTags,
            tagCounts = tagCounts,
            favoritesFilter = filter.favoritesFilter,
            rewatchingFilter = filter.rewatchingFilter,
            airingFilter = filter.airingFilter,
            externalTrackingFilter = filter.externalTrackingFilter,
            validExternalIdFilter = filter.validExternalIdFilter,
            coverImageFilter = filter.coverImageFilter,
            selectedSort = filter.sortOption,
            totalCount = sortedList.size,
            selectedIds = filter.selectedIds,
            isSelectionModeExplicit = filter.isSelectionModeExplicit,
            customCategories = customCats,
            subCategories = subCats,
            isFilterSheetOpen = filter.isFilterSheetOpen,
            isSortMenuOpen = filter.isSortMenuOpen,
            activeFilterCount = filter.activeFilterCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun setSearchQuery(query: String) {
        _filterState.update { it.copy(query = query) }
    }

    fun setCategoryFilter(category: MediaType?) {
        _filterState.update { it.withCategorySelection(category) }
    }

    fun setCustomCategoryFilter(customCat: String?) {
        _filterState.update { it.withCustomCategorySelection(customCat, uiState.value.customCategories) }
    }

    fun setSubCategoryFilter(subCat: String?) {
        _filterState.update { it.copy(subCategoryFilter = subCat) }
    }

    fun setStatusFilter(status: MediaStatus?) {
        _filterState.update { it.copy(statusFilter = status) }
    }

    fun setMinScore(score: Int?) {
        _filterState.update { it.copy(minScore = score, onlyUnrated = false) }
    }

    fun setOnlyUnrated(unrated: Boolean) {
        _filterState.update { it.copy(onlyUnrated = unrated, minScore = if (unrated) null else it.minScore) }
    }

    fun cycleTagState(tag: String) {
        _filterState.update { state ->
            val cleanTag = tag.trim()
            val isIncluded = state.includedTags.any { it.equals(cleanTag, ignoreCase = true) }
            val isExcluded = state.excludedTags.any { it.equals(cleanTag, ignoreCase = true) }

            when {
                !isIncluded && !isExcluded -> {
                    // 1st press: UNSELECTED -> INCLUDED (tick)
                    state.copy(
                        includedTags = state.includedTags + cleanTag,
                        excludedTags = state.excludedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
                    )
                }
                isIncluded -> {
                    // 2nd press: INCLUDED -> EXCLUDED (x)
                    state.copy(
                        includedTags = state.includedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet(),
                        excludedTags = state.excludedTags + cleanTag
                    )
                }
                else -> {
                    // 3rd press: EXCLUDED -> UNSELECTED (no select)
                    state.copy(
                        includedTags = state.includedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet(),
                        excludedTags = state.excludedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
                    )
                }
            }
        }
    }

    fun toggleIncludedTag(tag: String) {
        _filterState.update { state ->
            val cleanTag = tag.trim()
            val newIncluded = if (state.includedTags.any { it.equals(cleanTag, ignoreCase = true) }) {
                state.includedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
            } else {
                state.includedTags + cleanTag
            }
            val newExcluded = state.excludedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
            state.copy(includedTags = newIncluded, excludedTags = newExcluded)
        }
    }

    fun toggleExcludedTag(tag: String) {
        _filterState.update { state ->
            val cleanTag = tag.trim()
            val newExcluded = if (state.excludedTags.any { it.equals(cleanTag, ignoreCase = true) }) {
                state.excludedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
            } else {
                state.excludedTags + cleanTag
            }
            val newIncluded = state.includedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
            state.copy(includedTags = newIncluded, excludedTags = newExcluded)
        }
    }

    fun removeTagFilter(tag: String) {
        _filterState.update { state ->
            val cleanTag = tag.trim()
            state.copy(
                includedTags = state.includedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet(),
                excludedTags = state.excludedTags.filter { !it.equals(cleanTag, ignoreCase = true) }.toSet()
            )
        }
    }

    fun clearTagFilters() {
        _filterState.update { it.copy(includedTags = emptySet(), excludedTags = emptySet()) }
    }

    fun cyclePlatformState(platform: String) {
        _filterState.update { state ->
            val cleanPlatform = platform.trim()
            val isIncluded = state.includedPlatforms.any { it.equals(cleanPlatform, ignoreCase = true) }
            val isExcluded = state.excludedPlatforms.any { it.equals(cleanPlatform, ignoreCase = true) }

            when {
                !isIncluded && !isExcluded -> {
                    state.copy(
                        includedPlatforms = state.includedPlatforms + cleanPlatform,
                        excludedPlatforms = state.excludedPlatforms.filter { !it.equals(cleanPlatform, ignoreCase = true) }.toSet()
                    )
                }
                isIncluded -> {
                    state.copy(
                        includedPlatforms = state.includedPlatforms.filter { !it.equals(cleanPlatform, ignoreCase = true) }.toSet(),
                        excludedPlatforms = state.excludedPlatforms + cleanPlatform
                    )
                }
                else -> {
                    state.copy(
                        includedPlatforms = state.includedPlatforms.filter { !it.equals(cleanPlatform, ignoreCase = true) }.toSet(),
                        excludedPlatforms = state.excludedPlatforms.filter { !it.equals(cleanPlatform, ignoreCase = true) }.toSet()
                    )
                }
            }
        }
    }

    fun removePlatformFilter(platform: String) {
        _filterState.update { state ->
            val clean = platform.trim()
            state.copy(
                includedPlatforms = state.includedPlatforms.filter { !it.equals(clean, ignoreCase = true) }.toSet(),
                excludedPlatforms = state.excludedPlatforms.filter { !it.equals(clean, ignoreCase = true) }.toSet()
            )
        }
    }

    fun clearPlatformFilters() {
        _filterState.update { it.copy(includedPlatforms = emptySet(), excludedPlatforms = emptySet()) }
    }

    fun toggleLanguageFilter(languageCode: String) {
        _filterState.update { state ->
            val cleanCode = languageCode.trim().lowercase(Locale.ROOT)
            val newLanguages = if (state.includedLanguages.any { it.equals(cleanCode, ignoreCase = true) }) {
                state.includedLanguages.filter { !it.equals(cleanCode, ignoreCase = true) }.toSet()
            } else {
                state.includedLanguages + cleanCode
            }
            state.copy(includedLanguages = newLanguages)
        }
    }

    fun removeLanguageFilter(languageCode: String) {
        _filterState.update { state ->
            val cleanCode = languageCode.trim().lowercase(Locale.ROOT)
            state.copy(includedLanguages = state.includedLanguages.filter { !it.equals(cleanCode, ignoreCase = true) }.toSet())
        }
    }

    fun clearLanguageFilters() {
        _filterState.update { it.copy(includedLanguages = emptySet()) }
    }

    fun cycleFavoritesFilter() {
        _filterState.update { it.copy(favoritesFilter = it.favoritesFilter.next()) }
    }

    fun cycleRewatchingFilter() {
        _filterState.update { it.copy(rewatchingFilter = it.rewatchingFilter.next()) }
    }

    fun cycleAiringFilter(category: MediaType? = null) {
        _filterState.update { state ->
            val effectiveCategory = category
                ?: state.categoryFilter
                ?: state.customCategoryFilter?.let { custom -> uiState.value.customCategories.effectiveMediaTypeFor(custom) }
            state.copy(airingFilter = state.airingFilter.nextFor(effectiveCategory))
        }
    }

    fun cycleExternalTrackingFilter() {
        _filterState.update { it.copy(externalTrackingFilter = it.externalTrackingFilter.next()) }
    }

    fun cycleValidExternalIdFilter() {
        _filterState.update { it.copy(validExternalIdFilter = it.validExternalIdFilter.next()) }
    }

    fun setFavoritesFilter(option: InclusionFilterOption) {
        _filterState.update { it.copy(favoritesFilter = option) }
    }

    fun setRewatchingFilter(option: InclusionFilterOption) {
        _filterState.update { it.copy(rewatchingFilter = option) }
    }

    fun setAiringFilter(option: AiringFilterOption) {
        _filterState.update { it.copy(airingFilter = option) }
    }

    fun setExternalTrackingFilter(option: InclusionFilterOption) {
        _filterState.update { it.copy(externalTrackingFilter = option) }
    }

    fun setValidExternalIdFilter(option: InclusionFilterOption) {
        _filterState.update { it.copy(validExternalIdFilter = option) }
    }

    fun cycleCoverImageFilter() {
        _filterState.update { it.copy(coverImageFilter = it.coverImageFilter.next()) }
    }

    fun setCoverImageFilter(option: CoverImageFilterOption) {
        _filterState.update { it.copy(coverImageFilter = option) }
    }

    fun toggleFavoritesFilter() = cycleFavoritesFilter()

    fun toggleRewatchingFilter() = cycleRewatchingFilter()

    fun toggleAiringFilter() = cycleAiringFilter()

    fun toggleExternalTrackingFilter() = cycleExternalTrackingFilter()

    fun toggleValidExternalIdFilter() = cycleValidExternalIdFilter()

    fun toggleCoverImageFilter() = cycleCoverImageFilter()

    fun validateCovers(context: Context, entries: List<MediaEntry>? = null) {
        if (entries != null && entries.isNotEmpty()) {
            FailedCoverTracker.validateEntries(context, entries)
        } else {
            viewModelScope.launch {
                val all = repository.getAllEntries().first()
                FailedCoverTracker.validateEntries(context, all)
            }
        }
    }

    fun setSortOption(sort: LibrarySortOption) {
        _filterState.update { it.copy(sortOption = sort, isSortMenuOpen = false) }
    }

    fun setFilterSheetOpen(open: Boolean) {
        _filterState.update { it.copy(isFilterSheetOpen = open) }
    }

    fun setSortMenuOpen(open: Boolean) {
        _filterState.update { it.copy(isSortMenuOpen = open) }
    }

    fun resetAllFilters() {
        _filterState.update { it.resetAll() }
    }

    // Selection management
    fun enterSelectionMode() {
        _filterState.update { it.copy(isSelectionModeExplicit = true) }
    }

    fun toggleSelect(id: Long) {
        _filterState.update { state ->
            val current = state.selectedIds
            val updated = if (current.contains(id)) current - id else current + id
            state.copy(selectedIds = updated, isSelectionModeExplicit = updated.isNotEmpty() || state.isSelectionModeExplicit)
        }
    }

    fun selectAll(visibleIds: List<Long>) {
        _filterState.update { it.copy(selectedIds = visibleIds.toSet()) }
    }

    fun selectRange(visibleIds: List<Long>) {
        _filterState.update { state ->
            val current = state.selectedIds
            if (current.isEmpty()) return@update state
            val indices = visibleIds.mapIndexedNotNull { index, id ->
                if (current.contains(id)) index else null
            }
            if (indices.isEmpty()) return@update state
            val minIdx = indices.minOrNull() ?: 0
            val maxIdx = indices.maxOrNull() ?: (visibleIds.size - 1)
            val rangeIds = visibleIds.subList(minIdx, (maxIdx + 1).coerceAtMost(visibleIds.size)).toSet()
            state.copy(selectedIds = current + rangeIds)
        }
    }

    fun invertSelection(visibleIds: List<Long>) {
        _filterState.update { state ->
            val current = state.selectedIds
            state.copy(selectedIds = visibleIds.filter { !current.contains(it) }.toSet())
        }
    }

    fun clearSelection() {
        _filterState.update { it.copy(selectedIds = emptySet(), isSelectionModeExplicit = false) }
    }

    fun deleteSelected() {
        viewModelScope.launch {
            val toDelete = _filterState.value.selectedIds.toList()
            if (toDelete.isNotEmpty()) {
                repository.deleteEntries(toDelete)
                clearSelection()
            }
        }
    }

    fun batchUpdateCategory(mediaType: MediaType, customCategory: String? = null) {
        val selected = _filterState.value.selectedIds.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            repository.batchUpdateCategory(selected, mediaType, customCategory)
            clearSelection()
        }
    }

    fun batchUpdateSubCategory(subCategory: String?) {
        val selected = _filterState.value.selectedIds.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            repository.batchUpdateSubCategory(selected, subCategory)
            clearSelection()
        }
    }

    fun batchUpdateStatus(status: MediaStatus) {
        val selected = _filterState.value.selectedIds.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            repository.batchUpdateStatus(selected, status)
            clearSelection()
        }
    }

    fun batchUpdateFavorite(isFavorite: Boolean) {
        val selected = _filterState.value.selectedIds.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            repository.batchUpdateFavorite(selected, isFavorite)
            clearSelection()
        }
    }

    fun batchUpdateExternalTracking(isExternallyTracked: Boolean) {
        val selected = _filterState.value.selectedIds.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val result = repository.batchUpdateExternalTracking(selected, isExternallyTracked)
            clearSelection()
            _batchFeedbackMessage.value = com.lx.tracklist.data.remote.mal.MalSyncManager
                .formatBatchExternalTrackingMessage(
                    updatedCount = result.eligibleIds.size,
                    skippedCount = result.skippedCount,
                    enable = isExternallyTracked
                )
        }
    }

    fun syncSelectedWithExternalDb(context: Context, forceRefresh: Boolean = false) {
        val selected = _filterState.value.selectedIds.toSet()
        if (selected.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val allEntries = repository.getAllEntriesSync()
            val selectedEntries = allEntries.filter { selected.contains(it.id) }

            val grouped = selectedEntries.groupBy { SyncRouter.jobFor(it) }
            val jikanIds = grouped[SyncJob.JIKAN].orEmpty().map { it.id }.toSet()
            val tmdbIds = grouped[SyncJob.TMDB].orEmpty().map { it.id }.toSet()
            val bookIds = grouped[SyncJob.BOOKS].orEmpty().map { it.id }.toSet()
            val gameIds = grouped[SyncJob.GAMES].orEmpty().map { it.id }.toSet()
            val musicIds = grouped[SyncJob.MUSIC].orEmpty().map { it.id }.toSet()
            val tachiyomiIds = grouped[SyncJob.RESOLVE_IDS].orEmpty().map { it.id }.toSet()

            val user = repository.activeUser.value
            withContext(Dispatchers.Main) {
                if (tachiyomiIds.isNotEmpty()) {
                    TachiyomiResolverManager.startResolution(
                        context = context,
                        repository = repository,
                        targetEntryIds = tachiyomiIds,
                        targetProfileId = user.id,
                        targetProfileName = user.name
                    )
                }
                if (jikanIds.isNotEmpty()) {
                    JikanSyncManager.startSync(
                        context = context,
                        repository = repository,
                        forceRefresh = forceRefresh,
                        targetEntryIds = jikanIds,
                        targetProfileId = user.id,
                        targetProfileName = user.name
                    )
                }
                if (tmdbIds.isNotEmpty()) {
                    TmdbSyncManager.startSync(
                        context = context,
                        repository = repository,
                        forceRefresh = forceRefresh,
                        targetEntryIds = tmdbIds,
                        targetProfileId = user.id,
                        targetProfileName = user.name
                    )
                }
                if (bookIds.isNotEmpty()) {
                    BookSyncManager.startSync(
                        context = context,
                        repository = repository,
                        forceRefresh = forceRefresh,
                        targetEntryIds = bookIds,
                        targetProfileId = user.id,
                        targetProfileName = user.name
                    )
                }
                if (gameIds.isNotEmpty()) {
                    GameSyncManager.syncLibrary(
                        context = context,
                        repository = repository,
                        profileId = user.id,
                        profileName = user.name,
                        forceRefresh = forceRefresh,
                        targetEntryIds = gameIds
                    )
                }
                if (musicIds.isNotEmpty()) {
                    MusicSyncManager.syncLibrary(
                        context = context,
                        repository = repository,
                        profileId = user.id,
                        profileName = user.name,
                        forceRefresh = forceRefresh,
                        targetEntryIds = musicIds
                    )
                }
            }
        }
    }

    fun syncSelectedWithJikan(context: Context, forceRefresh: Boolean = false) {
        val selected = _filterState.value.selectedIds.toSet()
        if (selected.isEmpty()) return
        clearSelection()
        val user = repository.activeUser.value
        JikanSyncManager.startSync(
            context = context,
            repository = repository,
            forceRefresh = forceRefresh,
            targetEntryIds = selected,
            targetProfileId = user.id,
            targetProfileName = user.name
        )
    }

    fun syncSelectedWithTmdb(context: Context, forceRefresh: Boolean = false) {
        val selected = _filterState.value.selectedIds.toSet()
        if (selected.isEmpty()) return
        clearSelection()
        val user = repository.activeUser.value
        TmdbSyncManager.startSync(
            context = context,
            repository = repository,
            forceRefresh = forceRefresh,
            targetEntryIds = selected,
            targetProfileId = user.id,
            targetProfileName = user.name
        )
    }

    fun resolveIdsSelected(context: Context) {
        val selected = _filterState.value.selectedIds.toSet()
        if (selected.isEmpty()) return
        clearSelection()
        val user = repository.activeUser.value
        TachiyomiResolverManager.startResolution(
            context = context,
            repository = repository,
            targetEntryIds = selected,
            targetProfileId = user.id,
            targetProfileName = user.name
        )
    }

    fun resolveTachiyomiSelected(context: Context) = resolveIdsSelected(context)

    fun incrementProgress(entry: MediaEntry, andChangeStatusTo: MediaStatus? = null) {
        viewModelScope.launch {
            repository.incrementProgress(entry, andChangeStatusTo)
        }
    }

    fun toggleFavorite(entry: MediaEntry) {
        viewModelScope.launch {
            repository.toggleFavorite(entry)
        }
    }

    fun deleteEntry(entry: MediaEntry) {
        viewModelScope.launch {
            repository.delete(entry)
        }
    }

    suspend fun addRelatedToLibrary(
        item: com.lx.tracklist.data.model.RelatedMediaItem,
        status: MediaStatus,
        context: Context? = null
    ): Result<Long> {
        return try {
            val id = repository.addRelatedItem(item, status, context, targetUserId = repository.activeUser.value.id)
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
}

class LibraryViewModelFactory(private val repository: MediaRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(LibraryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return LibraryViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}

/**
 * Formats the subtitle of a tri-state filter row in Sentence case using "Any / Only / Exclude".
 */
internal fun formatTriStateFilterSubtitle(title: String, state: InclusionFilterOption): String = when (state) {
    InclusionFilterOption.ALL -> "Tap: Any → Only → Exclude"
    InclusionFilterOption.INCLUDE_ONLY -> "$title: Only"
    InclusionFilterOption.EXCLUDE -> "$title: Exclude"
}

/**
 * Formats the subtitle of the Library cover-image filter row in Sentence case.
 */
internal fun formatCoverImageFilterSubtitle(state: CoverImageFilterOption): String = when (state) {
    CoverImageFilterOption.ALL -> "Tap: Has cover → Broken URL → No cover → Any"
    CoverImageFilterOption.HAS_COVER -> "Showing only entries with a cover image"
    CoverImageFilterOption.BROKEN_COVER -> "Showing only entries with broken cover URLs"
    CoverImageFilterOption.NO_COVER -> "Showing only entries without a cover image"
}
