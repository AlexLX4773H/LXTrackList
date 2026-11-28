package com.lx.tracklist.ui

import com.lx.tracklist.ui.theme.TABLET_BREAKPOINT_DP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz10TabletBreakpointTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    @Test
    fun `every screen uses the shared 600dp tablet breakpoint`() {
        assertEquals(600, TABLET_BREAKPOINT_DP)
        listOf(
            "navigation/AppNavigation.kt",
            "home/HomeScreen.kt",
            "library/LibraryScreen.kt",
            "search/SearchScreen.kt",
            "settings/SettingsScreen.kt",
            "stats/StatsScreen.kt",
            "detail/DetailScreen.kt"
        ).forEach { path ->
            val src = readSource("src/main/kotlin/com/lx/tracklist/ui/$path")
            assertTrue("$path should call isTabletLayout()", src.contains("val isTablet = isTabletLayout()"))
            assertFalse(
                "$path still computes its own breakpoint",
                Regex("""isTablet = configuration\.screenWidthDp >= \d+""").containsMatchIn(src)
            )
        }
    }
}
