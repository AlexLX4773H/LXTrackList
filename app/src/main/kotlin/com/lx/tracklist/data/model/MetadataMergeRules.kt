package com.lx.tracklist.data.model

/**
 * Rules for merging fetched metadata into an entry, shared by background sync, the Detail
 * refresh and the Add/Edit form.
 *
 * `confirmedMatch` means the fetched record's title confidently matches the entry, so it is
 * known to be the same work. Only a confirmed record may remove something the entry already
 * has; any other record can only add. A caller that does not check titles passes `false`.
 */
object MetadataMergeRules {

    const val MAX_ALTERNATE_TITLES = 10

    /**
     * A confirmed record decides the 18+ flag from its own flag and the tags being written, so a
     * correct refresh clears a flag latched by the wrong work. An unconfirmed record can only set it.
     */
    fun resolveAdultFlag(
        currentIsAdult: Boolean,
        incomingIsAdult: Boolean?,
        appliedTags: String?,
        mediaType: MediaType,
        confirmedMatch: Boolean
    ): Boolean {
        val incoming = incomingIsAdult == true || MediaEntry.hasAdultTag(appliedTags, mediaType)
        return incoming || (currentIsAdult && !confirmedMatch)
    }

    /**
     * A confirmed record's titles replace the current alternates, so a shared MAL id cannot leave
     * the other work's name behind. Otherwise the incoming titles are added. [entryTitle] is never
     * listed, and duplicates are dropped ignoring case.
     */
    fun mergeAlternateTitles(
        entryTitle: String,
        current: List<String>,
        incoming: List<String>,
        confirmedMatch: Boolean
    ): List<String> {
        val cleanIncoming = cleanTitles(incoming, entryTitle)
        if (confirmedMatch && cleanIncoming.isNotEmpty()) return cleanIncoming
        return cleanTitles(current + cleanIncoming, entryTitle)
    }

    /**
     * [mergeAlternateTitles] for an entry's stored one-per-line text, capped at
     * [MAX_ALTERNATE_TITLES]. Keeps [stored] when the merge leaves nothing.
     */
    fun mergeStoredAlternateTitles(
        entryTitle: String,
        stored: String?,
        incoming: List<String>,
        confirmedMatch: Boolean
    ): String? {
        val merged = mergeAlternateTitles(entryTitle, splitTitleLines(stored), incoming, confirmedMatch)
        return joinTitleLines(capAlternateTitles(merged)) ?: stored
    }

    /** Alternate titles are stored one per line. */
    fun splitTitleLines(stored: String?): List<String> = stored?.split("\n").orEmpty()

    fun joinTitleLines(titles: List<String>): String? = titles.joinToString("\n").takeIf { it.isNotBlank() }

    fun capAlternateTitles(titles: List<String>, maxCount: Int = MAX_ALTERNATE_TITLES): List<String> {
        if (maxCount <= 0) return emptyList()
        return cleanTitles(titles, exclude = null).take(maxCount)
    }

    private fun cleanTitles(titles: List<String>, exclude: String?): List<String> {
        val seen = HashSet<String>()
        exclude?.trim()?.lowercase()?.let(seen::add)
        return titles.map { it.trim() }.filter { it.isNotEmpty() && seen.add(it.lowercase()) }
    }
}
