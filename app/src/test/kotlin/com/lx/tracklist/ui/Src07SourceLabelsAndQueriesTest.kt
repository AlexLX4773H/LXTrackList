package com.lx.tracklist.ui

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.edit.AddEditViewModel
import com.lx.tracklist.ui.edit.ExternalDbSource
import com.lx.tracklist.ui.search.BookSortOrder
import com.lx.tracklist.ui.search.DiscoveryFilter
import com.lx.tracklist.ui.search.SearchCategory
import com.lx.tracklist.ui.search.SearchResultItem
import com.lx.tracklist.ui.search.formatSearchAttribution
import com.lx.tracklist.ui.search.formatSearchPlaceholder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Src07SourceLabelsAndQueriesTest {

    @Test
    fun `search category labels placeholders and attributions match queried services`() {
        assertEquals("MAL / AniList", SearchCategory.ANIME.sourceName)
        assertEquals("MAL / MangaDex / AniList", SearchCategory.MANGA.sourceName)
        assertEquals("MangaDex / AniList", SearchCategory.MANHWA.sourceName)
        assertEquals("Apple Music / MusicBrainz", SearchCategory.MUSIC.sourceName)

        assertEquals("Search anime (MyAnimeList, AniList)...", formatSearchPlaceholder(SearchCategory.ANIME))
        assertEquals("Search manga (MAL, MangaDex, AniList)...", formatSearchPlaceholder(SearchCategory.MANGA))
        assertEquals("Search songs, albums, or artists (Apple Music / MusicBrainz)...", formatSearchPlaceholder(SearchCategory.MUSIC))

        assertEquals("Results from MyAnimeList and AniList", formatSearchAttribution(SearchCategory.ANIME, emptyList()))
        assertEquals("Results from MyAnimeList, MangaDex, and AniList", formatSearchAttribution(SearchCategory.MANGA, emptyList()))
        assertEquals("Results from Apple Music & MusicBrainz", formatSearchAttribution(SearchCategory.MUSIC, emptyList()))

        val googleFallbackBook = SearchResultItem(
            externalId = "gb1",
            externalSource = ExternalSources.GOOGLE_BOOKS,
            mediaType = MediaType.BOOK,
            title = "Fallback Book"
        )
        assertEquals(
            "Results from Google Books fallback • Sorted by relevance",
            formatSearchAttribution(
                category = SearchCategory.BOOKS,
                results = listOf(googleFallbackBook),
                activeDiscoveryFilter = DiscoveryFilter.Book(sortOrder = BookSortOrder.RATING)
            )
        )
    }

    @Test
    fun `AddEdit source chips subtypes defaults and applied snackbar labels stay consistent`() {
        assertEquals(listOf(ExternalDbSource.TMDB), AddEditViewModel.externalSyncSourcesFor(MediaType.MOVIE))
        assertEquals(listOf(ExternalDbSource.TMDB), AddEditViewModel.externalSyncSourcesFor(MediaType.SHOW))
        assertEquals("Google Books + Open Library", ExternalDbSource.GOOGLE_BOOKS.displayName)
        assertEquals("Apple Music / MusicBrainz", ExternalDbSource.MUSICBRAINZ.displayName)

        assertEquals("lightnovel", AddEditViewModel.malSearchSubTypeFor(MediaType.BOOK))
        assertEquals("manhwa", AddEditViewModel.malSearchSubTypeFor(MediaType.MANHWA))
        assertNull(AddEditViewModel.malSearchSubTypeFor(MediaType.MANGA))

        assertEquals(
            ExternalDbSource.RAWG,
            AddEditViewModel.getDefaultSourceForType(MediaType.GAME, isIgdbConfigured = false, isRawgConfigured = true)
        )
        assertEquals(
            ExternalDbSource.IGDB,
            AddEditViewModel.getDefaultSourceForType(MediaType.GAME, isIgdbConfigured = true, isRawgConfigured = true)
        )

        val jikanApplied = AddEditViewModel.resolveAppliedSourceDisplayName("Jikan", ExternalDbSource.MAL)
        assertEquals("MyAnimeList", jikanApplied)
        assertFalse(jikanApplied.contains("Jikan", ignoreCase = true))
        assertTrue(
            AddEditViewModel.resolveAppliedSourceDisplayName("Apple Music", ExternalDbSource.MUSICBRAINZ) == "Apple Music"
        )
    }
}
