package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz05TextFieldsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `submenu search fields use LXSearchField and no 52dp sub-minimum heights`() {
        val files = listOf(
            "src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt",
            "src/main/kotlin/com/lx/tracklist/ui/search/GamePlatformsSubMenu.kt",
            "src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoveryLanguageSubMenu.kt",
            "src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt"
        )
        files.forEach { path ->
            val src = readSource(path)
            assertFalse("$path must not force 52dp OutlinedTextField height", src.contains(".height(52.dp)"))
            assertTrue("$path should use LXSearchField", src.contains("LXSearchField("))
        }

        val topNav = readSource("src/main/kotlin/com/lx/tracklist/ui/components/TopNavBar.kt")
        assertFalse(topNav.contains(".height(42.dp)"))
    }
}
