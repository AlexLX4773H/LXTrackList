package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MetadataMergeRules
import com.lx.tracklist.data.model.TitleMatch

/**
 * The fields every metadata source can supply, already in the entry's storage format: tags
 * comma-separated, the language as an ISO 639-1 code, related entries as JSON. A source's
 * adapter builds this from its own record; fields only one source has stay in that source's merge.
 */
data class IncomingMetadata(
    val title: String? = null,
    val alternateTitles: List<String> = emptyList(),
    val coverUrl: String? = null,
    val creator: String? = null,
    val tags: String? = null,
    val isAdult: Boolean? = null,
    val description: String? = null,
    val airedStartDate: Long? = null,
    val airedEndDate: Long? = null,
    val isAiring: Boolean? = null,
    val score: Float? = null,
    val scoreSource: String? = null,
    val relatedEntriesJson: String? = null,
    val originalLanguage: String? = null
)

/** How much a merge may change what the entry already has. */
data class MergePolicy(
    /** A forced refresh: every supplied field replaces the stored one. Otherwise only empty fields are filled. */
    val overwrite: Boolean = false,
    /**
     * The source's ids can name a different work (a MAL id is shared by an anime and a manga), so a
     * record whose title confidently matches the entry may repair the titles, tags, creator and
     * 18+ flag a wrong record left behind.
     */
    val repairOnTitleMatch: Boolean = false,
    val isCoverBroken: Boolean = false,
    val replaceCustomCovers: Boolean = false
)

/** Merges fetched metadata into a library entry, the same way for every source. */
object MetadataMerge {

    /**
     * Returns [entry] with [incoming] merged in and the sync time set to [now]. The entry's
     * identity (title, external id) and source-specific fields are left to the caller.
     */
    fun merge(entry: MediaEntry, incoming: IncomingMetadata, policy: MergePolicy, now: Long): MediaEntry {
        val overwrite = policy.overwrite
        val confirmedMatch = policy.repairOnTitleMatch && TitleMatch.isConfidentExactMatch(
            queryTitle = entry.title,
            candidateTitle = incoming.title,
            candidateAltTitles = MetadataMergeRules.joinTitleLines(incoming.alternateTitles)
        )

        val alternateTitle = if (confirmedMatch || overwrite || entry.alternateTitle.isNullOrBlank()) {
            MetadataMergeRules.mergeStoredAlternateTitles(
                entryTitle = entry.title,
                stored = entry.alternateTitle,
                incoming = listOfNotNull(incoming.title) + incoming.alternateTitles,
                confirmedMatch = confirmedMatch
            )
        } else entry.alternateTitle

        val coverUri = SyncJobReadiness.resolveSyncedCoverUri(
            existingUri = entry.coverImageUri,
            incomingUri = incoming.coverUrl,
            isCoverBroken = policy.isCoverBroken,
            forceRefresh = overwrite,
            replaceCustomCovers = policy.replaceCustomCovers,
            isCoverLocked = entry.isCoverLocked
        ).takeUnless { it.isNullOrBlank() } ?: entry.coverImageUri

        val tags = fillOrOverwrite(entry.tags, incoming.tags.present(), overwrite || confirmedMatch, entry.tags.isNullOrBlank())
        val (score, scoreSource) = SyncJobReadiness.resolveScorePair(
            existingScore = entry.externalScore,
            existingScoreSource = entry.externalScoreSource,
            incomingScore = incoming.score,
            incomingScoreSource = incoming.scoreSource,
            forceRefresh = overwrite
        )

        return entry.copy(
            alternateTitle = alternateTitle,
            coverImageUri = coverUri,
            creator = fillOrOverwrite(entry.creator, incoming.creator.present(), overwrite || confirmedMatch, entry.creator.isNullOrBlank()),
            tags = tags,
            isAdult = MetadataMergeRules.resolveAdultFlag(
                currentIsAdult = entry.isAdult,
                incomingIsAdult = incoming.isAdult,
                appliedTags = tags,
                mediaType = entry.mediaType,
                confirmedMatch = confirmedMatch
            ),
            description = fillOrOverwrite(entry.description, incoming.description.present(), overwrite, entry.description.isNullOrBlank()),
            airedStartDate = fillOrOverwrite(entry.airedStartDate, incoming.airedStartDate, overwrite, entry.airedStartDate == null),
            // A work still airing or publishing has no end date yet.
            airedEndDate = if (incoming.isAiring == true) null
            else fillOrOverwrite(entry.airedEndDate, incoming.airedEndDate, overwrite, entry.airedEndDate == null),
            isAiring = incoming.isAiring ?: entry.isAiring,
            externalScore = score,
            externalScoreSource = scoreSource?.let { ExternalSources.canonical(it) ?: it },
            relatedEntriesJson = fillOrOverwrite(
                entry.relatedEntriesJson,
                incoming.relatedEntriesJson.present(),
                overwrite,
                entry.relatedEntriesJson.isNullOrBlank()
            ),
            // The language is only ever filled: a stored one may have been chosen by the user.
            originalLanguage = entry.originalLanguage.present() ?: incoming.originalLanguage.present() ?: entry.originalLanguage,
            lastMetadataSyncAt = now,
            updatedAt = now
        )
    }

    /** [incoming] when there is one and the current value is unset or [overwrite] is on. */
    fun <T> fillOrOverwrite(current: T, incoming: T?, overwrite: Boolean, currentIsUnset: Boolean): T =
        if (incoming != null && (overwrite || currentIsUnset)) incoming else current

    private fun String?.present(): String? = this?.takeIf { it.isNotBlank() }
}
