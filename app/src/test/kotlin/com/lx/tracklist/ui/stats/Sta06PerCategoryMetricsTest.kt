package com.lx.tracklist.ui.stats

import androidx.compose.ui.graphics.Color
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.isValidScore
import com.lx.tracklist.ui.theme.contrastTextOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Sta06PerCategoryMetricsTest {

    @Test
    fun `All card uses neutral status labels and shows every non-zero unit row with rewatches`() {
        val entries = listOf(
            MediaEntry(title = "Frieren", mediaType = MediaType.ANIME, status = MediaStatus.COMPLETED, currentEpisodes = 28, totalEpisodes = 28, rewatchCount = 1),
            MediaEntry(title = "Severance", mediaType = MediaType.SHOW, status = MediaStatus.WATCHING, currentEpisodes = 5, totalEpisodes = 10, currentSeasons = 2),
            MediaEntry(title = "Dune", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED, rewatchCount = 1, durationMinutes = 155),
            MediaEntry(title = "Berserk", mediaType = MediaType.MANGA, status = MediaStatus.WATCHING, currentChapters = 50, totalChapters = 300, currentVolumes = 5, currentPages = 200),
            MediaEntry(title = "Mistborn", mediaType = MediaType.BOOK, status = MediaStatus.COMPLETED, currentPages = 600, totalPages = 600, rewatchCount = 1),
            MediaEntry(title = "Hades", mediaType = MediaType.GAME, status = MediaStatus.COMPLETED, customUnitLabel = "Hours", customUnitCurrent = 40.0),
            MediaEntry(title = "Numb", mediaType = MediaType.MUSIC, status = MediaStatus.COMPLETED, rewatchCount = 2, durationMinutes = 180)
        )

        val allSummary = calculateCategoryStatSummary(entries, "ALL", emptyList())
        assertEquals("In Progress", allSummary.getStatusLabel(MediaStatus.WATCHING))
        assertEquals("Planned", allSummary.getStatusLabel(MediaStatus.PLAN_TO_WATCH))
        assertEquals(61, allSummary.episodesCount) // 28*2 + 5
        assertEquals(50, allSummary.chaptersCount)
        assertEquals(5, allSummary.volumesCount)
        assertEquals(1400, allSummary.pagesCount) // 200 + 600*2
        assertEquals(2, allSummary.moviesWatchedCount)
        assertEquals(3, allSummary.tracksListenedCount)

        val labels = resolveMalUnitRows(allSummary).map { it.label }
        assertTrue(labels.containsAll(listOf("Episodes", "Chapters", "Volumes", "Pages", "Movies Watched", "Tracks Listened", "Hours Played", "Listening Time")))
    }

    @Test
    fun `per-category summaries expose category-specific unit rows and custom category colorHex`() {
        val showSummary = calculateCategoryStatSummary(
            listOf(MediaEntry(title = "Andor", mediaType = MediaType.SHOW, status = MediaStatus.WATCHING, currentEpisodes = 12, currentSeasons = 2)),
            MediaType.SHOW.name,
            emptyList()
        )
        assertEquals(listOf("Episodes", "Seasons"), resolveMalUnitRows(showSummary).map { it.label })

        val bookSummary = calculateCategoryStatSummary(
            listOf(MediaEntry(title = "Dune Book", mediaType = MediaType.BOOK, status = MediaStatus.WATCHING, trackingUnit = TrackingUnit.PAGES, currentPages = 150, currentChapters = 8, currentVolumes = 1)),
            MediaType.BOOK.name,
            emptyList()
        )
        assertEquals(listOf("Chapters", "Volumes", "Pages"), resolveMalUnitRows(bookSummary).map { it.label })

        val gameSummary = calculateCategoryStatSummary(
            listOf(MediaEntry(title = "Celeste", mediaType = MediaType.GAME, status = MediaStatus.COMPLETED, customUnitLabel = "Hours", customUnitCurrent = 12.0)),
            MediaType.GAME.name,
            emptyList()
        )
        assertEquals(listOf("Hours Played", "Completed"), resolveMalUnitRows(gameSummary).map { it.label })

        val customMusic = CustomCategory(name = "Podcasts", mediaType = MediaType.MUSIC, colorHex = "#FFF59E0B")
        val podcastSummary = calculateCategoryStatSummary(
            listOf(MediaEntry(title = "Ep 1", mediaType = MediaType.MUSIC, customCategory = "Podcasts", status = MediaStatus.COMPLETED, durationMinutes = 600)),
            customStatsKey("Podcasts"),
            listOf(customMusic)
        )
        assertEquals("Listening", podcastSummary.getStatusLabel(MediaStatus.WATCHING))
        val customColor = categoryAccentColor(customStatsKey("Podcasts"), listOf(customMusic))
        assertEquals(Color(0xFFF59E0B), customColor)
        assertNotEquals(Color.White, contrastTextOn(customColor)) // bright amber -> dark text
        assertNotEquals(categoryAccentColor("GAME", emptyList()), categoryAccentColor("MUSIC", emptyList()))
    }

    @Test
    fun `STA-09 score validity ignores out-of-range scores consistently across stats summary and distribution`() {
        assertFalse((null as Int?).isValidScore())
        assertFalse(0.isValidScore())
        assertFalse((-3).isValidScore())
        assertFalse(11.isValidScore())
        assertTrue(1.isValidScore())
        assertTrue(10.isValidScore())

        val entries = listOf(
            MediaEntry(title = "Valid", mediaType = MediaType.ANIME, status = MediaStatus.COMPLETED, score = 8),
            MediaEntry(title = "Invalid High", mediaType = MediaType.ANIME, status = MediaStatus.COMPLETED, score = 99),
            MediaEntry(title = "Invalid Zero", mediaType = MediaType.ANIME, status = MediaStatus.COMPLETED, score = 0)
        )
        val summary = calculateCategoryStatSummary(entries, MediaType.ANIME.name, emptyList())
        val dist = calculateScoreDistribution(entries, MediaType.ANIME.name)
        assertEquals(1, summary.scoredCount)
        assertEquals(8.0, summary.meanScore, 0.001)
        assertEquals(1, dist.scoredCount)
        assertEquals(8.0, dist.meanScore, 0.001)
    }

    @Test
    fun `STA-10 score empty state respects Completed Only filter`() {
        val entries = listOf(
            MediaEntry(title = "Watching", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING, score = 8),
            MediaEntry(title = "Planned", mediaType = MediaType.ANIME, status = MediaStatus.PLAN_TO_WATCH)
        )
        val completedDist = calculateScoreDistribution(entries, MediaType.ANIME.name, completedOnly = true)
        assertEquals(0, completedDist.scoredCount)
        assertEquals(0, completedDist.totalCategoryEntries)
        assertEquals("No completed entries are scored yet.", formatScoreEmptyStateSubtitle(true, completedDist.totalCategoryEntries))
        assertEquals("Found 2 entries, but none have been scored 1–10 yet.", formatScoreEmptyStateSubtitle(false, 2))
    }

    @Test
    fun `STA-11 buildCategoryStatSummaries precomputes all standard and custom keys and season episodes are cached`() {
        val show = MediaEntry(
            title = "Severance",
            mediaType = MediaType.SHOW,
            status = MediaStatus.WATCHING,
            seasonEpisodesJson = "[9,10]",
            currentSeasons = 2,
            currentEpisodes = 3
        )
        val firstList = show.getSeasonEpisodes()
        val secondList = show.getSeasonEpisodes()
        assertEquals(listOf(9, 10), firstList)
        assertTrue(firstList === secondList)

        val custom = CustomCategory(name = "Donghua", mediaType = MediaType.ANIME)
        val summaries = buildCategoryStatSummaries(listOf(show), listOf(custom))
        assertTrue(summaries.containsKey("ALL"))
        assertTrue(summaries.containsKey(MediaType.SHOW.name))
        assertTrue(summaries.containsKey(customStatsKey("Donghua")))
    }

    @Test
    fun `STA-12 stats screen has no bare 12sp Text without typography style and uses equal column weights`() {
        val statsFile = File("src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
        val text = statsFile.readText()
        assertFalse(text.contains("fontSize = 12.sp"))
        assertFalse(text.contains("weight(1.1f)"))
        assertFalse(text.contains("weight(0.9f)"))
    }

    @Test
    fun `STA-13 histogram always renders count text with typography badge and removes unreachable fallback`() {
        val statsFile = File("src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
        val text = statsFile.readText()
        assertFalse(text.contains("if (count > 99) 8.sp else 9.sp"))
        assertTrue(text.contains("""text = if (count > 0) "${'$'}count" else "0""""))
        assertFalse(text.contains("maxByOrNull { it.value }?.key ?: 10"))
        assertTrue(text.contains("MaterialTheme.typography.badge"))
    }

    @Test
    fun `STA-14 stats screen standardizes chips arrow icons card radii and font sizes`() {
        val statsFile = File("src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/stats/StatsScreen.kt")
        val text = statsFile.readText()
        assertFalse(text.contains("ArrowForwardIos"))
        assertFalse(text.contains("12.5.sp"))
        assertFalse(text.contains("fontSize = 24.sp"))
        assertFalse(text.contains("RoundedCornerShape(10.dp)"))
        assertFalse(text.contains("FilterChip("))
        assertTrue(text.contains("LXChip("))
        assertTrue(text.contains("Icons.AutoMirrored.Filled.ArrowForward"))
    }
}
