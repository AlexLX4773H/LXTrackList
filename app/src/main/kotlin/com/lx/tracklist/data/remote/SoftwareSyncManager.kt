package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.SoftwarePlatforms
import java.util.Locale

object SoftwareSyncManager {

    /**
     * Merges [details] into [entry] while preserving user tracking fields (status, score,
     * hours used/total, personal dates, comments, favorites, categories, and title).
     */
    fun applySyncedSoftwareDetails(
        entry: MediaEntry,
        details: SoftwareDetails,
        forceRefresh: Boolean = false,
        replaceCustomCovers: Boolean = false,
        now: Long = System.currentTimeMillis()
    ): MediaEntry {
        val existingId = (entry.externalId ?: entry.foreignDatabaseId)?.trim()?.takeIf { it.isNotBlank() }
        val existingCanonical = ExternalSources.canonical(entry.externalSource, existingId)
        val detailsCanonical = ExternalSources.canonical(details.externalSource, details.externalId)
            ?: details.externalSource

        val devs = details.developers.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val devStr = devs.joinToString(", ").takeIf { it.isNotBlank() }

        val seenTags = HashSet<String>()
        val tagsStr = details.tags
            .map { it.trim() }
            .filter { it.isNotEmpty() && seenTags.add(it.lowercase(Locale.ROOT)) }
            .take(8)
            .joinToString(", ")
            .takeIf { it.isNotBlank() }

        val wikiFromDetails = details.description
            ?.lines()
            ?.firstOrNull { it.trim().startsWith("Wikipedia:", ignoreCase = true) }
            ?.substringAfter(':')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: entry.softwareWikipediaUrl()

        val websiteForDesc = details.websiteUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: entry.softwareWebsiteUrl()

        val formattedDesc = buildSoftwareDescriptionWithMetadata(
            body = details.description,
            developers = devs,
            publishers = details.publishers,
            license = details.license,
            latestVersion = details.latestVersion,
            websiteUrl = websiteForDesc,
            wikipediaUrl = wikiFromDetails
        ).takeIf { it.isNotBlank() }

        val existingPlatforms = MediaEntry.splitRawGamePlatforms(entry.gamePlatforms).toMutableList()
        details.platforms.forEach { raw ->
            val clean = SoftwarePlatforms.canonicalize(raw)
            if (!clean.isNullOrBlank() && existingPlatforms.none { it.equals(clean, ignoreCase = true) }) {
                existingPlatforms.add(clean)
            }
        }
        val mergedPlatforms = existingPlatforms.joinToString(", ").takeIf { it.isNotBlank() } ?: entry.gamePlatforms

        val incoming = IncomingMetadata(
            title = details.title,
            alternateTitles = details.alternateTitles,
            coverUrl = details.iconUrl,
            creator = devStr,
            tags = tagsStr,
            description = formattedDesc,
            airedStartDate = details.releaseDateMillis,
            score = details.score,
            scoreSource = details.scoreSource ?: if (details.score != null) detailsCanonical else null
        )
        val policy = MergePolicy(
            overwrite = forceRefresh,
            repairOnTitleMatch = false,
            replaceCustomCovers = replaceCustomCovers
        )

        val keepExistingId = !existingId.isNullOrBlank() && existingCanonical != null
        val resolvedId = if (keepExistingId) existingId else details.externalId.takeIf { it.isNotBlank() } ?: existingId
        val resolvedSource = if (keepExistingId) existingCanonical else detailsCanonical

        return MetadataMerge.merge(entry, incoming, policy, now).copy(
            externalId = resolvedId,
            externalSource = resolvedSource,
            gamePlatforms = mergedPlatforms
        )
    }
}
