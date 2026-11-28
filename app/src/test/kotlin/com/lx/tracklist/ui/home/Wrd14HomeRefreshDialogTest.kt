package com.lx.tracklist.ui.home

import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** Tests WRD-14 Home Refresh dialog wording and category-aware airing/publishing option gating. */
class Wrd14HomeRefreshDialogTest {

    @Test
    fun `airing option is shown with Airing for anime and shows, Publishing for print, and omitted for one-shot types`() {
        val anime = resolveHomeRefreshDialogCopy(
            categoryName = "Anime",
            selectedMediaType = MediaType.ANIME,
            selectedSubCategory = null,
            selectedStatus = MediaStatus.WATCHING,
            currentTabCount = 5,
            airingCount = 2
        )
        assertEquals("Refresh Metadata", anime.title)
        assertEquals("Tab: Watching (5)", anime.tabOptionTitle)
        assertEquals("Airing Anime (2)", anime.ongoingOptionTitle)

        val manga = resolveHomeRefreshDialogCopy(
            categoryName = "Manga",
            selectedMediaType = MediaType.MANGA,
            selectedSubCategory = null,
            selectedStatus = MediaStatus.WATCHING,
            currentTabCount = 4,
            airingCount = 3
        )
        assertEquals("Refresh Metadata", manga.title)
        assertEquals("Tab: Reading (4)", manga.tabOptionTitle)
        assertEquals("Publishing Manga (3)", manga.ongoingOptionTitle)
        assertFalse(manga.tabOptionSubtitle.contains("episode", ignoreCase = true))

        listOf(MediaType.MOVIE, MediaType.GAME, MediaType.MUSIC).forEach { type ->
            val oneShot = resolveHomeRefreshDialogCopy(
                categoryName = type.displayName,
                selectedMediaType = type,
                selectedSubCategory = null,
                selectedStatus = MediaStatus.WATCHING,
                currentTabCount = 2,
                airingCount = 0
            )
            assertEquals("Refresh Metadata", oneShot.title)
            assertNull("One-shot ${type.name} should omit ongoing option", oneShot.ongoingOptionTitle)
            assertFalse(oneShot.tabOptionSubtitle.contains("episode", ignoreCase = true))
        }
    }
}
