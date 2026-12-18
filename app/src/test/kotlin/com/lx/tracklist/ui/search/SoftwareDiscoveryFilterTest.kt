package com.lx.tracklist.ui.search

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.remote.SoftwareDiscoveryRequest
import com.lx.tracklist.data.remote.SoftwareSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SoftwareDiscoveryFilterTest {

    @Test
    fun labels() {
        assertEquals("🔥 Most Popular Software", DiscoveryFilter.Software().label)
        assertEquals(
            "💻 Software 2024 • Most Popular",
            DiscoveryFilter.Software(mode = ContentDiscoveryMode.BY_YEAR, year = 2024, startYear = 2024, endYear = 2024).label
        )
        val busy = DiscoveryFilter.Software(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = 2024,
            startYear = 2020,
            endYear = 2024,
            sortOrder = SoftwareSortOrder.TITLE,
            includedTags = setOf("Web Browser"),
            includedPlatforms = setOf("Windows")
        ).label
        assertTrue(busy.startsWith("💻 Software 2020–2024"))
        assertTrue(busy.contains("Title (A–Z)"))
        assertTrue(busy.contains("Windows"))
    }

    @Test
    fun softwareFilterHasNoAdultModeOrLanguages() {
        val f = DiscoveryFilter.Software()
        assertEquals(AdultMode.OFF, f.adultMode)
        assertTrue(f.originalLanguages.isEmpty())
        assertEquals(SoftwareSortOrder.POPULARITY, f.sortOrder)
        assertEquals(listOf("Most Popular", "Release Date", "Title (A–Z)"), SoftwareSortOrder.entries.map { it.displayName })
    }

    @Test
    fun filterMapsToADiscoveryRequest() {
        val byYear = DiscoveryFilter.Software(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = 2024,
            startYear = 2022,
            endYear = 2024,
            includedTags = setOf("IDE"),
            excludedTags = setOf("Proprietary"),
            includedPlatforms = setOf("Linux"),
            excludedPlatforms = setOf("iOS")
        )
        assertEquals(
            SoftwareDiscoveryRequest(
                byYear = true,
                startYear = 2022,
                endYear = 2024,
                includedTags = setOf("IDE"),
                excludedTags = setOf("Proprietary"),
                includedPlatforms = setOf("Linux"),
                excludedPlatforms = setOf("iOS"),
                page = 3
            ),
            byYear.toDiscoveryRequest(page = 3)
        )
        val popular = DiscoveryFilter.Software(startYear = 2000, endYear = 2001).toDiscoveryRequest(page = 1)
        assertFalse(popular.byYear)
        assertEquals(null, popular.startYear)
        assertEquals(null, popular.endYear)
    }

    @Test
    fun textSearchFiltersByPlatforms() {
        val filter = DiscoveryFilter.Software(includedPlatforms = setOf("Windows"), excludedPlatforms = setOf("Linux"))
        val out = filterAndSortSoftwareSearchResults(listOf(win, linuxAndWin, mac, noPlatforms), filter, query = "")
        assertEquals(listOf("Win App"), out.map { it.title })
    }

    @Test
    fun textSearchFiltersByGenresAndTags() {
        val genre = DiscoveryFilter.Software(includedTags = setOf("Web Browser", "Media Player"))
        assertEquals(
            listOf("Win App", "Mac App"),
            filterAndSortSoftwareSearchResults(listOf(win, linuxAndWin, mac), genre, query = "").map { it.title }
        )
        val excluded = DiscoveryFilter.Software(excludedTags = setOf("Proprietary"))
        assertEquals(
            listOf("Linux App", "Win App"),
            filterAndSortSoftwareSearchResults(listOf(win, linuxAndWin, mac), excluded, query = "").map { it.title }
        )
        val openBrowser = DiscoveryFilter.Software(includedTags = setOf("Web Browser", "Open Source"))
        assertEquals(
            listOf("Win App"),
            filterAndSortSoftwareSearchResults(listOf(win, linuxAndWin, mac), openBrowser, query = "").map { it.title }
        )
    }

    @Test
    fun textSearchByYearKeepsReleasesInRange() {
        val filter = DiscoveryFilter.Software(mode = ContentDiscoveryMode.BY_YEAR, year = 2024, startYear = 2023, endYear = 2024)
        val out = filterAndSortSoftwareSearchResults(listOf(win, linuxAndWin, mac, noPlatforms), filter, query = "")
        assertEquals(listOf("Linux App", "Mac App"), out.map { it.title }.sorted())
    }

    @Test
    fun mostPopularPinsExactTitleThenSortsByPopularity() {
        val filter = DiscoveryFilter.Software()
        val out = filterAndSortSoftwareSearchResults(listOf(win, linuxAndWin, mac, noPlatforms), filter, query = "mac app")
        assertEquals(listOf("Mac App", "Linux App", "Win App", "Bare"), out.map { it.title })
    }

    @Test
    fun releaseDateAndTitleSorts() {
        val byDate = filterAndSortSoftwareSearchResults(
            listOf(win, linuxAndWin, mac, noPlatforms),
            DiscoveryFilter.Software(sortOrder = SoftwareSortOrder.RELEASE_DATE),
            query = ""
        )
        assertEquals(listOf("Mac App", "Linux App", "Win App", "Bare"), byDate.map { it.title })
        val byTitle = filterAndSortSoftwareSearchResults(
            listOf(win, linuxAndWin, mac, noPlatforms),
            DiscoveryFilter.Software(sortOrder = SoftwareSortOrder.TITLE),
            query = ""
        )
        assertEquals(listOf("Bare", "Linux App", "Mac App", "Win App"), byTitle.map { it.title })
    }

    @Test
    fun browsedResultsKeepTheirRankForMostPopular() {
        val ranked = listOf(mac, win, linuxAndWin)
        assertEquals(ranked, sortSoftwareBrowseResults(ranked, SoftwareSortOrder.POPULARITY))
        assertEquals(listOf("Linux App", "Mac App", "Win App"), sortSoftwareBrowseResults(ranked, SoftwareSortOrder.TITLE).map { it.title })
        assertEquals(listOf("Mac App", "Linux App", "Win App"), sortSoftwareBrowseResults(ranked, SoftwareSortOrder.RELEASE_DATE).map { it.title })
    }

    @Test
    fun browsedPagesCanLoadMore() {
        assertTrue(supportsSearchPagination(SearchCategory.SOFTWARE, DiscoveryFilter.Software()))
        assertFalse(supportsSearchPagination(SearchCategory.SOFTWARE, null))
    }

    private fun millis(year: Int): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(year, Calendar.JUNE, 1)
    }.timeInMillis

    private val win = SoftwareSearchResult(
        externalId = "Q1", externalSource = ExternalSources.WIKIDATA, title = "Win App",
        platforms = listOf("Windows"), tags = listOf("Web Browser", "Open Source"),
        releaseDateMillis = millis(2015), popularity = 0.5
    )
    private val linuxAndWin = SoftwareSearchResult(
        externalId = "Q2", externalSource = ExternalSources.WIKIDATA, title = "Linux App",
        platforms = listOf("Windows", "Linux"), tags = listOf("Text Editor"), license = "GPL-3.0-or-later",
        releaseDateMillis = millis(2023), popularity = 0.8
    )
    private val mac = SoftwareSearchResult(
        externalId = "Q3", externalSource = ExternalSources.WIKIDATA, title = "Mac App",
        platforms = listOf("macOS"), tags = listOf("Media Player", "Proprietary"),
        releaseDateMillis = millis(2024), popularity = 0.1
    )
    private val noPlatforms = SoftwareSearchResult(
        externalId = "Q4", externalSource = ExternalSources.WIKIDATA, title = "Bare"
    )
}
