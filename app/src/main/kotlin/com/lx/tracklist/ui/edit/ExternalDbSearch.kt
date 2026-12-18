package com.lx.tracklist.ui.edit

import android.content.Context
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.AniListNovelApiClient
import com.lx.tracklist.data.remote.GameMetadataManager
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.GoogleBooksApiClient
import com.lx.tracklist.data.remote.JikanApiClient
import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.JikanSyncManager
import com.lx.tracklist.data.remote.MalWorkKind
import com.lx.tracklist.data.remote.MangaDexApiClient
import com.lx.tracklist.data.remote.MusicMetadataManager
import com.lx.tracklist.data.remote.MusicSearchResult
import com.lx.tracklist.data.remote.OpenLibraryApiClient
import com.lx.tracklist.data.remote.SoftwareMetadataManager
import com.lx.tracklist.data.remote.SoftwareSearchResult
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.TmdbConfig
import com.lx.tracklist.data.remote.TmdbSearchResult
import com.lx.tracklist.data.remote.toSearchResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.util.Locale

/** The kind of work a pasted URL names. */
internal enum class LinkedWorkKind { ANIME, MANGA, MOVIE, TV }

/**
 * An id typed or pasted into the external-sync search box, for the selected source.
 * [kind] comes from a pasted URL; when it is null the form's category decides.
 */
internal data class ExternalIdQuery(
    val id: String,
    val kind: LinkedWorkKind? = null,
    /** A bare number may also be a title, such as "86" or "1984". */
    val isBareNumber: Boolean = false
)

/** One search's rows for every result list the sync dialog shows. */
internal data class ExternalResults(
    val mal: List<JikanMediaDetails> = emptyList(),
    val tmdb: List<TmdbSearchResult> = emptyList(),
    val games: List<GameSearchResult> = emptyList(),
    val music: List<MusicSearchResult> = emptyList(),
    val software: List<SoftwareSearchResult> = emptyList(),
    /** Why the search could not run, or the source's own error. Shown only when nothing was found. */
    val error: String? = null
) {
    val isEmpty: Boolean
        get() = mal.isEmpty() && tmdb.isEmpty() && games.isEmpty() && music.isEmpty() && software.isEmpty()

    /** [other]'s rows follow this one's. */
    operator fun plus(other: ExternalResults) = ExternalResults(
        mal = mal + other.mal,
        tmdb = tmdb + other.tmdb,
        games = games + other.games,
        music = music + other.music,
        software = software + other.software,
        error = error ?: other.error
    )
}

/** One search's rows, and the message to show instead when there are none. */
internal data class ExternalSearchOutcome(val results: ExternalResults, val message: String?)

/** Searches an external database from the Add/Edit sync dialog, by title or by id. */
internal object ExternalDbSearch {

    private const val LIMIT = 20
    private const val TMDB_TOKEN_MISSING =
        "TMDB Read Access Token is not configured. Please add your token in Settings → External Sync Jobs → API Keys."

    private val MAL_URL = Regex("(?i)myanimelist\\.net/(anime|manga)/(\\d+)")
    private val ANILIST_URL = Regex("(?i)anilist\\.co/(anime|manga)/(\\d+)")
    private val TMDB_URL = Regex("(?i)themoviedb\\.org/(movie|tv)/(\\d+)")

    /**
     * Reads [raw] as an id for [source], or returns null to search it as a title. Only that
     * source's own URLs count, and the URL's anime/manga or movie/TV segment is kept, so
     * `myanimelist.net/manga/61049` never looks up anime 61049. Sources without id lookup
     * always search by title.
     */
    fun parseIdQuery(raw: String, source: ExternalDbSource): ExternalIdQuery? {
        val trimmed = raw.trim()
        val bareNumber = trimmed.toLongOrNull()?.takeIf { it > 0L }
            ?.let { ExternalIdQuery(it.toString(), isBareNumber = true) }
        return when (source) {
            ExternalDbSource.MAL -> idFromUrl(MAL_URL, trimmed) ?: bareNumber
            ExternalDbSource.ANILIST -> idFromUrl(ANILIST_URL, trimmed) ?: bareNumber
            ExternalDbSource.TMDB -> idFromUrl(TMDB_URL, trimmed) ?: bareNumber
            ExternalDbSource.MANGADEX -> JikanSyncManager.extractMangaDexUuid(trimmed)?.let { ExternalIdQuery(it) }
            ExternalDbSource.IGDB, ExternalDbSource.RAWG -> bareNumber
            ExternalDbSource.GOOGLE_BOOKS,
            ExternalDbSource.OPEN_LIBRARY,
            ExternalDbSource.MUSICBRAINZ,
            ExternalDbSource.WIKIDATA,
            ExternalDbSource.FLATHUB,
            ExternalDbSource.APP_STORE -> null
        }
    }

    /** A bare number runs both lookups, id hit first, since it may be either. */
    suspend fun search(
        query: String,
        source: ExternalDbSource,
        mediaType: MediaType,
        context: Context
    ): ExternalSearchOutcome {
        val idQuery = parseIdQuery(query, source)
        val results = when {
            idQuery == null -> byTitle(query, source, mediaType, context)
            !idQuery.isBareNumber -> byId(idQuery, source, mediaType, context)
            else -> coroutineScope {
                val idHits = async { byId(idQuery, source, mediaType, context) }
                val titleHits = async { byTitle(query, source, mediaType, context) }
                idHits.await() + titleHits.await()
            }
        }
        if (!results.isEmpty) return ExternalSearchOutcome(results, message = null)
        val noneFound = if (idQuery != null && !idQuery.isBareNumber) {
            "No entry found on ${source.displayName} for ID ${idQuery.id}"
        } else noMatches(source, query)
        return ExternalSearchOutcome(results, results.error ?: noneFound)
    }

    private fun idFromUrl(pattern: Regex, text: String): ExternalIdQuery? {
        val match = pattern.find(text) ?: return null
        val id = match.groupValues[2].toLongOrNull()?.takeIf { it > 0L } ?: return null
        val kind = LinkedWorkKind.valueOf(match.groupValues[1].uppercase(Locale.ROOT))
        return ExternalIdQuery(id.toString(), kind)
    }

    private fun noMatches(source: ExternalDbSource, query: String): String {
        val label = when (source) {
            ExternalDbSource.MANGADEX -> "MangaDex / AniList"
            ExternalDbSource.TMDB -> "TMDB"
            ExternalDbSource.GOOGLE_BOOKS -> "Google Books / Open Library"
            ExternalDbSource.OPEN_LIBRARY -> "Open Library"
            ExternalDbSource.ANILIST -> "AniList"
            else -> source.displayName
        }
        return "No matches found on $label for '$query'"
    }

    private fun isMangaLookup(query: ExternalIdQuery, mediaType: MediaType): Boolean = when (query.kind) {
        LinkedWorkKind.MANGA -> true
        LinkedWorkKind.ANIME -> false
        else -> JikanSyncManager.isMangaType(mediaType)
    }

    private suspend fun byId(
        query: ExternalIdQuery,
        source: ExternalDbSource,
        mediaType: MediaType,
        context: Context
    ): ExternalResults {
        val numericId = query.id.toLongOrNull()
        return when (source) {
            ExternalDbSource.MAL -> ExternalResults(
                mal = listOfNotNull(
                    numericId?.let {
                        JikanApiClient.fetchMediaDetails(malId = it, kind = MalWorkKind.of(isMangaLookup(query, mediaType))).getOrNull()
                    }
                )
            )
            ExternalDbSource.ANILIST -> ExternalResults(
                mal = listOfNotNull(
                    numericId?.let {
                        JikanApiClient.queryAniListById(aniListId = it, isManga = isMangaLookup(query, mediaType)).getOrNull()
                    }
                )
            )
            ExternalDbSource.MANGADEX -> ExternalResults(
                mal = listOfNotNull(MangaDexApiClient.fetchMangaDetails(query.id).getOrNull())
            )
            ExternalDbSource.TMDB -> {
                if (!TmdbConfig.isConfigured(context)) return ExternalResults(error = TMDB_TOKEN_MISSING)
                val isTv = query.kind?.let { it == LinkedWorkKind.TV } ?: (mediaType == MediaType.SHOW)
                val details = numericId?.let { TmdbApiClient.fetchMediaDetails(tmdbId = it, isTv = isTv, context = context).getOrNull() }
                ExternalResults(tmdb = listOfNotNull(details?.toSearchResult(isMovie = !isTv)))
            }
            ExternalDbSource.IGDB, ExternalDbSource.RAWG -> {
                val details = GameMetadataManager.getGameDetails(
                    context = context,
                    externalId = query.id,
                    externalSource = source.shortName
                ).getOrNull()
                ExternalResults(games = listOfNotNull(details?.toSearchResult()))
            }
            ExternalDbSource.GOOGLE_BOOKS,
            ExternalDbSource.OPEN_LIBRARY,
            ExternalDbSource.MUSICBRAINZ,
            ExternalDbSource.WIKIDATA,
            ExternalDbSource.FLATHUB,
            ExternalDbSource.APP_STORE -> ExternalResults()
        }
    }

    private suspend fun byTitle(
        query: String,
        source: ExternalDbSource,
        mediaType: MediaType,
        context: Context
    ): ExternalResults = when (source) {
        ExternalDbSource.MUSICBRAINZ -> {
            val res = MusicMetadataManager.searchMusic(query, limit = LIMIT)
            ExternalResults(music = res.getOrDefault(emptyList()), error = res.exceptionOrNull()?.message)
        }
        ExternalDbSource.IGDB, ExternalDbSource.RAWG -> {
            val res = GameMetadataManager.searchGames(context, query, source = source.shortName, limit = LIMIT)
            ExternalResults(games = res.getOrDefault(emptyList()), error = res.exceptionOrNull()?.message)
        }
        ExternalDbSource.MAL -> {
            val subType = AddEditViewModel.malSearchSubTypeFor(mediaType)
            val isManga = JikanSyncManager.isMangaType(mediaType)
            val items = JikanApiClient.searchJikanMultiple(query, isManga = isManga, subType = subType, limit = LIMIT)
                .getOrDefault(emptyList())
                .ifEmpty {
                    if (subType == "manhwa") {
                        JikanApiClient.searchJikanMultiple(query, isManga = true, subType = null, limit = LIMIT).getOrDefault(emptyList())
                    } else emptyList()
                }
            ExternalResults(mal = items)
        }
        ExternalDbSource.MANGADEX -> coroutineScope {
            val isManhwa = mediaType == MediaType.MANHWA
            val mangaDex = async { MangaDexApiClient.searchMangaMultiple(query, isManhwa = isManhwa, limit = LIMIT).getOrDefault(emptyList()) }
            val aniList = async {
                if (isManhwa) {
                    JikanApiClient.queryAniListMultiple(query, isManga = true, subType = "manhwa", limit = 15).getOrDefault(emptyList())
                } else emptyList()
            }
            ExternalResults(mal = distinctByTitle(mangaDex.await() + aniList.await()))
        }
        ExternalDbSource.TMDB -> {
            if (!TmdbConfig.isConfigured(context)) {
                ExternalResults(error = TMDB_TOKEN_MISSING)
            } else coroutineScope {
                val tv = async { TmdbApiClient.searchTvMultiple(query, context).getOrDefault(emptyList()) }
                val movies = async { TmdbApiClient.searchMoviesMultiple(query, context).getOrDefault(emptyList()) }
                val ordered = if (mediaType == MediaType.SHOW) tv.await() + movies.await() else movies.await() + tv.await()
                ExternalResults(tmdb = ordered)
            }
        }
        ExternalDbSource.GOOGLE_BOOKS -> coroutineScope {
            val googleBooks = async { GoogleBooksApiClient.searchBooks(query, context, limit = LIMIT).getOrDefault(emptyList()).map { it.toJikanMediaDetails() } }
            val openLibrary = async { OpenLibraryApiClient.searchBooks(query, limit = LIMIT).getOrDefault(emptyList()).map { it.toJikanMediaDetails() } }
            ExternalResults(mal = distinctByTitle(googleBooks.await() + openLibrary.await()))
        }
        ExternalDbSource.OPEN_LIBRARY -> ExternalResults(
            mal = OpenLibraryApiClient.searchBooks(query, limit = LIMIT).getOrDefault(emptyList()).map { it.toJikanMediaDetails() }
        )
        ExternalDbSource.ANILIST -> {
            val res = when {
                mediaType == MediaType.BOOK -> AniListNovelApiClient.searchLightNovels(query, limit = LIMIT)
                mediaType == MediaType.MANHWA -> {
                    val korean = JikanApiClient.queryAniListMultiple(query, isManga = true, subType = "manhwa", limit = LIMIT)
                    if (korean.getOrDefault(emptyList()).isNotEmpty()) korean
                    else JikanApiClient.queryAniListMultiple(query, isManga = true, subType = null, limit = LIMIT)
                }
                mediaType == MediaType.ANIME || mediaType == MediaType.MOVIE || mediaType == MediaType.SHOW ->
                    JikanApiClient.queryAniListMultiple(query, isManga = false, subType = null, limit = LIMIT)
                mediaType == MediaType.SOFTWARE -> Result.success(emptyList())
                else -> JikanApiClient.queryAniListMultiple(query, isManga = mediaType.isReadType, subType = null, limit = LIMIT)
            }
            ExternalResults(mal = res.getOrDefault(emptyList()))
        }
        ExternalDbSource.WIKIDATA,
        ExternalDbSource.FLATHUB,
        ExternalDbSource.APP_STORE -> {
            val res = SoftwareMetadataManager.searchSoftware(query, limit = LIMIT)
            ExternalResults(software = res.getOrDefault(emptyList()), error = res.exceptionOrNull()?.message)
        }
    }

    /** Keeps the first row for each title, ignoring case; rows without a title are dropped. */
    private fun distinctByTitle(items: List<JikanMediaDetails>): List<JikanMediaDetails> {
        val seen = HashSet<String>()
        return items.filter { item ->
            val key = item.title?.trim()?.lowercase(Locale.ROOT) ?: return@filter false
            seen.add(key)
        }
    }
}
