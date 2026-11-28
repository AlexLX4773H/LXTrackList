package com.lx.tracklist.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Locale

class Wrd24TagRegistryNamesTest {

    @Test
    fun `consistent Sci-Fi Sports Historical names across registries while preserving API mappings`() {
        assertEquals(878, TmdbTagRegistry.getMovieGenreId("Sci-Fi"))
        assertEquals(36, TmdbTagRegistry.getMovieGenreId("Historical"))
        assertEquals(10765, TmdbTagRegistry.getTvGenreId("Sci-Fi & Fantasy"))

        assertEquals("science_fiction", BookTagRegistry.getSubject("Sci-Fi"))
        assertEquals("history", BookTagRegistry.getSubject("Historical"))

        assertEquals("sports", GameTagRegistry.findGenre("Sports")?.rawgSlug)
        assertEquals(14, GameTagRegistry.findGenre("Sports")?.igdbId)

        assertNotNull(AnimeTagRegistry.findTag("Sci-Fi"))
        assertNotNull(AnimeTagRegistry.findTag("Sports"))
        assertNotNull(AnimeTagRegistry.findTag("Historical"))
    }

    @Test
    fun `game and acronym tag names use consistent casing separators and subtitles`() {
        assertEquals(25, GameTagRegistry.findGenre("Hack and Slash / Beat 'em Up")?.igdbId)
        assertEquals(2, GameTagRegistry.findGenre("Point-and-Click")?.igdbId)
        assertEquals(11, GameTagRegistry.findGenre("Real-Time Strategy (RTS)")?.igdbId)
        assertEquals(16, GameTagRegistry.findGenre("Turn-Based Strategy (TBS)")?.igdbId)

        assertEquals("Multiplayer Online Battle Arena", GameTagRegistry.findGenre("MOBA")?.subtitle)
        assertEquals("Cute Girls Doing Cute Things", AnimeTagRegistry.findTag("CGDCT")?.subtitle)

        assertEquals(
            MusicTagRegistry.PRESET_GENRES.map { it.name.lowercase(Locale.ROOT) }.sorted(),
            MusicTagRegistry.PRESET_GENRES.map { it.name.lowercase(Locale.ROOT) }
        )
    }
}
