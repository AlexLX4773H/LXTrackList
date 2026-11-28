package com.lx.tracklist.ui

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Imp12ImportFavoritesSideEffectsTest {

    @Test
    fun `mixed Import All preserves JSON favorites regardless of per-import Tachiyomi switch`() {
        val jsonFav = MediaEntry(
            title = "JSON Starred",
            mediaType = MediaType.MANGA,
            status = MediaStatus.COMPLETED,
            isFavorite = true,
            externalSource = null
        )
        val jsonNormal = MediaEntry(
            title = "JSON Unstarred",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            isFavorite = false,
            externalSource = ExternalSources.MAL,
            externalId = "123"
        )
        val tachiyomiEntry = MediaEntry(
            title = "Tachiyomi Manga",
            mediaType = MediaType.MANGA,
            status = MediaStatus.WATCHING,
            isFavorite = false,
            externalSource = ExternalSources.TACHIYOMI,
            externalId = "/manga/sample"
        )

        // Switch OFF: JSON fav must NOT be cleared; Tachiyomi stays false
        val whenOff = SettingsViewModel.preparePreviewEntriesForImport(
            entries = listOf(jsonFav, jsonNormal, tachiyomiEntry),
            importFavorites = false,
            targetUserId = 7L
        )
        assertTrue(whenOff[0].isFavorite)
        assertFalse(whenOff[1].isFavorite)
        assertFalse(whenOff[2].isFavorite)
        assertEquals(7L, whenOff[0].userId)

        // Switch ON: Tachiyomi gets favorited; non-Tachiyomi unstarred stays unstarred
        val whenOn = SettingsViewModel.preparePreviewEntriesForImport(
            entries = listOf(jsonFav, jsonNormal, tachiyomiEntry),
            importFavorites = true,
            targetUserId = 7L
        )
        assertTrue(whenOn[0].isFavorite)
        assertFalse(whenOn[1].isFavorite)
        assertTrue(whenOn[2].isFavorite)
    }
}
