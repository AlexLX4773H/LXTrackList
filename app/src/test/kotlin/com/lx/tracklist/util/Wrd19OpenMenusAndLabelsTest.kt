package com.lx.tracklist.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Tests WRD-19 removal of inline emojis from ExternalLinkHelper Open menu option titles. */
class Wrd19OpenMenusAndLabelsTest {

    @Test
    fun `external open option builders emit plain provider titles without trailing emojis`() {
        val tmdbOptions = ExternalLinkHelper.buildTmdbOpenOptions(
            title = "Inception",
            tmdbId = "27205",
            isMovie = true,
            imdbId = "tt1375666"
        )
        assertEquals(
            listOf("The Movie Database (TMDB)", "IMDb", "Rotten Tomatoes"),
            tmdbOptions.map { it.title }
        )

        val bookOptions = ExternalLinkHelper.buildBookOpenOptions(
            title = "Dune",
            externalId = "123",
            externalSource = "Google Books"
        )
        assertEquals(
            listOf("Google Books", "Open Library", "Goodreads"),
            bookOptions.map { it.title }
        )

        val musicOptions = ExternalLinkHelper.buildMusicOpenOptions(
            title = "Numb",
            artist = "Linkin Park",
            album = null,
            externalId = null,
            externalSource = null
        )
        assertEquals(
            listOf("MusicBrainz", "Apple Music", "Spotify", "YouTube Music"),
            musicOptions.map { it.title }
        )

        val lnOptions = ExternalLinkHelper.buildLightNovelOpenOptions(
            title = "Overlord",
            externalId = "85976",
            externalSource = "AniList"
        )
        val bookWalker = lnOptions.first { it.title.contains("BookWalker") }
        assertEquals("BookWalker", bookWalker.title)
        assertFalse(lnOptions.any { it.title.contains("🇯🇵") })
    }
}
