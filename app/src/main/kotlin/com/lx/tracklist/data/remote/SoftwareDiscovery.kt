package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.SoftwareGenreKind
import com.lx.tracklist.data.model.SoftwareGenres
import com.lx.tracklist.data.model.SoftwarePlatforms
import kotlin.math.log10

/**
 * One page of Software browsing (Discover with no search text).
 *
 * [includedTags]/[excludedTags] are [SoftwareGenres] names; [includedPlatforms]/[excludedPlatforms] are
 * [SoftwarePlatforms.CANONICAL] names. [page] starts at 1.
 */
data class SoftwareDiscoveryRequest(
    val byYear: Boolean = false,
    val startYear: Int? = null,
    val endYear: Int? = null,
    val includedTags: Set<String> = emptySet(),
    val excludedTags: Set<String> = emptySet(),
    val includedPlatforms: Set<String> = emptySet(),
    val excludedPlatforms: Set<String> = emptySet(),
    val page: Int = 1
)

data class SoftwareDiscoveryPage(
    val hits: List<SoftwareSearchResult>,
    val hasMore: Boolean
)

/**
 * Scales each provider's popularity signal to 0..1 on a log scale, so hits from different providers
 * can be compared: Wikipedia articles about the item (Wikidata sitelinks), Flathub installs last month,
 * and App Store rating counts. Each scale tops out at roughly the most popular apps of that provider.
 */
object SoftwarePopularity {
    private const val SITELINKS_TOP = 300.0
    private const val INSTALLS_TOP = 1_000_000.0
    private const val RATINGS_TOP = 10_000_000.0

    fun fromSitelinks(count: Int?): Double? = count?.takeIf { it >= 0 }?.let { scale(it.toDouble(), SITELINKS_TOP) }

    fun fromInstalls(installsLastMonth: Long?): Double? =
        installsLastMonth?.takeIf { it >= 0 }?.let { scale(it.toDouble(), INSTALLS_TOP) }

    /** `null` for no ratings: an app nobody rated says nothing about popularity. */
    fun fromRatingCount(count: Int?): Double? = count?.takeIf { it > 0 }?.let { scale(it.toDouble(), RATINGS_TOP) }

    private fun scale(value: Double, top: Double): Double =
        (log10(1.0 + value) / log10(1.0 + top)).coerceIn(0.0, 1.0)
}

/** Wikidata operating system items for the canonical platforms. "Web" has none and is only filtered locally. */
internal object SoftwarePlatformQids {
    private val BY_PLATFORM = mapOf(
        "Windows" to "Q1406",
        "macOS" to "Q14116",
        "Linux" to "Q388",
        "Android" to "Q94",
        "iOS" to "Q48493",
        "iPadOS" to "Q64350339",
        "ChromeOS" to "Q79531"
    )

    fun qidsFor(platforms: Collection<String>): List<String> =
        platforms.mapNotNull { raw -> SoftwarePlatforms.canonicalize(raw)?.let { BY_PLATFORM[it] } }.distinct()
}

/**
 * True when [this] hit passes the Discover filters:
 * - platforms: at least one included platform (when any), and no excluded one;
 * - genres: at least one included genre (when any), every included licence tag, and no excluded genre or tag.
 */
internal fun SoftwareSearchResult.matchesDiscoveryFilters(
    includedTags: Set<String>,
    excludedTags: Set<String>,
    includedPlatforms: Set<String>,
    excludedPlatforms: Set<String>
): Boolean {
    val ownPlatforms = SoftwarePlatforms.fromProvider(platforms).toSet()
    val wantedPlatforms = includedPlatforms.mapNotNull { SoftwarePlatforms.canonicalize(it) }
    if (wantedPlatforms.isNotEmpty() && wantedPlatforms.none { it in ownPlatforms }) return false
    if (excludedPlatforms.mapNotNull { SoftwarePlatforms.canonicalize(it) }.any { it in ownPlatforms }) return false

    if (excludedTags.any { SoftwareGenres.hasGenre(it, tags, license) }) return false
    val (includedLicenceTags, includedGenres) = includedTags.partition {
        SoftwareGenres.find(it)?.kind == SoftwareGenreKind.TAG
    }
    if (includedGenres.isNotEmpty() && includedGenres.none { SoftwareGenres.hasGenre(it, tags, license) }) return false
    return includedLicenceTags.all { SoftwareGenres.hasGenre(it, tags, license) }
}
