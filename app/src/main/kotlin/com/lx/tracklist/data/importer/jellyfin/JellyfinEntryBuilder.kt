package com.lx.tracklist.data.importer.jellyfin

import com.google.gson.Gson
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory

data class JellyfinImportPayload(val entries: List<MediaEntry>, val subCategories: List<SubCategory>)

/**
 * Turns a [JellyfinBackup] into LX [MediaEntry] lists for one Jellyfin user.
 *
 * Status rules (selected user only), from what was watched:
 * - Movies / tracks: played -> Completed; started (position > 0, not played) -> Watching; otherwise Plan to Watch.
 * - Series: every regular episode played and the series has ended -> Completed; caught up on a still-airing
 *   ("Continuing") series, or any episode played or started -> Watching; otherwise Plan to Watch.
 * Series count regular episodes only (season != 0).
 */
object JellyfinEntryBuilder {

    private const val TICKS_PER_MINUTE = 600_000_000L
    private const val TICKS_PER_SECOND = 10_000_000L
    private val gson = Gson()

    /** Key = library id; one key per supported library (an empty list is allowed). */
    fun buildEntries(
        backup: JellyfinBackup,
        userId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Map<String, List<MediaEntry>> {
        val userData = backup.userData[userId].orEmpty()
        val episodesBySeries = backup.items.values
            .filter { it.kind == JellyfinItemKind.EPISODE && it.seriesId != null }
            .groupBy { it.seriesId!! }
        val itemsByLibrary = backup.items.values.groupBy { backup.libraryOf(it)?.id }

        val result = LinkedHashMap<String, List<MediaEntry>>()
        for (library in backup.libraries) {
            val type = library.targetType ?: continue
            val items = itemsByLibrary[library.id].orEmpty()
            val entries = when (type) {
                MediaType.MOVIE -> items.filter { it.kind == JellyfinItemKind.MOVIE }
                    .map { movieEntry(it, backup, userData, nowMillis) }
                MediaType.MUSIC -> items.filter { it.kind == JellyfinItemKind.AUDIO }
                    .map { trackEntry(it, userData, nowMillis) }
                MediaType.ANIME, MediaType.SHOW -> items.filter { it.kind == JellyfinItemKind.SERIES }
                    .map { seriesEntry(it, type, episodesBySeries[it.id].orEmpty(), backup, userData, nowMillis) }
                MediaType.SOFTWARE -> emptyList()
                else -> emptyList()
            }
            result[library.id] = entries.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        }
        return result
    }

    fun selectForImport(
        backup: JellyfinBackup,
        entriesByLibrary: Map<String, List<MediaEntry>>,
        selectedLibraryIds: Set<String>,
        keepLibrariesAsSubCategories: Boolean
    ): JellyfinImportPayload {
        val entries = mutableListOf<MediaEntry>()
        val subCategories = mutableListOf<SubCategory>()
        for (library in backup.libraries) {
            if (library.id !in selectedLibraryIds) continue
            val type = library.targetType ?: continue
            val libraryEntries = entriesByLibrary[library.id].orEmpty()
            if (libraryEntries.isEmpty()) continue
            if (keepLibrariesAsSubCategories) {
                entries += libraryEntries.map { it.copy(subCategory = library.name) }
                subCategories += SubCategory(categoryKey = type.name, name = library.name)
            } else {
                entries += libraryEntries
            }
        }
        return JellyfinImportPayload(
            entries = entries,
            subCategories = subCategories.distinctBy { "${it.categoryKey}::${it.name.lowercase()}" }
        )
    }

    // ---------------------------------------------------------------- per kind

    private fun movieEntry(
        item: JellyfinItem,
        backup: JellyfinBackup,
        userData: Map<String, JellyfinUserData>,
        nowMillis: Long
    ): MediaEntry {
        val ud = userData[item.id]
        val status = statusOf(ud)
        val tmdbId = backup.providers[item.id]?.get("Tmdb")
        val posSecs = if (status == MediaStatus.WATCHING) positionSeconds(ud) else null
        return base(item, MediaType.MOVIE, status, nowMillis, lastActivity = ud?.lastPlayedDate).copy(
            isFavorite = ud?.isFavorite == true,
            externalId = tmdbId,
            externalSource = tmdbId?.let { ExternalSources.TMDB },
            durationMinutes = item.runTimeTicks?.let { roundDiv(it, TICKS_PER_MINUTE) }?.takeIf { it > 0 },
            currentTimeMinutes = posSecs?.let { (it / 60).takeIf { mins -> mins > 0 } },
            currentTimeSeconds = posSecs,
            finishDate = if (status == MediaStatus.COMPLETED) ud?.lastPlayedDate else null,
            creator = item.studios.firstOrNull()
        )
    }

    private fun trackEntry(item: JellyfinItem, userData: Map<String, JellyfinUserData>, nowMillis: Long): MediaEntry {
        val ud = userData[item.id]
        val status = statusOf(ud)
        return base(item, MediaType.MUSIC, status, nowMillis, lastActivity = ud?.lastPlayedDate).copy(
            isFavorite = ud?.isFavorite == true,
            creator = item.artists.firstOrNull() ?: item.albumArtists.firstOrNull(),
            movieSeriesName = item.album,
            movieSeriesNumber = item.indexNumber,
            // MUSIC overload: durationMinutes holds the track length in seconds.
            durationMinutes = item.runTimeTicks?.let { roundDiv(it, TICKS_PER_SECOND) }?.takeIf { it > 0 },
            finishDate = if (status == MediaStatus.COMPLETED) ud?.lastPlayedDate else null
        )
    }

    private fun seriesEntry(
        series: JellyfinItem,
        type: MediaType,
        episodes: List<JellyfinItem>,
        backup: JellyfinBackup,
        userData: Map<String, JellyfinUserData>,
        nowMillis: Long
    ): MediaEntry {
        val regular = episodes.filter { it.parentIndexNumber != 0 }
        fun season(e: JellyfinItem) = e.parentIndexNumber ?: 1
        fun played(e: JellyfinItem) = userData[e.id]?.played == true
        fun started(e: JellyfinItem) = !played(e) && (userData[e.id]?.playbackPositionTicks ?: 0L) > 0L

        val seriesUd = userData[series.id]
        val isAiring = series.seriesStatus.equals("Continuing", ignoreCase = true)
        // The series-level "played" flag only stands in for episodes the backup doesn't have: once episodes are
        // known, every one of them must be played (new episodes added after marking the series keep it open).
        val allWatched = if (regular.isNotEmpty()) regular.all(::played) else seriesUd?.played == true
        val completed = allWatched && !isAiring
        val status = when {
            completed -> MediaStatus.COMPLETED
            allWatched || seriesUd?.played == true || regular.any { played(it) || started(it) } -> MediaStatus.WATCHING
            else -> MediaStatus.PLAN_TO_WATCH
        }

        val furthest = regular.filter { played(it) || started(it) }
            .maxWithOrNull(compareBy<JellyfinItem>({ season(it) }, { it.indexNumber ?: 0 }))
        val playedDates = regular.filter(::played).mapNotNull { userData[it.id]?.lastPlayedDate }
        val seasons = regular.map(::season).filter { it > 0 }.distinct()
        val useSeasonTracking = type == MediaType.SHOW && seasons.size > 1

        val lastActivity = (episodes.mapNotNull { userData[it.id]?.lastPlayedDate } + listOfNotNull(seriesUd?.lastPlayedDate))
            .maxOrNull()

        val posSecs = furthest?.takeIf { started(it) }?.let { positionSeconds(userData[it.id]) }
        var entry = base(series, type, status, nowMillis, lastActivity).copy(
            isFavorite = seriesUd?.isFavorite == true,
            totalEpisodes = regular.size,
            isAiring = isAiring,
            episodeLengthMinutes = series.runTimeTicks?.let { roundDiv(it, TICKS_PER_MINUTE) }?.takeIf { it > 0 },
            currentTimeMinutes = posSecs?.let { (it / 60).takeIf { mins -> mins > 0 } },
            currentTimeSeconds = posSecs,
            startDate = playedDates.minOrNull(),
            finishDate = if (completed) playedDates.maxOrNull() ?: seriesUd?.lastPlayedDate else null,
            creator = series.studios.firstOrNull()
        )

        if (type == MediaType.SHOW) {
            val tmdbId = backup.providers[series.id]?.get("Tmdb")
            entry = entry.copy(externalId = tmdbId, externalSource = tmdbId?.let { ExternalSources.TMDB })
        }

        entry = if (useSeasonTracking) {
            val lastSeason = seasons.max()
            val perSeason = (1..lastSeason).map { s -> regular.count { season(it) == s } }
            val (currentSeason, currentEpisodes) = when {
                completed -> lastSeason to perSeason[lastSeason - 1]
                furthest != null -> season(furthest).let { s -> s to regular.count { season(it) == s && played(it) } }
                else -> 1 to 0
            }
            entry.copy(
                seasonEpisodesJson = gson.toJson(perSeason),
                totalSeasons = lastSeason,
                currentSeasons = currentSeason,
                currentEpisodes = currentEpisodes
            )
        } else {
            entry.copy(currentEpisodes = if (completed) regular.size else regular.count(::played))
        }
        return entry
    }

    // ---------------------------------------------------------------- helpers

    /**
     * [lastActivity] becomes `updatedAt`: MERGE imports resolve status by `updatedAt`, so an entry must carry
     * when the user last watched it on Jellyfin. Without history it is 0, so it never overrides a status the
     * user already has in LX (it still sorts last under "Recently updated").
     */
    private fun base(
        item: JellyfinItem,
        type: MediaType,
        status: MediaStatus,
        nowMillis: Long,
        lastActivity: Long?
    ): MediaEntry =
        MediaEntry(
            title = item.name,
            alternateTitle = item.originalTitle?.takeIf { !it.equals(item.name, ignoreCase = true) },
            mediaType = type,
            status = status,
            description = item.overview,
            tags = item.genres.joinToString(", ").ifBlank { null },
            airedStartDate = item.premiereDate,
            airedEndDate = item.endDate,
            originalLanguage = item.originalLanguage,
            createdAt = item.dateCreated ?: nowMillis,
            updatedAt = lastActivity ?: 0L
        )

    private fun statusOf(ud: JellyfinUserData?): MediaStatus = when {
        ud == null -> MediaStatus.PLAN_TO_WATCH
        ud.played -> MediaStatus.COMPLETED
        ud.playbackPositionTicks > 0L -> MediaStatus.WATCHING
        else -> MediaStatus.PLAN_TO_WATCH
    }

    private fun positionSeconds(ud: JellyfinUserData?): Int? =
        ud?.playbackPositionTicks?.takeIf { it > 0L }?.let { roundDiv(it, TICKS_PER_SECOND) }?.takeIf { it > 0 }

    private fun roundDiv(value: Long, divisor: Long): Int = ((value + divisor / 2) / divisor).toInt()
}
