package com.lx.tracklist

import com.lx.tracklist.ui.library.CoverImageFilterOption
import com.lx.tracklist.ui.library.InclusionFilterOption
import com.lx.tracklist.ui.library.formatCoverImageFilterSubtitle
import com.lx.tracklist.ui.library.formatTriStateFilterSubtitle
import com.lx.tracklist.ui.search.AnimeDiscoveryMode
import com.lx.tracklist.ui.search.AnimeSeason
import com.lx.tracklist.ui.search.AnimeSortOrder
import com.lx.tracklist.ui.search.ContentDiscoveryMode
import com.lx.tracklist.ui.search.DiscoveryFilter
import com.lx.tracklist.ui.search.GameSortOrder
import com.lx.tracklist.util.formatFilterCountSuffix
import com.lx.tracklist.util.formatFilterDoneLabel
import com.lx.tracklist.util.formatIncludeExclude
import com.lx.tracklist.util.formatIncludeExcludeOrDefault
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests WRD-11 filter/submenu action wording, count formats, and tri-state helper copy. */
class Wrd11FilterActionsAndCountsTest {

    @Test
    fun `formatIncludeExclude helpers unify submenu and apply count strings`() {
        assertEquals("+2 / \u22121", formatIncludeExclude(2, 1))
        assertEquals("+2", formatIncludeExclude(2, 0))
        assertEquals("\u22121", formatIncludeExclude(0, 1))
        assertEquals("", formatIncludeExclude(0, 0))

        assertEquals("None", formatIncludeExcludeOrDefault(0, 0))
        assertEquals("+2 / \u22121", formatIncludeExcludeOrDefault(2, 1))

        assertEquals("Done", formatFilterDoneLabel(0, 0))
        assertEquals("Done (+2 / \u22121)", formatFilterDoneLabel(2, 1))
        assertEquals("Done (+3)", formatFilterDoneLabel(3, 0))

        assertEquals("", formatFilterCountSuffix(0, 0))
        assertEquals(" (+2 / \u22121)", formatFilterCountSuffix(2, 1))
        assertEquals(" (+1 / \u22122 plat)", formatFilterCountSuffix(1, 2, unit = "plat"))
    }

    @Test
    fun `discovery filters format include and exclude tag counts via formatIncludeExclude`() {
        val anime = DiscoveryFilter.Anime(
            mode = AnimeDiscoveryMode.SEASONAL,
            season = AnimeSeason.WINTER,
            year = 2026,
            sortOrder = AnimeSortOrder.POPULARITY,
            includedTags = setOf("Action", "Fantasy"),
            excludedTags = setOf("Horror")
        )
        assertEquals("❄️ Winter 2026 • Most Popular • +2 / \u22121 tags", anime.label)

        val game = DiscoveryFilter.Game(
            mode = ContentDiscoveryMode.MOST_POPULAR,
            sortOrder = GameSortOrder.POPULARITY,
            includedTags = emptySet(),
            excludedTags = setOf("Sports")
        )
        // WRD-18: drops duplicate "• Most Popular" when mode already indicates Most Popular
        assertEquals("🔥 Most Popular Games • \u22121 tags", game.label)
    }

    @Test
    fun `library tri-state and cover filter subtitles follow Any Only Exclude Sentence case`() {
        assertEquals("Tap: Any → Only → Exclude", formatTriStateFilterSubtitle("Favorites", InclusionFilterOption.ALL))
        assertEquals("Favorites: Only", formatTriStateFilterSubtitle("Favorites", InclusionFilterOption.INCLUDE_ONLY))
        assertEquals("Favorites: Exclude", formatTriStateFilterSubtitle("Favorites", InclusionFilterOption.EXCLUDE))

        assertEquals("Tap: Any → Only → Exclude", formatTriStateFilterSubtitle("18+ Content", InclusionFilterOption.ALL))
        assertEquals("18+ Content: Only", formatTriStateFilterSubtitle("18+ Content", InclusionFilterOption.INCLUDE_ONLY))
        assertEquals("18+ Content: Exclude", formatTriStateFilterSubtitle("18+ Content", InclusionFilterOption.EXCLUDE))

        assertEquals("Showing only entries with a cover image", formatCoverImageFilterSubtitle(CoverImageFilterOption.HAS_COVER))
        assertEquals("Tap: Has cover → Broken URL → MAL placeholder → No cover → Any", formatCoverImageFilterSubtitle(CoverImageFilterOption.ALL))
        assertEquals("Showing only entries with broken cover URLs", formatCoverImageFilterSubtitle(CoverImageFilterOption.BROKEN_COVER))
        assertEquals("Showing only entries with MyAnimeList's placeholder image", formatCoverImageFilterSubtitle(CoverImageFilterOption.MAL_PLACEHOLDER))
        assertEquals("Showing only entries without a cover image", formatCoverImageFilterSubtitle(CoverImageFilterOption.NO_COVER))
    }
}
