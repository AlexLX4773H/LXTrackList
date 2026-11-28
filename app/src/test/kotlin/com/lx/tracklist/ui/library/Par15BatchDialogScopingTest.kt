package com.lx.tracklist.ui.library

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par15BatchDialogScopingTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun batchSubCategoriesOnlyIncludeSelectedEntriesCategories() {
        val animeSub = SubCategory(id = 1L, name = "Seasonal Watch", categoryKey = "ANIME")
        val gameSub = SubCategory(id = 2L, name = "Co-op", categoryKey = "GAME")
        val customSub = SubCategory(id = 3L, name = "Manhwa Favorites", categoryKey = "Donghua")
        val allSubs = listOf(animeSub, gameSub, customSub)

        val selectedGame = MediaEntry(
            id = 10L,
            title = "Portal 2",
            mediaType = MediaType.GAME,
            status = MediaStatus.COMPLETED
        )
        assertEquals(listOf(gameSub), filterBatchSubCategories(allSubs, listOf(selectedGame)))

        val selectedCustom = MediaEntry(
            id = 11L,
            title = "Link Click",
            mediaType = MediaType.ANIME,
            customCategory = "Donghua",
            status = MediaStatus.WATCHING
        )
        assertEquals(listOf(customSub), filterBatchSubCategories(allSubs, listOf(selectedCustom)))

        val mixed = filterBatchSubCategories(allSubs, listOf(selectedGame, selectedCustom))
        assertEquals(2, mixed.size)
        assertEquals("Games", formatSubCategoryKeyLabel("GAME"))
    }

    @Test
    fun libraryScreenBatchDialogsUseCategoryColorAndScopedSubCategories() {
        val libraryScreen = readSource("src/main/kotlin/com/lx/tracklist/ui/library/LibraryScreen.kt")
        assertTrue(libraryScreen.contains("parseHexColor(customCat.colorHex)"))
        assertTrue(libraryScreen.contains("filterBatchSubCategories(state.subCategories, selectedEntries)"))
    }
}
