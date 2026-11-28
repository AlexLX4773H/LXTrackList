package com.lx.tracklist.ui.library

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import com.lx.tracklist.ui.search.SearchCategory
import com.lx.tracklist.ui.search.formatLanguageSubMenuTopHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par11LibraryLanguageFilterTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun languageFilterIncludesJapaneseGamesAndExcludesEntriesWithoutStoredLanguage() {
        val jpGame = MediaEntry(
            id = 1L,
            title = "Elden Ring",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            originalLanguage = "ja"
        )
        val jpAnime = MediaEntry(
            id = 2L,
            title = "Frieren",
            mediaType = MediaType.ANIME,
            status = MediaStatus.COMPLETED,
            originalLanguage = "ja"
        )
        val unsetAnime = MediaEntry(
            id = 3L,
            title = "Unset Language Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.PLAN_TO_WATCH,
            originalLanguage = null
        )
        val unsetGame = MediaEntry(
            id = 4L,
            title = "Unset Language Game",
            mediaType = MediaType.GAME,
            status = MediaStatus.PLAN_TO_WATCH,
            originalLanguage = ""
        )

        val result = filterLibraryEntries(
            entries = listOf(jpGame, jpAnime, unsetAnime, unsetGame),
            filter = LibraryFilterState(includedLanguages = setOf("ja"))
        )

        assertEquals(listOf(jpGame, jpAnime), result)
    }

    @Test
    fun neutralLanguageListAndLibraryScreenLabelsMatchPar11() {
        assertEquals("Popular Languages", formatLanguageSubMenuTopHeader(null))
        assertEquals("Top for Games", formatLanguageSubMenuTopHeader(SearchCategory.GAMES))

        val neutralTop = OriginalLanguageRegistry.getTopLanguagesForCategory(null).map { it.code }
        assertTrue(neutralTop.containsAll(listOf("en", "ja", "ko")))
        assertFalse(neutralTop.contains("ml")) // Not TMDB Movies India-heavy list

        val libraryScreen = readSource("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
        assertFalse(libraryScreen.contains("Original Language (Media)"))
        assertTrue(libraryScreen.contains("null -> null"))
    }
}
