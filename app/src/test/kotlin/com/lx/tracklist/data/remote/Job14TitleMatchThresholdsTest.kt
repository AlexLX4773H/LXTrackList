package com.lx.tracklist.data.remote

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Regression tests for JOB-14 TMDB title/year confidence checks and Music
 * Unicode normalization + minimum match thresholds.
 */
class Job14TitleMatchThresholdsTest {

    @Test
    fun tmdbRejectsMismatchedTitleOrYearAndAcceptsOriginalTitleWithMatchingYear() {
        val results = JsonParser.parseString(
            """
            [
              {
                "id": 100,
                "title": "Dune: Drifter",
                "original_title": "Dune: Drifter",
                "release_date": "2020-11-24",
                "popularity": 50.0
              },
              {
                "id": 841,
                "title": "Dune",
                "original_title": "Dune",
                "release_date": "1984-12-14",
                "popularity": 30.0
              },
              {
                "id": 438631,
                "title": "Dune",
                "original_title": "Dune",
                "release_date": "2021-09-15",
                "popularity": 95.0
              }
            ]
            """.trimIndent()
        ).asJsonArray

        // Exact title + expectedYear = 1984 picks 841 instead of 2020 or 2021
        val match1984 = TmdbApiClient.findBestConfidentSearchMatch("Dune", results, isMovie = true, expectedYear = 1984)
        assertEquals(841L, match1984?.get("id")?.asLong)

        // Exact title + expectedYear = 1999 rejects all non-matching years instead of returning index 0
        val matchWrongYear = TmdbApiClient.findBestConfidentSearchMatch("Dune", results, isMovie = true, expectedYear = 1999)
        assertNull(matchWrongYear)

        // Non-matching title rejects partial/unrelated result
        val matchMissingTitle = TmdbApiClient.findBestConfidentSearchMatch("Totally Different Movie", results, isMovie = true, expectedYear = null)
        assertNull(matchMissingTitle)

        // Unicode / Japanese original title matches cleanly
        val animeResults = JsonParser.parseString(
            """
            [
              {
                "id": 372058,
                "name": "Your Name.",
                "original_name": "君の名は。",
                "first_air_date": "2016-08-26",
                "popularity": 80.0
              }
            ]
            """.trimIndent()
        ).asJsonArray
        val jpMatch = TmdbApiClient.findBestConfidentSearchMatch("君の名は。", animeResults, isMovie = false, expectedYear = 2016)
        assertNotNull(jpMatch)
        assertEquals(372058L, jpMatch?.get("id")?.asLong)
    }

    @Test
    fun musicMatcherPreservesNonLatinScriptsAndRejectsNonMatches() {
        val wrongTrack = MusicSearchResult(
            externalId = "9991",
            externalSource = "Apple Music",
            title = "夜に駆ける",
            artist = "YOASOBI",
            albumName = "THE BOOK",
            musicAlbumId = "1540000",
            coverUrl = "https://example.com/yoasobi.jpg"
        )
        val rightTrack = MusicSearchResult(
            externalId = "1475000",
            externalSource = "Apple Music",
            title = "紅蓮華",
            artist = "LiSA",
            albumName = "LEO-NiNE",
            musicAlbumId = "1530000",
            coverUrl = "https://example.com/lisa.jpg"
        )

        // Searching for a Japanese track with only a wrong Japanese candidate must return null, never arbitrary match
        val noMatch = MusicMetadataManager.pickBestMusicMatch(
            targetTitle = "紅蓮華",
            targetArtist = "LiSA",
            targetAlbum = null,
            candidates = listOf(wrongTrack)
        )
        assertNull(noMatch)

        // Searching with the matching Japanese track succeeds
        val exactMatch = MusicMetadataManager.pickBestMusicMatch(
            targetTitle = "紅蓮華",
            targetArtist = "LiSA",
            targetAlbum = null,
            candidates = listOf(wrongTrack, rightTrack)
        )
        assertEquals("1475000", exactMatch?.externalId)

        // Empty / punctuation-only target title must never match any candidate
        val punctuationOnly = MusicMetadataManager.pickBestMusicMatch(
            targetTitle = "!!!",
            targetArtist = null,
            targetAlbum = null,
            candidates = listOf(wrongTrack, rightTrack)
        )
        assertNull(punctuationOnly)
    }
}
