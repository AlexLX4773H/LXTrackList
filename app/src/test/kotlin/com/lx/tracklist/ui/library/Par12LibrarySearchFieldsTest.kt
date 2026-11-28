package com.lx.tracklist.ui.library

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class Par12LibrarySearchFieldsTest {

    @Test
    fun librarySearchMatchesCreatorAndAlbumOrSeriesWithTrimmedQuery() {
        val musicTrack = MediaEntry(
            id = 1L,
            title = "In the End",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.COMPLETED,
            creator = "Linkin Park",
            movieSeriesName = "Hybrid Theory"
        )
        val movieEntry = MediaEntry(
            id = 2L,
            title = "Fellowship of the Ring",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.COMPLETED,
            creator = "Peter Jackson",
            movieSeriesName = "The Lord of the Rings"
        )
        val otherEntry = MediaEntry(
            id = 3L,
            title = "Spirited Away",
            mediaType = MediaType.ANIME,
            status = MediaStatus.COMPLETED,
            creator = "Studio Ghibli"
        )
        val entries = listOf(musicTrack, movieEntry, otherEntry)

        assertEquals(
            listOf(musicTrack),
            filterLibraryEntries(entries, LibraryFilterState(query = "  linkin park  "))
        )
        assertEquals(
            listOf(musicTrack),
            filterLibraryEntries(entries, LibraryFilterState(query = "Hybrid Theory "))
        )
        assertEquals(
            listOf(movieEntry),
            filterLibraryEntries(entries, LibraryFilterState(query = "Lord of the Rings"))
        )
        assertEquals(
            listOf(otherEntry),
            filterLibraryEntries(entries, LibraryFilterState(query = " ghibli"))
        )
    }
}
