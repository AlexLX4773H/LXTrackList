package com.lx.tracklist.data.model

data class RelatedMediaItem(
    val title: String,
    val relationship: String, // "Sequel", "Prequel", "Part of Series", "Side Story", "Alternative Version", "Related"
    val externalId: String,
    val externalSource: String, // canonical ExternalSources name: MAL, AniList, Kitsu, MangaDex, TMDB, Google Books, Open Library, IGDB, RAWG, Apple Music, MusicBrainz
    val mediaType: MediaType,
    val posterUrl: String? = null,
    val releaseYear: String? = null,
    val score: Float? = null,
    val inLibraryEntryId: Long? = null,
    val inLibraryStatus: MediaStatus? = null,
    val platforms: List<String>? = emptyList(),
    val subCategory: String? = null
) {
    fun isLightNovelRelation(): Boolean =
        mediaType == MediaType.BOOK && subCategory.equals("Light Novel", ignoreCase = true)

    /** Singular category label for a single related item (WRD-05). */
    fun singleItemCategoryLabel(): String =
        if (isLightNovelRelation()) "Light Novel" else mediaType.singularName
}

