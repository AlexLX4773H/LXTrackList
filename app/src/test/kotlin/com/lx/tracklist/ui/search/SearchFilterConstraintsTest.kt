package com.lx.tracklist.ui.search

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.lx.tracklist.data.remote.GameSearchResult
import com.lx.tracklist.data.remote.MusicSearchResult
import com.lx.tracklist.data.remote.TmdbApiClient
import com.lx.tracklist.data.remote.TmdbSearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFilterConstraintsTest {

    @Test
    fun parseTmdbSearchItem_extractsGenreIdsAndPopularity() {
        val movieJson = JsonObject().apply {
            addProperty("id", 501L)
            addProperty("title", "Night House")
            addProperty("release_date", "2020-08-20")
            addProperty("vote_average", 7.1f)
            addProperty("popularity", 48.5f)
            addProperty("original_language", "en")
            addProperty("adult", false)
            add("genre_ids", JsonArray().apply { add(27); add(53) })
        }
        val movie = TmdbApiClient.parseTmdbSearchItem(movieJson, isMovie = true)
        assertNotNull(movie)
        assertEquals(listOf(27, 53), movie!!.genreIds)
        assertEquals(48.5f, movie.popularity)
        assertEquals("2020", movie.releaseYear)

        val tvJson = JsonObject().apply {
            addProperty("id", 777L)
            addProperty("name", "Dark Night")
            addProperty("first_air_date", "2019-11-01")
            addProperty("vote_average", 8.2f)
            addProperty("popularity", 91.0f)
            addProperty("original_language", "de")
            add("genre_ids", JsonArray().apply { add(10765); add(9648) })
        }
        val tv = TmdbApiClient.parseTmdbSearchItem(tvJson, isMovie = false)
        assertNotNull(tv)
        assertEquals(listOf(10765, 9648), tv!!.genreIds)
        assertEquals(91.0f, tv.popularity)
        assertEquals("2019", tv.releaseYear)
    }

    @Test
    fun tmdbSingleYearParam_returnsNullForYearRangeEvenWhenFallbackYearSet() {
        assertNull(
            resolveTmdbSingleYearParam(
                mode = ContentDiscoveryMode.BY_YEAR,
                year = 2026,
                startYear = 2015,
                endYear = 2020
            )
        )
        assertEquals(
            2020,
            resolveTmdbSingleYearParam(
                mode = ContentDiscoveryMode.BY_YEAR,
                year = 2026,
                startYear = 2020,
                endYear = 2020
            )
        )
        assertNull(
            resolveTmdbSingleYearParam(
                mode = ContentDiscoveryMode.MOST_POPULAR,
                year = 2020,
                startYear = 2020,
                endYear = 2020
            )
        )
    }

    @Test
    fun tmdbTextSearch_movies2015To2020HorrorNight_enforcedAcrossPages1And2AndSorted() {
        val filter = DiscoveryFilter.Movie(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = 2026,
            startYear = 2015,
            endYear = 2020,
            sortOrder = TmdbMovieSort.RATING,
            includedTags = setOf("Horror"),
            excludedTags = setOf("Comedy"),
            adultMode = AdultMode.OFF,
            originalLanguages = setOf("en")
        )

        val page1Raw = listOf(
            TmdbSearchResult(1, "Night Romance", releaseYear = "2018", voteAverage = 8.9f, isMovie = true, originalLanguage = "en", genreIds = listOf(10749), popularity = 80f),
            TmdbSearchResult(2, "Night Slasher 2012", releaseYear = "2012", voteAverage = 7.5f, isMovie = true, originalLanguage = "en", genreIds = listOf(27), popularity = 50f),
            TmdbSearchResult(3, "Night Scream", releaseYear = "2016", voteAverage = 6.8f, isMovie = true, originalLanguage = "en", genreIds = listOf(27, 53), popularity = 40f),
            TmdbSearchResult(4, "Night Comedy Horror", releaseYear = "2019", voteAverage = 9.0f, isMovie = true, originalLanguage = "en", genreIds = listOf(27, 35), popularity = 60f),
            TmdbSearchResult(5, "Nuit Horreur", releaseYear = "2018", voteAverage = 7.9f, isMovie = true, originalLanguage = "fr", genreIds = listOf(27), popularity = 30f),
            TmdbSearchResult(6, "Night Terror 2020", releaseYear = "2020", voteAverage = 8.1f, isMovie = true, originalLanguage = "en", genreIds = listOf(27), popularity = 70f)
        )
        val page2Raw = listOf(
            TmdbSearchResult(7, "Night Haunting 2024", releaseYear = "2024", voteAverage = 9.2f, isMovie = true, originalLanguage = "en", genreIds = listOf(27), popularity = 95f),
            TmdbSearchResult(8, "Night Crypt 2017", releaseYear = "2017", voteAverage = 8.5f, isMovie = true, originalLanguage = "en", genreIds = listOf(27, 9648), popularity = 55f),
            TmdbSearchResult(9, "Noche Horror", releaseYear = "2019", voteAverage = 8.8f, isMovie = true, originalLanguage = "es", genreIds = listOf(27), popularity = 45f)
        )

        val page1Filtered = filterAndSortTmdbSearchResults(page1Raw, filter)
        assertEquals(listOf(6L, 3L), page1Filtered.map { it.tmdbId })

        val page2Filtered = filterAndSortTmdbSearchResults(page2Raw, filter)
        assertEquals(listOf(8L), page2Filtered.map { it.tmdbId })

        val combinedItems = sortFilteredSearchResultItems(
            (page1Filtered + page2Filtered).map { r ->
                SearchResultItem(
                    externalId = r.tmdbId.toString(),
                    externalSource = "TMDB",
                    mediaType = com.lx.tracklist.data.model.MediaType.MOVIE,
                    title = r.title,
                    releaseYear = r.releaseYear,
                    originalLanguage = r.originalLanguage,
                    score = r.voteAverage,
                    rawTmdbResult = r
                )
            },
            filter
        )
        assertEquals(listOf("8", "6", "3"), combinedItems.map { it.externalId })
        assertNull(resolveDiscoveryTextSearchNotice(filter, "night"))
    }

    @Test
    fun tmdbTextSearch_tvYearRangeGenreLanguageAndNotice() {
        val tvFilter = DiscoveryFilter.Tv(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = 2026,
            startYear = 2018,
            endYear = 2022,
            sortOrder = TmdbTvSort.RELEASE_DATE,
            includedTags = setOf("Sci-Fi & Fantasy"),
            originalLanguages = setOf("ja", "en")
        )
        val raw = listOf(
            TmdbSearchResult(10, "Old Sci-Fi", releaseYear = "2015", releaseDate = 1420070400000L, isMovie = false, originalLanguage = "en", genreIds = listOf(10765)),
            TmdbSearchResult(11, "Anime Sci-Fi", releaseYear = "2020", releaseDate = 1577836800000L, isMovie = false, originalLanguage = "ja", genreIds = listOf(10765, 16)),
            TmdbSearchResult(12, "Later Drama", releaseYear = "2021", releaseDate = 1609459200000L, isMovie = false, originalLanguage = "en", genreIds = listOf(18)),
            TmdbSearchResult(13, "Future Sci-Fi", releaseYear = "2021", releaseDate = 1620000000000L, isMovie = false, originalLanguage = "en", genreIds = listOf(10765))
        )
        val filtered = filterAndSortTmdbSearchResults(raw, tvFilter)
        assertEquals(listOf(13L, 11L), filtered.map { it.tmdbId })

        val revenueMovieFilter = DiscoveryFilter.Movie(sortOrder = TmdbMovieSort.REVENUE)
        val notice = resolveDiscoveryTextSearchNotice(revenueMovieFilter, "avatar")
        assertNotNull(notice)
        assertTrue(notice!!.contains("Box Office"))
        assertNull(resolveDiscoveryTextSearchNotice(revenueMovieFilter, ""))
    }

    @Test
    fun musicTextSearch_enforcesYearRangeGenresLanguageAndSort() {
        val filter = DiscoveryFilter.Music(
            mode = MusicDiscoveryMode.BY_YEAR,
            selectedGenre = "Hip-Hop / Rap",
            year = 2026,
            startYear = 2016,
            endYear = 2020,
            sortOrder = MusicSortOrder.TITLE,
            excludedTags = setOf("Classical"),
            originalLanguages = setOf("en")
        )
        val raw = listOf(
            MusicSearchResult("1", "Apple Music", "Zebra Beats", "A", releaseYear = "2018", genres = listOf("Hip-Hop/Rap"), originalLanguage = "en"),
            MusicSearchResult("2", "Apple Music", "Alpha Flow", "A", releaseYear = "2019", genres = listOf("Hip-Hop/Rap"), originalLanguage = "en"),
            MusicSearchResult("3", "Apple Music", "Rock Anthem", "B", releaseYear = "2018", genres = listOf("Rock"), originalLanguage = "en"),
            MusicSearchResult("4", "Apple Music", "Early Tape", "C", releaseYear = "2010", genres = listOf("Hip-Hop/Rap"), originalLanguage = "en"),
            MusicSearchResult("5", "Apple Music", "French Rap", "D", releaseYear = "2018", genres = listOf("Hip-Hop/Rap"), originalLanguage = "fr")
        )
        val result = filterAndSortMusicSearchResults(raw, filter)
        assertEquals(listOf("2", "1"), result.map { it.externalId })

        val recentFilter = filter.copy(sortOrder = MusicSortOrder.RECENT, mode = MusicDiscoveryMode.BY_GENRE)
        val recentResult = filterAndSortMusicSearchResults(raw.take(2), recentFilter)
        assertEquals(listOf("2", "1"), recentResult.map { it.externalId })
        assertFalse(musicGenreMatches("Rock", "Jazz"))
        assertTrue(musicGenreMatches("Indie / Alternative", "Alternative"))
    }

    @Test
    fun gameTextSearch_enforcesYearBoundsAndSortOrder() {
        val filter = DiscoveryFilter.Game(
            mode = ContentDiscoveryMode.BY_YEAR,
            year = 2026,
            startYear = 2018,
            endYear = 2022,
            sortOrder = GameSortOrder.RATING
        )
        val raw = listOf(
            GameSearchResult("1", "Lower Rated", "IGDB", releaseYear = "2020", score = 7.4f),
            GameSearchResult("2", "Out of Range", "IGDB", releaseYear = "2015", score = 9.8f),
            GameSearchResult("3", "Top Rated", "IGDB", releaseYear = "2021", score = 9.1f)
        )
        val sorted = filterAndSortGameSearchResults(raw, filter)
        assertEquals(listOf("3", "1"), sorted.map { it.externalId })
    }

    @Test
    fun musicPagination_disabledForSearchAndDiscoveryEvenWhenResultsExceedTen() {
        assertFalse(supportsSearchPagination(SearchCategory.MUSIC, null))
        assertFalse(supportsSearchPagination(SearchCategory.MUSIC, DiscoveryFilter.Music()))
        assertFalse(supportsSearchPagination(SearchCategory.ANIME, DiscoveryFilter.Music()))
        assertTrue(supportsSearchPagination(SearchCategory.MOVIES, null))

        assertFalse(resolveCanLoadMoreForSearch(SearchCategory.MUSIC, null, resultCount = 20))
        assertFalse(resolveCanLoadMoreForSearch(SearchCategory.MUSIC, DiscoveryFilter.Music(), resultCount = 30, override = true))
        assertTrue(resolveCanLoadMoreForSearch(SearchCategory.MOVIES, null, resultCount = 20))
        assertFalse(resolveCanLoadMoreForSearch(SearchCategory.MOVIES, null, resultCount = 5))
    }
}
