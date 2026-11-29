package com.lx.tracklist.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class JellyfinImportSectionSourceTest {

    private fun readSource(rel: String): String =
        (File(rel).takeIf { it.exists() } ?: File("app/$rel")).readText()

    @Test
    fun `settings dialog renders the jellyfin section in place of the category list`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt")
        assertTrue(screen.contains("JellyfinImportSection("))
        assertTrue(screen.contains("preview.jellyfin"))
        assertTrue(screen.contains("viewModel.selectJellyfinUser("))
        assertTrue(screen.contains("viewModel.toggleJellyfinLibrary("))
        assertTrue(screen.contains("viewModel.setAllJellyfinLibrariesSelected("))
        assertTrue(screen.contains("viewModel.setKeepJellyfinLibrariesAsSubCategories("))
    }

    @Test
    fun `jellyfin section uses theme tokens and exact copy`() {
        val src = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/JellyfinImportSection.kt")
        listOf(
            "Jellyfin user",
            "Keep library names as sub-categories",
            "lxCardShape()",
            "formatJellyfinLibraryDetail(",
            "formatWatchedItems(",
            "formatJellyfinVersion("
        ).forEach { assertTrue("missing $it", src.contains(it)) }
        // Counts live on the line under the name; a trailing count column squeezed long names to one letter per line.
        assertFalse(src.contains("text = formatJellyfinLibrarySummary(row)"))
        assertFalse(Regex("""shape\s*=\s*RoundedCornerShape\(\d+\.dp\)""").containsMatchIn(src))
        assertFalse(Regex("""Color\(0x""").containsMatchIn(src))
        assertFalse(Regex("""fontSize\s*=\s*\d""").containsMatchIn(src))
    }
}
