package com.lx.tracklist.ui.home

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Home refresh dialog's ongoing (Airing / Publishing) option is scoped to the current tab or subcategory. */
class HomeRefreshTargetsTest {

    private fun anime(id: Long, subCategory: String?, airing: Boolean) = MediaEntry(
        id = id,
        title = "Anime $id",
        mediaType = MediaType.ANIME,
        status = MediaStatus.WATCHING,
        subCategory = subCategory,
        isAiring = airing
    )

    private val isekaiAiring = anime(1L, "Isekai", airing = true)
    private val isekaiFinished = anime(2L, "Isekai", airing = false)
    private val mechaAiring = anime(3L, "Mecha", airing = true)
    private val noSubAiring = anime(4L, null, airing = true)
    private val category = listOf(isekaiAiring, isekaiFinished, mechaAiring, noSubAiring)
    private val otherCategoryMovie = MediaEntry(id = 9L, title = "Movie", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED)

    private fun stateFor(currentView: List<MediaEntry>, subCategory: String? = null) = HomeUiState(
        selectedCategory = MediaType.ANIME,
        selectedSubCategory = subCategory,
        entries = currentView,
        categoryEntries = category,
        allUserEntries = category + otherCategoryMovie
    )

    @Test
    fun `airing option refreshes only airing entries in the selected subcategory`() {
        val state = stateFor(currentView = listOf(isekaiAiring, isekaiFinished), subCategory = "Isekai")

        assertEquals(listOf(isekaiAiring), resolveHomeRefreshTargets(state, HomeRefreshScope.AIRING_ONLY))
    }

    @Test
    fun `airing option on the All tab covers every airing entry in the category`() {
        val state = stateFor(currentView = category)

        assertEquals(
            listOf(isekaiAiring, mechaAiring, noSubAiring),
            resolveHomeRefreshTargets(state, HomeRefreshScope.AIRING_ONLY)
        )
    }

    @Test
    fun `other scopes keep their existing targets`() {
        val state = stateFor(currentView = listOf(isekaiAiring, isekaiFinished), subCategory = "Isekai")

        assertEquals(listOf(isekaiAiring, isekaiFinished), resolveHomeRefreshTargets(state, HomeRefreshScope.CURRENT_VIEW))
        assertEquals(category, resolveHomeRefreshTargets(state, HomeRefreshScope.CURRENT_CATEGORY))
        assertEquals(category + otherCategoryMovie, resolveHomeRefreshTargets(state, HomeRefreshScope.ALL_CATEGORIES))
    }
}
