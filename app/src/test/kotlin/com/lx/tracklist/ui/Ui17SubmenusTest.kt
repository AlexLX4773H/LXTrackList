package com.lx.tracklist.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui17SubmenusTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(
            File(relativePath),
            File("app/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `submenu headers keep back arrow without cosmetic apply checkmark morph`() {
        val files = listOf(
            "src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt",
            "src/main/kotlin/com/lx/tracklist/ui/search/GamePlatformsSubMenu.kt",
            "src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoveryLanguageSubMenu.kt",
            "src/main/kotlin/com/lx/tracklist/ui/search/SearchDiscoverySheet.kt"
        )
        files.forEach { path ->
            val src = readSource(path)
            assertFalse("$path should not morph back arrow into Check/Apply", src.contains("else Icons.AutoMirrored.Filled.ArrowBack"))
            assertFalse("$path should not use Apply contentDescription on back arrow", src.contains("\"Apply\" else \"Back\""))
            assertTrue("$path should use Back arrow", src.contains("Icons.AutoMirrored.Filled.ArrowBack"))
            assertTrue("$path should use formatFilterDoneLabel", src.contains("formatFilterDoneLabel"))
        }
    }
}
