package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.MetadataMergeRules
import com.lx.tracklist.data.model.SoftwarePlatforms
import com.lx.tracklist.data.model.TrackingUnit
import java.net.URLEncoder
import java.util.Locale

data class SoftwareSearchResult(
    val externalId: String,
    val externalSource: String,
    val title: String,
    val developer: String? = null,
    val summary: String? = null,
    val iconUrl: String? = null,
    val releaseDateMillis: Long? = null,
    val platforms: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val license: String? = null,
    val score: Float? = null,
    val webUrl: String? = null,
    val wikidataId: String? = null,
    val flathubId: String? = null,
    val appStoreId: String? = null,
    /** Other names for the software (Wikidata aliases). Software Sync matches on these when no title matches. */
    val aliases: List<String> = emptyList(),
    /** 0..1 on a log scale (see [SoftwarePopularity]); `null` when no provider reports a popularity signal. */
    val popularity: Double? = null
) {
    val releaseYear: String?
        get() = releaseDateMillis?.let { MediaEntry.extractYearFromMillis(it) }

    fun toMediaEntry(
        userId: Long = 0L,
        status: MediaStatus = MediaStatus.PLAN_TO_WATCH,
        customCategory: String? = null,
        subCategory: String? = null,
        details: SoftwareDetails? = null
    ): MediaEntry {
        val rawSrc = details?.externalSource?.takeIf { it.isNotBlank() } ?: externalSource
        val canonicalSrc = ExternalSources.canonical(rawSrc) ?: rawSrc
        val resolvedExtId = details?.externalId?.takeIf { it.isNotBlank() } ?: externalId
        val devString = details?.developers
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?.distinct()
            ?.joinToString(", ")
            ?.takeIf { it.isNotBlank() }
            ?: developer?.trim()?.takeIf { it.isNotBlank() }

        val resolvedPlatforms = SoftwarePlatforms.format(
            details?.platforms?.takeIf { it.isNotEmpty() } ?: platforms
        )

        val rawTags = details?.tags?.takeIf { it.isNotEmpty() } ?: tags
        val seenTags = HashSet<String>()
        val resolvedTags = rawTags
            .map { it.trim() }
            .filter { it.isNotEmpty() && seenTags.add(it.lowercase(Locale.ROOT)) }
            .take(8)
            .joinToString(", ")
            .takeIf { it.isNotBlank() }

        val resolvedDesc = details?.description?.takeIf { it.isNotBlank() }
            ?: buildSoftwareDescriptionWithMetadata(
                body = summary,
                developers = listOfNotNull(developer),
                publishers = emptyList(),
                license = license,
                latestVersion = null,
                websiteUrl = null,
                wikipediaUrl = null
            ).takeIf { it.isNotBlank() }

        val resolvedScore = details?.score ?: score
        val resolvedScoreSource = if (resolvedScore != null) {
            details?.scoreSource?.takeIf { it.isNotBlank() }
                ?: if (canonicalSrc == ExternalSources.APP_STORE || !appStoreId.isNullOrBlank()) {
                    ExternalSources.APP_STORE
                } else {
                    canonicalSrc
                }
        } else {
            null
        }

        val resolvedAltTitles = if (details != null) {
            MetadataMergeRules.mergeStoredAlternateTitles(
                entryTitle = title,
                stored = null,
                incoming = details.alternateTitles + listOfNotNull(details.title),
                confirmedMatch = true
            )
        } else {
            null
        }

        val entry = MediaEntry(
            userId = userId,
            title = title,
            alternateTitle = resolvedAltTitles,
            mediaType = MediaType.SOFTWARE,
            status = status,
            creator = devString,
            customCategory = customCategory,
            subCategory = subCategory,
            externalId = resolvedExtId,
            externalSource = canonicalSrc,
            externalScore = resolvedScore,
            externalScoreSource = resolvedScoreSource,
            coverImageUri = details?.iconUrl?.takeIf { it.isNotBlank() } ?: iconUrl?.takeIf { it.isNotBlank() },
            tags = resolvedTags,
            description = resolvedDesc,
            airedStartDate = details?.releaseDateMillis ?: releaseDateMillis,
            gamePlatforms = resolvedPlatforms,
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = MediaEntry.SOFTWARE_HOURS_LABEL,
            customUnitCurrent = 0.0,
            customUnitTotal = MediaEntry.SOFTWARE_DEFAULT_TOTAL_HOURS,
            isAdult = false
        )
        return if (status == MediaStatus.COMPLETED) entry.withSoftwareCompletedHours() else entry
    }
}

data class SoftwareDetails(
    val externalId: String,
    val externalSource: String,
    val title: String,
    val description: String? = null,
    val developers: List<String> = emptyList(),
    val publishers: List<String> = emptyList(),
    val iconUrl: String? = null,
    val releaseDateMillis: Long? = null,
    val platforms: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val license: String? = null,
    val latestVersion: String? = null,
    val websiteUrl: String? = null,
    val score: Float? = null,
    val scoreSource: String? = null,
    val alternateTitles: List<String> = emptyList(),
    val wikidataId: String? = null,
    val flathubId: String? = null,
    val appStoreId: String? = null
)

private val SOFTWARE_METADATA_PREFIXES = listOf(
    "Developer:",
    "Publisher:",
    "License:",
    "Latest version:",
    "Website:",
    "Wikipedia:"
)

/**
 * Builds the canonical Software description block, stripping any prior metadata lines
 * from [body] so repeated refreshes never duplicate lines.
 */
fun buildSoftwareDescriptionWithMetadata(
    body: String?,
    developers: List<String>,
    publishers: List<String>,
    license: String?,
    latestVersion: String?,
    websiteUrl: String?,
    wikipediaUrl: String? = null
): String {
    val cleanBody = body?.trim().orEmpty().let { text ->
        if (text.isBlank()) {
            ""
        } else {
            text.lines()
                .filterNot { line ->
                    val trimmed = line.trim()
                    SOFTWARE_METADATA_PREFIXES.any { prefix ->
                        trimmed.startsWith(prefix, ignoreCase = true)
                    }
                }
                .joinToString("\n")
                .trim()
        }
    }

    val metaLines = mutableListOf<String>()
    val devs = developers.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    val pubs = publishers.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    if (devs.isNotEmpty()) {
        metaLines.add("Developer: ${devs.joinToString(", ")}")
    }
    if (pubs.isNotEmpty()) {
        metaLines.add("Publisher: ${pubs.joinToString(", ")}")
    }
    license?.trim()?.takeIf { it.isNotBlank() }?.let {
        metaLines.add("License: $it")
    }
    latestVersion?.trim()?.takeIf { it.isNotBlank() }?.let {
        metaLines.add("Latest version: $it")
    }
    websiteUrl?.trim()?.takeIf { it.isNotBlank() }?.let {
        metaLines.add("Website: $it")
    }
    wikipediaUrl?.trim()?.takeIf { it.isNotBlank() }?.let {
        metaLines.add("Wikipedia: $it")
    }

    val metaBlock = metaLines.joinToString("\n")
    return when {
        cleanBody.isNotBlank() && metaBlock.isNotBlank() -> "$cleanBody\n\n$metaBlock"
        metaBlock.isNotBlank() -> metaBlock
        else -> cleanBody
    }
}

/** Formats an English Wikipedia article URL with spaces as `_` and `(`, `)`, `_` unencoded. */
fun wikipediaArticleUrl(enwikiTitle: String): String {
    val withUnderscores = enwikiTitle.trim().replace(' ', '_')
    val encoded = URLEncoder.encode(withUnderscores, "UTF-8")
        .replace("%28", "(")
        .replace("%29", ")")
        .replace("%5F", "_")
    return "https://en.wikipedia.org/wiki/$encoded"
}

fun FlathubApp.toSearchResult(): SoftwareSearchResult {
    val seenTags = HashSet<String>()
    val mergedTags = (categories + if (isFreeLicense) listOf("Open Source") else emptyList())
        .map { it.trim() }
        .filter { it.isNotEmpty() && seenTags.add(it.lowercase(Locale.ROOT)) }
    return SoftwareSearchResult(
        externalId = appId,
        externalSource = ExternalSources.FLATHUB,
        title = name,
        developer = developerName,
        summary = summary,
        iconUrl = iconUrl,
        releaseDateMillis = null,
        platforms = listOf("Linux"),
        tags = mergedTags,
        license = license,
        score = null,
        webUrl = "https://flathub.org/apps/$appId",
        flathubId = appId,
        popularity = SoftwarePopularity.fromInstalls(installsLastMonth)
    )
}

fun AppStoreApp.toSearchResult(): SoftwareSearchResult {
    val scaledScore = if (rating != null && ratingCount >= 5) rating * 2f else null
    return SoftwareSearchResult(
        externalId = trackId,
        externalSource = ExternalSources.APP_STORE,
        title = name,
        developer = developer,
        summary = description?.take(1200),
        iconUrl = artworkUrl,
        releaseDateMillis = releaseDateMillis,
        platforms = platforms,
        tags = genres,
        license = null,
        score = scaledScore,
        webUrl = viewUrl?.takeIf { it.isNotBlank() } ?: "https://apps.apple.com/app/id$trackId",
        appStoreId = trackId,
        popularity = SoftwarePopularity.fromRatingCount(ratingCount)
    )
}
