package com.lx.tracklist.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par08DiscoveryParityTest {

    private fun resolveMainFile(relativePath: String): File {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.first { it.exists() }
    }

    @Test
    fun `OR genre semantics and maturity parameters match TMDB IGDB and Google Books APIs`() {
        val tmdbSource = resolveMainFile("src/main/kotlin/com/lx/tracklist/data/remote/TmdbApiClient.kt").readText()
        assertTrue(tmdbSource.contains("withGenres.joinToString(\"|\")"))
        assertFalse(tmdbSource.contains("withGenres.joinToString(\",\")"))

        val igdbSource = resolveMainFile("src/main/kotlin/com/lx/tracklist/data/remote/IgdbApiClient.kt").readText()
        assertTrue(igdbSource.contains("genres = (\${includedGenreIds.joinToString(\",\")})"))
        assertFalse(igdbSource.contains("genres = [\${includedGenreIds.joinToString(\",\")}]"))

        val googleBooksSource = resolveMainFile("src/main/kotlin/com/lx/tracklist/data/remote/GoogleBooksApiClient.kt").readText()
        assertTrue(googleBooksSource.contains("&maxAllowedMaturityRating=not-mature"))

        assertNull(GameTagRegistry.findGenre("Action"))
    }

    @Test
    fun `discovery sheet defaults year bounds Music genre picker and Games controls match PAR-08`() {
        val sheetSource = resolveMainFile("src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt").readText()
        assertTrue(sheetSource.contains("minYear: Int = 1960"))
        assertTrue(sheetSource.contains("(maxYear downTo 1960)"))
        assertTrue(sheetSource.contains("selectedGenre = selectedMusicGenre"))
        assertTrue(sheetSource.contains("allowAdultOnly = false"))

        val musicContentSource = resolveMainFile("src/main/kotlin/com/lx/tracklist/ui/search/MusicDiscoveryContent.kt").readText()
        assertTrue(musicContentSource.contains("MusicDiscoveryMode.BY_GENRE"))
        assertTrue(musicContentSource.contains("MusicTagRegistry.PRESET_GENRES"))
        assertTrue(musicContentSource.contains("onSelectGenre("))

        val gameContentSource = resolveMainFile("src/main/kotlin/com/lx/tracklist/ui/search/GameDiscoveryContent.kt").readText()
        assertFalse(gameContentSource.contains("onOpenLanguages"))

        // DiscoveryFilter defaults align with sheet fallback modes
        assertEquals(ContentDiscoveryMode.BY_YEAR, DiscoveryFilter.Movie().mode)
        assertEquals(ContentDiscoveryMode.BY_YEAR, DiscoveryFilter.Tv().mode)
        assertEquals(ContentDiscoveryMode.BY_YEAR, DiscoveryFilter.Manga().mode)
    }
}
