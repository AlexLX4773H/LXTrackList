package com.lx.tracklist.data.importer.jellyfin

import com.lx.tracklist.data.model.MediaType

/** Jellyfin ids normalised to lowercase hex without dashes, so dashed and undashed GUIDs compare equal. */
object JellyfinIds {
    fun normalize(raw: String?): String? {
        val cleaned = raw?.trim()?.replace("-", "")?.lowercase()
        return cleaned?.takeIf { it.isNotEmpty() }
    }

    /** True for an absent id or the all-zero GUID Jellyfin uses as "no value". */
    fun isUnset(raw: String?): Boolean = normalize(raw)?.all { it == '0' } ?: true
}

data class JellyfinUser(val id: String, val name: String)

data class JellyfinLibrary(
    val id: String,
    val name: String,
    val collectionType: String?,
    /** Target LX category, or null when the library type is not supported. */
    val targetType: MediaType?,
    val physicalFolderIds: Set<String>
)

enum class JellyfinItemKind { MOVIE, SERIES, EPISODE, AUDIO }

data class JellyfinItem(
    val id: String,
    val kind: JellyfinItemKind,
    val name: String,
    val originalTitle: String?,
    val overview: String?,
    val genres: List<String>,
    val studios: List<String>,
    val premiereDate: Long?,
    val endDate: Long?,
    val dateCreated: Long?,
    val runTimeTicks: Long?,
    val indexNumber: Int?,
    val parentIndexNumber: Int?,
    val originalLanguage: String?,
    val album: String?,
    val artists: List<String>,
    val albumArtists: List<String>,
    val topParentId: String?,
    val seriesId: String?,
    /** Series only: `Data.Status` ("Ended" / "Continuing"). */
    val seriesStatus: String?
)

/** One merged watch record per (user, item); Jellyfin stores up to three copies under different keys. */
data class JellyfinUserData(
    val itemId: String,
    val played: Boolean,
    val playbackPositionTicks: Long,
    val isFavorite: Boolean,
    val lastPlayedDate: Long?
)

data class JellyfinBackup(
    val serverVersion: String?,
    val users: List<JellyfinUser>,
    val libraries: List<JellyfinLibrary>,
    /** Movie / Series / Episode / Audio items only; virtual items and extras are already dropped. */
    val items: Map<String, JellyfinItem>,
    /** userId -> itemId -> merged record (only for items present in [items]). */
    val userData: Map<String, Map<String, JellyfinUserData>>,
    /** itemId -> providerId ("Tmdb", "AniDB", "Shoko Series") -> value. */
    val providers: Map<String, Map<String, String>>
) {
    private val libraryByFolder: Map<String, JellyfinLibrary> by lazy {
        val map = HashMap<String, JellyfinLibrary>()
        libraries.forEach { lib ->
            map.putIfAbsent(lib.id, lib)
            lib.physicalFolderIds.forEach { map.putIfAbsent(it, lib) }
        }
        map
    }

    fun libraryOf(item: JellyfinItem): JellyfinLibrary? = item.topParentId?.let { libraryByFolder[it] }

    fun watchedItemCount(userId: String): Int = userData[userId]?.size ?: 0
}
