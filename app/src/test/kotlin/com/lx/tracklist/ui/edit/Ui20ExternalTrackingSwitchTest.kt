package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.mal.MalSyncManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui20ExternalTrackingSwitchTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `canBeExternallyTracked gates unsupported categories and missing MAL ids`() {
        assertTrue(MalSyncManager.canBeExternallyTracked(MediaType.ANIME, "MAL", "9253"))
        assertTrue(MalSyncManager.canBeExternallyTracked(MediaType.BOOK, "MYANIMELIST", "175521"))
        assertFalse(MalSyncManager.canBeExternallyTracked(MediaType.MOVIE, "TMDB", "550"))
        assertFalse(MalSyncManager.canBeExternallyTracked(MediaType.GAME, "IGDB", "123"))
        assertFalse(MalSyncManager.canBeExternallyTracked(MediaType.ANIME, "MAL", ""))
        assertFalse(MalSyncManager.canBeExternallyTracked(MediaType.ANIME, "ANILIST", "9253"))
    }

    @Test
    fun `add edit uses gated Switch matching DetailScreen`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        assertTrue(screen.contains("MalSyncManager.canBeExternallyTracked"))
        assertTrue(screen.contains("Switch("))
        assertTrue(screen.contains("enabled = canTrack || state.isExternallyTracked"))
        assertTrue(screen.contains("Link a MyAnimeList ID to enable live sync"))
    }
}
