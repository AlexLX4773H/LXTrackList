package com.lx.tracklist.ui.search

import com.lx.tracklist.util.formatIncludeExclude
import java.util.Calendar

enum class AnimeSeason(
    val apiValue: String,
    val displayName: String,
    val emoji: String,
    val monthsText: String
) {
    WINTER("WINTER", "Winter", "❄️", "Jan – Mar"),
    SPRING("SPRING", "Spring", "🌸", "Apr – Jun"),
    SUMMER("SUMMER", "Summer", "☀️", "Jul – Sep"),
    FALL("FALL", "Fall", "🍂", "Oct – Dec");

    companion object {
        fun current(): AnimeSeason {
            val month = Calendar.getInstance().get(Calendar.MONTH) // 0-based: 0=Jan, 11=Dec
            return when (month) {
                0, 1, 2 -> WINTER
                3, 4, 5 -> SPRING
                6, 7, 8 -> SUMMER
                else -> FALL
            }
        }

        fun currentYear(): Int {
            return Calendar.getInstance().get(Calendar.YEAR)
        }

        fun maxDiscoveryYear(): Int {
            return currentYear() + 2
        }

        fun nextSeason(current: AnimeSeason = current()): Pair<AnimeSeason, Int> {
            val year = currentYear()
            return when (current) {
                WINTER -> Pair(SPRING, year)
                SPRING -> Pair(SUMMER, year)
                SUMMER -> Pair(FALL, year)
                FALL -> Pair(WINTER, year + 1)
            }
        }
    }
}

enum class AnimeDiscoveryMode(val displayName: String) {
    SEASONAL("Seasonal"),
    MOST_POPULAR("Most Popular");

    val iconEmoji: String
        get() = when (this) {
            SEASONAL -> AnimeSeason.current().emoji
            MOST_POPULAR -> "🔥"
        }
}

enum class AnimeSortOrder(val apiValue: String, val displayName: String) {
    POPULARITY("POPULARITY_DESC", "Most Popular"),
    SCORE("SCORE_DESC", "Highest Rated"),
    AIR_DATE("START_DATE_DESC", "Release Date"),
    TITLE("TITLE_ROMAJI", "Title (A–Z)")
}

enum class ContentDiscoveryMode(val displayName: String, val iconEmoji: String) {
    BY_YEAR("By Year", "🗓️"),
    MOST_POPULAR("Most Popular", "🔥")
}

typealias TmdbDiscoveryMode = ContentDiscoveryMode

enum class MangaSortOrder(val apiValue: String, val displayName: String) {
    POPULARITY("POPULARITY_DESC", "Most Popular"),
    SCORE("SCORE_DESC", "Highest Rated"),
    START_DATE("START_DATE_DESC", "Release Date"),
    TITLE("TITLE_ROMAJI", "Title (A–Z)")
}

enum class BookSortOrder(val apiValue: String, val displayName: String) {
    POPULARITY("editions", "Most Popular"),
    RATING("rating", "Highest Rated"),
    NEWEST("new", "Release Date"),
    TITLE("title", "Title (A–Z)")
}

enum class TmdbMovieSort(val apiValue: String, val displayName: String) {
    POPULARITY("popularity.desc", "Most Popular"),
    RATING("vote_average.desc", "Highest Rated"),
    RELEASE_DATE("primary_release_date.desc", "Release Date"),
    REVENUE("revenue.desc", "Box Office")
}

enum class TmdbTvSort(val apiValue: String, val displayName: String) {
    POPULARITY("popularity.desc", "Most Popular"),
    RATING("vote_average.desc", "Highest Rated"),
    RELEASE_DATE("first_air_date.desc", "Premiere Date")
}

enum class GameSortOrder(val apiValue: String, val displayName: String) {
    POPULARITY("total_rating_count desc", "Most Popular"),
    RATING("total_rating desc", "Highest Rated"),
    RELEASE_DATE("first_release_date desc", "Release Date")
}

/** Software has no ratings worth sorting by: most Wikidata and Flathub hits carry none. */
enum class SoftwareSortOrder(val displayName: String) {
    POPULARITY("Most Popular"),
    RELEASE_DATE("Release Date"),
    TITLE("Title (A–Z)")
}

enum class MusicDiscoveryMode(val displayName: String, val iconEmoji: String) {
    TOP_CHARTS("Top Charts", "🔥"),
    BY_GENRE("By Genre", "🎸"),
    BY_YEAR("By Year", "🗓️")
}

enum class MusicSortOrder(val apiValue: String, val displayName: String) {
    POPULARITY("popularity", "Most Popular"),
    RECENT("recent", "Release Date"),
    TITLE("title", "Title (A–Z)")
}

enum class AdultMode(val displayName: String) {
    OFF("Off"),
    INCLUDE("18+"),
    ONLY("18+ Only");

    fun next(): AdultMode = when (this) {
        OFF -> INCLUDE
        INCLUDE -> ONLY
        ONLY -> OFF
    }

    companion object {
        fun formatToggleLabel(mode: AdultMode): String = when (mode) {
            OFF -> "18+ Off"
            INCLUDE -> "Include 18+"
            ONLY -> "18+ Only"
        }

        fun formatApplySuffix(mode: AdultMode): String = when (mode) {
            OFF -> ""
            INCLUDE -> " • Include 18+"
            ONLY -> " • 18+ Only"
        }
    }
}

internal const val DISCOVERY_TAGS_CARD_TITLE = "Genres & Tags"
internal const val DISCOVERY_TRI_STATE_INSTRUCTION = "Tap: include • Tap again: exclude • Tap again: clear"

internal fun formatTagSubmenuTitle(categoryName: String): String = when (categoryName) {
    "Movies" -> "Movie Genres & Tags"
    "TV Shows" -> "TV Show Genres & Tags"
    "Light Novels" -> "Light Novel Genres & Tags"
    "Books" -> "Book Genres & Tags"
    "Games" -> "Game Genres & Tags"
    else -> "$categoryName Genres & Tags"
}

internal fun formatLanguageLabel(languages: Set<String>): String {
    return when {
        languages.isEmpty() -> ""
        languages.size == 1 -> " • ${OriginalLanguageRegistry.getDisplayWithFlag(languages.first()) ?: languages.first()}"
        languages.size in 2..3 -> " • ${languages.mapNotNull { OriginalLanguageRegistry.getDisplayWithFlag(it) ?: it }.joinToString(", ")}"
        else -> " • ${languages.take(2).mapNotNull { OriginalLanguageRegistry.getDisplayWithFlag(it) ?: it }.joinToString(", ")} +${languages.size - 2}"
    }
}

internal fun formatPlatformLabel(platforms: Set<String>): String {
    return when {
        platforms.isEmpty() -> ""
        platforms.size in 1..2 -> " • ${platforms.joinToString(", ")}"
        else -> " • ${platforms.take(2).joinToString(", ")} +${platforms.size - 2}"
    }
}

internal fun formatDiscoveryTagSummary(includedCount: Int, excludedCount: Int): String {
    val counts = formatIncludeExclude(includedCount, excludedCount)
    return if (counts.isNotEmpty()) " • $counts tags" else ""
}

internal fun formatDiscoverySortSuffix(base: String, sortDisplayName: String): String =
    if (base.contains(sortDisplayName, ignoreCase = true)) "" else " • $sortDisplayName"

sealed class DiscoveryFilter {
    abstract val label: String
    abstract val adultMode: AdultMode
    abstract val includedTags: Set<String>
    abstract val excludedTags: Set<String>
    abstract val originalLanguages: Set<String>
    open val includedPlatforms: Set<String> get() = emptySet()
    open val excludedPlatforms: Set<String> get() = emptySet()
    open val originalLanguage: String? get() = originalLanguages.firstOrNull()
    val includeAdult: Boolean get() = adultMode != AdultMode.OFF

    data class Anime(
        val mode: AnimeDiscoveryMode = AnimeDiscoveryMode.SEASONAL,
        val season: AnimeSeason = AnimeSeason.current(),
        val year: Int = AnimeSeason.currentYear(),
        val sortOrder: AnimeSortOrder = AnimeSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: AnimeDiscoveryMode = AnimeDiscoveryMode.SEASONAL,
            season: AnimeSeason = AnimeSeason.current(),
            year: Int = AnimeSeason.currentYear(),
            sortOrder: AnimeSortOrder = AnimeSortOrder.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            season = season,
            year = year,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        constructor(
            season: AnimeSeason,
            year: Int,
            sortOrder: AnimeSortOrder,
            adultMode: AdultMode = AdultMode.OFF
        ) : this(
            mode = AnimeDiscoveryMode.SEASONAL,
            season = season,
            year = year,
            sortOrder = sortOrder,
            includedTags = emptySet(),
            excludedTags = emptySet(),
            adultMode = adultMode,
            originalLanguages = emptySet()
        )

        constructor(
            season: AnimeSeason,
            year: Int,
            sortOrder: AnimeSortOrder,
            includeAdult: Boolean
        ) : this(
            mode = AnimeDiscoveryMode.SEASONAL,
            season = season,
            year = year,
            sortOrder = sortOrder,
            includedTags = emptySet(),
            excludedTags = emptySet(),
            adultMode = if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF,
            originalLanguages = emptySet()
        )

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    AnimeDiscoveryMode.SEASONAL -> "${season.emoji} ${season.displayName} $year"
                    AnimeDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class Movie(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        val year: Int? = AnimeSeason.currentYear(),
        val startYear: Int? = null,
        val endYear: Int? = year,
        val sortOrder: TmdbMovieSort = TmdbMovieSort.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
            year: Int? = AnimeSeason.currentYear(),
            startYear: Int? = null,
            endYear: Int? = year,
            sortOrder: TmdbMovieSort = TmdbMovieSort.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            year = year,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        constructor(
            year: Int,
            sortOrder: TmdbMovieSort,
            adultMode: AdultMode = AdultMode.OFF
        ) : this(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = year,
            startYear = null,
            endYear = year,
            sortOrder = sortOrder,
            includedTags = emptySet(),
            excludedTags = emptySet(),
            adultMode = adultMode,
            originalLanguages = emptySet()
        )

        constructor(
            year: Int,
            sortOrder: TmdbMovieSort,
            includeAdult: Boolean
        ) : this(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = year,
            startYear = null,
            endYear = year,
            sortOrder = sortOrder,
            includedTags = emptySet(),
            excludedTags = emptySet(),
            adultMode = if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF,
            originalLanguages = emptySet()
        )

        val yearText: String
            get() = when {
                startYear != null && endYear != null && startYear != endYear -> "$startYear–$endYear"
                endYear != null -> "$endYear"
                year != null -> "$year"
                startYear != null -> "$startYear"
                else -> ""
            }

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "🎬 Movies $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Movies"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class Tv(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        val year: Int? = AnimeSeason.currentYear(),
        val startYear: Int? = null,
        val endYear: Int? = year,
        val sortOrder: TmdbTvSort = TmdbTvSort.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
            year: Int? = AnimeSeason.currentYear(),
            startYear: Int? = null,
            endYear: Int? = year,
            sortOrder: TmdbTvSort = TmdbTvSort.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            year = year,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        constructor(
            year: Int,
            sortOrder: TmdbTvSort,
            adultMode: AdultMode = AdultMode.OFF
        ) : this(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = year,
            startYear = null,
            endYear = year,
            sortOrder = sortOrder,
            includedTags = emptySet(),
            excludedTags = emptySet(),
            adultMode = adultMode,
            originalLanguages = emptySet()
        )

        constructor(
            year: Int,
            sortOrder: TmdbTvSort,
            includeAdult: Boolean
        ) : this(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = year,
            startYear = null,
            endYear = year,
            sortOrder = sortOrder,
            includedTags = emptySet(),
            excludedTags = emptySet(),
            adultMode = if (includeAdult) AdultMode.INCLUDE else AdultMode.OFF,
            originalLanguages = emptySet()
        )

        val yearText: String
            get() = when {
                startYear != null && endYear != null && startYear != endYear -> "$startYear–$endYear"
                endYear != null -> "$endYear"
                year != null -> "$year"
                startYear != null -> "$startYear"
                else -> ""
            }

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "📺 TV Shows $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular TV Shows"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class Manga(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        val startYear: Int? = AnimeSeason.currentYear() - 2,
        val endYear: Int? = AnimeSeason.currentYear(),
        val sortOrder: MangaSortOrder = MangaSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
            startYear: Int? = AnimeSeason.currentYear() - 2,
            endYear: Int? = AnimeSeason.currentYear(),
            sortOrder: MangaSortOrder = MangaSortOrder.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        val yearText: String
            get() = when {
                startYear == null && endYear == null -> ""
                startYear == null -> "${endYear ?: ""}"
                endYear == null -> "${startYear}"
                startYear == endYear -> "$startYear"
                else -> "$startYear–$endYear"
            }

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "📖 Manga $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Manga"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class Manhwa(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        val startYear: Int? = AnimeSeason.currentYear() - 2,
        val endYear: Int? = AnimeSeason.currentYear(),
        val sortOrder: MangaSortOrder = MangaSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
            startYear: Int? = AnimeSeason.currentYear() - 2,
            endYear: Int? = AnimeSeason.currentYear(),
            sortOrder: MangaSortOrder = MangaSortOrder.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        val yearText: String
            get() = when {
                startYear == null && endYear == null -> ""
                startYear == null -> "${endYear ?: ""}"
                endYear == null -> "${startYear}"
                startYear == endYear -> "$startYear"
                else -> "$startYear–$endYear"
            }

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "🇰🇷 Manhwa $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Manhwa"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class LightNovel(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        val startYear: Int? = AnimeSeason.currentYear() - 2,
        val endYear: Int? = AnimeSeason.currentYear(),
        val sortOrder: MangaSortOrder = MangaSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
            startYear: Int? = AnimeSeason.currentYear() - 2,
            endYear: Int? = AnimeSeason.currentYear(),
            sortOrder: MangaSortOrder = MangaSortOrder.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        val yearText: String
            get() = when {
                startYear == null && endYear == null -> ""
                startYear == null -> "${endYear ?: ""}"
                endYear == null -> "${startYear}"
                startYear == endYear -> "$startYear"
                else -> "$startYear–$endYear"
            }

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "📜 Light Novels $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Light Novels"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class Book(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
        val startYear: Int? = AnimeSeason.currentYear() - 5,
        val endYear: Int? = AnimeSeason.currentYear(),
        val sortOrder: BookSortOrder = BookSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.BY_YEAR,
            startYear: Int? = AnimeSeason.currentYear() - 5,
            endYear: Int? = AnimeSeason.currentYear(),
            sortOrder: BookSortOrder = BookSortOrder.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet()
        )

        val yearText: String
            get() = when {
                startYear == null && endYear == null -> ""
                startYear == null -> "${endYear ?: ""}"
                endYear == null -> "${startYear}"
                startYear == endYear -> "$startYear"
                else -> "$startYear–$endYear"
            }

        override val label: String
            get() {
                val adultTag = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "📚 Books $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Books"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val tagSummary = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langTag = formatLanguageLabel(originalLanguages)
                return "$base$sortText$tagSummary$langTag$adultTag"
            }
    }

    data class Game(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.MOST_POPULAR,
        val year: Int? = AnimeSeason.currentYear(),
        val startYear: Int? = null,
        val endYear: Int? = year,
        val sortOrder: GameSortOrder = GameSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet(),
        override val includedPlatforms: Set<String> = emptySet(),
        override val excludedPlatforms: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        constructor(
            mode: ContentDiscoveryMode = ContentDiscoveryMode.MOST_POPULAR,
            year: Int? = AnimeSeason.currentYear(),
            startYear: Int? = null,
            endYear: Int? = year,
            sortOrder: GameSortOrder = GameSortOrder.POPULARITY,
            includedTags: Set<String> = emptySet(),
            excludedTags: Set<String> = emptySet(),
            adultMode: AdultMode = AdultMode.OFF,
            originalLanguage: String?
        ) : this(
            mode = mode,
            year = year,
            startYear = startYear,
            endYear = endYear,
            sortOrder = sortOrder,
            includedTags = includedTags,
            excludedTags = excludedTags,
            adultMode = adultMode,
            originalLanguages = originalLanguage?.let { setOf(it) } ?: emptySet(),
            includedPlatforms = emptySet(),
            excludedPlatforms = emptySet()
        )

        val yearText: String
            get() = when {
                startYear != null && endYear != null && startYear != endYear -> "$startYear–$endYear"
                endYear != null -> "$endYear"
                year != null -> "$year"
                startYear != null -> "$startYear"
                else -> ""
            }

        override val label: String
            get() {
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "🎮 Games $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Games"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val platText = formatPlatformLabel(includedPlatforms)
                val tagsText = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val adultText = when (adultMode) {
                    AdultMode.OFF -> ""
                    AdultMode.INCLUDE -> " • 18+"
                    AdultMode.ONLY -> " • 18+ Only"
                }
                return "$base$sortText$platText$tagsText$adultText"
            }
    }

    data class Music(
        val mode: MusicDiscoveryMode = MusicDiscoveryMode.TOP_CHARTS,
        val selectedGenre: String? = null,
        val year: Int? = AnimeSeason.currentYear(),
        val startYear: Int? = null,
        val endYear: Int? = year,
        val sortOrder: MusicSortOrder = MusicSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val adultMode: AdultMode = AdultMode.OFF,
        override val originalLanguages: Set<String> = emptySet(),
        override val includedPlatforms: Set<String> = emptySet(),
        override val excludedPlatforms: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        val yearText: String
            get() = when {
                startYear != null && endYear != null && startYear != endYear -> "$startYear–$endYear"
                endYear != null -> "$endYear"
                year != null -> "$year"
                startYear != null -> "$startYear"
                else -> ""
            }

        override val label: String
            get() {
                val effectiveGenre = selectedGenre?.takeIf { it.isNotBlank() } ?: includedTags.firstOrNull()
                val base = when (mode) {
                    MusicDiscoveryMode.TOP_CHARTS -> "🔥 Top Music Charts"
                    MusicDiscoveryMode.BY_GENRE -> if (!effectiveGenre.isNullOrBlank()) "🎸 $effectiveGenre Music" else "🎸 Music by Genre"
                    MusicDiscoveryMode.BY_YEAR -> "🗓️ Music $yearText".trim()
                }
                val isSingleGenreAsBase = (mode == MusicDiscoveryMode.BY_GENRE && selectedGenre.isNullOrBlank() && includedTags.size == 1 && excludedTags.isEmpty())
                val tagsText = if (isSingleGenreAsBase) "" else formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                val langText = formatLanguageLabel(originalLanguages)
                return "$base$tagsText$langText"
            }
    }

    /** Software Discover filter. Tags are [com.lx.tracklist.data.model.SoftwareGenres] names; no 18+ or language filter. */
    data class Software(
        val mode: ContentDiscoveryMode = ContentDiscoveryMode.MOST_POPULAR,
        val year: Int? = AnimeSeason.currentYear(),
        val startYear: Int? = null,
        val endYear: Int? = year,
        val sortOrder: SoftwareSortOrder = SoftwareSortOrder.POPULARITY,
        override val includedTags: Set<String> = emptySet(),
        override val excludedTags: Set<String> = emptySet(),
        override val includedPlatforms: Set<String> = emptySet(),
        override val excludedPlatforms: Set<String> = emptySet()
    ) : DiscoveryFilter() {
        override val adultMode: AdultMode get() = AdultMode.OFF
        override val originalLanguages: Set<String> get() = emptySet()

        val yearText: String
            get() = when {
                startYear != null && endYear != null && startYear != endYear -> "$startYear–$endYear"
                endYear != null -> "$endYear"
                year != null -> "$year"
                startYear != null -> "$startYear"
                else -> ""
            }

        override val label: String
            get() {
                val base = when (mode) {
                    ContentDiscoveryMode.BY_YEAR -> "💻 Software $yearText".trim()
                    ContentDiscoveryMode.MOST_POPULAR -> "🔥 Most Popular Software"
                }
                val sortText = formatDiscoverySortSuffix(base, sortOrder.displayName)
                val platText = formatPlatformLabel(includedPlatforms)
                val tagsText = formatDiscoveryTagSummary(includedTags.size, excludedTags.size)
                return "$base$sortText$platText$tagsText"
            }
    }
}

/** Concise Discovery Apply button label with optional active-filter count badge (UI-05). */
internal fun formatDiscoverApplyLabel(filterCount: Int): String =
    if (filterCount > 0) "Discover • ${com.lx.tracklist.util.plural(filterCount, "filter")}" else "Discover"
