package com.lx.tracklist.ui.library

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/** Library search matches every credited name (Director / Developer / Author / Publisher / ...), not just the primary creator. */
class LibrarySearchCreditsTest {

    private val game = MediaEntry(
        id = 1L,
        title = "Elden Ring",
        mediaType = MediaType.GAME,
        status = MediaStatus.COMPLETED,
        creator = "FromSoftware",
        description = "Rise, Tarnished.\n\nDeveloper: FromSoftware, Hidetaka Miyazaki\nPublisher: Bandai Namco Entertainment"
    )
    private val book = MediaEntry(
        id = 2L,
        title = "Dune",
        mediaType = MediaType.BOOK,
        status = MediaStatus.COMPLETED,
        description = "A desert planet.\n\nAuthor: Frank Herbert\nISBN: 9780441013593\nPublisher: Ace Books"
    )
    private val manga = MediaEntry(
        id = 3L,
        title = "Vagabond",
        mediaType = MediaType.MANGA,
        status = MediaStatus.WATCHING,
        description = "Author: Eiji Yoshikawa • Artist: Takehiko Inoue"
    )
    private val show = MediaEntry(
        id = 4L,
        title = "Severance",
        mediaType = MediaType.SHOW,
        status = MediaStatus.WATCHING,
        creator = "Dan Erickson",
        description = "Office workers split their memories.\n\nStudio: Red Hour Productions\nNetwork: Apple TV+"
    )
    private val movie = MediaEntry(
        id = 5L,
        title = "Sunset Boulevard",
        mediaType = MediaType.MOVIE,
        status = MediaStatus.COMPLETED,
        description = "A struggling screenwriter meets a faded star and her director husband."
    )
    private val entries = listOf(game, book, manga, show, movie)

    private fun search(query: String) = filterLibraryEntries(entries, LibraryFilterState(query = query))

    @Test
    fun `matches secondary developer and publisher credits`() {
        assertEquals(listOf(game), search("miyazaki"))
        assertEquals(listOf(game), search("Bandai"))
    }

    @Test
    fun `matches author and publisher credits when creator is blank`() {
        assertEquals(listOf(book), search("Herbert"))
        assertEquals(listOf(book), search(" ace books "))
    }

    @Test
    fun `matches each credit on a bullet-joined credits line`() {
        assertEquals(listOf(manga), search("Inoue"))
        assertEquals(listOf(manga), search("Yoshikawa"))
    }

    @Test
    fun `matches studio and network credits`() {
        assertEquals(listOf(show), search("red hour"))
        assertEquals(listOf(show), search("Apple TV"))
    }

    @Test
    fun `does not match synopsis words or credit labels`() {
        assertEquals(emptyList<MediaEntry>(), search("screenwriter"))
        assertEquals(emptyList<MediaEntry>(), search("Publisher"))
        assertEquals(emptyList<MediaEntry>(), search("9780441013593"))
    }
}
