package com.lx.tracklist.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/** Returns true when a nullable user rating is within the valid 1..10 range (STA-09). */
fun Int?.isValidScore(): Boolean = this != null && this in 1..10

@Entity(
    tableName = "media_entries",
    indices = [
        Index("mediaType"),
        Index("status"),
        Index("isFavorite"),
        Index("isExternallyTracked"),
        Index("title"),
        Index("userId"),
        Index("customCategory"),
        Index("subCategory"),
        Index("creator"),
        Index("isAdult"),
        Index(value = ["externalId", "externalSource"])
    ]
)
data class MediaEntry(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    // User profile association
    val userId: Long = 0L,

    // Custom Category override (Top-level custom category, e.g. "Donghua", "Web Novels")
    val customCategory: String? = null,

    // Sub-category (e.g. "Isekai", "Murim", specific to this category)
    val subCategory: String? = null,

    // Common fields
    val title: String,
    val alternateTitle: String? = null,
    val mediaType: MediaType,
    val status: MediaStatus,
    val score: Int? = null,
    val externalScore: Float? = null,
    val externalScoreSource: String? = null,
    // User personal viewing / reading dates
    val startDate: Long? = null,
    val finishDate: Long? = null,

    // Official media release / broadcast dates (when the show / manga aired / published)
    val airedStartDate: Long? = null,
    val airedEndDate: Long? = null,

    @ColumnInfo(name = "notes")
    @SerializedName(value = "description", alternate = ["notes"])
    val description: String? = null,
    val tags: String? = null,
    val coverImageUri: String? = null,
    val priority: Priority = Priority.MEDIUM,
    val rewatchCount: Int = 0,
    val isRewatching: Boolean = false,
    val isFavorite: Boolean = false,
    val isExternallyTracked: Boolean = false,
    val externalId: String? = null,
    val externalSource: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),

    // Video / Watch fields (Anime, Show, Movie)
    val currentEpisodes: Int = 0,
    val totalEpisodes: Int = 0,
    val airedEpisodes: Int = 0,
    val seasonNumber: Int = 1,
    val currentSeasons: Int = 1,
    val totalSeasons: Int = 1,
    val seasonEpisodesJson: String? = null,
    val episodeLengthMinutes: Int? = null,
    val currentTimeMinutes: Int? = null,
    val currentTimeSeconds: Int? = null,
    val isAiring: Boolean = false,
    val broadcastTime: String? = null,
    val nextAiringEpoch: Long? = null,

    // Reading fields (Manga, Manhwa, Book)
    val currentVolumes: Int = 0,
    val totalVolumes: Int = 0,
    val currentChapters: Int = 0,
    val totalChapters: Int = 0,
    val airedChapters: Int = 0,
    val currentPages: Int = 0,
    val totalPages: Int = 0,
    val trackingUnit: TrackingUnit = TrackingUnit.CHAPTERS,

    // Movie / Music / Game overloaded fields (see typed @get:Ignore accessors below)
    /**
     * For [MediaType.MOVIE]: ordinal position within a movie series/franchise.
     * For [MediaType.MUSIC]: track number on the album.
     * Unused for other media types.
     */
    val movieSeriesNumber: Int? = null,
    /**
     * For [MediaType.MOVIE]: movie series/collection name.
     * For [MediaType.MUSIC]: album title.
     * Unused for other media types.
     */
    val movieSeriesName: String? = null,
    /**
     * Overloaded duration column:
     * - [MediaType.MOVIE]: runtime in **minutes**.
     * - [MediaType.MUSIC]: track duration in **seconds**.
     * - [MediaType.GAME]: average 100% completion time in **minutes**.
     */
    val durationMinutes: Int? = null,
    val relatedEntriesJson: String? = null,

    // Game fields
    val gamePlatforms: String? = null,
    val isGameFranchise: Boolean = false,
    val gameSeriesEntriesJson: String? = null,
    val gameProgressPercent: Int = 0,
    val customUnitLabel: String? = null,
    val customUnitCurrent: Double = 0.0,
    val customUnitTotal: Double = 0.0,

    // User personal thoughts / comments about the entity
    @SerializedName("userComments")
    val userComments: String? = null,

    // Original language code (e.g. "ja", "ko", "zh", "en", "fr")
    val originalLanguage: String? = null,

    // Universal creator field (Music Artist, Book Author, Game Developer, Anime Studio, Movie Director, TV Network)
    @SerializedName(value = "creator", alternate = ["artist", "author", "studio", "developer"])
    val creator: String? = null,

    // Music album external ID (MusicBrainz Release Group MBID / Apple Music Album ID)
    @SerializedName(value = "musicAlbumId", alternate = ["albumId"])
    val musicAlbumId: String? = null,

    // Epoch millis of the last metadata sync attempt (used by Fetch Missing)
    val lastMetadataSyncAt: Long? = null,

    // Whether this entity represents 18+ / adult content (aligned with Discovery 18+ rules)
    val isAdult: Boolean = false,

    // Whether metadata refreshes and sync jobs must preserve the current cover image
    val isCoverLocked: Boolean = false
) {
    // Backward compatibility reference for legacy callers
    @get:Ignore
    val notes: String?
        get() = description

    @get:Ignore
    val runtimeMinutes: Int?
        get() = if (mediaType == MediaType.MOVIE) durationMinutes else null

    @get:Ignore
    val trackDurationSeconds: Int?
        get() = if (mediaType == MediaType.MUSIC) durationMinutes else null

    @get:Ignore
    val avgCompletionMinutes: Int?
        get() = if (mediaType == MediaType.GAME) durationMinutes else null

    @get:Ignore
    val albumName: String?
        get() = if (mediaType == MediaType.MUSIC) movieSeriesName else null

    @get:Ignore
    val trackNumber: Int?
        get() = if (mediaType == MediaType.MUSIC) movieSeriesNumber else null

    fun getCreatorRoleLabel(): String = mediaType.getCreatorRoleLabel()

    val artist: String? get() = creator
    val author: String? get() = creator
    val studio: String? get() = creator
    val developer: String? get() = creator

    val isNotYetAiredOrPublished: Boolean
        get() {
            val now = System.currentTimeMillis()
            // 1. Release / broadcast start date is strictly in the future
            if (airedStartDate != null && airedStartDate > now) {
                return true
            }
            // 2. Next airing epoch is strictly in the future and 0 episodes/chapters have aired
            if (isAiring && mediaType.isWatchType && airedEpisodes == 0 && nextAiringEpoch != null && nextAiringEpoch > now) {
                return true
            }
            if (isAiring && !mediaType.isWatchType && airedChapters == 0 && airedStartDate != null && airedStartDate > now) {
                return true
            }
            return false
        }

    /** Returns the canonical release-state badge ("NYA"/"NYP"/"UNRELEASED" or "AIRING"/"PUBLISHING"), or null. */
    fun releaseBadge(): String? = when {
        isNotYetAiredOrPublished -> mediaType.unreleasedBadge()
        isAiring -> mediaType.ongoingBadge()
        else -> null
    }

    /** Returns the category-aware display label for this entry's current [status]. */
    fun statusLabel(): String = status.getDisplayLabel(mediaType)

    /**
     * Canonical Light Novel detection rule: only [MediaType.BOOK] entries qualify,
     * either via light-novel sub/custom category markers or MAL/AniList external source.
     * Web Novels intentionally remain false so they use print book providers.
     */
    fun isLightNovel(): Boolean {
        if (mediaType != MediaType.BOOK) return false
        if (isLightNovelMarker(subCategory)) return true
        if (isLightNovelMarker(customCategory)) return true
        val src = ExternalSources.canonical(externalSource)
        return src == ExternalSources.MAL || src == ExternalSources.ANILIST
    }

    /** Singular category label for a single entry, resolving Light Novel when applicable (WRD-05). */
    fun singleItemCategoryLabel(): String =
        if (isLightNovel()) "Light Novel" else mediaType.singularName

    /**
     * Returns true when this entry represents 18+ content, either via the persisted [isAdult] flag
     * or via legacy/imported adult tags ([hasAdultTag]).
     */
    fun isAdultContent(): Boolean = isAdult || hasAdultTag(tags, mediaType)
    fun getRelatedMediaItems(): List<RelatedMediaItem> {
        if (relatedEntriesJson.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<RelatedMediaItem>>() {}.type
            val list = Gson().fromJson<List<RelatedMediaItem>>(relatedEntriesJson, type) ?: emptyList()
            list.map { item ->
                if (item.platforms == null) item.copy(platforms = emptyList()) else item
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getEffectiveRuntimeMinutes(): Int? {
        return if (mediaType == MediaType.MOVIE) {
            durationMinutes?.takeIf { it > 0 } ?: episodeLengthMinutes?.takeIf { it > 0 }
        } else {
            episodeLengthMinutes?.takeIf { it > 0 } ?: durationMinutes?.takeIf { it > 0 }
        }
    }

    /**
     * Returns the active intra-episode or movie watch position in seconds, preferring exact
     * [currentTimeSeconds] and falling back to legacy [currentTimeMinutes].
     */
    fun getEffectiveCurrentTimeSeconds(): Int? {
        val secs = currentTimeSeconds?.takeIf { it > 0 }
        if (secs != null) return secs
        val mins = currentTimeMinutes?.takeIf { it > 0 } ?: return null
        return mins * 60
    }

    fun getPlaybackProgressPercent(): Int? {
        val currentSec = getEffectiveCurrentTimeSeconds() ?: return null
        val totalMin = getEffectiveRuntimeMinutes() ?: return null
        return ((currentSec.toDouble() * 100.0) / (totalMin.toDouble() * 60.0)).toInt().coerceIn(0, 100)
    }

    fun formatPlaybackTime(): String? {
        val currentSec = getEffectiveCurrentTimeSeconds() ?: return null
        return com.lx.tracklist.util.DurationFormatter.formatRuntimeSeconds(currentSec)
    }

    private fun hasReadingUnitData(unit: TrackingUnit): Boolean = when (unit) {
        TrackingUnit.PAGES -> currentPages > 0 || totalPages > 0
        TrackingUnit.VOLUMES -> currentVolumes > 0 || totalVolumes > 0
        TrackingUnit.CHAPTERS, TrackingUnit.COMBINED -> currentChapters > 0 || totalChapters > 0
        else -> false
    }

    internal fun resolveReadingTimeUnit(): TrackingUnit? {
        val preferredOrder = when (effectivePrimaryReadingUnit()) {
            TrackingUnit.PAGES -> listOf(TrackingUnit.PAGES, TrackingUnit.CHAPTERS, TrackingUnit.VOLUMES)
            TrackingUnit.VOLUMES -> listOf(TrackingUnit.VOLUMES, TrackingUnit.CHAPTERS, TrackingUnit.PAGES)
            else -> if (mediaType == MediaType.BOOK) {
                listOf(TrackingUnit.CHAPTERS, TrackingUnit.PAGES, TrackingUnit.VOLUMES)
            } else {
                listOf(TrackingUnit.CHAPTERS, TrackingUnit.VOLUMES, TrackingUnit.PAGES)
            }
        }
        return preferredOrder.firstOrNull { hasReadingUnitData(it) }
    }

    private fun readingMinutesPerUnit(unit: TrackingUnit): Double = when (mediaType) {
        MediaType.BOOK -> when (unit) {
            TrackingUnit.PAGES -> 1.5
            TrackingUnit.VOLUMES -> 180.0
            else -> 10.0
        }
        else -> when (unit) {
            TrackingUnit.PAGES -> 0.25
            TrackingUnit.VOLUMES -> 60.0
            else -> 5.0
        }
    }

    private fun readingProgressCounts(unit: TrackingUnit): Pair<Int, Int> = when (unit) {
        TrackingUnit.PAGES -> currentPages to totalPages
        TrackingUnit.VOLUMES -> currentVolumes to totalVolumes
        else -> currentChapters to totalChapters
    }

    fun totalConsumedEpisodes(): Int {
        val watched = getTotalWatchedEpisodes()
        val effectiveTotal = getEffectiveTotalEpisodes()
        return watched + (rewatchCount * (if (effectiveTotal > 0) effectiveTotal else watched))
    }

    fun totalConsumedChapters(): Int =
        currentChapters + (rewatchCount * (if (totalChapters > 0) totalChapters else currentChapters))

    fun totalConsumedVolumes(): Int =
        currentVolumes + (rewatchCount * (if (totalVolumes > 0) totalVolumes else currentVolumes))

    fun totalConsumedPages(): Int =
        currentPages + (rewatchCount * (if (totalPages > 0) totalPages else currentPages))

    fun totalConsumedCycles(): Int =
        (if (status == MediaStatus.COMPLETED) 1 else 0) + rewatchCount

    private fun defaultEpisodeMinutes(): Int =
        if (mediaType == MediaType.SHOW) DEFAULT_SHOW_EPISODE_MINUTES else DEFAULT_ANIME_EPISODE_MINUTES

    /**
     * Calculates the time already consumed/spent for this entry in minutes.
     * Incorporates watched episodes/runtime, read pages/chapters/volumes, and played hours/percentages,
     * including rewatch/re-read/replay multipliers.
     */
    fun calculateSpentTimeMinutes(): Double {
        val isCompleted = status == MediaStatus.COMPLETED
        return when (mediaType) {
            MediaType.ANIME, MediaType.SHOW -> {
                val epLen = (episodeLengthMinutes ?: defaultEpisodeMinutes()).toDouble().coerceAtLeast(1.0)
                val watchedEp = getTotalWatchedEpisodes().toDouble()
                val effectiveTotalEp = getEffectiveTotalEpisodes().toDouble()
                val totalEpConsumed = watchedEp + (rewatchCount * (if (effectiveTotalEp > 0) effectiveTotalEp else watchedEp))
                totalEpConsumed * epLen
            }
            MediaType.MOVIE -> {
                val dur = (durationMinutes ?: DEFAULT_MOVIE_MINUTES).toDouble().coerceAtLeast(1.0)
                val totalViews = (if (isCompleted) 1 else 0) + rewatchCount
                val watchedMin = if (isCompleted) 0.0 else ((getEffectiveCurrentTimeSeconds() ?: 0) / 60.0).coerceIn(0.0, dur)
                (totalViews * dur) + watchedMin
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                val unit = resolveReadingTimeUnit() ?: return 0.0
                val rate = readingMinutesPerUnit(unit)
                val (current, total) = readingProgressCounts(unit)
                val consumed = current + (rewatchCount * (if (total > 0) total else current))
                consumed.toDouble() * rate
            }
            MediaType.GAME -> {
                val userHours = if (customUnitLabel?.trim()?.equals("Hours", ignoreCase = true) == true) {
                    customUnitCurrent
                } else null

                val avgCompletionMin = (durationMinutes ?: 0).toDouble()

                if (userHours != null && userHours > 0) {
                    userHours * 60.0
                } else if (avgCompletionMin > 0) {
                    val isDone = isCompleted || gameProgressPercent >= 100
                    val totalViews = (if (isDone) 1 else 0) + rewatchCount
                    val fraction = when {
                        isDone -> 1.0
                        customUnitTotal > 0.0 && customUnitCurrent > 0.0 -> (customUnitCurrent / customUnitTotal).coerceIn(0.0, 1.0)
                        gameProgressPercent > 0 -> (gameProgressPercent.coerceIn(0, 100) / 100.0)
                        else -> 0.0
                    }
                    if (isDone) {
                        totalViews * avgCompletionMin
                    } else {
                        val replayedMinutes = rewatchCount * avgCompletionMin
                        val currentRunMinutes = fraction * avgCompletionMin
                        replayedMinutes + currentRunMinutes
                    }
                } else {
                    0.0
                }
            }
            MediaType.MUSIC -> {
                val durSec = (durationMinutes ?: 0).toDouble()
                val totalListens = (if (isCompleted) 1 else 0) + rewatchCount
                (totalListens * durSec) / 60.0
            }
            MediaType.SOFTWARE -> {
                val total = softwareTotalHours()
                val used = customUnitCurrent.coerceAtLeast(0.0)
                (used + rewatchCount * total) * 60.0
            }
        }
    }

    /**
     * Calculates the time remaining to complete this entry in minutes.
     * Returns 0.0 for [MediaStatus.COMPLETED] and [MediaStatus.DROPPED] entries.
     */
    fun calculateRemainingTimeMinutes(): Double {
        if (status == MediaStatus.COMPLETED || status == MediaStatus.DROPPED) return 0.0

        return when (mediaType) {
            MediaType.ANIME, MediaType.SHOW -> {
                val epLen = (episodeLengthMinutes ?: defaultEpisodeMinutes()).toDouble().coerceAtLeast(1.0)
                val watchedEp = getTotalWatchedEpisodes()
                val effectiveTotalEp = getEffectiveTotalEpisodes()
                if (effectiveTotalEp > 0 && effectiveTotalEp > watchedEp) {
                    (effectiveTotalEp - watchedEp) * epLen
                } else if (totalEpisodes > 0 && totalEpisodes > watchedEp) {
                    (totalEpisodes - watchedEp) * epLen
                } else {
                    0.0
                }
            }
            MediaType.MOVIE -> {
                val dur = (durationMinutes ?: DEFAULT_MOVIE_MINUTES).toDouble().coerceAtLeast(1.0)
                val watchedMin = ((getEffectiveCurrentTimeSeconds() ?: 0) / 60.0).coerceIn(0.0, dur)
                (dur - watchedMin).coerceAtLeast(0.0)
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                val unit = resolveReadingTimeUnit() ?: return 0.0
                val rate = readingMinutesPerUnit(unit)
                val (current, total) = readingProgressCounts(unit)
                if (total > 0 && total > current) (total - current).toDouble() * rate else 0.0
            }
            MediaType.GAME -> {
                if (gameProgressPercent >= 100) return 0.0

                val userHours = if (customUnitLabel?.trim()?.equals("Hours", ignoreCase = true) == true) {
                    customUnitCurrent
                } else null

                val avgCompletionMin = (durationMinutes ?: 0).toDouble()

                if (userHours != null && userHours > 0) {
                    val effTotalHours = getEffectiveCustomUnitTotal()
                    if (effTotalHours > 0.0 && effTotalHours > userHours) {
                        (effTotalHours - userHours) * 60.0
                    } else {
                        0.0
                    }
                } else if (avgCompletionMin > 0) {
                    val fraction = when {
                        customUnitTotal > 0.0 && customUnitCurrent > 0.0 -> (customUnitCurrent / customUnitTotal).coerceIn(0.0, 1.0)
                        gameProgressPercent > 0 -> (gameProgressPercent.coerceIn(0, 100) / 100.0)
                        else -> 0.0
                    }
                    (1.0 - fraction).coerceAtLeast(0.0) * avgCompletionMin
                } else {
                    0.0
                }
            }
            // COMPLETED/DROPPED already returned 0.0 above (DEAD-03)
            MediaType.MUSIC -> (durationMinutes ?: 0).toDouble() / 60.0
            MediaType.SOFTWARE -> {
                val total = softwareTotalHours()
                val used = customUnitCurrent.coerceAtLeast(0.0)
                (total - used).coerceAtLeast(0.0) * 60.0
            }
        }
    }

    fun matchesExternal(
        candidateExternalId: String?,
        candidateExternalSource: String?,
        candidateTitle: String,
        candidateMediaType: MediaType,
        candidateReleaseYear: String? = null,
        candidateAlternateTitle: String? = null
    ): Boolean {
        val entrySrc = normalizeSource(externalSource)
        val candidateSrc = normalizeSource(candidateExternalSource)
        val compatibleSource = (entrySrc == null || candidateSrc == null || entrySrc == candidateSrc)

        // 1. If both have external IDs and sources are compatible, ID equality is authoritative.
        if (!externalId.isNullOrBlank() && !candidateExternalId.isNullOrBlank()) {
            if (compatibleSource && mediaType == candidateMediaType) {
                return externalId.equals(candidateExternalId, ignoreCase = true)
            }
        }

        // 2. If both have external IDs from compatible sources and they didn't match,
        // they are definitively different items in that catalog. Never fall back to title matching.
        if (!externalId.isNullOrBlank() && !candidateExternalId.isNullOrBlank() && compatibleSource && mediaType == candidateMediaType) {
            return false
        }

        // 3. Fallback matching: media type must match.
        if (mediaType != candidateMediaType) {
            return false
        }

        // 4. Title or alternate title must match.
        val titleMatches = title.equals(candidateTitle, ignoreCase = true) ||
                (!alternateTitle.isNullOrBlank() && alternateTitle.equals(candidateTitle, ignoreCase = true)) ||
                (!candidateAlternateTitle.isNullOrBlank() && (title.equals(candidateAlternateTitle, ignoreCase = true) || (!alternateTitle.isNullOrBlank() && alternateTitle.equals(candidateAlternateTitle, ignoreCase = true))))

        if (!titleMatches) {
            return false
        }

        // 5. If titles match, check release year if available on both sides to prevent
        // false-matching remakes / reboots with identical names.
        val entryYear = airedStartDate?.let { extractYearFromMillis(it) }
        val candidateYear = candidateReleaseYear?.trim()?.take(4)?.takeIf { it.length == 4 && it.all { c -> c.isDigit() } }

        if (entryYear != null && candidateYear != null) {
            return entryYear == candidateYear
        }

        return true
    }

    fun getCorrelatedRelatedItems(allEntries: List<MediaEntry>): List<RelatedMediaItem> {
        val items = getRelatedMediaItems()
        if (items.isEmpty()) return emptyList()
        return items.map { item ->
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
    }

    val foreignDatabaseId: String?
        get() = externalId

    val foreignDatabaseSource: String?
        get() = externalSource

    @delegate:Ignore
    private val cachedSeasonEpisodes: List<Int> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (mediaType != MediaType.SHOW) emptyList() else parseSeasonEpisodes(seasonEpisodesJson)
    }

    fun getSeasonEpisodes(): List<Int> = cachedSeasonEpisodes

    fun hasSeasonEpisodeTracking(): Boolean {
        return mediaType == MediaType.SHOW && getSeasonEpisodes().any { it > 0 }
    }

    fun getEffectiveTotalSeasons(): Int {
        if (mediaType != MediaType.SHOW) return totalSeasons
        val listSize = getSeasonEpisodes().size
        return maxOf(totalSeasons, listSize, 1)
    }

    fun getTotalEpisodesForSeason(season: Int = currentSeasons): Int {
        if (!hasSeasonEpisodeTracking()) return totalEpisodes
        val idx = season - 1
        if (idx < 0) return 0
        return getSeasonEpisodes().getOrNull(idx)?.coerceAtLeast(0) ?: 0
    }

    fun getEffectiveTotalEpisodes(): Int {
        if (!hasSeasonEpisodeTracking()) return totalEpisodes
        val sum = getSeasonEpisodes().sum()
        return if (sum > 0) sum else totalEpisodes
    }

    fun getTotalWatchedEpisodes(): Int {
        if (!hasSeasonEpisodeTracking()) return currentEpisodes.coerceAtLeast(0)
        val counts = getSeasonEpisodes()
        val curSeason = currentSeasons.coerceIn(1, maxOf(counts.size, totalSeasons, 1))
        val priorEpisodes = (0 until (curSeason - 1).coerceAtMost(counts.size))
            .sumOf { counts[it].coerceAtLeast(0) }
        return priorEpisodes + currentEpisodes.coerceAtLeast(0)
    }

    /**
     * Canonical primary reading unit shared across progress display, Detail progress edit, and +/- steppers.
     * `COMBINED` always treats [TrackingUnit.CHAPTERS] as the primary editable/stepped unit for all reading types.
     */
    fun effectivePrimaryReadingUnit(): TrackingUnit =
        when (TrackingUnit.sanitizeForMediaType(trackingUnit, mediaType)) {
            TrackingUnit.VOLUMES -> TrackingUnit.VOLUMES
            TrackingUnit.PAGES -> TrackingUnit.PAGES
            else -> TrackingUnit.CHAPTERS
        }

    /**
     * Canonical tracking unit for [MediaType.GAME] entries. Legacy or uninitialized non-custom units
     * (such as [TrackingUnit.CHAPTERS]) resolve to [TrackingUnit.PERCENTAGE], matching Detail and Add/Edit UI.
     */
    fun effectiveGameTrackingUnit(): TrackingUnit =
        TrackingUnit.sanitizeForMediaType(trackingUnit, MediaType.GAME)

    fun softwareTotalHours(): Double =
        if (customUnitTotal > 0.0) customUnitTotal else SOFTWARE_DEFAULT_TOTAL_HOURS

    fun normalizeSoftwareHours(): MediaEntry {
        if (mediaType != MediaType.SOFTWARE) return this
        val used = customUnitCurrent.coerceAtLeast(0.0)
        val total = maxOf(softwareTotalHours(), used)
        return copy(
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = SOFTWARE_HOURS_LABEL,
            customUnitCurrent = used,
            customUnitTotal = total
        )
    }

    fun withSoftwareCompletedHours(): MediaEntry {
        if (mediaType != MediaType.SOFTWARE) return this
        val total = softwareTotalHours()
        return copy(
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = SOFTWARE_HOURS_LABEL,
            customUnitTotal = total,
            customUnitCurrent = maxOf(customUnitCurrent, total)
        )
    }

    fun getSoftwarePlatformList(): List<String> = SoftwarePlatforms.parse(gamePlatforms)

    private fun extractDescriptionLineValue(prefix: String): String? =
        description?.lineSequence()
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith(prefix, ignoreCase = true) }
            ?.substring(prefix.length)
            ?.trim()
            ?.takeIf { it.isNotBlank() }

    fun softwareWebsiteUrl(): String? = extractDescriptionLineValue("Website:")

    fun softwareWikipediaUrl(): String? = extractDescriptionLineValue("Wikipedia:")

    val displayProgress: String
        get() = when (mediaType) {
            MediaType.ANIME, MediaType.SHOW -> {
                val timeStr = formatPlaybackTime()?.let { " ($it)" } ?: ""
                if (hasSeasonEpisodeTracking()) {
                    val seasonTotal = getTotalEpisodesForSeason(currentSeasons)
                    val seasonTotalStr = if (seasonTotal > 0) "$seasonTotal" else "?"
                    "S$currentSeasons • Ep $currentEpisodes/$seasonTotalStr$timeStr"
                } else {
                    val totalStr = if (totalEpisodes > 0) "$totalEpisodes" else "?"
                    if (mediaType == MediaType.SHOW && (totalSeasons > 1 || currentSeasons > 1)) {
                        if (isAiring && airedEpisodes > 0) {
                            "S$currentSeasons • Ep $currentEpisodes/$airedEpisodes ($totalStr)$timeStr"
                        } else {
                            "S$currentSeasons • Ep $currentEpisodes/$totalStr$timeStr"
                        }
                    } else {
                        if (isAiring && airedEpisodes > 0) {
                            "Ep $currentEpisodes/$airedEpisodes ($totalStr)$timeStr"
                        } else {
                            "Ep $currentEpisodes/$totalStr$timeStr"
                        }
                    }
                }
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                if (trackingUnit == TrackingUnit.COMBINED) {
                    val parts = mutableListOf<String>()
                    if (currentVolumes > 0 || totalVolumes > 0) {
                        parts.add("Vol $currentVolumes" + if (totalVolumes > 0) "/$totalVolumes" else "")
                    }
                    if (currentChapters > 0 || totalChapters > 0 || airedChapters > 0) {
                        val chStr = if (isAiring && airedChapters > 0) {
                            "Ch $currentChapters/$airedChapters" + if (totalChapters > 0) " ($totalChapters)" else ""
                        } else {
                            "Ch $currentChapters" + if (totalChapters > 0) "/$totalChapters" else ""
                        }
                        parts.add(chStr)
                    }
                    if (currentPages > 0 || totalPages > 0) {
                        parts.add("Pg $currentPages" + (if (totalPages > 0) "/$totalPages" else ""))
                    }
                    if (parts.isEmpty()) {
                        val totalStr = if (totalChapters > 0) "$totalChapters" else "?"
                        if (isAiring && airedChapters > 0) {
                            "Ch $currentChapters/$airedChapters ($totalStr)"
                        } else {
                            "Ch $currentChapters/$totalStr"
                        }
                    } else {
                        parts.joinToString(" • ")
                    }
                } else {
                    when (effectivePrimaryReadingUnit()) {
                        TrackingUnit.VOLUMES -> {
                            val totalStr = if (totalVolumes > 0) "$totalVolumes" else "?"
                            "Vol $currentVolumes/$totalStr"
                        }
                        TrackingUnit.PAGES -> {
                            val totalStr = if (totalPages > 0) "$totalPages" else "?"
                            "Pg $currentPages/$totalStr"
                        }
                        else -> {
                            val totalStr = if (totalChapters > 0) "$totalChapters" else "?"
                            if (isAiring && airedChapters > 0) {
                                "Ch $currentChapters/$airedChapters ($totalStr)"
                            } else {
                                "Ch $currentChapters/$totalStr"
                            }
                        }
                    }
                }
            }
            MediaType.MOVIE -> {
                val seriesStr = if (movieSeriesNumber != null) "#$movieSeriesNumber" else ""
                val durStr = if (durationMinutes != null && durationMinutes > 0) {
                    com.lx.tracklist.util.DurationFormatter.formatRuntime(durationMinutes)
                } else ""
                val timeStr = formatPlaybackTime().orEmpty()
                val progressText = if (timeStr.isNotBlank() && durStr.isNotBlank()) {
                    "$timeStr / $durStr"
                } else if (timeStr.isNotBlank()) {
                    timeStr
                } else durStr

                listOf(seriesStr, progressText).filter { it.isNotBlank() }.joinToString(" • ")
                    .ifBlank { status.getDisplayLabel(mediaType) }
            }
            MediaType.GAME -> {
                if (effectiveGameTrackingUnit() == TrackingUnit.PERCENTAGE) {
                    "$gameProgressPercent%"
                } else {
                    val label = customUnitLabel?.takeIf { it.isNotBlank() } ?: "Units"
                    val curStr = formatCustomUnitValue(customUnitCurrent)
                    val effTotal = getEffectiveCustomUnitTotal()
                    if (effTotal > 0.0) {
                        val totStr = formatCustomUnitValue(effTotal)
                        "$curStr/$totStr $label"
                    } else "$curStr $label"
                }
            }
            MediaType.MUSIC -> {
                val durSec = durationMinutes ?: 0
                val durStr = if (durSec > 0) formatMusicDuration(durSec) else ""
                val trackStr = if (movieSeriesNumber != null) "Track $movieSeriesNumber" else ""
                listOf(durStr, trackStr).filter { it.isNotBlank() }.joinToString(" • ")
                    .ifBlank { status.getDisplayLabel(mediaType) }
            }
            MediaType.SOFTWARE -> {
                val total = softwareTotalHours()
                val used = customUnitCurrent.coerceAtLeast(0.0)
                "${formatCustomUnitValue(used)}/${formatCustomUnitValue(total)} $SOFTWARE_HOURS_LABEL"
            }
        }

    fun formatMusicDuration(seconds: Int? = durationMinutes): String = Companion.formatMusicDuration(seconds)

    /**
     * How far along this entry is (0..1), drawn by the progress bars and used by "sort by progress". It follows the
     * counts the card shows (e.g. "Ch 4/455" is about 1%) whatever the status; only when there is nothing to measure
     * against (no total, aired count, duration...) does it fall back to Completed = full (1f), non-zero current
     * progress = middle (0.5f), otherwise empty (0f).
     */
    val progressFraction: Float
        get() = knownProgressFraction() ?: when {
            status == MediaStatus.COMPLETED -> 1f
            hasCurrentProgress() -> 0.5f
            else -> 0f
        }

    /**
     * Progress measured from the entry's own counts, or `null` when there is no known denominator to measure
     * against. Uses the total when known, else the aired / released count (the "x/aired (?)" on cards).
     */
    fun knownProgressFraction(): Float? = when (mediaType) {
        MediaType.ANIME, MediaType.SHOW -> {
            val overallTotal = getEffectiveTotalEpisodes()
            val denominator = if (overallTotal > 0) overallTotal else airedEpisodes
            if (denominator > 0) {
                val epLen = episodeLengthMinutes ?: defaultEpisodeMinutes()
                val currentSec = getEffectiveCurrentTimeSeconds()
                val intraEp = if (currentSec != null && epLen > 0) {
                    (currentSec.toFloat() / (epLen.toFloat() * 60f)).coerceIn(0f, 0.99f)
                } else 0f
                val watched = getTotalWatchedEpisodes()
                ((watched.toFloat() + intraEp) / denominator).coerceIn(0f, 1f)
            } else null
        }
        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
            when (effectivePrimaryReadingUnit()) {
                TrackingUnit.VOLUMES -> ratioOrNull(currentVolumes, totalVolumes)
                TrackingUnit.PAGES -> ratioOrNull(currentPages, totalPages)
                else -> {
                    val chapterDenominator = if (totalChapters > 0) totalChapters else airedChapters
                    ratioOrNull(currentChapters, chapterDenominator)
                        ?: if (trackingUnit == TrackingUnit.COMBINED) ratioOrNull(currentVolumes, totalVolumes) else null
                }
            }
        }
        MediaType.MOVIE -> {
            val currentSec = getEffectiveCurrentTimeSeconds()
            if (status == MediaStatus.COMPLETED) 1f
            else if (durationMinutes != null && durationMinutes > 0 && currentSec != null) {
                (currentSec.toFloat() / (durationMinutes.toFloat() * 60f)).coerceIn(0f, 1f)
            } else null
        }
        MediaType.GAME -> {
            if (effectiveGameTrackingUnit() == TrackingUnit.PERCENTAGE) {
                (gameProgressPercent / 100f).coerceIn(0f, 1f)
            } else {
                val effTotal = getEffectiveCustomUnitTotal()
                if (effTotal > 0.0) (customUnitCurrent / effTotal).toFloat().coerceIn(0f, 1f) else null
            }
        }
        MediaType.MUSIC -> null
        MediaType.SOFTWARE -> {
            val total = softwareTotalHours()
            val used = customUnitCurrent.coerceAtLeast(0.0)
            (used / total).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun ratioOrNull(current: Int, denominator: Int): Float? =
        if (denominator > 0) (current.toFloat() / denominator).coerceIn(0f, 1f) else null

    /** Returns true when the entry has non-zero progress even though no total/aired denominator is known. */
    private fun hasCurrentProgress(): Boolean = when (mediaType) {
        MediaType.ANIME, MediaType.SHOW ->
            getTotalWatchedEpisodes() > 0 || getEffectiveCurrentTimeSeconds() != null
        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> when (effectivePrimaryReadingUnit()) {
            TrackingUnit.VOLUMES -> currentVolumes > 0
            TrackingUnit.PAGES -> currentPages > 0
            else -> currentChapters > 0 || (trackingUnit == TrackingUnit.COMBINED && currentVolumes > 0)
        }
        MediaType.MOVIE -> getEffectiveCurrentTimeSeconds() != null
        MediaType.GAME -> effectiveGameTrackingUnit() == TrackingUnit.CUSTOM && customUnitCurrent > 0.0
        MediaType.MUSIC -> false
        MediaType.SOFTWARE -> customUnitCurrent > 0.0
    }

    /** Returns true when "+" should ask whether to move a planned entry into active tracking. */
    fun shouldPromptStatusOnIncrement(): Boolean =
        status == MediaStatus.PLAN_TO_WATCH && mediaType != MediaType.MOVIE && mediaType != MediaType.MUSIC

    private fun applyIncrementCompletion(
        isDone: Boolean,
        now: Long,
        updateFields: MediaEntry.() -> MediaEntry = { this }
    ): MediaEntry {
        val newStatus = if (isDone) MediaStatus.COMPLETED else status
        val newRewatchCount = if (isDone && isRewatching) rewatchCount + 1 else rewatchCount
        val newIsRewatching = if (isDone) false else isRewatching
        val transitionedToCompleted = newStatus == MediaStatus.COMPLETED && status != MediaStatus.COMPLETED
        return updateFields().copy(
            status = newStatus,
            rewatchCount = newRewatchCount,
            isRewatching = newIsRewatching,
            updatedAt = now,
            finishDate = if (transitionedToCompleted && finishDate == null) now else finishDate
        )
    }

    /** Returns the user-facing step label for quick-increment actions ("+1", "+10 Pg", "+5%", or "+5h"). */
    fun progressStepLabel(): String = when (mediaType) {
        MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK ->
            if (effectivePrimaryReadingUnit() == TrackingUnit.PAGES) "+10 Pg" else "+1"
        MediaType.GAME ->
            if (effectiveGameTrackingUnit() == TrackingUnit.PERCENTAGE) "+5%" else "+1"
        MediaType.SOFTWARE -> "+5h"
        else -> "+1"
    }

    /** Accessibility description for quick-increment card buttons matching the real step size. */
    fun progressStepContentDescription(): String = "${progressStepLabel()} Progress"

    fun incrementProgress(): MediaEntry {
        val now = System.currentTimeMillis()
        return when (mediaType) {
            MediaType.ANIME, MediaType.SHOW -> {
                if (hasSeasonEpisodeTracking()) {
                    val effectiveSeasons = getEffectiveTotalSeasons()
                    val curSeason = currentSeasons.coerceIn(1, effectiveSeasons)
                    val curSeasonTotal = getTotalEpisodesForSeason(curSeason)
                    var nextSeason = curSeason
                    var nextEp = currentEpisodes + 1

                    if (curSeasonTotal > 0 && currentEpisodes >= curSeasonTotal) {
                        if (curSeason < effectiveSeasons) {
                            nextSeason = curSeason + 1
                            nextEp = 1
                        } else {
                            nextEp = curSeasonTotal
                        }
                    } else if (curSeasonTotal > 0) {
                        nextEp = nextEp.coerceAtMost(curSeasonTotal)
                    }

                    val lastSeasonTotal = getTotalEpisodesForSeason(effectiveSeasons)
                    val isDone = nextSeason >= effectiveSeasons && lastSeasonTotal > 0 && nextEp >= lastSeasonTotal
                    applyIncrementCompletion(isDone, now) {
                        copy(
                            currentSeasons = nextSeason,
                            currentEpisodes = nextEp,
                            currentTimeMinutes = null,
                            currentTimeSeconds = null
                        )
                    }
                } else {
                    val nextEp = if (totalEpisodes > 0) (currentEpisodes + 1).coerceAtMost(totalEpisodes) else currentEpisodes + 1
                    val isDone = totalEpisodes > 0 && nextEp >= totalEpisodes
                    applyIncrementCompletion(isDone, now) {
                        copy(currentEpisodes = nextEp, currentTimeMinutes = null, currentTimeSeconds = null)
                    }
                }
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                when (effectivePrimaryReadingUnit()) {
                    TrackingUnit.VOLUMES -> {
                        val nextVol = if (totalVolumes > 0) (currentVolumes + 1).coerceAtMost(totalVolumes) else currentVolumes + 1
                        val isDone = totalVolumes > 0 && nextVol >= totalVolumes
                        applyIncrementCompletion(isDone, now) { copy(currentVolumes = nextVol) }
                    }
                    TrackingUnit.PAGES -> {
                        val nextPages = if (totalPages > 0) (currentPages + 10).coerceAtMost(totalPages) else currentPages + 10
                        val isDone = totalPages > 0 && nextPages >= totalPages
                        applyIncrementCompletion(isDone, now) { copy(currentPages = nextPages) }
                    }
                    else -> {
                        val nextCh = if (totalChapters > 0) (currentChapters + 1).coerceAtMost(totalChapters) else currentChapters + 1
                        val isDone = totalChapters > 0 && nextCh >= totalChapters
                        applyIncrementCompletion(isDone, now) { copy(currentChapters = nextCh) }
                    }
                }
            }
            MediaType.MOVIE, MediaType.MUSIC -> {
                applyIncrementCompletion(isDone = true, now = now)
            }
            MediaType.GAME -> {
                if (effectiveGameTrackingUnit() == TrackingUnit.PERCENTAGE) {
                    val nextPercent = (gameProgressPercent + 5).coerceAtMost(100)
                    val isDone = nextPercent >= 100
                    applyIncrementCompletion(isDone, now) {
                        copy(
                            trackingUnit = TrackingUnit.PERCENTAGE,
                            gameProgressPercent = nextPercent
                        )
                    }
                } else {
                    val effTotal = getEffectiveCustomUnitTotal()
                    val nextVal = if (effTotal > 0.0) (customUnitCurrent + 1.0).coerceAtMost(effTotal) else customUnitCurrent + 1.0
                    val isDone = effTotal > 0.0 && nextVal >= effTotal
                    applyIncrementCompletion(isDone, now) { copy(customUnitCurrent = nextVal) }
                }
            }
            MediaType.SOFTWARE -> {
                val total = softwareTotalHours()
                val used = customUnitCurrent.coerceAtLeast(0.0)
                val next = if (used >= total) used else minOf(used + SOFTWARE_HOURS_STEP, total)
                val isDone = next >= total
                applyIncrementCompletion(isDone, now) {
                    copy(
                        trackingUnit = TrackingUnit.CUSTOM,
                        customUnitLabel = SOFTWARE_HOURS_LABEL,
                        customUnitTotal = total,
                        customUnitCurrent = next
                    )
                }
            }
        }
    }

    fun decrementProgress(): MediaEntry {
        val now = System.currentTimeMillis()
        return when (mediaType) {
            MediaType.ANIME, MediaType.SHOW -> {
                if (hasSeasonEpisodeTracking()) {
                    val effectiveSeasons = getEffectiveTotalSeasons()
                    val curSeason = currentSeasons.coerceIn(1, effectiveSeasons)
                    val (prevSeason, prevEp) = if (currentEpisodes <= 1 && curSeason > 1) {
                        val targetSeason = curSeason - 1
                        val targetSeasonTotal = getTotalEpisodesForSeason(targetSeason)
                        targetSeason to if (targetSeasonTotal > 0) targetSeasonTotal else 1
                    } else {
                        curSeason to (currentEpisodes - 1).coerceAtLeast(0)
                    }
                    copy(
                        currentSeasons = prevSeason,
                        currentEpisodes = prevEp,
                        currentTimeMinutes = null,
                        currentTimeSeconds = null,
                        updatedAt = now
                    )
                } else {
                    copy(
                        currentEpisodes = (currentEpisodes - 1).coerceAtLeast(0),
                        currentTimeMinutes = null,
                        currentTimeSeconds = null,
                        updatedAt = now
                    )
                }
            }
            MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> {
                when (effectivePrimaryReadingUnit()) {
                    TrackingUnit.VOLUMES -> copy(
                        currentVolumes = (currentVolumes - 1).coerceAtLeast(0),
                        updatedAt = now
                    )
                    TrackingUnit.PAGES -> copy(
                        currentPages = (currentPages - 10).coerceAtLeast(0),
                        updatedAt = now
                    )
                    else -> copy(
                        currentChapters = (currentChapters - 1).coerceAtLeast(0),
                        updatedAt = now
                    )
                }
            }
            MediaType.GAME -> {
                if (effectiveGameTrackingUnit() == TrackingUnit.PERCENTAGE) {
                    val nextPercent = (gameProgressPercent - 5).coerceAtLeast(0)
                    copy(
                        trackingUnit = TrackingUnit.PERCENTAGE,
                        gameProgressPercent = nextPercent,
                        status = if (status == MediaStatus.COMPLETED && nextPercent < 100) MediaStatus.WATCHING else status,
                        updatedAt = now
                    )
                } else {
                    val effTotal = getEffectiveCustomUnitTotal()
                    val nextVal = (customUnitCurrent - 1.0).coerceAtLeast(0.0)
                    copy(
                        customUnitCurrent = nextVal,
                        status = if (status == MediaStatus.COMPLETED && effTotal > 0.0 && nextVal < effTotal) MediaStatus.WATCHING else status,
                        updatedAt = now
                    )
                }
            }
            MediaType.MOVIE, MediaType.MUSIC -> copy(updatedAt = now)
            MediaType.SOFTWARE -> {
                val total = softwareTotalHours()
                val used = customUnitCurrent.coerceAtLeast(0.0)
                val next = (used - SOFTWARE_HOURS_STEP).coerceAtLeast(0.0)
                copy(
                    trackingUnit = TrackingUnit.CUSTOM,
                    customUnitLabel = SOFTWARE_HOURS_LABEL,
                    customUnitTotal = total,
                    customUnitCurrent = next,
                    status = if (status == MediaStatus.COMPLETED && next < total) MediaStatus.WATCHING else status,
                    updatedAt = now
                )
            }
        }
    }

    /** Returns score if in 1..10, treating 0 or negative values as unrated (`null`). */
    fun normalizedScore(): Int? = score?.takeIf { it in 1..10 }

    fun getAlternateTitles(): List<String> {
        return alternateTitle
            ?.split("\n")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    /**
     * Every credited name: [creator] plus the values of the labelled credit lines that sync
     * writes into [description] ("Developer: A, B", "Publisher: C", "Author: X • Artist: Y").
     * Synopsis text and non-credit lines such as ISBN or page counts are ignored.
     */
    fun getCreditNames(): List<String> {
        val fromDescription = description.orEmpty()
            .lineSequence()
            .flatMap { line -> line.split(" • ").asSequence() }
            .mapNotNull { segment -> CREDIT_LINE_REGEX.matchEntire(segment.trim())?.groupValues?.get(1)?.trim() }
            .filter { it.isNotBlank() }
            .toList()
        return (listOfNotNull(creator?.trim()?.takeIf { it.isNotBlank() }) + fromDescription)
            .distinctBy { it.lowercase() }
    }

    /**
     * Shared Library / Home search rule: [query] (already trimmed, non-blank) appears in the
     * title, an alternate title, tags, album / series name, or any credited name.
     */
    fun matchesSearchQuery(query: String): Boolean =
        title.contains(query, ignoreCase = true) ||
            getAlternateTitles().any { it.contains(query, ignoreCase = true) } ||
            (tags?.contains(query, ignoreCase = true) == true) ||
            (movieSeriesName?.contains(query, ignoreCase = true) == true) ||
            getCreditNames().any { it.contains(query, ignoreCase = true) }

    fun getTagList(): List<String> {
        return tags
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    fun getGamePlatformList(): List<String> {
        return parseGamePlatforms(gamePlatforms)
    }

    fun getEffectiveCustomUnitTotal(): Double {
        if (customUnitTotal > 0.0) return customUnitTotal
        if (customUnitLabel?.trim()?.equals("Hours", ignoreCase = true) == true && durationMinutes != null && durationMinutes > 0) {
            return durationMinutes / 60.0
        }
        return 0.0
    }

    fun getEffectiveLanguage(): String {
        val lang = originalLanguage?.trim()?.lowercase(Locale.ROOT)
        if (!lang.isNullOrBlank()) return lang

        // 1. Tags scan for language names or codes
        val allTags = getTagList()
        for (tag in allTags) {
            val opt = com.lx.tracklist.ui.search.OriginalLanguageRegistry.findByCode(tag)
            if (opt != null) return opt.code
        }

        // 2. Custom Category / Sub Category heuristics
        val catText = (customCategory.orEmpty() + " " + subCategory.orEmpty()).lowercase(Locale.ROOT)
        when {
            catText.contains("donghua") || catText.contains("manhua") || catText.contains("cdrama") || catText.contains("c-drama") || catText.contains("chinese") -> return "zh"
            catText.contains("manhwa") || catText.contains("aeni") || catText.contains("kdrama") || catText.contains("k-drama") || catText.contains("korean") || catText.contains("webtoon") -> return "ko"
            catText.contains("jdrama") || catText.contains("j-drama") || catText.contains("anime") || catText.contains("manga") || catText.contains("japanese") -> return "ja"
        }

        // 3. Fallback by MediaType
        return when (mediaType) {
            MediaType.ANIME -> "ja"
            MediaType.MANGA -> "ja"
            MediaType.MANHWA -> "ko"
            MediaType.BOOK -> "en"
            MediaType.MOVIE, MediaType.SHOW -> "en"
            MediaType.GAME, MediaType.MUSIC, MediaType.SOFTWARE -> "en"
        }
    }

    fun getGameSeriesEntries(): List<GameSeriesItem> {
        if (gameSeriesEntriesJson.isNullOrBlank()) return emptyList()
        return try {
            val type = object : TypeToken<List<GameSeriesItem>>() {}.type
            Gson().fromJson<List<GameSeriesItem>>(gameSeriesEntriesJson, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getFranchiseProgressSummary(): Triple<Int, Int, Int> {
        val items = getGameSeriesEntries()
        val completedCount = items.count { it.status == GameSeriesItemStatus.COMPLETED }
        val activeNonSkippedCount = items.count { it.status != GameSeriesItemStatus.SKIPPED }
        val skippedCount = items.count { it.status == GameSeriesItemStatus.SKIPPED }
        return Triple(completedCount, activeNonSkippedCount, skippedCount)
    }

    fun formatExternalScore(): String? {
        val sc = externalScore ?: return null
        val src = externalScoreSource?.takeIf { it.isNotBlank() } ?: "External"
        return "${formatScoreNumber(sc)} ($src)"
    }

    fun formatAiredDateRange(): String {
        if (airedStartDate == null && airedEndDate == null) return ""
        val startStr = airedStartDate?.let { com.lx.tracklist.util.DateFormats.formatIsoDateOnly(it) } ?: "?"
        val endStr = if (isAiring && !isNotYetAiredOrPublished && airedEndDate == null) {
            "Present"
        } else {
            airedEndDate?.let { com.lx.tracklist.util.DateFormats.formatIsoDateOnly(it) } ?: ""
        }
        return if (endStr.isNotBlank()) "$startStr - $endStr" else startStr
    }

    fun formatUserDateRange(): String {
        if (startDate == null && finishDate == null) return ""
        val startStr = startDate?.let { com.lx.tracklist.util.DateFormats.formatIsoDateOnly(it) } ?: "?"
        val finishStr = finishDate?.let { com.lx.tracklist.util.DateFormats.formatIsoDateOnly(it) } ?: ""
        return if (finishStr.isNotBlank()) "$startStr - $finishStr" else startStr
    }

    @JvmOverloads
    fun getEffectiveAiredEpisodes(now: Long = System.currentTimeMillis()): Int {
        if (isAiring && (mediaType == MediaType.ANIME || mediaType == MediaType.SHOW)) {
            val hasSchedule = (nextAiringEpoch != null && nextAiringEpoch > 0L) || !broadcastTime.isNullOrBlank()
            val calculated = projectWeeklyAiredEpisodes(
                startDate = airedStartDate,
                totalEpisodes = totalEpisodes,
                hasSchedule = hasSchedule,
                now = now
            )
            if (calculated != null) {
                return maxOf(airedEpisodes, calculated)
            }
        }
        return airedEpisodes
    }

    fun getComputedNextAiringEpoch(): Long? {
        val now = System.currentTimeMillis()

        // 1. Any entry that is not yet aired / published / released
        if (isNotYetAiredOrPublished) {
            val epoch = nextAiringEpoch?.takeIf { it > now }
                ?: airedStartDate?.takeIf { it > now }
            if (epoch != null) return epoch
        }

        // 2. Airing episodic media (Anime or TV Show)
        if (isAiring && (mediaType == MediaType.ANIME || mediaType == MediaType.SHOW)) {
            // Explicit next airing epoch (roll forward weekly if elapsed)
            if (nextAiringEpoch != null && nextAiringEpoch > 0L) {
                var epoch = nextAiringEpoch
                while (epoch <= now) {
                    epoch += WEEKLY_INTERVAL_MS
                }
                return epoch
            }

            // Broadcast time string (e.g. "Sundays at 00:00 (JST)")
            if (!broadcastTime.isNullOrBlank()) {
                val parsed = parseBroadcastToNextEpoch(broadcastTime, now)
                if (parsed != null) return parsed
            }
        }

        return null
    }

    fun formatAiringSchedule(
        short: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault(),
        includeTimeZone: Boolean = !short
    ): String? {
        val nextEpoch = getComputedNextAiringEpoch() ?: return null

        val isCalendarDate = isNotYetAiredOrPublished || (mediaType != MediaType.ANIME && mediaType != MediaType.SHOW)
        if (isCalendarDate) {
            val pattern = if (short) "MMM d, yyyy" else "MMMM d, yyyy"
            if (timeZone == TimeZone.getDefault() || timeZone.id == "UTC") {
                return com.lx.tracklist.util.DateFormats.formatDateOnly(nextEpoch, pattern, Locale.getDefault())
            }
            val sdf = SimpleDateFormat(pattern, Locale.getDefault()).apply {
                this.timeZone = timeZone
            }
            return sdf.format(Date(nextEpoch))
        }

        val pattern = when {
            short && includeTimeZone -> "EEE HH:mm z"
            short && !includeTimeZone -> "EEE HH:mm"
            !short && includeTimeZone -> "EEEE 'at' HH:mm z"
            else -> "EEEE 'at' HH:mm"
        }
        val sdf = SimpleDateFormat(pattern, Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return sdf.format(Date(nextEpoch))
    }

    fun getTimeUntilNextEpisode(prefixIn: Boolean = true): String? {
        val nextEpoch = getComputedNextAiringEpoch() ?: return null
        val now = System.currentTimeMillis()
        val diff = nextEpoch - now
        if (diff <= 0) {
            return when (mediaType) {
                MediaType.MOVIE, MediaType.GAME, MediaType.MUSIC, MediaType.SOFTWARE -> "Releasing today"
                MediaType.MANGA, MediaType.MANHWA, MediaType.BOOK -> "Publishing today"
                MediaType.SHOW, MediaType.ANIME -> if (isNotYetAiredOrPublished) "Premieres today" else "Airing now"
            }
        }

        val totalHours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = totalHours / 24
        val hours = totalHours % 24
        val timeStr = when {
            days > 30 -> "${days}d"
            days > 0 && hours > 0 -> "${days}d ${hours}h"
            days > 0 -> "${days}d"
            hours > 0 -> "${hours}h"
            else -> {
                val mins = TimeUnit.MILLISECONDS.toMinutes(diff).coerceAtLeast(1)
                "${mins}m"
            }
        }
        return if (prefixIn) "in $timeStr" else timeStr
    }

    fun formatAiringCardText(): String? {
        val schedule = formatAiringSchedule(short = true, includeTimeZone = false)
        val countdown = getTimeUntilNextEpisode(prefixIn = true)
        return when {
            !schedule.isNullOrBlank() && !countdown.isNullOrBlank() -> "$schedule • $countdown"
            !countdown.isNullOrBlank() -> countdown
            !schedule.isNullOrBlank() -> schedule
            else -> null
        }
    }

    companion object {
        /** A "Label: names" credit line in a synced description; group 1 holds the names. */
        private val CREDIT_LINE_REGEX = Regex(
            "^(?:Studio\\s*/\\s*(?:Developer|Publisher)|Authors?|Artists?|Developers?|Publishers?|Studios?|" +
                "Directors?|Networks?|Broadcasters?|Production|Creators?|Illustrators?|Writers?|Composers?)\\s*:\\s*(.+)$",
            RegexOption.IGNORE_CASE
        )

        /** One external-score number format everywhere (DEAD-04): "9", "8.2", "9.31". */
        fun formatScoreNumber(score: Float): String =
            if (score % 1.0f == 0.0f) score.toInt().toString()
            else String.format(Locale.US, "%.2f", score).trimEnd('0').trimEnd('.')

        const val DEFAULT_ANIME_EPISODE_MINUTES = 24
        const val DEFAULT_SHOW_EPISODE_MINUTES = 45
        const val DEFAULT_MOVIE_MINUTES = 100
        const val SOFTWARE_DEFAULT_TOTAL_HOURS = 100.0
        const val SOFTWARE_HOURS_STEP = 5.0
        const val SOFTWARE_HOURS_LABEL = "Hours"
        internal const val WEEKLY_INTERVAL_MS = 7L * 24 * 60 * 60 * 1000L
        private const val UNSCHEDULED_STALL_BUFFER_WEEKS = 12

        /**
         * Estimates aired episode count on a weekly cadence from [startDate] when [totalEpisodes]
         * is known (> 0). Without an explicit broadcast schedule ([hasSchedule]), stops projecting
         * once elapsed weeks exceed `totalEpisodes + UNSCHEDULED_STALL_BUFFER_WEEKS` so irregular
         * multi-year OVAs or stalled releases are not inflated or overridden.
         */
        internal fun projectWeeklyAiredEpisodes(
            startDate: Long?,
            totalEpisodes: Int?,
            hasSchedule: Boolean,
            now: Long = System.currentTimeMillis()
        ): Int? {
            if (startDate == null || startDate <= 0L) return null
            if (totalEpisodes == null || totalEpisodes <= 0) return null
            if (now < startDate) return 0
            val weeks = ((now - startDate) / WEEKLY_INTERVAL_MS).toInt() + 1
            if (!hasSchedule && weeks > totalEpisodes + UNSCHEDULED_STALL_BUFFER_WEEKS) {
                return null
            }
            return minOf(weeks, totalEpisodes)
        }

        private val LIGHT_NOVEL_MARKERS = setOf("light novel", "light novels", "ln")
        private val LIGHT_NOVEL_TYPE_TOKENS = LIGHT_NOVEL_MARKERS + setOf("light_novel", "novel")

        /** Returns true if [raw] matches a canonical Light Novel marker (`"Light Novel"`, `"Light Novels"`, `"LN"`). */
        fun isLightNovelMarker(raw: String?): Boolean =
            raw?.trim()?.lowercase(Locale.ROOT) in LIGHT_NOVEL_MARKERS

        /** Returns true if [raw] identifies a Light Novel in API payloads or imports (e.g. `"light_novel"`, `"novel"`, `"Light Novel"`). */
        fun isLightNovelTypeToken(raw: String?): Boolean =
            raw?.trim()?.lowercase(Locale.ROOT) in LIGHT_NOVEL_TYPE_TOKENS

        /** Returns true when a category/subcategory selection targets Light Novels under [MediaType.BOOK]. */
        fun isLightNovelCategory(
            mediaType: MediaType?,
            customCategory: String?,
            subCategory: String?
        ): Boolean = mediaType == MediaType.BOOK && (isLightNovelMarker(subCategory) || isLightNovelMarker(customCategory))

        fun formatMusicDuration(seconds: Int?): String {
            val s = (seconds ?: 0).coerceAtLeast(0)
            val m = s / 60
            val remSec = s % 60
            return "$m:${remSec.toString().padStart(2, '0')}"
        }

        fun parseBroadcastToNextEpoch(broadcastStr: String, now: Long = System.currentTimeMillis()): Long? {
            if (broadcastStr.isBlank() || broadcastStr.equals("Unknown", ignoreCase = true)) return null
            val regex = Regex("""([A-Za-z]+)\s+at\s+(\d{1,2}):(\d{2})""", RegexOption.IGNORE_CASE)
            val match = regex.find(broadcastStr) ?: return null
            val dayStr = match.groupValues[1].lowercase(Locale.ROOT)
            val hour = match.groupValues[2].toIntOrNull() ?: return null
            val min = match.groupValues[3].toIntOrNull() ?: return null

            val dayOfWeek = when {
                dayStr.startsWith("sun") -> Calendar.SUNDAY
                dayStr.startsWith("mon") -> Calendar.MONDAY
                dayStr.startsWith("tue") -> Calendar.TUESDAY
                dayStr.startsWith("wed") -> Calendar.WEDNESDAY
                dayStr.startsWith("thu") -> Calendar.THURSDAY
                dayStr.startsWith("fri") -> Calendar.FRIDAY
                dayStr.startsWith("sat") -> Calendar.SATURDAY
                else -> return null
            }

            val tz = com.lx.tracklist.util.DateFormats.parseBroadcastTimeZone(broadcastStr)

            val cal = Calendar.getInstance(tz)
            cal.timeInMillis = now
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, min)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)

            var attempts = 0
            while ((cal.get(Calendar.DAY_OF_WEEK) != dayOfWeek || cal.timeInMillis <= now) && attempts < 14) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                attempts++
            }
            return cal.timeInMillis
        }
        fun formatAlternateTitles(titles: List<String>): String? {
            val cleaned = titles.map { it.trim() }.filter { it.isNotBlank() }
            return if (cleaned.isEmpty()) null else cleaned.joinToString("\n")
        }

        fun extractYearFromMillis(timestamp: Long): String {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            cal.timeInMillis = timestamp
            return cal.get(Calendar.YEAR).toString()
        }

        fun normalizeSource(source: String?): String? {
            return ExternalSources.canonical(source)?.uppercase(Locale.US)
        }

        fun formatSeasonEpisodes(counts: List<Int>): String? {
            if (counts.isEmpty() || counts.all { it <= 0 }) return null
            return Gson().toJson(counts.map { it.coerceAtLeast(0) })
        }

        private val sharedGson = Gson()
        private val seasonEpisodesListType = object : TypeToken<List<Int>>() {}.type

        fun parseSeasonEpisodes(json: String?): List<Int> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                sharedGson.fromJson<List<Int>>(json, seasonEpisodesListType)?.map { it.coerceAtLeast(0) } ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }

        fun formatGameSeriesEntries(items: List<GameSeriesItem>): String? {
            if (items.isEmpty()) return null
            return Gson().toJson(items)
        }

        val CANONICAL_GAME_PLATFORMS = listOf("PC", "PS", "Xbox", "Switch", "Mobile", "Retro")

        fun canonicalizeGamePlatform(raw: String): String {
            val lower = raw.trim().lowercase(Locale.US)
            return when {
                lower == "pc" || lower.contains("windows") || lower.contains("steam") || lower.contains("epic") || lower.contains("gog") || lower.contains("mac") || lower.contains("linux") || lower.contains("dos") -> "PC"
                lower == "ps" || lower.contains("playstation") || lower.contains("ps5") || lower.contains("ps4") || lower.contains("ps3") || lower.contains("ps2") || lower.contains("ps1") || lower.contains("psx") || lower.contains("psp") || lower.contains("vita") -> "PS"
                lower == "xbox" || lower.contains("xbox") -> "Xbox"
                lower == "switch" || lower.contains("switch") -> "Switch"
                lower == "mobile" || lower.contains("android") || lower.contains("ios") || lower.contains("iphone") || lower.contains("ipad") || lower.contains("phone") -> "Mobile"
                lower == "retro" || lower.contains("retro") || lower.contains("emulat") || lower.contains("arcade") || lower.contains("nes") || lower.contains("snes") || lower.contains("game boy") || lower.contains("gba") || lower.contains("gbc") || lower.contains("sega") || lower.contains("atari") || lower.contains("amiga") || lower.contains("commodore") || lower.contains("dreamcast") || lower.contains("gamecube") || lower.contains("nintendo 64") || lower.contains("n64") || lower.contains("wii") || lower.contains("ds") -> "Retro"
                else -> {
                    CANONICAL_GAME_PLATFORMS.firstOrNull { it.equals(raw.trim(), ignoreCase = true) } ?: raw.trim()
                }
            }
        }

        fun formatGamePlatforms(platforms: List<String>): String? {
            val canonicalList = platforms
                .map { canonicalizeGamePlatform(it) }
                .filter { it.isNotBlank() }
                .distinct()
            if (canonicalList.isEmpty()) return null
            val sorted = canonicalList.sortedWith(Comparator { a, b ->
                val idxA = CANONICAL_GAME_PLATFORMS.indexOf(a).let { if (it == -1) Int.MAX_VALUE else it }
                val idxB = CANONICAL_GAME_PLATFORMS.indexOf(b).let { if (it == -1) Int.MAX_VALUE else it }
                if (idxA != idxB) idxA.compareTo(idxB) else a.compareTo(b)
            })
            return sorted.joinToString(", ")
        }

        fun parseGamePlatforms(platformsString: String?): List<String> {
            return platformsString
                ?.split(",")
                ?.map { canonicalizeGamePlatform(it.trim()) }
                ?.filter { it.isNotBlank() }
                ?.distinct()
                ?: emptyList()
        }

        /**
         * Splits comma-separated game platform entries while preserving custom user text
         * (e.g. "Steam Deck", "Nintendo 3DS", "Wii U") and deduplicating case-insensitively.
         */
        fun splitRawGamePlatforms(platformsString: String?): List<String> {
            val result = mutableListOf<String>()
            val seen = mutableSetOf<String>()
            platformsString?.split(",")?.forEach { raw ->
                val clean = raw.trim()
                val key = clean.lowercase(Locale.US)
                if (clean.isNotBlank() && seen.add(key)) {
                    result.add(clean)
                }
            }
            return result
        }

        fun formatCustomUnitValue(value: Double): String {
            return if (value % 1.0 == 0.0) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
            }
        }

        private val ADULT_MARKER_TOKENS = setOf(
            "hentai",
            "nsfw",
            "pornographic",
            "adults only",
            "adult only",
            "r18",
            "rx",
            "18+"
        )

        /**
         * Fallback 18+ detection from comma-separated [tags] when [MediaEntry.isAdult] has not been
         * synced yet. Matches explicit adult markers (`Hentai`, `NSFW`, `Pornographic`, `Adults Only`,
         * `R18`, `18+`) and IGDB's `Erotic` theme for [MediaType.GAME].
         */
        internal fun hasAdultTag(tags: String?, mediaType: MediaType): Boolean {
            if (tags.isNullOrBlank()) return false
            return tags.split(',').any { raw ->
                val clean = raw.trim().lowercase(Locale.ROOT)
                clean in ADULT_MARKER_TOKENS ||
                    (mediaType == MediaType.GAME && clean == "erotic")
            }
        }
    }
}
