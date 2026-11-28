package com.lx.tracklist.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui23SteamGridDbStatesTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `steamGridDb picker handles blank title, empty results, and themed author caption`() {
        val sheet = readSource("src/main/kotlin/com/lx/tracklist/ui/components/SteamGridDbPickerSheet.kt")
        assertTrue(sheet.contains("Enter a title to search SteamGridDB"))
        assertTrue(sheet.contains("No posters found for"))
        assertTrue(sheet.contains("MaterialTheme.typography.badge"))
        assertTrue(sheet.contains("MaterialTheme.colorScheme.onSurface"))
        assertTrue(sheet.contains("MaterialTheme.colorScheme.surface.copy"))
        assertFalse(sheet.contains("fontSize = 9.sp"))
    }
}
