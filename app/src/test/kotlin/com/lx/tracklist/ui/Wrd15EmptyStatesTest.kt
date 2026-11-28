package com.lx.tracklist.ui

import com.lx.tracklist.ui.home.resolveHomeEmptyStateCopy
import com.lx.tracklist.ui.library.LibraryEmptyStateCopy
import com.lx.tracklist.ui.library.LibraryFilterState
import com.lx.tracklist.ui.library.resetAll
import com.lx.tracklist.ui.library.resolveLibraryEmptyStateCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests WRD-15 Home and Library empty-state templates, search recovery actions, and full filter reset. */
class Wrd15EmptyStatesTest {

    @Test
    fun `home empty state formats status and search templates naturally`() {
        val statusEmpty = resolveHomeEmptyStateCopy(
            categoryName = "Music",
            statusLabel = "Listening",
            subCategoryName = null,
            searchQuery = ""
        )
        assertEquals("No Music in \u201CListening\u201D yet", statusEmpty.title)
        assertEquals("Tap + to create an entry or import from Settings", statusEmpty.subtitle)

        val searchEmpty = resolveHomeEmptyStateCopy(
            categoryName = "Anime",
            statusLabel = "Watching",
            subCategoryName = null,
            searchQuery = "  Frieren  "
        )
        assertEquals("No results for \u201CFrieren\u201D", searchEmpty.title)
        assertNull(searchEmpty.subtitle)
        assertTrue(searchEmpty.showClearSearch)
    }

    @Test
    fun `library empty state offers Clear Search on search misses and resetAll clears query`() {
        assertEquals(
            LibraryEmptyStateCopy(
                message = "No results for \u201CChainsaw\u201D",
                showClearSearch = true,
                showResetFilters = false
            ),
            resolveLibraryEmptyStateCopy(searchQuery = " Chainsaw ", activeFilterCount = 0)
        )

        assertEquals(
            LibraryEmptyStateCopy(
                message = "No results for \u201CChainsaw\u201D with current filters",
                showClearSearch = true,
                showResetFilters = true
            ),
            resolveLibraryEmptyStateCopy(searchQuery = "Chainsaw", activeFilterCount = 2)
        )

        val dirty = LibraryFilterState(
            query = "stale query",
            minScore = 8,
            onlyUnrated = false
        )
        val reset = dirty.resetAll()
        assertEquals("", reset.query)
        assertNull(reset.minScore)
    }
}
