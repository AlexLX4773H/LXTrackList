package com.lx.tracklist.ui

import com.lx.tracklist.data.remote.GameApiConfig
import com.lx.tracklist.ui.search.SearchCategory
import com.lx.tracklist.ui.search.formatSearchAttribution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Src09GameAttributionTest {

    @Test
    fun `GameApiConfig defines attribution text and valid IGDB and RAWG backlink URLs`() {
        assertEquals("Game data from IGDB and RAWG", GameApiConfig.COMBINED_ATTRIBUTION_TEXT)
        assertEquals("https://www.igdb.com", GameApiConfig.IGDB_SITE_URL)
        assertEquals("https://rawg.io", GameApiConfig.RAWG_SITE_URL)
        assertEquals(
            GameApiConfig.COMBINED_ATTRIBUTION_TEXT,
            formatSearchAttribution(SearchCategory.GAMES, emptyList())
        )
    }

    @Test
    fun `SettingsScreen and SearchScreen render GameAttributionBanner on Games card and Games search or discovery`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/kotlin").exists() }
            ?: error("Could not locate repo root")

        val settingsText = File(
            repoRoot,
            "app/src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt"
        ).readText()
        val searchText = File(
            repoRoot,
            "app/src/main/kotlin/com/lx/tracklist/ui/search/SearchScreen.kt"
        ).readText()

        assertTrue(settingsText.contains("GameAttributionBanner"))
        assertTrue(searchText.contains("if (state.selectedCategory == SearchCategory.GAMES)"))
        assertTrue(searchText.contains("GameAttributionBanner"))
    }
}
