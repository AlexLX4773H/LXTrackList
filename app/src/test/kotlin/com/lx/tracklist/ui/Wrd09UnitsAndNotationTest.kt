package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wrd09UnitsAndNotationTest {

    @Test
    fun displayProgressUsesPrefixUnitsAndCompactRuntime() {
        val anime = MediaEntry(
            title = "Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            currentEpisodes = 3,
            totalEpisodes = 12
        )
        assertEquals("Ep 3/12", anime.displayProgress)

        val bookPages = MediaEntry(
            title = "Book",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PAGES,
            currentPages = 50,
            totalPages = 300
        )
        assertEquals("Pg 50/300", bookPages.displayProgress)

        val exactTwoHourMovie = MediaEntry(
            title = "Movie",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.PLAN_TO_WATCH,
            durationMinutes = 120
        )
        assertEquals("2h", exactTwoHourMovie.displayProgress)
        assertFalse(exactTwoHourMovie.displayProgress.contains("2h 0m"))
    }

    @Test
    fun addEditAndDetailScreenLabelsFollowWrd09StyleGuide() {
        val uiRoot = listOf(File("src/main/kotlin/com/lx/tracklist/ui"), File("app/src/main/kotlin/com/lx/tracklist/ui"))
            .firstOrNull { it.exists() }
            ?: error("Could not locate ui source directory")

        val addEdit = File(uiRoot, "edit/AddEditScreen.kt").readText()
        assertTrue(addEdit.contains("\"Episode Length (min)\""))
        assertTrue(addEdit.contains("\"Runtime (min)\""))
        assertTrue(addEdit.contains("\"Track Length (m:ss)\""))
        assertTrue(addEdit.contains("\"Avg 100% Completion (h)\""))
        assertTrue(addEdit.contains("\"Watch Position (min or m:ss)\""))
        assertTrue(addEdit.contains("\"Percentage (0–100%)\""))
        assertTrue(addEdit.contains("\"Custom Unit\""))
        assertFalse(addEdit.contains("(mins)"))
        assertFalse(addEdit.contains("0..100%"))

        val detail = File(uiRoot, "detail/DetailScreen.kt").readText()
        assertFalse(detail.contains("totalStr, \"Eps\""))
        assertFalse(detail.contains("totalStr,\n                        \"Pages\""))
    }
}
