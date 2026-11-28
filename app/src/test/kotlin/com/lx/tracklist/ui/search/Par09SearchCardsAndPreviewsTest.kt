package com.lx.tracklist.ui.search

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.GameSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par09SearchCardsAndPreviewsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun subtitleFormatsCreatorYearAndUnitsUniformlyAcrossCategories() {
        val music = SearchResultItem(
            externalId = "m1",
            externalSource = ExternalSources.APPLE_MUSIC,
            mediaType = MediaType.MUSIC,
            title = "In the End",
            releaseYear = "2000",
            durationMinutes = 184,
            creator = "Linkin Park",
            musicArtist = "Linkin Park"
        )
        assertEquals("Artist: Linkin Park • 2000 • 3:04", formatSearchCardSubtitle(music))

        val manga = SearchResultItem(
            externalId = "mg1",
            externalSource = ExternalSources.MAL,
            mediaType = MediaType.MANGA,
            title = "One Punch-Man",
            releaseYear = "2012",
            totalUnits = 200,
            author = "ONE",
            statusText = "Publishing"
        )
        assertEquals("Author: ONE • 2012 • Ch 200", formatSearchCardSubtitle(manga))

        val tvShow = SearchResultItem(
            externalId = "tv1",
            externalSource = ExternalSources.TMDB,
            mediaType = MediaType.SHOW,
            title = "Dark",
            releaseYear = "2017",
            creator = "Netflix",
            totalSeasons = 3,
            totalUnits = 26,
            durationMinutes = 57
        )
        assertEquals(
            "Creator / Network: Netflix • 2017 • 3 Seasons • 26 Ep • 57 min/ep",
            formatSearchCardSubtitle(tvShow)
        )

        val game = SearchResultItem(
            externalId = "g1",
            externalSource = ExternalSources.IGDB,
            mediaType = MediaType.GAME,
            title = "Hades",
            releaseYear = "2020",
            rawGameResult = GameSearchResult(
                externalId = "g1",
                externalSource = ExternalSources.IGDB,
                title = "Hades",
                developers = listOf("Supergiant Games")
            ),
            gameDevelopers = listOf("Supergiant Games")
        )
        assertEquals("Developer: Supergiant Games • 2020", formatSearchCardSubtitle(game))
    }

    @Test
    fun unknownCountsOmitFillerStringsInSubtitlesAndPreviews() {
        val ongoingManga = SearchResultItem(
            externalId = "mg2",
            externalSource = ExternalSources.MANGADEX,
            mediaType = MediaType.MANGA,
            title = "Unknown Chaps",
            author = "Author Name",
            releaseYear = "2023",
            statusText = "Publishing",
            totalUnits = null
        )
        assertEquals("Author: Author Name • 2023", formatSearchCardSubtitle(ongoingManga))
        assertNull(formatSearchPreviewUnits(ongoingManga))

        val emptyAnime = SearchResultItem(
            externalId = "a1",
            externalSource = ExternalSources.MAL,
            mediaType = MediaType.ANIME,
            title = "Upcoming Anime"
        )
        assertNull(formatSearchCardSubtitle(emptyAnime))
        assertNull(formatSearchPreviewUnits(emptyAnime))

        val tvPreview = SearchResultItem(
            externalId = "tv2",
            externalSource = ExternalSources.TMDB,
            mediaType = MediaType.SHOW,
            title = "Severance"
        )
        assertEquals(
            "3 Seasons • 24 Ep • 57 min/ep",
            formatSearchPreviewUnits(tvPreview, detailedSeasons = 3, detailedEpisodes = 24, detailedDuration = 57)
        )

        val movieLoading = SearchResultItem(
            externalId = "mv1",
            externalSource = ExternalSources.TMDB,
            mediaType = MediaType.MOVIE,
            title = "Movie"
        )
        assertEquals("Loading details...", formatSearchPreviewUnits(movieLoading, isLoadingDetails = true))
        assertEquals(
            "2h 16m runtime",
            formatSearchPreviewUnits(movieLoading, detailedDuration = 136, isLoadingDetails = false)
        )
    }

    @Test
    fun searchScreenAndSheetUseGetCategoryIconAndLoadingState() {
        val searchScreen = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchScreen.kt")
        val sheet = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt")

        assertTrue(searchScreen.contains("getCategoryIcon(item.mediaType)"))
        assertFalse(searchScreen.contains("Episodes unknown"))
        assertFalse(searchScreen.contains("Pages unknown"))
        assertFalse(searchScreen.contains("Chapters unknown"))
        assertTrue(searchScreen.contains("item.mediaType == MediaType.MANGA || item.mediaType == MediaType.MANHWA"))
        assertTrue(sheet.contains("getCategoryIcon(category.toMediaType())"))
    }
}
