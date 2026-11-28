package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.model.ExternalSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui22SyncResultCardsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `external sync dialog uses unified SyncResultCard, executed query, and centered error`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        assertTrue(screen.contains("private fun SyncResultCard("))
        val syncCardCalls = Regex("""\bSyncResultCard\(""").findAll(screen).count()
        assertTrue("Expected 4 SyncResultCard usages across Game/Music/MAL/TMDB, found $syncCardCalls", syncCardCalls >= 4)

        assertTrue(screen.contains("val executedQuery = syncState.query.ifBlank { searchInput }"))
        assertTrue(screen.contains("Searching \${syncState.selectedSource.shortName} for '\$executedQuery'..."))
        assertTrue(screen.contains("textAlign = TextAlign.Center"))
        assertFalse("Jikan raw provider label should be canonicalized", screen.contains("text = \"(\$provLabel)\""))
        assertEquals(ExternalSources.MAL, ExternalSources.canonical("Jikan"))
    }
}
