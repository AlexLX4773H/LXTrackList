package com.lx.tracklist.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Tests WRD-18 Search & Discover wording consistency across banners, adult toggles, and menus. */
class Wrd18SearchAndDiscoverWordingTest {

    @Test
    fun `discovery banners drop redundant sort suffix when Most Popular repeats the mode`() {
        val anime = DiscoveryFilter.Anime(
            mode = AnimeDiscoveryMode.MOST_POPULAR,
            sortOrder = AnimeSortOrder.POPULARITY
        )
        assertEquals("🔥 Most Popular", anime.label)

        val animeRated = anime.copy(sortOrder = AnimeSortOrder.SCORE)
        assertEquals("🔥 Most Popular • Highest Rated", animeRated.label)

        val tvPopular = DiscoveryFilter.Tv(
            mode = TmdbDiscoveryMode.MOST_POPULAR,
            sortOrder = TmdbTvSort.POPULARITY
        )
        assertEquals("🔥 Most Popular TV Shows", tvPopular.label)
    }

    @Test
    fun `adult toggle labels, apply suffixes, and submenu titles follow WRD-18 standards`() {
        assertEquals("18+ Off", AdultMode.formatToggleLabel(AdultMode.OFF))
        assertEquals("Include 18+", AdultMode.formatToggleLabel(AdultMode.INCLUDE))
        assertEquals("18+ Only", AdultMode.formatToggleLabel(AdultMode.ONLY))

        assertEquals("", AdultMode.formatApplySuffix(AdultMode.OFF))
        assertEquals(" • Include 18+", AdultMode.formatApplySuffix(AdultMode.INCLUDE))
        assertEquals(" • 18+ Only", AdultMode.formatApplySuffix(AdultMode.ONLY))

        assertEquals("Genres & Tags", DISCOVERY_TAGS_CARD_TITLE)
        assertEquals("Anime Genres & Tags", formatTagSubmenuTitle("Anime"))
        assertEquals("Movie Genres & Tags", formatTagSubmenuTitle("Movies"))
        assertEquals("TV Show Genres & Tags", formatTagSubmenuTitle("TV Shows"))
        assertEquals("Music Genres & Tags", formatTagSubmenuTitle("Music"))
        assertFalse(DISCOVERY_TRI_STATE_INSTRUCTION.contains("1 tap ="))
    }
}
