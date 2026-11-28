package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.ui.detail.formatDetailPlatformChipLabel
import com.lx.tracklist.ui.search.GamePlatformRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wrd06XboxAndPlayStationChipsTest {

    @Test
    fun canonicalXboxAndDetailChipFormattingMatchWrd06() {
        assertTrue(MediaEntry.CANONICAL_GAME_PLATFORMS.contains("Xbox"))
        assertFalse(MediaEntry.CANONICAL_GAME_PLATFORMS.contains("XBox"))
        assertEquals("Xbox", MediaEntry.canonicalizeGamePlatform("Xbox One"))
        assertEquals("Xbox", MediaEntry.canonicalizeGamePlatform("XBox"))

        assertEquals("PlayStation", formatDetailPlatformChipLabel("PS"))
        assertEquals("Xbox", formatDetailPlatformChipLabel("XBox"))
        assertEquals("Xbox", formatDetailPlatformChipLabel("Xbox"))
        assertEquals("Steam Deck", formatDetailPlatformChipLabel("Steam Deck"))

        assertTrue(GamePlatformRegistry.matchesAnyLibraryPlatform(setOf("Xbox"), listOf("XBox")))
    }

    @Test
    fun noXBoxCamelCaseLiteralsRemainInMainSourcesOrUi() {
        val mainRoot = listOf(File("src/main/kotlin"), File("app/src/main/kotlin")).firstOrNull { it.exists() }
            ?: error("Could not locate main kotlin sources")
        val stringOffenders = mutableListOf<String>()
        mainRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                // Exclude LXTrackListDatabase migration SQL and DetailScreen backward-compat mapper
                val allowedCompat = file.name == "LXTrackListDatabase.kt" ||
                    (file.name == "DetailScreen.kt" && line.contains("formatDetailPlatformChipLabel")) ||
                    line.trimStart().startsWith("//")
                if (!allowedCompat && line.contains("\"XBox\"")) {
                    stringOffenders.add("${file.name}:${idx + 1}: ${line.trim()}")
                }
            }
        }
        assertEquals(emptyList<String>(), stringOffenders)
    }
}
