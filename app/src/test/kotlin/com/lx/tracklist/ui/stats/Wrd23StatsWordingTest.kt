package com.lx.tracklist.ui.stats

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Tests WRD-23 Stats wording, Mean Score formatting, and category-specific primary unit rows. */
class Wrd23StatsWordingTest {

    @Test
    fun `formatMeanScore formats 2 decimals and em dash when unscored`() {
        assertEquals("8.50", formatMeanScore(8.5))
        assertEquals("\u2014", formatMeanScore(0.0))
    }

    @Test
    fun `movies and music summaries show Movies Watched and Tracks Listened using completed plus repeats`() {
        val movies = listOf(
            MediaEntry(title = "Dune", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED, rewatchCount = 2),
            MediaEntry(title = "Arrival", mediaType = MediaType.MOVIE, status = MediaStatus.PLAN_TO_WATCH)
        )
        val movieSummary = calculateCategoryStatSummary(movies, MediaType.MOVIE.name, emptyList())
        assertEquals("Movies Watched" to 3, resolveMalPrimaryCountMetric(movieSummary))

        val tracks = listOf(
            MediaEntry(title = "Numb", mediaType = MediaType.MUSIC, status = MediaStatus.COMPLETED, rewatchCount = 4),
            MediaEntry(title = "Faint", mediaType = MediaType.MUSIC, status = MediaStatus.DROPPED)
        )
        val musicSummary = calculateCategoryStatSummary(tracks, MediaType.MUSIC.name, emptyList())
        assertEquals("Tracks Listened" to 5, resolveMalPrimaryCountMetric(musicSummary))

        val games = listOf(MediaEntry(title = "Hades", mediaType = MediaType.GAME, status = MediaStatus.COMPLETED))
        val gameSummary = calculateCategoryStatSummary(games, MediaType.GAME.name, emptyList())
        assertNull(resolveMalPrimaryCountMetric(gameSummary))
    }

    @Test
    fun `STA-05 Mean Score card opens All Categories histogram with global mean`() {
        val entries = listOf(
            MediaEntry(title = "Frieren", mediaType = MediaType.ANIME, status = MediaStatus.COMPLETED, score = 10),
            MediaEntry(title = "Dune", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED, score = 8),
            MediaEntry(title = "Donghua", mediaType = MediaType.ANIME, customCategory = "Donghua", status = MediaStatus.COMPLETED, score = 6)
        )
        val dist = calculateScoreDistribution(entries, "ALL", completedOnly = false)
        assertEquals("ALL", dist.categoryName)
        assertEquals(8.0, dist.meanScore, 0.001)
        assertEquals(3, dist.scoredCount)

        val statsScreen = File("src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
        val text = statsScreen.readText()
        assertEquals(2, Regex("""scoreDistributionCategory = "ALL"""").findAll(text).count())
    }
}
