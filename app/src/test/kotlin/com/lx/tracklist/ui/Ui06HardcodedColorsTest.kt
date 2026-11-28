package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui06HardcodedColorsTest {

    private fun readUi(rel: String): String =
        (File("src/main/kotlin/com/lx/tracklist/ui/$rel")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/$rel"))
            .readText()

    @Test
    fun `UI chrome files avoid hard-coded status and contrast colors`() {
        val checkedFiles = listOf(
            "components/SteamGridDbPickerSheet.kt",
            "components/CoverImageSearchDialog.kt",
            "components/MediaCard.kt",
            "components/UserSwitcherSheet.kt",
            "edit/AddEditScreen.kt",
            "home/HomeScreen.kt",
            "library/LibraryScreen.kt",
            "detail/DetailScreen.kt",
            "search/GameDiscoveryContent.kt",
            "search/MusicDiscoveryContent.kt",
            "search/GamePlatformsSubMenu.kt",
            "search/SearchDiscoveryLanguageSubMenu.kt",
            "search/SearchDiscoverySheet.kt",
            "search/SearchScreen.kt",
            "settings/SettingsScreen.kt"
        )
        val forbiddenLiterals = listOf(
            "Color(0xFF1E1E1E)",
            "Color(0xFFF59E0B)",
            "Color(0xFFE67E22)",
            "Color(0xFFEF4444)",
            "Color(0xFF4DA8DA)",
            "Color(0xFFFF8A65)",
            "Color(0xFFBB86FC)",
            "Color(0xFF00E5FF)"
        )
        checkedFiles.forEach { rel ->
            val content = readUi(rel)
            forbiddenLiterals.forEach { lit ->
                assertFalse("$rel still contains $lit", content.contains(lit))
            }
        }
        assertTrue(readUi("library/LibraryScreen.kt").contains("AiringFilterOption.AIRING_ONLY -> LXAiringBlue"))
    }
}
