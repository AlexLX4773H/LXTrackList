package com.lx.tracklist.ui.home

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/** Home search uses the same matching as Library search (credits, album / series), plus subcategory. */
class HomeSearchTest {

    private val game = MediaEntry(
        id = 1L,
        title = "Elden Ring",
        mediaType = MediaType.GAME,
        status = MediaStatus.COMPLETED,
        creator = "FromSoftware",
        subCategory = "Soulslike",
        description = "Rise, Tarnished.\n\nDeveloper: FromSoftware\nPublisher: Bandai Namco Entertainment"
    )
    private val movie = MediaEntry(
        id = 2L,
        title = "The Two Towers",
        mediaType = MediaType.MOVIE,
        status = MediaStatus.COMPLETED,
        creator = "Peter Jackson",
        movieSeriesName = "The Lord of the Rings",
        alternateTitle = "LOTR 2",
        tags = "Fantasy, Epic",
        description = "The fellowship is broken and a director's cut exists."
    )
    private val entries = listOf(game, movie)

    @Test
    fun `matches primary creator and secondary credits`() {
        assertEquals(listOf(movie), filterHomeEntriesByQuery(entries, "jackson"))
        assertEquals(listOf(game), filterHomeEntriesByQuery(entries, "Bandai"))
    }

    @Test
    fun `matches album or series name`() {
        assertEquals(listOf(movie), filterHomeEntriesByQuery(entries, "lord of the rings"))
    }

    @Test
    fun `keeps title, alternate title, tag, and subcategory matching with a trimmed query`() {
        assertEquals(listOf(game), filterHomeEntriesByQuery(entries, " elden "))
        assertEquals(listOf(movie), filterHomeEntriesByQuery(entries, "LOTR"))
        assertEquals(listOf(movie), filterHomeEntriesByQuery(entries, "epic"))
        assertEquals(listOf(game), filterHomeEntriesByQuery(entries, "soulslike"))
    }

    @Test
    fun `blank query keeps every entry and synopsis words do not match`() {
        assertEquals(entries, filterHomeEntriesByQuery(entries, "   "))
        assertEquals(emptyList<MediaEntry>(), filterHomeEntriesByQuery(entries, "fellowship"))
    }
}
