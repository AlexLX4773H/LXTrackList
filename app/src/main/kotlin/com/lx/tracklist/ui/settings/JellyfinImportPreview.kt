package com.lx.tracklist.ui.settings

import com.lx.tracklist.data.importer.jellyfin.JellyfinBackup
import com.lx.tracklist.data.importer.jellyfin.JellyfinEntryBuilder
import com.lx.tracklist.data.importer.jellyfin.JellyfinImportPayload
import com.lx.tracklist.data.importer.jellyfin.JellyfinLibrary
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus

data class JellyfinLibraryRow(
    val library: JellyfinLibrary,
    val count: Int,
    val completed: Int,
    val watching: Int
) {
    val isSupported: Boolean get() = library.targetType != null
}

/**
 * Immutable state of the Jellyfin section of the import dialog: which Jellyfin user's history drives the
 * statuses, which libraries are ticked, and whether library names become LX sub-categories.
 */
data class JellyfinImportPreview(
    val backup: JellyfinBackup,
    val selectedUserId: String,
    val entriesByLibrary: Map<String, List<MediaEntry>>,
    val selectedLibraryIds: Set<String>,
    val keepLibrariesAsSubCategories: Boolean = false
) {
    val libraryRows: List<JellyfinLibraryRow> by lazy {
        backup.libraries.map { library ->
            val entries = entriesByLibrary[library.id].orEmpty()
            JellyfinLibraryRow(
                library = library,
                count = entries.size,
                completed = entries.count { it.status == MediaStatus.COMPLETED },
                watching = entries.count { it.status == MediaStatus.WATCHING }
            )
        }
    }

    val totalCount: Int get() = entriesByLibrary.values.sumOf { it.size }

    val selectedCount: Int
        get() = entriesByLibrary.entries.sumOf { (id, entries) -> if (id in selectedLibraryIds) entries.size else 0 }

    private val supportedLibraryIds: Set<String>
        get() = backup.libraries.filter { it.targetType != null }.map { it.id }.toSet()

    fun withUser(userId: String): JellyfinImportPreview =
        copy(selectedUserId = userId, entriesByLibrary = JellyfinEntryBuilder.buildEntries(backup, userId))

    fun toggleLibrary(libraryId: String): JellyfinImportPreview {
        if (libraryId !in supportedLibraryIds) return this
        val next = if (libraryId in selectedLibraryIds) selectedLibraryIds - libraryId else selectedLibraryIds + libraryId
        return copy(selectedLibraryIds = next)
    }

    fun withAllLibrariesSelected(selected: Boolean): JellyfinImportPreview =
        copy(selectedLibraryIds = if (selected) supportedLibraryIds else emptySet())

    fun payload(): JellyfinImportPayload = JellyfinEntryBuilder.selectForImport(
        backup = backup,
        entriesByLibrary = entriesByLibrary,
        selectedLibraryIds = selectedLibraryIds,
        keepLibrariesAsSubCategories = keepLibrariesAsSubCategories
    )

    companion object {
        /** Defaults to the Jellyfin user with the most watch history and ticks every supported library. */
        fun create(backup: JellyfinBackup): JellyfinImportPreview {
            val defaultUser = backup.users.maxByOrNull { backup.watchedItemCount(it.id) }
                ?: throw IllegalArgumentException("Jellyfin backup has no users")
            val supported = backup.libraries.filter { it.targetType != null }.map { it.id }.toSet()
            return JellyfinImportPreview(
                backup = backup,
                selectedUserId = defaultUser.id,
                entriesByLibrary = JellyfinEntryBuilder.buildEntries(backup, defaultUser.id),
                selectedLibraryIds = supported
            )
        }
    }
}

/** "12.4.0.0" -> "12.4": drops trailing ".0" parts but keeps at least major.minor. */
fun formatJellyfinVersion(serverVersion: String?): String? {
    val parts = serverVersion?.trim()?.takeIf { it.isNotEmpty() }?.split('.')?.toMutableList() ?: return null
    while (parts.size > 2 && parts.last() == "0") parts.removeAt(parts.lastIndex)
    return parts.joinToString(".")
}

fun formatWatchedItems(count: Int): String = if (count == 1) "1 watched item" else "$count watched items"

/** Line shown under a library's name: "→ Anime · 72 · 2 completed · 2 watching", or "Not supported". */
fun formatJellyfinLibraryDetail(row: JellyfinLibraryRow): String {
    val target = row.library.targetType?.displayName ?: return formatJellyfinLibrarySummary(row)
    return "→ $target · ${formatJellyfinLibrarySummary(row)}"
}

fun formatJellyfinLibrarySummary(row: JellyfinLibraryRow): String {
    if (!row.isSupported) return "Not supported"
    val parts = mutableListOf(row.count.toString())
    if (row.completed > 0) parts += "${row.completed} completed"
    if (row.watching > 0) parts += "${row.watching} watching"
    return parts.joinToString(" · ")
}
