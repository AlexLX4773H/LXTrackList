package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Dead04ConsolidationTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    private val base = "src/main/kotlin/com/lx/tracklist/ui/"

    private fun count(src: String, pattern: String) = Regex(pattern).findAll(src).count()

    @Test
    fun `external score number has one format`() {
        assertEquals("9", MediaEntry.formatScoreNumber(9f))
        assertEquals("8.2", MediaEntry.formatScoreNumber(8.2f))
        assertEquals("9.31", MediaEntry.formatScoreNumber(9.31f))
        val detail = readSource(base + "detail/DetailScreen.kt")
        assertFalse(detail.contains("String.format(Locale.US, \"%.2f\", entry.externalScore)"))
        assertTrue(count(detail, """MediaEntry\.formatScoreNumber\(""") >= 2)
    }

    @Test
    fun `detail shares relationship color, cover art, header and body between layouts`() {
        val detail = readSource(base + "detail/DetailScreen.kt")
        assertEquals(1, count(detail, """relationship\.contains\("Sequel""""))
        assertEquals(2, count(detail, """relationshipColor\(item\.relationship\)"""))
        assertEquals(1, count(detail, """SubcomposeAsyncImage\(\s*model = coverUri"""))
        assertEquals(2, count(detail, """DetailCoverArt\(coverUri = currentEntry\.coverImageUri"""))
        assertEquals(2, count(detail, """(?<!fun )DetailHeaderInfo\(\)"""))
        assertEquals(2, count(detail, """(?<!fun )DetailBodyCards\(\)"""))
        assertEquals(1, count(detail, """(?<!fun )DetailProgressCard\("""))
    }

    @Test
    fun `library top bar, filter rows and tag checkbox are single implementations`() {
        val library = readSource(base + "library/LibraryScreen.kt")
        assertEquals(1, count(library, """LibrarySortOption\.entries\.forEach"""))
        assertEquals(1, count(library, """ThemeManager\.isBeyondTheme -> LibraryActionStyle\("""))
        assertTrue(library.contains("private fun FilterStateRow("))
        assertFalse(library.contains("fun TriStateTagCheckbox("))
        assertFalse(readSource(base + "search/SearchDiscoverySheet.kt").contains("fun TriStateTagCheckbox("))
        assertTrue(readSource(base + "components/TriStateTagCheckbox.kt").contains("fun TriStateTagCheckbox("))
    }

    @Test
    fun `stats chip row and sheet scaffold are shared`() {
        val stats = readSource(base + "stats/StatsScreen.kt")
        assertEquals(3, count(stats, """StatsCategoryChipRow\(\s*selectedKey = """))
        assertEquals(1, count(stats, """ModalBottomSheet\("""))
        assertEquals(2, count(stats, """StatsSheetScaffold\(onDismiss"""))
        assertEquals(1, count(stats, """object : NestedScrollConnection"""))
    }

    @Test
    fun `add edit sync dropdown is one item driven by helpers`() {
        val edit = readSource(base + "edit/AddEditScreen.kt")
        assertEquals(1, count(edit, """viewModel\.searchExternalDb\(state\.title, src, context\)"""))
        assertFalse(edit.contains("ANILIST_NOVEL"))
        assertFalse(readSource(base + "edit/AddEditViewModel.kt").contains("ANILIST_NOVEL"))
        assertTrue(edit.contains("private fun syncMenuSubtitle("))
    }
}
