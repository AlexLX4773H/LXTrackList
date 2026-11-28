package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wrd08DateLabelsTest {

    @Test
    fun personalDatesLabelsMatchFnd02() {
        assertEquals("My Watching Dates", MediaType.ANIME.personalDatesLabel())
        assertEquals("My Reading Dates", MediaType.MANGA.personalDatesLabel())
        assertEquals("My Playing Dates", MediaType.GAME.personalDatesLabel())
        assertEquals("My Listening Dates", MediaType.MUSIC.personalDatesLabel())
    }

    @Test
    fun detailAndAddEditDateLabelsFollowWrd08Rules() {
        val uiRoot = listOf(File("src/main/kotlin/com/lx/tracklist/ui"), File("app/src/main/kotlin/com/lx/tracklist/ui"))
            .firstOrNull { it.exists() }
            ?: error("Could not locate ui source directory")

        val detail = File(uiRoot, "detail/DetailScreen.kt").readText()
        val addEdit = File(uiRoot, "edit/AddEditScreen.kt").readText()

        assertTrue(detail.contains("entry.mediaType.personalDatesLabel()"))
        assertFalse(detail.contains("My Watch Dates"))
        assertFalse(detail.contains("My Play Dates"))
        assertFalse(detail.contains("Publication Date"))
        assertFalse(detail.contains("Publishing Period"))

        assertTrue(addEdit.contains("state.mediaType.personalDatesLabel()"))
        assertFalse(addEdit.contains("My Watch Dates"))
        assertFalse(addEdit.contains("My Play Dates"))
        assertFalse(addEdit.contains("\"Aired Ch\""))
        // WRD-09: Full "Published Chapters" label
        assertTrue(addEdit.contains("\"Published Chapters\""))
    }
}
