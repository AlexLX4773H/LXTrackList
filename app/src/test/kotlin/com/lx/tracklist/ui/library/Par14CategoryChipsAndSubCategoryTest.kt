package com.lx.tracklist.ui.library

import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Par14CategoryChipsAndSubCategoryTest {

    @Test
    fun builtInAndCustomCategoryChipsAreMutuallyExclusiveAndClearSubCategory() {
        val initial = LibraryFilterState(
            categoryFilter = MediaType.ANIME,
            subCategoryFilter = "Isekai"
        )

        // Switching to a custom category clears Anime and clears the stale Isekai subcategory
        val customSelected = initial.withCustomCategorySelection("Donghua")
        assertNull(customSelected.categoryFilter)
        assertEquals("Donghua", customSelected.customCategoryFilter)
        assertNull(customSelected.subCategoryFilter)

        // Setting another subcategory and switching back to a built-in category clears both custom & subCategory
        val withSub = customSelected.copy(subCategoryFilter = "Action")
        val builtInSelected = withSub.withCategorySelection(MediaType.GAME)
        assertEquals(MediaType.GAME, builtInSelected.categoryFilter)
        assertNull(builtInSelected.customCategoryFilter)
        assertNull(builtInSelected.subCategoryFilter)

        // Deselecting Game back to All also clears subcategory
        val withGameSub = builtInSelected.copy(subCategoryFilter = "RPG")
        val clearedToAll = withGameSub.withCategorySelection(null)
        assertNull(clearedToAll.categoryFilter)
        assertNull(clearedToAll.customCategoryFilter)
        assertNull(clearedToAll.subCategoryFilter)
    }
}
