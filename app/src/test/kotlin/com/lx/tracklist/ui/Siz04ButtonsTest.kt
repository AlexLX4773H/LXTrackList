package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz04ButtonsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `buttons standardize on 48dp primary, 40dp secondary, and 32dp compact heights`() {
        val search = readSource("src/main/kotlin/com/lx/tracklist/ui/search/SearchScreen.kt")
        assertFalse(search.contains(".height(44.dp)"))

        val library = readSource("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
        assertFalse(library.contains(".height(42.dp)"))

        val detail = readSource("src/main/kotlin/com/lx/tracklist/ui/detail/DetailScreen.kt")
        assertFalse(detail.contains("Modifier.height(28.dp)"))
        assertFalse(detail.contains(".height(36.dp)"))
        assertFalse(detail.contains(".height(44.dp)"))
        assertTrue(detail.contains("Modifier.height(32.dp)"))

        val addEdit = readSource("src/main/kotlin/com/lx/tracklist/ui/edit/AddEditScreen.kt")
        assertFalse(addEdit.contains(".heightIn(min = 34.dp)"))
    }
}
