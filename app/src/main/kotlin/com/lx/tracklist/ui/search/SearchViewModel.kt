package com.lx.tracklist.ui.search

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.remote.BookDetails
import com.lx.tracklist.data.remote.BookMetadataManager
import com.lx.tracklist.data.remote.GameMetadataManager
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.MusicMetadataManager
import com.lx.tracklist.data.remote.MusicSearchResult
import com.lx.tracklist.data.remote.buildGameDescriptionWithMetadata
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.SoftwareDiscoveryRequest
import com.lx.tracklist.data.remote.SoftwareMetadataManager
import com.lx.tracklist.data.remote.SoftwareSearchResult
import com.lx.tracklist.data.remote.matchesDiscoveryFilters
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.repository.MediaRepository
import com.lx.tracklist.util.DurationFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class SearchCategory(val displayName: String, val sourceName: String) {
    ANIME("Anime", "MAL / AniList"),
    MANGA("Manga", "MAL / MangaDex / AniList"),
    MANHWA("Manhwa", "MangaDex / AniList"),
    MOVIES("Movies", "TMDB"),
    TV_SHOWS("TV Shows", "TMDB"),
    BOOKS("Books", "Google Books / Open Library"),
    LIGHT_NOVELS("Light Novels", "AniList / MAL"),
    GAMES("Games", "IGDB / RAWG"),
    MUSIC("Music", "Apple Music / MusicBrainz"),
    SOFTWARE("Software", "Wikidata / Flathub / App Store");

    fun toMediaType(): MediaType = when (this) {
        ANIME -> MediaType.ANIME
        MANGA -> MediaType.MANGA
        MANHWA -> MediaType.MANHWA
        MOVIES -> MediaType.MOVIE
        TV_SHOWS -> MediaType.SHOW
        BOOKS, LIGHT_NOVELS -> MediaType.BOOK
        GAMES -> MediaType.GAME
        MUSIC -> MediaType.MUSIC
        SOFTWARE -> MediaType.SOFTWARE
    }
}

/**
 * Shared Search result card subtitle builder across every media category (PAR-09):
 * `"<creatorRole>: <creator> • <year> • <primary units>"`.
 * Unknown or blank parts are omitted without filler like "Ongoing" or "Track".
 */
internal fun formatSearchCardSubtitle(item: SearchResultItem): String? {
    val parts = mutableListOf<String>()
    val creatorName = item.resolveCreatorDisplay()
    if (!creatorName.isNullOrBlank()) {
        parts.add("${item.mediaType.getCreatorRoleLabel()}: $creatorName")
    }
    item.releaseYear?.trim()?.takeIf { it.isNotBlank() }?.let { parts.add(it) }

    val primaryUnits = when (item.mediaType) {
        MediaType.MUSIC -> item.durationMinutes?.takeIf { it > 0 }?.let { DurationFormatter.formatTrack(it) }
        MediaType.BOOK -> if (item.isLightNovelResult()) {
            val chs = (item.rawBookDetails?.totalChapters ?: item.totalUnits)?.takeIf { it > 0 }?.let { "Ch $it" }
            val vols = item.totalVolumes?.takeIf { it > 0 }?.let { if (it == 1) "1 Vol" else "$it Vols" }
            listOfNotNull(chs, vols).joinToString(" • ").takeIf { it.isNotBlank() }
        } else {
            item.totalUnits?.takeIf { it > 0 }?.let { if (it == 1) "1 Page" else "$it Pages" }
        }
        MediaType.MANGA, MediaType.MANHWA -> {
            item.totalUnits?.takeIf { it > 0 }?.let { "Ch $it" }
                ?: item.totalVolumes?.takeIf { it > 0 }?.let { if (it == 1) "1 Vol" else "$it Vols" }
        }
        MediaType.ANIME -> {
            item.totalUnits?.takeIf { it > 0 }?.let { "$it Ep" }
                ?: item.durationMinutes?.takeIf { it > 0 }?.let { DurationFormatter.formatPerEpisode(it) }
        }
        MediaType.SHOW -> {
            val seasons = (item.totalSeasons ?: item.totalVolumes)?.takeIf { it > 0 }?.let {
                if (it == 1) "1 Season" else "$it Seasons"
            }
            val episodes = item.totalUnits?.takeIf { it > 0 }?.let { "$it Ep" }
            val perEp = item.durationMinutes?.takeIf { it > 0 }?.let { DurationFormatter.formatPerEpisode(it) }
            listOfNotNull(seasons, episodes, perEp).joinToString(" • ").takeIf { it.isNotBlank() }
        }
        MediaType.MOVIE -> item.durationMinutes?.takeIf { it > 0 }?.let { DurationFormatter.formatRuntime(it) }
        MediaType.GAME -> item.durationMinutes?.takeIf { it > 0 }?.let { "Avg 100%: ${DurationFormatter.formatRuntime(it)}" }
        MediaType.SOFTWARE -> item.gamePlatforms
            .filter { it.isNotBlank() }
            .takeIf { it.isNotEmpty() }
            ?.let { plats ->
                val head = plats.take(3).joinToString(" • ")
                if (plats.size > 3) "$head +${plats.size - 3}" else head
            }
    }
    if (!primaryUnits.isNullOrBlank()) {
        parts.add(primaryUnits)
    }
    return parts.joinToString(" • ").takeIf { it.isNotBlank() }
}

/**
 * Shared Search preview-sheet units/runtime formatter across all categories (PAR-09).
 * Omits unknown counts rather than showing placeholder text like "Ongoing" or "unknown".
 */
internal fun formatSearchPreviewUnits(
    item: SearchResultItem,
    detailedSeasons: Int? = item.totalSeasons,
    detailedEpisodes: Int? = item.totalUnits,
    detailedDuration: Int? = item.durationMinutes,
    isLoadingDetails: Boolean = false
): String? = when (item.mediaType) {
    MediaType.SHOW -> {
        val seasonText = (detailedSeasons ?: item.totalSeasons ?: item.totalVolumes)?.takeIf { it > 0 }?.let {
            if (it == 1) "1 Season" else "$it Seasons"
        }
        val epText = (detailedEpisodes ?: item.totalUnits)?.takeIf { it > 0 }?.let { "$it Ep" }
        val durText = (detailedDuration ?: item.durationMinutes)?.takeIf { it > 0 }?.let {
            DurationFormatter.formatPerEpisode(it)
        }
        listOfNotNull(seasonText, epText, durText).joinToString(" • ").ifBlank {
            if (isLoadingDetails) "Loading details..." else null
        }
    }
    MediaType.ANIME -> {
        val eps = (detailedEpisodes ?: item.totalUnits)?.takeIf { it > 0 }?.let { "$it Ep" }
        val dur = (detailedDuration ?: item.durationMinutes)?.takeIf { it > 0 }?.let {
            DurationFormatter.formatPerEpisode(it)
        }
        listOfNotNull(eps, dur).joinToString(" • ").takeIf { it.isNotBlank() }
    }
    MediaType.MOVIE -> {
        (detailedDuration ?: item.durationMinutes)?.takeIf { it > 0 }?.let {
            "${DurationFormatter.formatRuntime(it)} runtime"
        } ?: if (isLoadingDetails) "Loading details..." else null
    }
    MediaType.MANGA, MediaType.MANHWA -> {
        val chs = item.totalUnits?.takeIf { it > 0 }?.let { "Ch $it" }
        val vols = item.totalVolumes?.takeIf { it > 0 }?.let { if (it == 1) "1 Vol" else "$it Vols" }
        listOfNotNull(chs, vols).joinToString(" • ").takeIf { it.isNotBlank() }
    }
    MediaType.BOOK -> if (item.isLightNovelResult()) {
        val chs = (item.rawBookDetails?.totalChapters ?: item.totalUnits)?.takeIf { it > 0 }?.let { "Ch $it" }
        val vols = item.totalVolumes?.takeIf { it > 0 }?.let { if (it == 1) "1 Vol" else "$it Vols" }
        listOfNotNull(chs, vols).joinToString(" • ").takeIf { it.isNotBlank() }
    } else {
        val pages = item.totalUnits?.takeIf { it > 0 }?.let { if (it == 1) "1 Page" else "$it Pages" }
        val vols = item.totalVolumes?.takeIf { it > 0 }?.let { if (it == 1) "1 Vol" else "$it Vols" }
        val chs = item.rawBookDetails?.totalChapters?.takeIf { it > 0 }?.let { "Ch $it" }
        listOfNotNull(pages, vols, chs).joinToString(" • ").takeIf { it.isNotBlank() }
    }
    MediaType.GAME -> item.gamePlatforms.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    MediaType.MUSIC -> {
        val dur = (detailedDuration ?: item.durationMinutes)?.takeIf { it > 0 }?.let { DurationFormatter.formatTrack(it) }
        val album = item.albumName?.takeIf { it.isNotBlank() }
        listOfNotNull(album, dur).joinToString(" • ").takeIf { it.isNotBlank() }
    }
    MediaType.SOFTWARE -> {
        val platParts = item.gamePlatforms.filter { it.isNotBlank() }
        val licensePart = item.rawSoftwareResult?.license?.takeIf { it.isNotBlank() }
        (platParts + listOfNotNull(licensePart)).joinToString(" • ").takeIf { it.isNotBlank() }
    }
}

internal fun formatSearchPlaceholder(category: SearchCategory): String = when (category) {
    SearchCategory.ANIME -> "Search anime (MyAnimeList, AniList)..."
    SearchCategory.MANGA -> "Search manga (MAL, MangaDex, AniList)..."
    SearchCategory.MANHWA -> "Search manhwa (MangaDex, AniList)..."
    SearchCategory.MOVIES -> "Search movies on TMDB..."
    SearchCategory.TV_SHOWS -> "Search TV shows on TMDB..."
    SearchCategory.BOOKS -> "Search books on Google Books / Open Library..."
    SearchCategory.LIGHT_NOVELS -> "Search light novels on AniList / MAL..."
    SearchCategory.GAMES -> "Search games on IGDB / RAWG..."
    SearchCategory.MUSIC -> "Search songs, albums, or artists (Apple Music / MusicBrainz)..."
    SearchCategory.SOFTWARE -> "Search software and apps (Wikidata / Flathub / App Store)..."
}

internal fun formatSearchAttribution(
    category: SearchCategory,
    results: List<SearchResultItem>,
    activeDiscoveryFilter: DiscoveryFilter? = null
): String {
    if (category == SearchCategory.BOOKS &&
        activeDiscoveryFilter is DiscoveryFilter.Book &&
        activeDiscoveryFilter.sortOrder != BookSortOrder.NEWEST &&
        results.isNotEmpty() &&
        results.all { ExternalSources.canonical(it.externalSource, it.externalId) == ExternalSources.GOOGLE_BOOKS }
    ) {
        return "Results from Google Books fallback • Sorted by relevance"
    }
    return when (category) {
        SearchCategory.ANIME -> "Results from MyAnimeList and AniList"
        SearchCategory.MANGA -> "Results from MyAnimeList, MangaDex, and AniList"
        SearchCategory.MANHWA -> "Results fetched from MangaDex / AniList"
        SearchCategory.GAMES -> com.lx.tracklist.data.remote.GameApiConfig.COMBINED_ATTRIBUTION_TEXT
        SearchCategory.MUSIC -> "Results from Apple Music & MusicBrainz"
        SearchCategory.BOOKS -> "Results from Google Books / Open Library"
        SearchCategory.LIGHT_NOVELS -> "Results from AniList (Jikan/MAL fallback)"
        SearchCategory.SOFTWARE -> "Results from Wikidata, Flathub & the App Store"
        else -> "Results fetched from ${category.sourceName}"
    }
}

data class SearchResultItem(
    val externalId: String,
    val externalSource: String, // "MAL", "MangaDex", "AniList", "TMDB", "Google Books", "Open Library", "IGDB", "RAWG"
    val mediaType: MediaType,
    val title: String,
    val alternateTitle: String? = null,
    val posterUrl: String? = null,
    val releaseYear: String? = null,
    val originalLanguage: String? = null,
    val totalUnits: Int? = null,
    val totalVolumes: Int? = null,
    val totalSeasons: Int? = null,
    val durationMinutes: Int? = null,
    val score: Float? = null,
    val scoreSource: String? = null,
    val statusText: String? = null,
    val synopsis: String? = null,
    val isAlreadyInLibrary: Boolean = false,
    val existingEntryId: Long? = null,
    val existingStatus: MediaStatus? = null,
    val author: String? = null,
    val publisher: String? = null,
    val isbn: String? = null,
    val creator: String? = null,
    val albumName: String? = null,
    val musicAlbumId: String? = null,
    val musicTrackNumber: Int? = null,
    val musicArtist: String? = null,
    val rawBookDetails: BookDetails? = null,
    val rawJikanDetails: JikanMediaDetails? = null,
    val rawTmdbResult: TmdbSearchResult? = null,
    val rawGameResult: GameSearchResult? = null,
    val rawMusicResult: MusicSearchResult? = null,
    val rawSoftwareResult: SoftwareSearchResult? = null,
    val gamePlatforms: List<String> = emptyList(),
    val gameGenres: List<String> = emptyList(),
    val gameDevelopers: List<String> = emptyList(),
    val gamePublishers: List<String> = emptyList(),
    val imdbId: String? = null,
    val directMalId: Long? = null,
    val directAniListId: Long? = null,
    val directSiteUrl: String? = null,
    val isLightNovel: Boolean = false,
    val isAdult: Boolean = false
) {
    /**
     * Canonical Light Novel detection rule for search and discovery results, matching
     * [MediaEntry.isLightNovel] for search items before they are inserted into the library.
     */
    fun isLightNovelResult(): Boolean {
        if (mediaType != MediaType.BOOK) return false
        if (isLightNovel) return true
        if (MediaEntry.isLightNovelTypeToken(statusText)) return true
        val canon = ExternalSources.canonical(externalSource, externalId)
        return canon == ExternalSources.MAL || canon == ExternalSources.ANILIST
    }

    /** Singular category label for a single search result (WRD-05). */
    fun singleItemCategoryLabel(): String =
        if (isLightNovelResult()) "Light Novel" else mediaType.singularName

    fun resolveCreatorDisplay(): String? =
        creator?.trim()?.takeIf { it.isNotBlank() }
            ?: author?.trim()?.takeIf { it.isNotBlank() }
            ?: musicArtist?.trim()?.takeIf { it.isNotBlank() }
            ?: rawBookDetails?.authorString?.trim()?.takeIf { it.isNotBlank() }
            ?: rawJikanDetails?.authors?.trim()?.takeIf { it.isNotBlank() }
            ?: gameDevelopers.takeIf { it.isNotEmpty() }?.joinToString(", ")
            ?: rawGameResult?.developers?.takeIf { it.isNotEmpty() }?.joinToString(", ")

    val originalLanguageWithFlag: String?
        get() = OriginalLanguageRegistry.getDisplayWithFlag(originalLanguage)

    val webUrl: String?
        get() {
            if (rawSoftwareResult?.webUrl != null) return rawSoftwareResult.webUrl
            if (rawMusicResult?.webUrl != null) return rawMusicResult.webUrl
            if (rawGameResult?.webUrl != null) return rawGameResult.webUrl
            if (rawJikanDetails?.webUrl != null) return rawJikanDetails.webUrl
            if (rawBookDetails?.infoUrl != null) return rawBookDetails.infoUrl
            if (rawTmdbResult != null) return rawTmdbResult.webUrl
            if (!directSiteUrl.isNullOrBlank()) return directSiteUrl
            if (externalId.isBlank() || externalId == "0") return null

            val isMangaType = mediaType == MediaType.MANGA || mediaType == MediaType.MANHWA || mediaType == MediaType.BOOK
            val canonSource = ExternalSources.canonical(externalSource, externalId)
            return when (canonSource) {
                ExternalSources.MUSICBRAINZ -> "https://musicbrainz.org/recording/$externalId"
                ExternalSources.APPLE_MUSIC -> {
                    val q = listOfNotNull(creator ?: musicArtist, title).joinToString(" ")
                    val encoded = try {
                        android.net.Uri.encode(q)
                    } catch (_: Throwable) {
                        java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20")
                    }
                    "https://music.apple.com/us/search?term=$encoded"
                }
                ExternalSources.RAWG -> "https://rawg.io/games/$externalId"
                ExternalSources.IGDB -> "https://www.igdb.com/games/$externalId"
                ExternalSources.TMDB -> {
                    val type = if (mediaType == MediaType.MOVIE) "movie" else "tv"
                    "https://www.themoviedb.org/$type/$externalId"
                }
                ExternalSources.MANGADEX -> "https://mangadex.org/title/$externalId"
                ExternalSources.ANILIST -> {
                    val type = if (isMangaType) "manga" else "anime"
                    "https://anilist.co/$type/$externalId"
                }
                ExternalSources.KITSU -> {
                    val type = if (isMangaType) "manga" else "anime"
                    if (!externalId.all { it.isDigit() } && externalId.isNotBlank()) {
                        "https://kitsu.app/$type/$externalId"
                    } else {
                        val encoded = android.net.Uri.encode(title.trim())
                        val kitsuId = externalId.takeIf { it.all { c -> c.isDigit() } } ?: "0"
                        "kitsu-resolve://$type?title=$encoded&kitsuId=$kitsuId"
                    }
                }
                ExternalSources.GOOGLE_BOOKS -> "https://books.google.com/books?id=$externalId"
                ExternalSources.OPEN_LIBRARY -> {
                    val cleanKey = externalId.removePrefix("/works/").removePrefix("/").trim()
                    "https://openlibrary.org/works/$cleanKey"
                }
                ExternalSources.WIKIDATA -> "https://www.wikidata.org/wiki/$externalId"
                ExternalSources.FLATHUB -> "https://flathub.org/apps/$externalId"
                ExternalSources.APP_STORE -> "https://apps.apple.com/app/id$externalId"
                else -> {
                    if (mediaType == MediaType.SOFTWARE) {
                        null
                    } else {
                        val type = if (isMangaType) "manga" else "anime"
                        "https://myanimelist.net/$type/$externalId"
                    }
                }
            }
        }

    val openWebLabel: String
        get() = when (ExternalSources.canonical(externalSource, externalId)) {
            ExternalSources.IGDB -> "Open IGDB"
            ExternalSources.RAWG -> "Open RAWG"
            ExternalSources.TMDB -> "Open TMDB"
            ExternalSources.MANGADEX -> "Open MangaDex"
            ExternalSources.ANILIST -> "Open AniList"
            ExternalSources.KITSU -> "Open Kitsu"
            ExternalSources.GOOGLE_BOOKS -> "Open Books"
            ExternalSources.OPEN_LIBRARY -> "Open Library"
            ExternalSources.MUSICBRAINZ -> "Open MusicBrainz"
            ExternalSources.APPLE_MUSIC -> "Open Apple Music"
            ExternalSources.WIKIDATA -> "Open Wikidata"
            ExternalSources.FLATHUB -> "Open Flathub"
            ExternalSources.APP_STORE -> "Open App Store"
            else -> if (mediaType == MediaType.SOFTWARE) "Open" else "Open MAL"
        }
}

data class SearchUiState(
    val query: String = "",
    val selectedCategory: SearchCategory = SearchCategory.ANIME,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    val currentPage: Int = 1,
    val errorMessage: String? = null,
    val results: List<SearchResultItem> = emptyList(),
    val customCategories: List<CustomCategory> = emptyList(),
    val subCategories: List<SubCategory> = emptyList(),
    val userAddedMessage: String? = null,
    val activeDiscoveryFilter: DiscoveryFilter? = null
)

internal fun resolveYearBounds(startYear: Int?, endYear: Int?, year: Int?): Pair<Int?, Int?> {
    val s = startYear ?: year
    val e = endYear ?: year
    return if (s != null && e != null) {
        minOf(s, e) to maxOf(s, e)
    } else {
        s to e
    }
}

internal fun resolveTmdbSingleYearParam(
    mode: ContentDiscoveryMode,
    year: Int?,
    startYear: Int?,
    endYear: Int?
): Int? {
    if (mode != ContentDiscoveryMode.BY_YEAR) return null
    val (minYr, maxYr) = resolveYearBounds(startYear, endYear, year)
    return if (minYr != null && minYr == maxYr) minYr else null
}

internal fun matchesYearBounds(releaseYear: String?, minYear: Int?, maxYear: Int?): Boolean {
    if (minYear == null && maxYear == null) return true
    val yr = releaseYear?.trim()?.toIntOrNull() ?: return false
    if (minYear != null && yr < minYear) return false
    if (maxYear != null && yr > maxYear) return false
    return true
}

internal fun filterAndSortTmdbSearchResults(
    results: List<TmdbSearchResult>,
    filter: DiscoveryFilter
): List<TmdbSearchResult> {
    val isMovie: Boolean
    val isByYear: Boolean
    val minYr: Int?
    val maxYr: Int?
    val movieSort: TmdbMovieSort?
    val tvSort: TmdbTvSort?

    when (filter) {
        is DiscoveryFilter.Movie -> {
            isMovie = true
            isByYear = filter.mode == ContentDiscoveryMode.BY_YEAR
            val bounds = if (isByYear) resolveYearBounds(filter.startYear, filter.endYear, filter.year) else null to null
            minYr = bounds.first
            maxYr = bounds.second
            movieSort = filter.sortOrder
            tvSort = null
        }
        is DiscoveryFilter.Tv -> {
            isMovie = false
            isByYear = filter.mode == ContentDiscoveryMode.BY_YEAR
            val bounds = if (isByYear) resolveYearBounds(filter.startYear, filter.endYear, filter.year) else null to null
            minYr = bounds.first
            maxYr = bounds.second
            movieSort = null
            tvSort = filter.sortOrder
        }
        else -> return results
    }

    val incGenreIds = filter.includedTags.mapNotNull {
        if (isMovie) TmdbTagRegistry.getMovieGenreId(it) else TmdbTagRegistry.getTvGenreId(it)
    }.distinct()
    val excGenreIds = filter.excludedTags.mapNotNull {
        if (isMovie) TmdbTagRegistry.getMovieGenreId(it) else TmdbTagRegistry.getTvGenreId(it)
    }.distinct()

    val filtered = results.filter { item ->
        val adultOk = when (filter.adultMode) {
            AdultMode.ONLY -> item.isAdult
            AdultMode.OFF -> !item.isAdult
            AdultMode.INCLUDE -> true
        }
        if (!adultOk) return@filter false

        if (isByYear && !matchesYearBounds(item.releaseYear, minYr, maxYr)) {
            return@filter false
        }

        if (filter.originalLanguages.isNotEmpty() &&
            !OriginalLanguageRegistry.matchesAny(filter.originalLanguages, item.originalLanguage)
        ) {
            return@filter false
        }

        if (incGenreIds.isNotEmpty() && !incGenreIds.all { it in item.genreIds }) {
            return@filter false
        }

        if (excGenreIds.isNotEmpty() && excGenreIds.any { it in item.genreIds }) {
            return@filter false
        }

        true
    }

    return when {
        movieSort == TmdbMovieSort.RATING || tvSort == TmdbTvSort.RATING ->
            filtered.sortedByDescending { it.voteAverage ?: 0f }
        movieSort == TmdbMovieSort.RELEASE_DATE || tvSort == TmdbTvSort.RELEASE_DATE ->
            filtered.sortedByDescending { it.releaseDate ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 10_000L) }
        movieSort == TmdbMovieSort.POPULARITY || movieSort == TmdbMovieSort.REVENUE || tvSort == TmdbTvSort.POPULARITY ->
            filtered.sortedByDescending { it.popularity ?: 0f }
        else -> filtered
    }
}

internal fun musicGenreMatches(filterTag: String, trackGenre: String): Boolean {
    val cleanFilter = filterTag.trim().lowercase(Locale.ROOT)
    val cleanTrack = trackGenre.trim().lowercase(Locale.ROOT)
    if (cleanFilter.isBlank() || cleanTrack.isBlank()) return false
    if (cleanTrack == cleanFilter || cleanTrack.contains(cleanFilter) || cleanFilter.contains(cleanTrack)) {
        return true
    }
    val filterTokens = cleanFilter.split("/", "&", ",", "-").map { it.trim() }.filter { it.length >= 2 }
    val trackTokens = cleanTrack.split("/", "&", ",", "-").map { it.trim() }.filter { it.length >= 2 }
    return filterTokens.any { ft ->
        trackTokens.any { tt -> tt == ft || tt.contains(ft) || ft.contains(tt) }
    }
}

internal fun filterAndSortMusicSearchResults(
    results: List<MusicSearchResult>,
    filter: DiscoveryFilter.Music
): List<MusicSearchResult> {
    val isByYear = filter.mode == MusicDiscoveryMode.BY_YEAR
    val (minYr, maxYr) = if (isByYear) {
        resolveYearBounds(filter.startYear, filter.endYear, filter.year)
    } else {
        null to null
    }
    val effectiveIncGenres = buildSet {
        filter.selectedGenre?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
        filter.includedTags.mapNotNullTo(this) { it.trim().takeIf { tag -> tag.isNotBlank() } }
    }

    val filtered = results.filter { track ->
        if (isByYear && !matchesYearBounds(track.releaseYear, minYr, maxYr)) {
            return@filter false
        }
        if (filter.originalLanguages.isNotEmpty() &&
            !OriginalLanguageRegistry.matchesAny(filter.originalLanguages, track.originalLanguage)
        ) {
            return@filter false
        }
        if (filter.excludedTags.isNotEmpty() &&
            track.genres.any { g -> filter.excludedTags.any { ex -> musicGenreMatches(ex, g) } }
        ) {
            return@filter false
        }
        if (effectiveIncGenres.isNotEmpty() &&
            track.genres.none { g -> effectiveIncGenres.any { inc -> musicGenreMatches(inc, g) } }
        ) {
            return@filter false
        }
        true
    }

    return when (filter.sortOrder) {
        MusicSortOrder.POPULARITY -> filtered
        MusicSortOrder.RECENT -> filtered.sortedByDescending {
            it.releaseDateMillis ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 1_000_000L)
        }
        MusicSortOrder.TITLE -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
    }
}

internal fun filterAndSortGameSearchResults(
    results: List<GameSearchResult>,
    filter: DiscoveryFilter.Game
): List<GameSearchResult> {
    val isByYear = filter.mode == ContentDiscoveryMode.BY_YEAR
    val (minYr, maxYr) = if (isByYear) {
        resolveYearBounds(filter.startYear, filter.endYear, filter.year)
    } else {
        null to null
    }

    val filtered = if (isByYear && (minYr != null || maxYr != null)) {
        results.filter { matchesYearBounds(it.releaseYear, minYr, maxYr) }
    } else {
        results
    }

    return when (filter.sortOrder) {
        GameSortOrder.POPULARITY -> filtered
        GameSortOrder.RATING -> filtered.sortedByDescending { it.score ?: 0f }
        GameSortOrder.RELEASE_DATE -> filtered.sortedByDescending {
            it.releaseDateMillis ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 10_000L)
        }
    }
}

/** Maps the Software Discover filter to a data-layer browse request; years only count in By Year mode. */
internal fun DiscoveryFilter.Software.toDiscoveryRequest(page: Int): SoftwareDiscoveryRequest {
    val byYear = mode == ContentDiscoveryMode.BY_YEAR
    val (minYr, maxYr) = if (byYear) resolveYearBounds(startYear, endYear, year) else null to null
    return SoftwareDiscoveryRequest(
        byYear = byYear,
        startYear = minYr,
        endYear = maxYr,
        includedTags = includedTags,
        excludedTags = excludedTags,
        includedPlatforms = includedPlatforms,
        excludedPlatforms = excludedPlatforms,
        page = page
    )
}

/**
 * Applies the Software Discover filter to text-search hits: platforms, genres and tags, the year range in
 * By Year mode, then the sort. Most Popular keeps exact title matches for [query] first.
 */
internal fun filterAndSortSoftwareSearchResults(
    results: List<SoftwareSearchResult>,
    filter: DiscoveryFilter.Software,
    query: String
): List<SoftwareSearchResult> {
    val (minYr, maxYr) = if (filter.mode == ContentDiscoveryMode.BY_YEAR) {
        resolveYearBounds(filter.startYear, filter.endYear, filter.year)
    } else {
        null to null
    }
    val filtered = results.filter { hit ->
        matchesYearBounds(hit.releaseYear, minYr, maxYr) &&
            hit.matchesDiscoveryFilters(
                includedTags = filter.includedTags,
                excludedTags = filter.excludedTags,
                includedPlatforms = filter.includedPlatforms,
                excludedPlatforms = filter.excludedPlatforms
            )
    }
    return when (filter.sortOrder) {
        SoftwareSortOrder.POPULARITY -> {
            val normQuery = SoftwareMetadataManager.normalizeTitle(query)
            filtered.sortedWith(
                compareByDescending<SoftwareSearchResult> { normQuery.isNotEmpty() && SoftwareMetadataManager.normalizeTitle(it.title) == normQuery }
                    .thenByDescending { it.popularity ?: -1.0 }
            )
        }
        SoftwareSortOrder.RELEASE_DATE, SoftwareSortOrder.TITLE -> sortSoftwareBrowseResults(filtered, filter.sortOrder)
    }
}

/**
 * Sorts browsed Software (already filtered by the data layer). Most Popular keeps the browse rank,
 * which comes from Wikidata/Wikipedia page views.
 */
internal fun sortSoftwareBrowseResults(
    hits: List<SoftwareSearchResult>,
    sortOrder: SoftwareSortOrder
): List<SoftwareSearchResult> = when (sortOrder) {
    SoftwareSortOrder.POPULARITY -> hits
    SoftwareSortOrder.RELEASE_DATE -> hits.sortedByDescending { it.releaseDateMillis ?: Long.MIN_VALUE }
    SoftwareSortOrder.TITLE -> hits.sortedBy { it.title.lowercase(Locale.ROOT) }
}

internal fun sortFilteredSearchResultItems(
    items: List<SearchResultItem>,
    filter: DiscoveryFilter?
): List<SearchResultItem> {
    return when (filter) {
        is DiscoveryFilter.Movie -> when (filter.sortOrder) {
            TmdbMovieSort.RATING -> items.sortedByDescending { it.score ?: 0f }
            TmdbMovieSort.RELEASE_DATE -> items.sortedByDescending {
                it.rawTmdbResult?.releaseDate ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 10_000L)
            }
            TmdbMovieSort.POPULARITY, TmdbMovieSort.REVENUE -> items.sortedByDescending {
                it.rawTmdbResult?.popularity ?: 0f
            }
        }
        is DiscoveryFilter.Tv -> when (filter.sortOrder) {
            TmdbTvSort.RATING -> items.sortedByDescending { it.score ?: 0f }
            TmdbTvSort.RELEASE_DATE -> items.sortedByDescending {
                it.rawTmdbResult?.releaseDate ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 10_000L)
            }
            TmdbTvSort.POPULARITY -> items.sortedByDescending {
                it.rawTmdbResult?.popularity ?: 0f
            }
        }
        is DiscoveryFilter.Game -> when (filter.sortOrder) {
            GameSortOrder.POPULARITY -> items
            GameSortOrder.RATING -> items.sortedByDescending { it.score ?: 0f }
            GameSortOrder.RELEASE_DATE -> items.sortedByDescending {
                it.rawGameResult?.releaseDateMillis ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 10_000L)
            }
        }
        is DiscoveryFilter.Music -> when (filter.sortOrder) {
            MusicSortOrder.POPULARITY -> items
            MusicSortOrder.RECENT -> items.sortedByDescending {
                it.rawMusicResult?.releaseDateMillis ?: ((it.releaseYear?.toLongOrNull() ?: 0L) * 1_000_000L)
            }
            MusicSortOrder.TITLE -> items.sortedBy { it.title.lowercase(Locale.ROOT) }
        }
        else -> items
    }
}

internal fun resolveDiscoveryTextSearchNotice(filter: DiscoveryFilter, query: String): String? {
    if (query.trim().length < 2) return null
    return when (filter) {
        is DiscoveryFilter.Movie -> if (filter.sortOrder == TmdbMovieSort.REVENUE) {
            "Box Office sort is not available in text search (sorted by popularity)"
        } else null
        is DiscoveryFilter.Book -> when {
            filter.adultMode != AdultMode.OFF -> "18+ filter not applied to book text search"
            filter.includedTags.size > 1 -> "Only the first genre (${filter.includedTags.first()}) is applied to text search"
            else -> null
        }
        is DiscoveryFilter.Game -> if (filter.originalLanguages.isNotEmpty()) {
            "Language filter not applied to game text search"
        } else null
        else -> null
    }
}

internal fun mapSoftwareToSearchResult(hit: SoftwareSearchResult): SearchResultItem {
    val extSource = ExternalSources.canonical(hit.externalSource, hit.externalId) ?: hit.externalSource
    return SearchResultItem(
        externalId = hit.externalId,
        externalSource = extSource,
        mediaType = MediaType.SOFTWARE,
        title = hit.title,
        posterUrl = hit.iconUrl,
        releaseYear = hit.releaseYear,
        score = hit.score,
        scoreSource = if (hit.score != null) ExternalSources.APP_STORE else null,
        statusText = if (hit.releaseDateMillis != null && hit.releaseDateMillis > System.currentTimeMillis()) {
            MediaType.SOFTWARE.unreleasedBadge()
        } else {
            MediaType.SOFTWARE.singularName
        },
        synopsis = hit.summary,
        creator = hit.developer,
        rawSoftwareResult = hit,
        gamePlatforms = hit.platforms,
        gameGenres = hit.tags,
        directSiteUrl = hit.webUrl
    )
}

internal fun supportsSearchPagination(
    category: SearchCategory,
    filter: DiscoveryFilter?
): Boolean = category != SearchCategory.MUSIC &&
    (category != SearchCategory.SOFTWARE || filter is DiscoveryFilter.Software) &&
    filter !is DiscoveryFilter.Music

internal fun resolveCanLoadMoreForSearch(
    category: SearchCategory,
    filter: DiscoveryFilter?,
    resultCount: Int,
    override: Boolean? = null
): Boolean {
    if (!supportsSearchPagination(category, filter)) return false
    return override ?: (resultCount >= 10)
}

/**
 * Resolves the canonical `(externalSource, externalId)` pair for a [JikanMediaDetails] search or
 * discovery item, falling back by canonical provider without mislabeling Kitsu or AniList-only items.
 */
internal fun buildJikanOrBookLibraryEntry(
    item: SearchResultItem,
    targetUserId: Long,
    status: MediaStatus,
    customCategory: String? = null,
    subCategory: String? = null
): MediaEntry {
    val details = item.rawJikanDetails
    val isVideo = item.mediaType == MediaType.ANIME
    val isBook = item.mediaType == MediaType.BOOK
    val isLightNovel = item.isLightNovelResult()
    val resolvedSubCategory = subCategory?.trim()?.takeIf { it.isNotBlank() }
        ?: if (isLightNovel) "Light Novel" else null
    val unit = when {
        isLightNovel -> TrackingUnit.CHAPTERS
        (details?.totalPages ?: 0) > 0 -> TrackingUnit.PAGES
        (details?.totalVolumes ?: 0) > 0 -> TrackingUnit.VOLUMES
        (details?.totalChapters ?: 0) > 0 -> TrackingUnit.CHAPTERS
        isBook -> TrackingUnit.PAGES
        else -> TrackingUnit.CHAPTERS
    }
    val startEpoch = details?.airedStartDate
    val endEpoch = details?.airedEndDate ?: if (isBook && !isLightNovel) startEpoch else null
    val itemExtSrc = ExternalSources.canonical(item.externalSource, item.externalId) ?: item.externalSource
    val itemScoreSrc = details?.externalScoreSource?.let { ExternalSources.canonical(it) ?: it }
        ?: item.scoreSource?.let { ExternalSources.canonical(it) ?: it }
        ?: itemExtSrc
    return MediaEntry(
        userId = targetUserId,
        title = details?.title ?: item.title,
        alternateTitle = details?.alternateTitle ?: item.alternateTitle,
        mediaType = item.mediaType,
        status = status,
        creator = item.author ?: details?.authors ?: item.creator,
        customCategory = customCategory,
        subCategory = resolvedSubCategory,
        externalId = item.externalId,
        externalSource = itemExtSrc,
        externalScore = details?.externalScore ?: item.score,
        externalScoreSource = itemScoreSrc,
        coverImageUri = details?.posterUrl ?: item.posterUrl,
        totalEpisodes = if (isVideo) (details?.totalEpisodes ?: item.totalUnits ?: 0) else 0,
        airedEpisodes = if (isVideo) (details?.airedEpisodes ?: 0) else 0,
        broadcastTime = if (isVideo) details?.broadcastTime else null,
        nextAiringEpoch = if (isVideo) details?.nextAiringEpoch else null,
        totalChapters = when {
            isLightNovel -> details?.totalChapters ?: item.totalUnits ?: 0
            !isVideo && !isBook -> details?.totalChapters ?: item.totalUnits ?: 0
            else -> details?.totalChapters ?: 0
        },
        totalVolumes = if (!isVideo) (details?.totalVolumes ?: item.totalVolumes ?: 0) else 0,
        totalPages = when {
            isLightNovel -> 0
            isBook -> details?.totalPages ?: item.totalUnits ?: 0
            else -> 0
        },
        trackingUnit = unit,
        durationMinutes = details?.durationMinutes,
        episodeLengthMinutes = details?.durationMinutes,
        tags = details?.tags,
        isAdult = (details?.isAdult == true) || (item.rawBookDetails?.isAdult == true) || item.isAdult || MediaEntry.hasAdultTag(details?.tags, item.mediaType),
        description = details?.synopsis ?: item.synopsis,
        airedStartDate = startEpoch,
        airedEndDate = endEpoch,
        isAiring = if (isBook && !isLightNovel) false else (details?.isAiring ?: false),
        originalLanguage = details?.originalLanguage ?: item.originalLanguage
    )
}

internal fun resolveJikanSearchExternalRef(
    details: JikanMediaDetails,
    fallbackPrefix: String,
    fallbackIndex: Int,
    defaultSource: String = ExternalSources.MAL
): Pair<String, String> {
    val ref = details.preferredExternalRef()
    if (ref != null) return ref
    val canonicalProvider = ExternalSources.canonical(details.sourceProvider) ?: defaultSource
    val fallbackId = when (canonicalProvider) {
        ExternalSources.KITSU -> details.kitsuId?.takeIf { it.isNotBlank() }
        ExternalSources.MANGADEX -> details.url?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ExternalSources.ANILIST -> details.aniListId?.takeIf { it > 0 }?.toString()
        ExternalSources.MAL -> details.malId?.takeIf { it > 0 }?.toString()
        else -> null
    } ?: "${fallbackPrefix}_${details.title?.hashCode() ?: fallbackIndex}_$fallbackIndex"
    return canonicalProvider to fallbackId
}

/**
 * Returns the canonical score attribution label for a [JikanMediaDetails] search item, preserving
 * [JikanMediaDetails.externalScoreSource] separately from the stored primary ID source.
 */
internal fun resolveJikanScoreSource(details: JikanMediaDetails, externalSource: String): String {
    return details.externalScoreSource?.let { ExternalSources.canonical(it) ?: it } ?: externalSource
}

class SearchViewModel(
    private val repository: MediaRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    private var searchJob: Job? = null
    private var activeSearchKey: String? = null

    val uiState: StateFlow<SearchUiState> = combine(
        _uiState,
        repository.activeUserMediaSnapshot()
    ) { state: SearchUiState, snapshot ->
        val allEntries = snapshot.entries
        val customCats = snapshot.customCategories
        val subCats = snapshot.subCategories
        val updatedResults = state.results.map { item ->
            val match = allEntries.firstOrNull { entry ->
                entry.matchesExternal(
                    candidateExternalId = item.externalId,
                    candidateExternalSource = item.externalSource,
                    candidateTitle = item.title,
                    candidateMediaType = item.mediaType,
                    candidateReleaseYear = item.releaseYear,
                    candidateAlternateTitle = item.alternateTitle
                ) && (
                    item.mediaType != MediaType.SOFTWARE ||
                        MediaRepository.isSoftwareIdentityCompatible(
                            entry,
                            MediaEntry(
                                title = item.title,
                                mediaType = MediaType.SOFTWARE,
                                status = MediaStatus.PLAN_TO_WATCH,
                                creator = item.creator
                            )
                        )
                    )
            }
            if (match != null) {
                item.copy(
                    isAlreadyInLibrary = true,
                    existingEntryId = match.id,
                    existingStatus = match.status
                )
            } else {
                item.copy(
                    isAlreadyInLibrary = false,
                    existingEntryId = null,
                    existingStatus = null
                )
            }
        }
        state.copy(
            results = updatedResults,
            customCategories = customCats,
            subCategories = subCats
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState()
    )

    fun onQueryChanged(newQuery: String, context: Context? = null) {
        val oldQuery = _uiState.value.query
        val activeFilter = _uiState.value.activeDiscoveryFilter
        _uiState.update { it.copy(query = newQuery) }
        val trimmed = newQuery.trim()
        if (trimmed.length < 2) {
            if (activeFilter != null) {
                // If a discovery filter was active and user cleared their query, reload the seasonal/year list
                if (oldQuery.trim().length >= 2) {
                    reloadDiscoveryFilter(activeFilter, context)
                }
            } else {
                searchJob?.cancel()
                activeSearchKey = null
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        isLoading = false,
                        canLoadMore = false,
                        errorMessage = null
                    )
                }
            }
            return
        }
        if (trimmed == oldQuery.trim() && searchJob?.isActive == true) {
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(300)
            executeSearch(trimmed, _uiState.value.selectedCategory, context)
        }
    }

    fun onCategorySelected(category: SearchCategory, context: Context? = null) {
        if (_uiState.value.selectedCategory == category) return
        searchJob?.cancel()
        activeSearchKey = null
        _uiState.update {
            it.copy(
                selectedCategory = category,
                activeDiscoveryFilter = null,
                results = emptyList(),
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null
            )
        }
        val currentQuery = _uiState.value.query.trim()
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, category, context)
            }
        }
    }

    private fun reloadDiscoveryFilter(filter: DiscoveryFilter, context: Context? = null) {
        when (filter) {
            is DiscoveryFilter.Anime -> applyAnimeDiscoveryFilter(filter)
            is DiscoveryFilter.Movie -> applyMovieDiscoveryFilter(filter, context)
            is DiscoveryFilter.Tv -> applyTvDiscoveryFilter(filter, context)
            is DiscoveryFilter.Manga -> applyMangaDiscoveryFilter(filter, context)
            is DiscoveryFilter.Manhwa -> applyManhwaDiscoveryFilter(filter, context)
            is DiscoveryFilter.LightNovel -> applyLightNovelDiscoveryFilter(filter, context)
            is DiscoveryFilter.Book -> applyBookDiscoveryFilter(filter, context)
            is DiscoveryFilter.Game -> applyGameDiscoveryFilter(filter, context)
            is DiscoveryFilter.Music -> applyMusicDiscoveryFilter(filter, context)
            is DiscoveryFilter.Software -> applySoftwareDiscoveryFilter(filter, context)
        }
    }

    fun applyAnimeDiscoveryFilter(filter: DiscoveryFilter.Anime, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        activeSearchKey = "DISCOVER:ANIME:${filter.mode}:${filter.season}:${filter.year}:${filter.sortOrder}:${filter.includedTags}:${filter.excludedTags}:${filter.adultMode}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.ANIME,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.ANIME, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val detailsList = withContext(Dispatchers.IO) {
                    JikanApiClient.fetchAnimeDiscovery(
                        mode = filter.mode,
                        year = if (filter.mode == AnimeDiscoveryMode.SEASONAL) filter.year else null,
                        season = if (filter.mode == AnimeDiscoveryMode.SEASONAL) filter.season.apiValue else null,
                        sort = filter.sortOrder.apiValue,
                        search = null,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        adultMode = filter.adultMode,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        page = 1
                    ).getOrThrow()
                }
                val mapped = detailsList.mapIndexed { idx, details ->
                    mapJikanToSearchResult(details, idx)
                }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 20
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering anime", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover anime") }
            }
        }
    }

    fun removeAnimeTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Anime ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyAnimeDiscoveryFilter(
            currentFilter.copy(
                includedTags = newIncluded,
                excludedTags = newExcluded
            ),
            context = context
        )
    }

    fun removeMovieTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Movie ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyMovieDiscoveryFilter(
            currentFilter.copy(
                includedTags = newIncluded,
                excludedTags = newExcluded
            ),
            context = context
        )
    }

    fun removeTvTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Tv ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyTvDiscoveryFilter(
            currentFilter.copy(
                includedTags = newIncluded,
                excludedTags = newExcluded
            ),
            context = context
        )
    }

    fun removeMangaTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Manga ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyMangaDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeManhwaTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Manhwa ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyManhwaDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeLightNovelTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.LightNovel ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyLightNovelDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeBookTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Book ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyBookDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeGameTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Game ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyGameDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeMusicTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Music ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applyMusicDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeGamePlatformFilter(platform: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Game ?: return
        val newIncluded = currentFilter.includedPlatforms.filter { !it.equals(platform, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedPlatforms.filter { !it.equals(platform, ignoreCase = true) }.toSet()
        applyGameDiscoveryFilter(
            currentFilter.copy(includedPlatforms = newIncluded, excludedPlatforms = newExcluded),
            context = context
        )
    }

    fun removeSoftwareTagFilter(tag: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Software ?: return
        val newIncluded = currentFilter.includedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedTags.filter { !it.equals(tag, ignoreCase = true) }.toSet()
        applySoftwareDiscoveryFilter(
            currentFilter.copy(includedTags = newIncluded, excludedTags = newExcluded),
            context = context
        )
    }

    fun removeSoftwarePlatformFilter(platform: String, context: Context? = null) {
        val currentFilter = _uiState.value.activeDiscoveryFilter as? DiscoveryFilter.Software ?: return
        val newIncluded = currentFilter.includedPlatforms.filter { !it.equals(platform, ignoreCase = true) }.toSet()
        val newExcluded = currentFilter.excludedPlatforms.filter { !it.equals(platform, ignoreCase = true) }.toSet()
        applySoftwareDiscoveryFilter(
            currentFilter.copy(includedPlatforms = newIncluded, excludedPlatforms = newExcluded),
            context = context
        )
    }

    fun removePlatformFilter(platform: String, context: Context? = null) {
        when (_uiState.value.activeDiscoveryFilter) {
            is DiscoveryFilter.Game -> removeGamePlatformFilter(platform, context)
            is DiscoveryFilter.Software -> removeSoftwarePlatformFilter(platform, context)
            else -> {}
        }
    }

    fun removeTagFilter(tag: String, context: Context? = null) {
        when (_uiState.value.activeDiscoveryFilter) {
            is DiscoveryFilter.Anime -> removeAnimeTagFilter(tag)
            is DiscoveryFilter.Movie -> removeMovieTagFilter(tag, context)
            is DiscoveryFilter.Tv -> removeTvTagFilter(tag, context)
            is DiscoveryFilter.Manga -> removeMangaTagFilter(tag, context)
            is DiscoveryFilter.Manhwa -> removeManhwaTagFilter(tag, context)
            is DiscoveryFilter.LightNovel -> removeLightNovelTagFilter(tag, context)
            is DiscoveryFilter.Book -> removeBookTagFilter(tag, context)
            is DiscoveryFilter.Game -> removeGameTagFilter(tag, context)
            is DiscoveryFilter.Music -> removeMusicTagFilter(tag, context)
            is DiscoveryFilter.Software -> removeSoftwareTagFilter(tag, context)
            null -> {}
        }
    }

    fun applyMangaDiscoveryFilter(filter: DiscoveryFilter.Manga, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        activeSearchKey = "DISCOVER:MANGA:${filter.mode}:${filter.startYear}:${filter.endYear}:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags}:${filter.excludedTags}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.MANGA,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.MANGA, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    JikanApiClient.fetchMangaDiscovery(
                        isManhwa = false,
                        isLightNovel = false,
                        mode = filter.mode,
                        startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sort = filter.sortOrder.apiValue,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        adultMode = filter.adultMode,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        page = 1
                    ).getOrThrow()
                }
                val mapped = list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx, MediaType.MANGA) }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 15
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering manga", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover manga") }
            }
        }
    }

    fun applyManhwaDiscoveryFilter(filter: DiscoveryFilter.Manhwa, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        activeSearchKey = "DISCOVER:MANHWA:${filter.mode}:${filter.startYear}:${filter.endYear}:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags}:${filter.excludedTags}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.MANHWA,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.MANHWA, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    JikanApiClient.fetchMangaDiscovery(
                        isManhwa = true,
                        isLightNovel = false,
                        mode = filter.mode,
                        startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sort = filter.sortOrder.apiValue,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        adultMode = filter.adultMode,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        page = 1
                    ).getOrThrow()
                }
                val mapped = list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx, MediaType.MANHWA) }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 15
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering manhwa", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover manhwa") }
            }
        }
    }

    fun applyLightNovelDiscoveryFilter(filter: DiscoveryFilter.LightNovel, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        activeSearchKey = "DISCOVER:LN:${filter.mode}:${filter.startYear}:${filter.endYear}:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags}:${filter.excludedTags}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.LIGHT_NOVELS,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.LIGHT_NOVELS, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    JikanApiClient.fetchMangaDiscovery(
                        isManhwa = false,
                        isLightNovel = true,
                        mode = filter.mode,
                        startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sort = filter.sortOrder.apiValue,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        adultMode = filter.adultMode,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        page = 1
                    ).getOrThrow()
                }
                val mapped = list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx, MediaType.BOOK) }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 15
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering light novels", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover light novels") }
            }
        }
    }

    fun applyBookDiscoveryFilter(filter: DiscoveryFilter.Book, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        activeSearchKey = "DISCOVER:BOOK:${filter.mode}:${filter.startYear}:${filter.endYear}:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags}:${filter.excludedTags}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.BOOKS,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.BOOKS, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    BookMetadataManager.discoverBooks(
                        mode = filter.mode,
                        startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sort = filter.sortOrder,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        adultMode = filter.adultMode,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        page = 1,
                        context = context
                    ).getOrThrow()
                }
                val mapped = list.mapIndexed { idx, b -> mapBookToSearchResult(b, idx) }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 15
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering books", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover books") }
            }
        }
    }

    fun applyMovieDiscoveryFilter(
        filter: DiscoveryFilter.Movie,
        context: Context? = null
    ) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        val yearPart = filter.year?.toString() ?: "ALL"
        activeSearchKey = "DISCOVER:MOVIE:${filter.mode}:$yearPart:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags.sorted()}:${filter.excludedTags.sorted()}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.MOVIES,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.MOVIES, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    TmdbApiClient.discoverMovies(
                        year = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.year else null,
                        startYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sortBy = filter.sortOrder.apiValue,
                        page = 1,
                        adultMode = filter.adultMode,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        context = context
                    ).getOrThrow()
                }
                val mapped = list.map { tmdb ->
                    mapTmdbToSearchResult(tmdb, isMovie = true)
                }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 20
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering movies", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover movies") }
            }
        }
    }

    fun applyTvDiscoveryFilter(
        filter: DiscoveryFilter.Tv,
        context: Context? = null
    ) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        val yearPart = filter.year?.toString() ?: "ALL"
        activeSearchKey = "DISCOVER:TV:${filter.mode}:$yearPart:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags.sorted()}:${filter.excludedTags.sorted()}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.TV_SHOWS,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.TV_SHOWS, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val list = withContext(Dispatchers.IO) {
                    TmdbApiClient.discoverTvShows(
                        year = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.year else null,
                        startYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sortBy = filter.sortOrder.apiValue,
                        page = 1,
                        adultMode = filter.adultMode,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        originalLanguages = filter.originalLanguages,
                        originalLanguage = filter.originalLanguage,
                        context = context
                    ).getOrThrow()
                }
                val mapped = list.map { tmdb ->
                    mapTmdbToSearchResult(tmdb, isMovie = false)
                }
                _uiState.update {
                    it.copy(
                        results = mapped,
                        isLoading = false,
                        currentPage = 1,
                        canLoadMore = mapped.size >= 20
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error discovering TV shows", e)
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message ?: "Failed to discover TV shows") }
            }
        }
    }

    fun applyGameDiscoveryFilter(filter: DiscoveryFilter.Game, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        val yearPart = filter.year?.toString() ?: filter.endYear?.toString() ?: "ALL"
        activeSearchKey = "DISCOVER:GAME:${filter.mode}:$yearPart:${filter.sortOrder}:${filter.adultMode}:${filter.includedTags.sorted()}:${filter.excludedTags.sorted()}:${filter.originalLanguages.sorted()}:${filter.includedPlatforms.sorted()}:${filter.excludedPlatforms.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.GAMES,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.GAMES, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val results = withContext(Dispatchers.IO) {
                    val appContext = context ?: com.lx.tracklist.LXApplication.instance
                    val res = GameMetadataManager.discoverGames(
                        context = appContext,
                        year = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.year else null,
                        startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sort = filter.sortOrder.apiValue,
                        limit = 20,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags,
                        adultMode = filter.adultMode,
                        includedPlatforms = filter.includedPlatforms,
                        excludedPlatforms = filter.excludedPlatforms
                    )
                    if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to discover games")
                    res.getOrDefault(emptyList()).map { game -> mapGameToSearchResult(game) }
                }
                _uiState.update {
                    it.copy(
                        results = results,
                        isLoading = false,
                        canLoadMore = results.size >= 15,
                        errorMessage = if (results.isEmpty()) "No games found matching filter" else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        isLoading = false,
                        errorMessage = e.message ?: "Failed to discover games"
                    )
                }
            }
        }
    }

    fun applySoftwareDiscoveryFilter(filter: DiscoveryFilter.Software, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        activeSearchKey = "DISCOVER:SOFTWARE:${filter.mode}:${filter.startYear}:${filter.endYear}:${filter.year}:${filter.sortOrder}:${filter.includedTags.sorted()}:${filter.excludedTags.sorted()}:${filter.includedPlatforms.sorted()}:${filter.excludedPlatforms.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.SOFTWARE,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.SOFTWARE, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    SoftwareMetadataManager.discoverSoftware(filter.toDiscoveryRequest(page = 1)).getOrThrow()
                }
                val results = sortSoftwareBrowseResults(page.hits, filter.sortOrder)
                    .map { mapSoftwareToSearchResult(it) }
                _uiState.update {
                    it.copy(
                        results = results,
                        isLoading = false,
                        canLoadMore = page.hasMore,
                        errorMessage = if (results.isEmpty() && !page.hasMore) "No software found matching filter" else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        isLoading = false,
                        errorMessage = e.message ?: "Failed to discover software"
                    )
                }
            }
        }
    }

    fun applyMusicDiscoveryFilter(filter: DiscoveryFilter.Music, context: Context? = null) {
        searchJob?.cancel()
        val currentQuery = _uiState.value.query.trim()
        val yearPart = filter.year?.toString() ?: filter.endYear?.toString() ?: "ALL"
        activeSearchKey = "DISCOVER:MUSIC:${filter.mode}:${filter.selectedGenre}:$yearPart:${filter.sortOrder}:${filter.includedTags.sorted()}:${filter.excludedTags.sorted()}:${filter.originalLanguages.sorted()}"
        _uiState.update {
            it.copy(
                selectedCategory = SearchCategory.MUSIC,
                activeDiscoveryFilter = filter,
                isLoading = true,
                currentPage = 1,
                canLoadMore = false,
                errorMessage = null,
                results = emptyList()
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, SearchCategory.MUSIC, context)
            }
            return
        }
        searchJob = viewModelScope.launch {
            try {
                val results = withContext(Dispatchers.IO) {
                    val res = MusicMetadataManager.discoverMusic(
                        mode = filter.mode,
                        genre = filter.selectedGenre ?: filter.includedTags.firstOrNull(),
                        year = if (filter.mode == MusicDiscoveryMode.BY_YEAR) (filter.endYear ?: filter.year ?: filter.startYear) else null,
                        startYear = if (filter.mode == MusicDiscoveryMode.BY_YEAR) filter.startYear else null,
                        endYear = if (filter.mode == MusicDiscoveryMode.BY_YEAR) filter.endYear else null,
                        sortOrder = filter.sortOrder,
                        limit = 30,
                        originalLanguages = filter.originalLanguages,
                        includedTags = filter.includedTags,
                        excludedTags = filter.excludedTags
                    )
                    if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to discover music")
                    res.getOrDefault(emptyList()).map { music -> mapMusicToSearchResult(music) }
                }
                _uiState.update {
                    it.copy(
                        results = results,
                        isLoading = false,
                        canLoadMore = false,
                        errorMessage = if (results.isEmpty()) "No tracks found matching filter" else null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        isLoading = false,
                        errorMessage = e.message ?: "Failed to discover music"
                    )
                }
            }
        }
    }

    private data class FilteredSearchOutcome(
        val items: List<SearchResultItem>,
        val lastPage: Int = 1,
        val canLoadMoreOverride: Boolean? = null
    )

    private fun fetchTmdbFilteredTextPage(
        startPage: Int,
        filter: DiscoveryFilter,
        query: String,
        context: Context?
    ): FilteredSearchOutcome {
        val isMovie: Boolean
        val singleYear: Int?
        val adultMode: AdultMode
        when (filter) {
            is DiscoveryFilter.Movie -> {
                isMovie = true
                singleYear = resolveTmdbSingleYearParam(filter.mode, filter.year, filter.startYear, filter.endYear)
                adultMode = filter.adultMode
            }
            is DiscoveryFilter.Tv -> {
                isMovie = false
                singleYear = resolveTmdbSingleYearParam(filter.mode, filter.year, filter.startYear, filter.endYear)
                adultMode = filter.adultMode
            }
            else -> return FilteredSearchOutcome(emptyList(), startPage, false)
        }

        val collected = mutableListOf<TmdbSearchResult>()
        var scanPage = startPage.coerceAtLeast(1)
        var hasMoreRaw = false
        val maxPagesToScan = 3

        for (step in 0 until maxPagesToScan) {
            val rawList = if (isMovie) {
                TmdbApiClient.searchMoviesMultiple(
                    title = query,
                    year = singleYear,
                    adultMode = adultMode,
                    page = scanPage,
                    context = context
                ).getOrThrow()
            } else {
                TmdbApiClient.searchTvMultiple(
                    title = query,
                    year = singleYear,
                    adultMode = adultMode,
                    page = scanPage,
                    context = context
                ).getOrThrow()
            }

            val filtered = filterAndSortTmdbSearchResults(rawList, filter)
            collected.addAll(filtered)
            hasMoreRaw = rawList.size >= 20
            if (collected.isNotEmpty() || !hasMoreRaw) {
                break
            }
            scanPage++
        }

        val sorted = filterAndSortTmdbSearchResults(
            collected.distinctBy { it.tmdbId },
            filter
        )
        return FilteredSearchOutcome(
            items = sorted.map { mapTmdbToSearchResult(it, isMovie = isMovie) },
            lastPage = scanPage,
            canLoadMoreOverride = hasMoreRaw && scanPage < 500
        )
    }

    fun loadMore(context: Context? = null) {
        val currentState = _uiState.value
        if (currentState.isLoading || currentState.isLoadingMore || !currentState.canLoadMore) return
        if (!supportsSearchPagination(currentState.selectedCategory, currentState.activeDiscoveryFilter)) {
            _uiState.update { it.copy(canLoadMore = false, isLoadingMore = false) }
            return
        }

        val nextPage = currentState.currentPage + 1
        _uiState.update { it.copy(isLoadingMore = true) }

        viewModelScope.launch {
            try {
                val outcome: FilteredSearchOutcome = withContext(Dispatchers.IO) {
                    val filter = currentState.activeDiscoveryFilter
                    val query = currentState.query.trim()
                    when {
                        filter is DiscoveryFilter.Anime -> {
                            val detailsList = JikanApiClient.fetchAnimeDiscovery(
                                mode = filter.mode,
                                year = if (filter.mode == AnimeDiscoveryMode.SEASONAL) filter.year else null,
                                season = if (filter.mode == AnimeDiscoveryMode.SEASONAL) filter.season.apiValue else null,
                                sort = filter.sortOrder.apiValue,
                                search = if (query.length >= 2) query else null,
                                includedTags = filter.includedTags,
                                excludedTags = filter.excludedTags,
                                adultMode = filter.adultMode,
                                originalLanguages = filter.originalLanguages,
                                originalLanguage = filter.originalLanguage,
                                page = nextPage
                            ).getOrThrow()
                            FilteredSearchOutcome(
                                items = detailsList.mapIndexed { idx, details ->
                                    mapJikanToSearchResult(details, currentState.results.size + idx)
                                },
                                lastPage = nextPage
                            )
                        }
                        filter is DiscoveryFilter.Movie -> {
                            if (query.length >= 2) {
                                fetchTmdbFilteredTextPage(
                                    startPage = nextPage,
                                    filter = filter,
                                    query = query,
                                    context = context
                                )
                            } else {
                                val list = TmdbApiClient.discoverMovies(
                                    year = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.year else null,
                                    startYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.startYear else null,
                                    endYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.endYear else null,
                                    sortBy = filter.sortOrder.apiValue,
                                    page = nextPage,
                                    adultMode = filter.adultMode,
                                    includedTags = filter.includedTags,
                                    excludedTags = filter.excludedTags,
                                    originalLanguages = filter.originalLanguages,
                                    originalLanguage = filter.originalLanguage,
                                    context = context
                                ).getOrThrow()
                                FilteredSearchOutcome(
                                    items = list.map { mapTmdbToSearchResult(it, isMovie = true) },
                                    lastPage = nextPage
                                )
                            }
                        }
                        filter is DiscoveryFilter.Tv -> {
                            if (query.length >= 2) {
                                fetchTmdbFilteredTextPage(
                                    startPage = nextPage,
                                    filter = filter,
                                    query = query,
                                    context = context
                                )
                            } else {
                                val list = TmdbApiClient.discoverTvShows(
                                    year = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.year else null,
                                    startYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.startYear else null,
                                    endYear = if (filter.mode == TmdbDiscoveryMode.BY_YEAR) filter.endYear else null,
                                    sortBy = filter.sortOrder.apiValue,
                                    page = nextPage,
                                    adultMode = filter.adultMode,
                                    includedTags = filter.includedTags,
                                    excludedTags = filter.excludedTags,
                                    originalLanguages = filter.originalLanguages,
                                    originalLanguage = filter.originalLanguage,
                                    context = context
                                ).getOrThrow()
                                FilteredSearchOutcome(
                                    items = list.map { mapTmdbToSearchResult(it, isMovie = false) },
                                    lastPage = nextPage
                                )
                            }
                        }
                        filter is DiscoveryFilter.Manga -> {
                            val list = JikanApiClient.fetchMangaDiscovery(
                                isManhwa = false,
                                isLightNovel = false,
                                mode = filter.mode,
                                startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                                endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                                sort = filter.sortOrder.apiValue,
                                search = if (query.length >= 2) query else null,
                                includedTags = filter.includedTags,
                                excludedTags = filter.excludedTags,
                                adultMode = filter.adultMode,
                                originalLanguages = filter.originalLanguages,
                                originalLanguage = filter.originalLanguage,
                                page = nextPage
                            ).getOrThrow()
                            FilteredSearchOutcome(
                                items = list.mapIndexed { idx, d -> mapJikanToSearchResult(d, currentState.results.size + idx, MediaType.MANGA) },
                                lastPage = nextPage
                            )
                        }
                        filter is DiscoveryFilter.Manhwa -> {
                            val list = JikanApiClient.fetchMangaDiscovery(
                                isManhwa = true,
                                isLightNovel = false,
                                mode = filter.mode,
                                startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                                endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                                sort = filter.sortOrder.apiValue,
                                search = if (query.length >= 2) query else null,
                                includedTags = filter.includedTags,
                                excludedTags = filter.excludedTags,
                                adultMode = filter.adultMode,
                                originalLanguages = filter.originalLanguages,
                                originalLanguage = filter.originalLanguage,
                                page = nextPage
                            ).getOrThrow()
                            FilteredSearchOutcome(
                                items = list.mapIndexed { idx, d -> mapJikanToSearchResult(d, currentState.results.size + idx, MediaType.MANHWA) },
                                lastPage = nextPage
                            )
                        }
                        filter is DiscoveryFilter.LightNovel -> {
                            val list = JikanApiClient.fetchMangaDiscovery(
                                isManhwa = false,
                                isLightNovel = true,
                                mode = filter.mode,
                                startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                                endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                                sort = filter.sortOrder.apiValue,
                                search = if (query.length >= 2) query else null,
                                includedTags = filter.includedTags,
                                excludedTags = filter.excludedTags,
                                adultMode = filter.adultMode,
                                originalLanguages = filter.originalLanguages,
                                originalLanguage = filter.originalLanguage,
                                page = nextPage
                            ).getOrThrow()
                            FilteredSearchOutcome(
                                items = list.mapIndexed { idx, d -> mapJikanToSearchResult(d, currentState.results.size + idx, MediaType.BOOK) },
                                lastPage = nextPage
                            )
                        }
                        filter is DiscoveryFilter.Book -> {
                            val list = BookMetadataManager.discoverBooks(
                                mode = filter.mode,
                                startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                                endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                                sort = filter.sortOrder,
                                search = if (query.length >= 2) query else null,
                                includedTags = filter.includedTags,
                                excludedTags = filter.excludedTags,
                                adultMode = filter.adultMode,
                                originalLanguages = filter.originalLanguages,
                                originalLanguage = filter.originalLanguage,
                                page = nextPage,
                                context = context
                            ).getOrThrow()
                            FilteredSearchOutcome(
                                items = list.mapIndexed { idx, b -> mapBookToSearchResult(b, currentState.results.size + idx) },
                                lastPage = nextPage
                            )
                        }
                        filter is DiscoveryFilter.Game -> {
                            val appContext = context ?: com.lx.tracklist.LXApplication.instance
                            val list = if (query.isNotBlank()) {
                                val raw = GameMetadataManager.searchGames(
                                    context = appContext,
                                    query = query,
                                    limit = 20,
                                    page = nextPage,
                                    includedPlatforms = filter.includedPlatforms,
                                    excludedPlatforms = filter.excludedPlatforms,
                                    includedTags = filter.includedTags,
                                    excludedTags = filter.excludedTags,
                                    adultMode = filter.adultMode,
                                    year = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.year else null,
                                    startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                                    endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null
                                ).getOrThrow()
                                filterAndSortGameSearchResults(raw, filter)
                            } else {
                                GameMetadataManager.discoverGames(
                                    context = appContext,
                                    year = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.year else null,
                                    startYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.startYear else null,
                                    endYear = if (filter.mode == ContentDiscoveryMode.BY_YEAR) filter.endYear else null,
                                    sort = filter.sortOrder.apiValue,
                                    limit = 20,
                                    page = nextPage,
                                    includedTags = filter.includedTags,
                                    excludedTags = filter.excludedTags,
                                    adultMode = filter.adultMode,
                                    includedPlatforms = filter.includedPlatforms,
                                    excludedPlatforms = filter.excludedPlatforms
                                ).getOrThrow()
                            }
                            FilteredSearchOutcome(
                                items = list.map { game -> mapGameToSearchResult(game) },
                                lastPage = nextPage
                            )
                        }
                        filter is DiscoveryFilter.Music -> {
                            FilteredSearchOutcome(emptyList(), nextPage, canLoadMoreOverride = false)
                        }
                        filter is DiscoveryFilter.Software -> {
                            if (query.length >= 2) {
                                FilteredSearchOutcome(emptyList(), nextPage, canLoadMoreOverride = false)
                            } else {
                                val page = SoftwareMetadataManager.discoverSoftware(filter.toDiscoveryRequest(nextPage)).getOrThrow()
                                FilteredSearchOutcome(
                                    items = sortSoftwareBrowseResults(page.hits, filter.sortOrder)
                                        .map { mapSoftwareToSearchResult(it) },
                                    lastPage = nextPage,
                                    canLoadMoreOverride = page.hasMore
                                )
                            }
                        }
                        currentState.selectedCategory == SearchCategory.MOVIES && query.length >= 2 -> {
                            val list = TmdbApiClient.searchMoviesMultiple(
                                title = query,
                                page = nextPage,
                                context = context
                            ).getOrThrow()
                            FilteredSearchOutcome(list.map { mapTmdbToSearchResult(it, isMovie = true) }, nextPage)
                        }
                        currentState.selectedCategory == SearchCategory.TV_SHOWS && query.length >= 2 -> {
                            val list = TmdbApiClient.searchTvMultiple(
                                title = query,
                                page = nextPage,
                                context = context
                            ).getOrThrow()
                            FilteredSearchOutcome(list.map { mapTmdbToSearchResult(it, isMovie = false) }, nextPage)
                        }
                        currentState.selectedCategory == SearchCategory.GAMES && query.length >= 2 -> {
                            val appContext = context ?: com.lx.tracklist.LXApplication.instance
                            val list = GameMetadataManager.searchGames(appContext, query, limit = 20, page = nextPage).getOrThrow()
                            FilteredSearchOutcome(list.map { game -> mapGameToSearchResult(game) }, nextPage)
                        }
                        currentState.selectedCategory == SearchCategory.ANIME && query.length >= 2 -> {
                            val list = JikanApiClient.searchJikanMultiple(query, isManga = false, limit = 20, page = nextPage).getOrThrow()
                            FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, currentState.results.size + idx, MediaType.ANIME) }, nextPage)
                        }
                        currentState.selectedCategory == SearchCategory.MANGA && query.length >= 2 -> {
                            val list = JikanApiClient.searchJikanMultiple(query, isManga = true, limit = 20, page = nextPage).getOrThrow()
                            FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, currentState.results.size + idx, MediaType.MANGA) }, nextPage)
                        }
                        currentState.selectedCategory == SearchCategory.MANHWA && query.length >= 2 -> {
                            val list = JikanApiClient.queryAniListMultiple(query, isManga = true, subType = "manhwa", limit = 20, page = nextPage).getOrThrow()
                            FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, currentState.results.size + idx, MediaType.MANHWA) }, nextPage)
                        }
                        currentState.selectedCategory == SearchCategory.LIGHT_NOVELS && query.length >= 2 -> {
                            val list = BookMetadataManager.searchLightNovels(query, limit = 20, page = nextPage).getOrThrow()
                            FilteredSearchOutcome(
                                list.mapIndexed { idx, details ->
                                    mapLightNovelToSearchResult(details, idx, currentState.results.size + idx)
                                },
                                nextPage
                            )
                        }
                        currentState.selectedCategory == SearchCategory.BOOKS && query.length >= 2 -> {
                            val list = BookMetadataManager.searchBooks(query, context, limit = 20, page = nextPage).getOrThrow()
                            FilteredSearchOutcome(list.mapIndexed { idx, b -> mapBookToSearchResult(b, currentState.results.size + idx) }, nextPage)
                        }
                        else -> FilteredSearchOutcome(emptyList(), nextPage)
                    }
                }

                _uiState.update { state ->
                    val merged = (state.results + outcome.items).distinctBy { "${it.externalSource}_${it.externalId}" }
                    val finalResults = if (state.activeDiscoveryFilter != null && state.query.trim().length >= 2) {
                        sortFilteredSearchResultItems(merged, state.activeDiscoveryFilter)
                    } else {
                        merged
                    }
                    val hasMore = if (!supportsSearchPagination(state.selectedCategory, state.activeDiscoveryFilter)) {
                        false
                    } else {
                        outcome.canLoadMoreOverride
                            ?: (outcome.items.isNotEmpty() && merged.size > state.results.size)
                    }
                    state.copy(
                        results = finalResults,
                        currentPage = outcome.lastPage,
                        canLoadMore = hasMore,
                        isLoadingMore = false
                    )
                }
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Error loading more results", e)
                _uiState.update { it.copy(isLoadingMore = false, canLoadMore = false) }
            }
        }
    }

    fun clearDiscoveryFilter(context: Context? = null) {
        searchJob?.cancel()
        activeSearchKey = null
        val currentQuery = _uiState.value.query.trim()
        val currentCategory = _uiState.value.selectedCategory
        _uiState.update {
            it.copy(
                activeDiscoveryFilter = null,
                results = emptyList(),
                currentPage = 1,
                canLoadMore = false,
                isLoading = currentQuery.length >= 2,
                errorMessage = null
            )
        }
        if (currentQuery.length >= 2) {
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, currentCategory, context)
            }
        }
    }

    private fun mapGameToSearchResult(game: GameSearchResult): SearchResultItem {
        val extSource = ExternalSources.canonical(game.externalSource, game.externalId) ?: game.externalSource
        return SearchResultItem(
            externalId = game.externalId,
            externalSource = extSource,
            mediaType = MediaType.GAME,
            title = game.title,
            alternateTitle = game.alternateTitle,
            posterUrl = game.coverUrl,
            releaseYear = game.releaseYear,
            score = game.score,
            scoreSource = extSource,
            statusText = if (game.releaseDateMillis != null && game.releaseDateMillis > System.currentTimeMillis()) {
                MediaType.GAME.unreleasedBadge()
            } else {
                MediaType.GAME.singularName
            },
            synopsis = game.summary,
            creator = game.developers.takeIf { it.isNotEmpty() }?.joinToString(", "),
            rawGameResult = game,
            gamePlatforms = game.platforms,
            gameGenres = game.genres,
            gameDevelopers = game.developers,
            gamePublishers = game.publishers,
            isAdult = game.isAdult
        )
    }

    private fun mapMusicToSearchResult(music: MusicSearchResult): SearchResultItem {
        val extSource = ExternalSources.canonical(music.externalSource, music.externalId) ?: music.externalSource
        return SearchResultItem(
            externalId = music.externalId,
            externalSource = extSource,
            mediaType = MediaType.MUSIC,
            title = music.title,
            alternateTitle = music.alternateTitle,
            posterUrl = music.coverUrl ?: music.albumCoverUrl,
            releaseYear = music.releaseYear,
            originalLanguage = music.originalLanguage,
            durationMinutes = music.durationSeconds,
            score = music.score,
            scoreSource = extSource,
            statusText = if (music.releaseDateMillis != null && music.releaseDateMillis > System.currentTimeMillis()) {
                MediaType.MUSIC.unreleasedBadge()
            } else {
                MediaType.MUSIC.singularName
            },
            synopsis = if (!music.albumName.isNullOrBlank()) "Album: ${music.albumName}" else null,
            creator = music.artist,
            albumName = music.albumName,
            musicAlbumId = music.musicAlbumId,
            musicTrackNumber = music.trackNumber,
            musicArtist = music.artist,
            rawMusicResult = music,
            directSiteUrl = music.webUrl
        )
    }

    private fun mapJikanToSearchResult(
        details: JikanMediaDetails,
        idx: Int,
        mediaType: MediaType = MediaType.ANIME
    ): SearchResultItem {
        val (extSource, extId) = resolveJikanSearchExternalRef(
            details = details,
            fallbackPrefix = when {
                ExternalSources.canonical(details.sourceProvider) == ExternalSources.MANGADEX -> "md"
                mediaType == MediaType.ANIME -> "anime"
                else -> "ani"
            },
            fallbackIndex = idx
        )
        val isNypOrNya = (details.airedStartDate != null && details.airedStartDate > System.currentTimeMillis()) ||
                (details.nextAiringEpoch != null && details.nextAiringEpoch > System.currentTimeMillis() && (details.airedEpisodes ?: 0) == 0)
        val status = when {
            isNypOrNya -> mediaType.unreleasedBadge()
            mediaType == MediaType.BOOK -> "Light Novel"
            details.isAiring == true -> mediaType.ongoingLabel() ?: "Ongoing"
            else -> "Finished"
        }
        val resolvedLang = OriginalLanguageRegistry.normalizeToIso6391(details.originalLanguage)
        return SearchResultItem(
            externalId = extId,
            externalSource = extSource,
            mediaType = mediaType,
            title = details.title ?: "Unknown",
            alternateTitle = details.alternateTitle,
            posterUrl = details.posterUrl,
            releaseYear = details.airedStartDate?.let { extractYear(it) },
            originalLanguage = resolvedLang,
            totalUnits = if (mediaType == MediaType.ANIME) details.totalEpisodes else details.totalChapters,
            totalVolumes = details.totalVolumes,
            durationMinutes = details.durationMinutes,
            score = details.externalScore,
            scoreSource = resolveJikanScoreSource(details, extSource),
            statusText = status,
            synopsis = details.synopsis,
            author = details.authors,
            rawJikanDetails = details,
            directMalId = details.malId?.takeIf { it > 0 },
            directAniListId = details.aniListId?.takeIf { it > 0 },
            directSiteUrl = details.url ?: details.webUrl,
            isLightNovel = (mediaType == MediaType.BOOK),
            isAdult = details.isAdult == true
        )
    }

    private fun mapLightNovelToSearchResult(details: JikanMediaDetails, idx: Int, offsetIdx: Int = idx): SearchResultItem {
        val (extSource, extId) = resolveJikanSearchExternalRef(
            details = details,
            fallbackPrefix = "ln",
            fallbackIndex = offsetIdx,
            defaultSource = ExternalSources.ANILIST
        )
        val isNyp = (details.airedStartDate != null && details.airedStartDate > System.currentTimeMillis()) ||
                (details.nextAiringEpoch != null && details.nextAiringEpoch > System.currentTimeMillis() && (details.airedEpisodes ?: 0) == 0)
        return SearchResultItem(
            externalId = extId,
            externalSource = extSource,
            mediaType = MediaType.BOOK,
            title = details.title ?: "Unknown",
            alternateTitle = details.alternateTitle,
            posterUrl = details.posterUrl,
            releaseYear = details.airedStartDate?.let { extractYear(it) },
            originalLanguage = OriginalLanguageRegistry.normalizeToIso6391(details.originalLanguage),
            totalUnits = details.totalChapters,
            totalVolumes = details.totalVolumes,
            score = details.externalScore,
            scoreSource = resolveJikanScoreSource(details, extSource),
            statusText = if (isNyp) "NYP" else "Light Novel",
            synopsis = details.synopsis,
            author = details.authors,
            rawJikanDetails = details,
            directMalId = details.malId?.takeIf { it > 0 },
            directAniListId = details.aniListId?.takeIf { it > 0 },
            directSiteUrl = details.url ?: details.webUrl,
            isLightNovel = true,
            isAdult = details.isAdult == true
        )
    }

    private fun mapBookToSearchResult(book: BookDetails, idx: Int): SearchResultItem {
        val jikanDetails = book.toJikanMediaDetails()
        val extId = if (book.id.isNotBlank()) book.id else "book_${book.title.hashCode()}_$idx"
        val extSource = ExternalSources.canonical(book.sourceProvider) ?: book.sourceProvider
        val scoreSrc = (book.scoreSource ?: extSource).let { ExternalSources.canonical(it) ?: it }
        val synopsisText = book.description?.takeIf { it.isNotBlank() } ?: book.buildDescriptionWithMetadata()
        return SearchResultItem(
            externalId = extId,
            externalSource = extSource,
            mediaType = MediaType.BOOK,
            title = book.title,
            alternateTitle = book.subtitle,
            posterUrl = book.coverUrl,
            releaseYear = book.publishedDate?.take(4),
            originalLanguage = OriginalLanguageRegistry.normalizeToIso6391(book.language),
            totalUnits = book.pageCount,
            score = book.averageScore,
            scoreSource = scoreSrc,
            statusText = "Book",
            synopsis = synopsisText,
            author = book.authorString.takeIf { it.isNotBlank() },
            publisher = book.publisher,
            isbn = book.primaryIsbn,
            rawBookDetails = book,
            rawJikanDetails = jikanDetails,
            isAdult = book.isAdult
        )
    }

    private fun mapTmdbToSearchResult(tmdb: TmdbSearchResult, isMovie: Boolean): SearchResultItem {
        val targetType = if (isMovie) MediaType.MOVIE else MediaType.SHOW
        val isNya = tmdb.releaseDate != null && tmdb.releaseDate > System.currentTimeMillis()
        return SearchResultItem(
            externalId = tmdb.tmdbId.toString(),
            externalSource = ExternalSources.TMDB,
            mediaType = targetType,
            title = tmdb.title,
            alternateTitle = tmdb.originalTitle,
            posterUrl = tmdb.posterUrl,
            releaseYear = tmdb.releaseYear,
            originalLanguage = tmdb.originalLanguage,
            score = tmdb.voteAverage,
            scoreSource = ExternalSources.TMDB,
            statusText = if (isNya) targetType.unreleasedBadge() else targetType.singularName,
            synopsis = tmdb.overview,
            rawTmdbResult = tmdb,
            isAdult = tmdb.isAdult
        )
    }

    fun submitSearch(context: Context? = null) {
        val currentQuery = _uiState.value.query.trim()
        val currentCategory = _uiState.value.selectedCategory
        val activeFilter = _uiState.value.activeDiscoveryFilter
        if (currentQuery.length >= 2) {
            val searchKey = if (activeFilter != null) "$currentCategory:$currentQuery:${activeFilter.hashCode()}" else "$currentCategory:$currentQuery"
            // If the exact same search is already actively executing, let it finish instead of cancelling & restarting
            if (searchJob?.isActive == true && activeSearchKey == searchKey && _uiState.value.isLoading) {
                return
            }
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, currentCategory, context)
            }
        }
    }

    private suspend fun executeSearch(
        query: String,
        category: SearchCategory,
        context: Context?
    ) {
        val activeFilter = _uiState.value.activeDiscoveryFilter
        val searchKey = if (activeFilter != null) "$category:$query:${activeFilter.hashCode()}" else "$category:$query"
        activeSearchKey = searchKey
        _uiState.update { it.copy(isLoading = true, errorMessage = null, currentPage = 1, canLoadMore = false) }

        try {
            val outcome = withContext(Dispatchers.IO) {
                // If a discovery filter is active, perform scoped search obeying every filter constraint!
                if (activeFilter != null) {
                    when (activeFilter) {
                        is DiscoveryFilter.Anime -> {
                            val list = JikanApiClient.fetchAnimeDiscovery(
                                mode = activeFilter.mode,
                                year = if (activeFilter.mode == AnimeDiscoveryMode.SEASONAL) activeFilter.year else null,
                                season = if (activeFilter.mode == AnimeDiscoveryMode.SEASONAL) activeFilter.season.apiValue else null,
                                sort = activeFilter.sortOrder.apiValue,
                                search = query,
                                includedTags = activeFilter.includedTags,
                                excludedTags = activeFilter.excludedTags,
                                adultMode = activeFilter.adultMode,
                                originalLanguages = activeFilter.originalLanguages,
                                originalLanguage = activeFilter.originalLanguage,
                                page = 1
                            ).getOrThrow()
                            return@withContext FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx) })
                        }
                        is DiscoveryFilter.Movie -> {
                            return@withContext fetchTmdbFilteredTextPage(
                                startPage = 1,
                                filter = activeFilter,
                                query = query,
                                context = context
                            )
                        }
                        is DiscoveryFilter.Tv -> {
                            return@withContext fetchTmdbFilteredTextPage(
                                startPage = 1,
                                filter = activeFilter,
                                query = query,
                                context = context
                            )
                        }
                        is DiscoveryFilter.Manga -> {
                            val list = JikanApiClient.fetchMangaDiscovery(
                                isManhwa = false,
                                isLightNovel = false,
                                mode = activeFilter.mode,
                                startYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                endYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.endYear else null,
                                sort = activeFilter.sortOrder.apiValue,
                                search = query,
                                includedTags = activeFilter.includedTags,
                                excludedTags = activeFilter.excludedTags,
                                adultMode = activeFilter.adultMode,
                                originalLanguages = activeFilter.originalLanguages,
                                originalLanguage = activeFilter.originalLanguage,
                                page = 1
                            ).getOrThrow()
                            return@withContext FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx, MediaType.MANGA) })
                        }
                        is DiscoveryFilter.Manhwa -> {
                            val list = JikanApiClient.fetchMangaDiscovery(
                                isManhwa = true,
                                isLightNovel = false,
                                mode = activeFilter.mode,
                                startYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                endYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.endYear else null,
                                sort = activeFilter.sortOrder.apiValue,
                                search = query,
                                includedTags = activeFilter.includedTags,
                                excludedTags = activeFilter.excludedTags,
                                adultMode = activeFilter.adultMode,
                                originalLanguages = activeFilter.originalLanguages,
                                originalLanguage = activeFilter.originalLanguage,
                                page = 1
                            ).getOrThrow()
                            return@withContext FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx, MediaType.MANHWA) })
                        }
                        is DiscoveryFilter.LightNovel -> {
                            val list = JikanApiClient.fetchMangaDiscovery(
                                isManhwa = false,
                                isLightNovel = true,
                                mode = activeFilter.mode,
                                startYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                endYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.endYear else null,
                                sort = activeFilter.sortOrder.apiValue,
                                search = query,
                                includedTags = activeFilter.includedTags,
                                excludedTags = activeFilter.excludedTags,
                                adultMode = activeFilter.adultMode,
                                originalLanguages = activeFilter.originalLanguages,
                                originalLanguage = activeFilter.originalLanguage,
                                page = 1
                            ).getOrThrow()
                            return@withContext FilteredSearchOutcome(list.mapIndexed { idx, d -> mapJikanToSearchResult(d, idx, MediaType.BOOK) })
                        }
                        is DiscoveryFilter.Book -> {
                            val list = BookMetadataManager.discoverBooks(
                                mode = activeFilter.mode,
                                startYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                endYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.endYear else null,
                                sort = activeFilter.sortOrder,
                                search = query,
                                includedTags = activeFilter.includedTags,
                                excludedTags = activeFilter.excludedTags,
                                adultMode = activeFilter.adultMode,
                                originalLanguages = activeFilter.originalLanguages,
                                originalLanguage = activeFilter.originalLanguage,
                                page = 1,
                                context = context
                            ).getOrThrow()
                            return@withContext FilteredSearchOutcome(list.mapIndexed { idx, b -> mapBookToSearchResult(b, idx) })
                        }
                        is DiscoveryFilter.Game -> {
                            val appContext = context ?: com.lx.tracklist.LXApplication.instance
                            val rawList = if (query.isNotBlank()) {
                                GameMetadataManager.searchGames(
                                    context = appContext,
                                    query = query,
                                    limit = 20,
                                    page = 1,
                                    includedPlatforms = activeFilter.includedPlatforms,
                                    excludedPlatforms = activeFilter.excludedPlatforms,
                                    includedTags = activeFilter.includedTags,
                                    excludedTags = activeFilter.excludedTags,
                                    adultMode = activeFilter.adultMode,
                                    year = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.year else null,
                                    startYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                    endYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.endYear else null
                                ).getOrThrow()
                            } else {
                                GameMetadataManager.discoverGames(
                                    context = appContext,
                                    year = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.year else null,
                                    startYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                    endYear = if (activeFilter.mode == ContentDiscoveryMode.BY_YEAR) activeFilter.endYear else null,
                                    sort = activeFilter.sortOrder.apiValue,
                                    limit = 20,
                                    includedTags = activeFilter.includedTags,
                                    excludedTags = activeFilter.excludedTags,
                                    adultMode = activeFilter.adultMode,
                                    includedPlatforms = activeFilter.includedPlatforms,
                                    excludedPlatforms = activeFilter.excludedPlatforms
                                ).getOrThrow()
                            }
                            val constrained = if (query.isNotBlank()) {
                                filterAndSortGameSearchResults(rawList, activeFilter)
                            } else rawList
                            return@withContext FilteredSearchOutcome(
                                items = constrained.map { game -> mapGameToSearchResult(game) },
                                lastPage = 1,
                                canLoadMoreOverride = rawList.size >= 20 || constrained.size >= 15
                            )
                        }
                        is DiscoveryFilter.Music -> {
                            val list = if (query.isNotBlank()) {
                                val hasPostFilters = activeFilter.mode == MusicDiscoveryMode.BY_YEAR ||
                                    activeFilter.selectedGenre != null ||
                                    activeFilter.includedTags.isNotEmpty()
                                val rawList = MusicMetadataManager.searchMusic(
                                    query = query,
                                    limit = if (hasPostFilters) 50 else 20,
                                    originalLanguages = activeFilter.originalLanguages,
                                    excludedTags = activeFilter.excludedTags
                                ).getOrThrow()
                                filterAndSortMusicSearchResults(rawList, activeFilter)
                            } else {
                                MusicMetadataManager.discoverMusic(
                                    mode = activeFilter.mode,
                                    genre = activeFilter.selectedGenre ?: activeFilter.includedTags.firstOrNull(),
                                    year = if (activeFilter.mode == MusicDiscoveryMode.BY_YEAR) (activeFilter.endYear ?: activeFilter.year ?: activeFilter.startYear) else null,
                                    startYear = if (activeFilter.mode == MusicDiscoveryMode.BY_YEAR) activeFilter.startYear else null,
                                    endYear = if (activeFilter.mode == MusicDiscoveryMode.BY_YEAR) activeFilter.endYear else null,
                                    sortOrder = activeFilter.sortOrder,
                                    limit = 30,
                                    originalLanguages = activeFilter.originalLanguages,
                                    includedTags = activeFilter.includedTags,
                                    excludedTags = activeFilter.excludedTags
                                ).getOrThrow()
                            }
                            return@withContext FilteredSearchOutcome(
                                items = list.map { music -> mapMusicToSearchResult(music) },
                                lastPage = 1,
                                canLoadMoreOverride = false
                            )
                        }
                        is DiscoveryFilter.Software -> {
                            if (query.isNotBlank()) {
                                val raw = SoftwareMetadataManager.searchSoftware(query, limit = 20).getOrThrow()
                                return@withContext FilteredSearchOutcome(
                                    items = filterAndSortSoftwareSearchResults(raw, activeFilter, query)
                                        .map { mapSoftwareToSearchResult(it) },
                                    lastPage = 1,
                                    canLoadMoreOverride = false
                                )
                            }
                            val page = SoftwareMetadataManager.discoverSoftware(activeFilter.toDiscoveryRequest(page = 1)).getOrThrow()
                            return@withContext FilteredSearchOutcome(
                                items = sortSoftwareBrowseResults(page.hits, activeFilter.sortOrder)
                                    .map { mapSoftwareToSearchResult(it) },
                                lastPage = 1,
                                canLoadMoreOverride = page.hasMore
                            )
                        }
                    }
                }

                val plainItems = when (category) {
                    SearchCategory.ANIME -> {
                        supervisorScope {
                            val jikanDeferred = async {
                                try {
                                    JikanApiClient.searchJikanDirect(query, isManga = false, limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }
                            val anilistDeferred = async {
                                try {
                                    JikanApiClient.queryAniListMultiple(query, isManga = false, limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }

                            val anilistRes = try {
                                anilistDeferred.await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val anilistList = anilistRes.getOrDefault(emptyList())

                            // If AniList already has results, wait at most 1800ms for Jikan so user gets fast results
                            val jikanTimeout = if (anilistList.isNotEmpty()) 1800L else 3500L
                            val jikanRes = try {
                                withTimeoutOrNull(jikanTimeout) {
                                    jikanDeferred.await()
                                } ?: run {
                                    Log.w("SearchViewModel", "Jikan anime search for '$query' exceeded ${jikanTimeout}ms; falling back to AniList")
                                    jikanDeferred.cancel()
                                    Result.failure(Exception("Search timed out"))
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val jikanList = jikanRes.getOrDefault(emptyList())

                            val seenKeys = mutableSetOf<String>()
                            val combined = mutableListOf<JikanMediaDetails>()

                            for (item in jikanList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seenKeys.add(key)) combined.add(item)
                            }
                            for (item in anilistList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seenKeys.add(key)) combined.add(item)
                            }

                            // If still empty (e.g. Jikan timed out and AniList had no results/error), query Kitsu as fallback
                            if (combined.isEmpty()) {
                                try {
                                    val kitsuList = com.lx.tracklist.data.remote.KitsuApiClient.searchAnimeMultiple(query, limit = 20).getOrDefault(emptyList())
                                    for (item in kitsuList) {
                                        val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                        if (seenKeys.add(key)) combined.add(item)
                                    }
                                } catch (_: Exception) {}
                            }

                            if (combined.isEmpty() && jikanRes.isFailure && anilistRes.isFailure) {
                                val err = jikanRes.exceptionOrNull()
                                val msg = if (err?.message?.contains("time", ignoreCase = true) == true) {
                                    "Search timed out. Please check your network and try again."
                                } else {
                                    err?.message ?: anilistRes.exceptionOrNull()?.message ?: "Failed to fetch anime"
                                }
                                throw Exception(msg)
                            }

                            combined.mapIndexed { idx, details ->
                                mapJikanToSearchResult(details, idx, MediaType.ANIME)
                            }
                        }
                    }
                    SearchCategory.MANGA -> {
                        supervisorScope {
                            val mangaDexDeferred = async {
                                try {
                                    MangaDexApiClient.searchMangaMultiple(query, isManhwa = false, limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }
                            val jikanDeferred = async {
                                try {
                                    JikanApiClient.searchJikanDirect(query, isManga = true, limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }
                            val anilistDeferred = async {
                                try {
                                    JikanApiClient.queryAniListMultiple(query, isManga = true, limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }

                            val mangaDexRes = try {
                                mangaDexDeferred.await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val anilistRes = try {
                                anilistDeferred.await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val mangaDexList = mangaDexRes.getOrDefault(emptyList())
                            val anilistList = anilistRes.getOrDefault(emptyList())
                            val hasFastResults = mangaDexList.isNotEmpty() || anilistList.isNotEmpty()

                            // If MangaDex or AniList already returned results, wait at most 1800ms for Jikan
                            val jikanTimeout = if (hasFastResults) 1800L else 3500L
                            val jikanRes = try {
                                withTimeoutOrNull(jikanTimeout) {
                                    jikanDeferred.await()
                                } ?: run {
                                    jikanDeferred.cancel()
                                    Result.failure(Exception("Search timed out"))
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val jikanList = jikanRes.getOrDefault(emptyList())

                            val seenKeys = mutableSetOf<String>()
                            val combined = mutableListOf<JikanMediaDetails>()

                            // Add MAL results first if available
                            for (item in jikanList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seenKeys.add(key)) combined.add(item)
                            }
                            // Then add MangaDex results
                            for (item in mangaDexList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seenKeys.add(key)) combined.add(item)
                            }
                            // Then add AniList results if list is short
                            if (combined.size < 10) {
                                for (item in anilistList) {
                                    val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                    if (seenKeys.add(key)) combined.add(item)
                                }
                            }

                            if (combined.isEmpty() && jikanRes.isFailure && mangaDexRes.isFailure) {
                                throw jikanRes.exceptionOrNull() ?: mangaDexRes.exceptionOrNull() ?: Exception("Failed to fetch manga")
                            }

                            combined.mapIndexed { idx, details ->
                                mapJikanToSearchResult(details, idx, MediaType.MANGA)
                            }
                        }
                    }
                    SearchCategory.MANHWA -> {
                        supervisorScope {
                            val mangaDexDeferred = async {
                                try {
                                    MangaDexApiClient.searchMangaMultiple(query, isManhwa = true, limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }
                            val anilistDeferred = async {
                                try {
                                    JikanApiClient.queryAniListMultiple(query, isManga = true, subType = "manhwa", limit = 20)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                            }

                            val mangaDexRes = try {
                                mangaDexDeferred.await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val anilistRes = try {
                                anilistDeferred.await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Result.failure(e)
                            }

                            val mangaDexList = mangaDexRes.getOrDefault(emptyList())
                            val anilistList = anilistRes.getOrDefault(emptyList())

                            val seenKeys = mutableSetOf<String>()
                            val combined = mutableListOf<JikanMediaDetails>()

                            for (item in mangaDexList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seenKeys.add(key)) combined.add(item)
                            }
                            for (item in anilistList) {
                                val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: continue
                                if (seenKeys.add(key)) combined.add(item)
                            }

                            if (combined.isEmpty()) {
                                val jikanRes = try {
                                    withTimeoutOrNull(2500L) {
                                        JikanApiClient.searchJikanDirect(query, isManga = true, subType = "manhwa", limit = 20)
                                    } ?: Result.failure(Exception("Search timed out"))
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Result.failure(e)
                                }
                                combined.addAll(jikanRes.getOrDefault(emptyList()))
                            }

                            if (combined.isEmpty() && mangaDexRes.isFailure && anilistRes.isFailure) {
                                throw mangaDexRes.exceptionOrNull() ?: anilistRes.exceptionOrNull() ?: Exception("Failed to fetch manhwa")
                            }

                            combined.mapIndexed { idx, details ->
                                mapJikanToSearchResult(details, idx, MediaType.MANHWA)
                            }
                        }
                    }
                    SearchCategory.MOVIES -> {
                        val res = TmdbApiClient.searchMoviesMultiple(query, context)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to search TMDB movies")
                        res.getOrDefault(emptyList()).map { mapTmdbToSearchResult(it, isMovie = true) }
                    }
                    SearchCategory.TV_SHOWS -> {
                        val res = TmdbApiClient.searchTvMultiple(query, context)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to search TMDB TV")
                        res.getOrDefault(emptyList()).map { mapTmdbToSearchResult(it, isMovie = false) }
                    }
                    SearchCategory.BOOKS -> {
                        val res = BookMetadataManager.searchBooks(query, context, limit = 20)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to fetch books")
                        res.getOrDefault(emptyList()).mapIndexed { idx, book -> mapBookToSearchResult(book, idx) }
                    }
                    SearchCategory.LIGHT_NOVELS -> {
                        val res = BookMetadataManager.searchLightNovels(query, limit = 20)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to fetch light novels")
                        res.getOrDefault(emptyList()).mapIndexed { idx, details ->
                            mapLightNovelToSearchResult(details, idx)
                        }
                    }
                    SearchCategory.GAMES -> {
                        val appContext = context ?: com.lx.tracklist.LXApplication.instance
                        val res = GameMetadataManager.searchGames(appContext, query, limit = 20)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to search games")
                        res.getOrDefault(emptyList()).map { game -> mapGameToSearchResult(game) }
                    }
                    SearchCategory.MUSIC -> {
                        val res = MusicMetadataManager.searchMusic(query, limit = 20)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to search music")
                        res.getOrDefault(emptyList()).map { music -> mapMusicToSearchResult(music) }
                    }
                    SearchCategory.SOFTWARE -> {
                        val res = SoftwareMetadataManager.searchSoftware(query, limit = 20)
                        if (res.isFailure) throw res.exceptionOrNull() ?: Exception("Failed to search software")
                        res.getOrDefault(emptyList()).map { sw -> mapSoftwareToSearchResult(sw) }
                    }
                }
                FilteredSearchOutcome(
                    items = plainItems,
                    lastPage = 1,
                    canLoadMoreOverride = if (category == SearchCategory.MUSIC || category == SearchCategory.SOFTWARE) false else null
                )
            }

            // Guard against stale results: only update UI if query and category still match current state
            if (_uiState.value.query.trim() == query && _uiState.value.selectedCategory == category) {
                _uiState.update {
                    it.copy(
                        results = outcome.items,
                        isLoading = false,
                        currentPage = outcome.lastPage,
                        canLoadMore = resolveCanLoadMoreForSearch(
                            category = category,
                            filter = activeFilter,
                            resultCount = outcome.items.size,
                            override = outcome.canLoadMoreOverride
                        ),
                        errorMessage = if (outcome.items.isEmpty()) "No results found for '$query'" else null
                    )
                }
            }
        } catch (e: CancellationException) {
            // Rethrow so coroutine cancellation behaves properly.
            // Do NOT overwrite UI state with cancellation errors or set isLoading = false.
            throw e
        } catch (e: Exception) {
            if (_uiState.value.query.trim() == query && _uiState.value.selectedCategory == category) {
                val cleanMsg = e.message?.takeIf { msg ->
                    msg.isNotBlank() && !msg.contains("cancel", ignoreCase = true)
                } ?: "An error occurred while searching."
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        isLoading = false,
                        errorMessage = cleanMsg
                    )
                }
            }
        } finally {
            if (activeSearchKey == searchKey) {
                activeSearchKey = null
            }
        }
    }

    fun addToLibrary(
        item: SearchResultItem,
        status: MediaStatus,
        customCategory: String? = null,
        subCategory: String? = null,
        context: Context? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val targetUserId = repository.activeUser.value.id
                val entry: MediaEntry = if (item.mediaType == MediaType.GAME) {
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
                    val platforms = fullDetails?.platforms?.takeIf { it.isNotEmpty() } ?: item.gamePlatforms
                    val gameGenres = fullDetails?.genres?.takeIf { it.isNotEmpty() } ?: item.gameGenres.takeIf { it.isNotEmpty() } ?: item.rawGameResult?.genres.orEmpty()
                    val gameDevs = fullDetails?.developers?.takeIf { it.isNotEmpty() } ?: item.gameDevelopers.takeIf { it.isNotEmpty() } ?: item.rawGameResult?.developers.orEmpty()
                    val gamePubs = fullDetails?.publishers?.takeIf { it.isNotEmpty() } ?: item.gamePublishers.takeIf { it.isNotEmpty() } ?: item.rawGameResult?.publishers.orEmpty()
                    val gameSummary = fullDetails?.summary ?: item.synopsis

                    val gameExtSrc = (fullDetails?.externalSource ?: item.externalSource)
                        .let { ExternalSources.canonical(it, fullDetails?.externalId ?: item.externalId) ?: it }
                    val gameScoreSrc = (fullDetails?.ratingSource ?: item.scoreSource ?: gameExtSrc)
                        .let { ExternalSources.canonical(it) ?: it }
                    MediaEntry(
                        userId = targetUserId,
                        title = fullDetails?.title ?: item.title,
                        alternateTitle = fullDetails?.alternateTitles?.firstOrNull() ?: item.alternateTitle,
                        mediaType = MediaType.GAME,
                        status = status,
                        creator = gameDevs.firstOrNull() ?: item.creator,
                        customCategory = customCategory,
                        subCategory = subCategory,
                        externalId = fullDetails?.externalId ?: item.externalId,
                        externalSource = gameExtSrc,
                        externalScore = fullDetails?.rating ?: item.score,
                        externalScoreSource = gameScoreSrc,
                        coverImageUri = fullDetails?.coverUrl ?: item.posterUrl,
                        tags = gameGenres.joinToString(", ").takeIf { it.isNotBlank() },
                        isAdult = (fullDetails?.isAdult == true) || item.isAdult || (item.rawGameResult?.isAdult == true) || MediaEntry.hasAdultTag(gameGenres.joinToString(", "), MediaType.GAME),
                        description = fullDetails?.buildDescriptionWithMetadata()
                            ?: buildGameDescriptionWithMetadata(gameSummary, gameDevs, gamePubs),
                        airedStartDate = fullDetails?.releaseDateMillis,
                        durationMinutes = fullDetails?.completionTimeMinutes ?: item.durationMinutes,
                        trackingUnit = TrackingUnit.PERCENTAGE,
                        gamePlatforms = MediaEntry.formatGamePlatforms(platforms),
                        isGameFranchise = false,
                        gameSeriesEntriesJson = null,
                        relatedEntriesJson = if (fullDetails != null && fullDetails.relatedItems.isNotEmpty()) com.google.gson.Gson().toJson(fullDetails.relatedItems) else null
                    )
                } else if (ExternalSources.canonical(item.externalSource, item.externalId) == ExternalSources.TMDB) {
                    val tmdbId = item.externalId.toLongOrNull() ?: 0L
                    if (item.mediaType == MediaType.MOVIE) {
                        val fullDetails = TmdbApiClient.fetchMovieDetails(tmdbId, context).getOrNull()
                        val movieAiredStartDate = fullDetails?.airedStartDate ?: item.rawTmdbResult?.releaseDate
                        val movieAiredEndDate = fullDetails?.airedEndDate ?: movieAiredStartDate
                        val movieScore = fullDetails?.externalScore ?: item.score
                        MediaEntry(
                            userId = targetUserId,
                            title = fullDetails?.title ?: item.title,
                            alternateTitle = fullDetails?.alternateTitle ?: item.alternateTitle,
                            mediaType = MediaType.MOVIE,
                            status = status,
                            creator = fullDetails?.resolveCreatorFor(false) ?: item.creator,
                            customCategory = customCategory,
                            subCategory = subCategory,
                            externalId = item.externalId,
                            externalSource = ExternalSources.TMDB,
                            externalScore = movieScore,
                            externalScoreSource = if (movieScore != null) ExternalSources.TMDB else null,
                            coverImageUri = fullDetails?.posterUrl ?: item.posterUrl,
                            durationMinutes = fullDetails?.durationMinutes ?: item.durationMinutes,
                            tags = fullDetails?.tags,
                            isAdult = (fullDetails?.isAdult == true) || item.isAdult || MediaEntry.hasAdultTag(fullDetails?.tags, MediaType.MOVIE),
                            description = fullDetails?.buildDescriptionWithMetadata() ?: item.synopsis,
                            airedStartDate = movieAiredStartDate,
                            airedEndDate = movieAiredEndDate,
                            movieSeriesName = fullDetails?.movieSeriesName,
                            movieSeriesNumber = fullDetails?.movieSeriesNumber,
                            originalLanguage = fullDetails?.originalLanguage ?: item.originalLanguage ?: item.rawTmdbResult?.originalLanguage
                        )
                    } else {
                        val fullDetails = TmdbApiClient.fetchTvDetails(tmdbId, context).getOrNull()
                        val tvIsAiring = fullDetails?.isAiring ?: false
                        val tvAiredStartDate = fullDetails?.airedStartDate ?: item.rawTmdbResult?.releaseDate
                        val tvAiredEndDate = if (tvIsAiring) null else (fullDetails?.airedEndDate ?: fullDetails?.airedStartDate)
                        val tvScore = fullDetails?.externalScore ?: item.score
                        MediaEntry(
                            userId = targetUserId,
                            title = fullDetails?.title ?: item.title,
                            alternateTitle = fullDetails?.alternateTitle ?: item.alternateTitle,
                            mediaType = MediaType.SHOW,
                            status = status,
                            creator = fullDetails?.resolveCreatorFor(true) ?: item.creator,
                            customCategory = customCategory,
                            subCategory = subCategory,
                            externalId = item.externalId,
                            externalSource = ExternalSources.TMDB,
                            externalScore = tvScore,
                            externalScoreSource = if (tvScore != null) ExternalSources.TMDB else null,
                            coverImageUri = fullDetails?.posterUrl ?: item.posterUrl,
                            totalEpisodes = fullDetails?.totalEpisodes ?: 0,
                            totalSeasons = fullDetails?.totalSeasons ?: 1,
                            seasonEpisodesJson = fullDetails?.seasonEpisodes?.let { MediaEntry.formatSeasonEpisodes(it) },
                            episodeLengthMinutes = fullDetails?.durationMinutes,
                            tags = fullDetails?.tags,
                            isAdult = (fullDetails?.isAdult == true) || item.isAdult || MediaEntry.hasAdultTag(fullDetails?.tags, MediaType.SHOW),
                            description = fullDetails?.buildDescriptionWithMetadata() ?: item.synopsis,
                            airedStartDate = tvAiredStartDate,
                            airedEndDate = tvAiredEndDate,
                            isAiring = tvIsAiring,
                            originalLanguage = fullDetails?.originalLanguage ?: item.originalLanguage ?: item.rawTmdbResult?.originalLanguage
                        )
                    }
                } else if (item.mediaType == MediaType.MUSIC) {
                    val artistName = item.creator ?: item.musicArtist ?: item.rawMusicResult?.artist
                    val relatedItems = MusicMetadataManager.fetchRelatedAlbumTracks(
                        title = item.title,
                        artist = artistName,
                        albumName = item.albumName,
                        musicAlbumId = item.musicAlbumId,
                        externalId = item.externalId,
                        externalSource = item.externalSource
                    ).getOrNull()?.filter { rel ->
                        !(rel.externalId.equals(item.externalId, ignoreCase = true) && rel.title.equals(item.title, ignoreCase = true)) &&
                        !rel.title.equals(item.title, ignoreCase = true)
                    }
                    val releaseMillis = item.rawMusicResult?.releaseDateMillis
                    val genresStr = item.rawMusicResult?.genres?.joinToString(", ")?.takeIf { it.isNotBlank() }

                    val musicExtSrc = ExternalSources.canonical(item.externalSource, item.externalId) ?: item.externalSource
                    val musicScoreSrc = item.scoreSource?.let { ExternalSources.canonical(it) ?: it } ?: musicExtSrc
                    MediaEntry(
                        userId = targetUserId,
                        title = item.title,
                        alternateTitle = item.alternateTitle,
                        mediaType = MediaType.MUSIC,
                        status = status,
                        creator = artistName,
                        movieSeriesName = item.albumName,
                        movieSeriesNumber = item.musicTrackNumber,
                        musicAlbumId = item.musicAlbumId,
                        customCategory = customCategory,
                        subCategory = subCategory,
                        externalId = item.externalId,
                        externalSource = musicExtSrc,
                        externalScore = item.score,
                        externalScoreSource = musicScoreSrc,
                        coverImageUri = item.posterUrl,
                        durationMinutes = item.durationMinutes,
                        tags = genresStr,
                        description = item.synopsis,
                        airedStartDate = releaseMillis,
                        airedEndDate = releaseMillis,
                        trackingUnit = TrackingUnit.PERCENTAGE,
                        originalLanguage = item.originalLanguage,
                        relatedEntriesJson = if (!relatedItems.isNullOrEmpty()) com.google.gson.Gson().toJson(relatedItems) else null
                    )
                } else if (item.mediaType == MediaType.SOFTWARE) {
                    val hit = item.rawSoftwareResult ?: SoftwareSearchResult(
                        externalId = item.externalId,
                        externalSource = item.externalSource,
                        title = item.title,
                        developer = item.creator,
                        summary = item.synopsis,
                        iconUrl = item.posterUrl,
                        platforms = item.gamePlatforms,
                        tags = item.gameGenres,
                        score = item.score,
                        webUrl = item.webUrl
                    )
                    val details = SoftwareMetadataManager.getSoftwareDetails(hit).getOrNull()
                    hit.toMediaEntry(
                        userId = targetUserId,
                        status = status,
                        customCategory = customCategory,
                        subCategory = subCategory,
                        details = details
                    )
                } else {
                    // MAL / Jikan / Book / Light Novel item
                    buildJikanOrBookLibraryEntry(
                        item = item,
                        targetUserId = targetUserId,
                        status = status,
                        customCategory = customCategory,
                        subCategory = subCategory
                    )
                }

                if (entry.isLightNovel() && entry.subCategory.equals("Light Novel", ignoreCase = true)) {
                    repository.ensureSubCategory(MediaType.BOOK.name, "Light Novel", targetUserId)
                }
                repository.insert(entry)
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(userAddedMessage = "Added '${entry.title}' to ${entry.mediaType.displayName}") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("SearchViewModel", "Failed to add '${item.title}' to library", e)
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(userAddedMessage = "Couldn't add: ${e.message ?: "Unknown error"}") }
                }
            }
        }
    }

    fun clearAddedMessage() {
        _uiState.update { it.copy(userAddedMessage = null) }
    }

    private fun extractYear(timestamp: Long): String {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = timestamp
        return cal.get(java.util.Calendar.YEAR).toString()
    }
}

class SearchViewModelFactory(
    private val repository: MediaRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SearchViewModel::class.java)) {
            return SearchViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
