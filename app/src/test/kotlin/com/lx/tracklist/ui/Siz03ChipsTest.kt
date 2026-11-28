package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz03ChipsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `chips follow 32dp standard or 28dp dense heights and 8dp themed corners`() {
        val library = readSource("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
        assertFalse(library.contains("Modifier.height(30.dp)"))
        assertFalse(library.contains("Modifier.height(34.dp)"))
        val themedChips = library.substringAfter("fun GateCategoryChip")
        assertFalse(themedChips.contains("RoundedCornerShape(6.dp)"))
        assertFalse(themedChips.contains("RoundedCornerShape(10.dp)"))
        assertTrue(themedChips.contains("RoundedCornerShape(8.dp)"))

        val addEdit = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        assertFalse(addEdit.contains("Modifier.height(26.dp)"))
        assertFalse(addEdit.contains("Modifier.height(30.dp)"))

        val discovery = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt")
        assertFalse(discovery.contains("Modifier.height(30.dp)"))

        val search = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchScreen.kt")
        assertFalse(search.contains("Modifier.height(34.dp)"))
    }
}
