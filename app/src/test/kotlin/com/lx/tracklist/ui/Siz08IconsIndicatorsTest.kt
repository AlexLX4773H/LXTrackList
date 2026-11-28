package com.lx.tracklist.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz08IconsIndicatorsTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    private val base = "src/main/kotlin/com/lx/tracklist/ui/"

    @Test
    fun `library top-bar sort icons are 24dp in every theme`() {
        val library = readSource(base + "library/LibraryScreen.kt")
        // DEAD-04: every theme renders its top-bar icons through one 24dp ActionIcon.
        assertTrue(library.contains("private fun LibraryTopBarActions("))
        assertTrue(
            Regex("""painter = painterResource\(drawable\),\s*contentDescription = description,\s*modifier = Modifier\.size\(24\.dp\)""")
                .containsMatchIn(library)
        )
        assertFalse(
            "No per-theme Sort icon sizes should remain",
            Regex("""contentDescription = "Sort",\s*modifier = Modifier\.size\((?!24)\d+\.dp\)""").containsMatchIn(library)
        )
    }

    @Test
    fun `themed tab underlines and fabs share one size`() {
        val tabs = readSource(base + "components/StatusFilterTabs.kt")
        assertEquals(4, Regex("""\.height\(ThemedTabIndicatorHeight\)""").findAll(tabs).count())
        assertFalse(tabs.contains(".width(52.dp)"))

        val fab = readSource(base + "components/ThemedFloatingActionButton.kt")
        assertEquals(4, Regex("""\.size\(ThemedFabArtSize\)""").findAll(fab).count())
        assertFalse(Regex("""\.size\(width = \d+\.dp""").containsMatchIn(fab))
    }

    @Test
    fun `detail edit icon and stats arrows use 16dp`() {
        val detail = readSource(base + "detail/DetailScreen.kt")
        assertFalse(detail.contains("size(14.dp).padding(bottom"))
        val stats = readSource(base + "stats/StatsScreen.kt")
        assertFalse(Regex("""Text\(\s*"→"""").containsMatchIn(stats))
    }
}
