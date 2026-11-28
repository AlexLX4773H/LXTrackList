package com.lx.tracklist.ui.detail

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.util.ExternalLinkHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailRefreshRoutingTest {

    @Test
    fun `TMDB movie in Anime Movies custom category routes to TMDB not MAL`() {
        val tmdbAnimeMovie = MediaEntry(
            title = "Spirited Away",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.COMPLETED,
            customCategory = "Anime Movies",
            externalSource = "tmdb",
            externalId = "129",
            externalScoreSource = "MAL"
        )
        val plan = DetailViewModel.resolveDetailRefreshPlan(tmdbAnimeMovie)
        assertEquals(DetailRefreshProvider.TMDB, plan.provider)
        assertEquals("The Movie Database (TMDB)", plan.sourceDisplayName)
        assertFalse(plan.isFindingAndLinking)
    }

    @Test
    fun `MAL-linked Manhwa routes to MAL and preserves MAL source after refresh`() {
        val malManhwa = MediaEntry(
            title = "Solo Leveling",
            mediaType = MediaType.MANHWA,
            status = MediaStatus.WATCHING,
            externalSource = "MyAnimeList",
            externalId = "121496"
        )
        val plan = DetailViewModel.resolveDetailRefreshPlan(malManhwa)
        assertEquals(DetailRefreshProvider.MAL, plan.provider)
        assertEquals("MyAnimeList (MAL)", plan.sourceDisplayName)
        assertTrue(plan.hasValidId)

        val preserved = DetailViewModel.resolveRefAfterRefresh(
            existing = malManhwa,
            candidateId = "abc-mangadex-uuid",
            candidateSource = "MangaDex",
            forceReLink = false
        )
        assertEquals("121496" to ExternalSources.MAL, preserved)

        val relinked = DetailViewModel.resolveRefAfterRefresh(
            existing = malManhwa,
            candidateId = "abc-mangadex-uuid",
            candidateSource = "MangaDex",
            forceReLink = true
        )
        assertEquals("abc-mangadex-uuid" to ExternalSources.MANGADEX, relinked)
    }

    @Test
    fun `AniList MangaDex Kitsu and unlinked entries route deterministically`() {
        val aniManga = MediaEntry(
            title = "Vagabond",
            mediaType = MediaType.MANGA,
            status = MediaStatus.WATCHING,
            externalSource = "AniList",
            externalId = "30656"
        )
        assertEquals(DetailRefreshProvider.ANILIST, DetailViewModel.resolveDetailRefreshPlan(aniManga).provider)

        val mdManhwa = aniManga.copy(
            mediaType = MediaType.MANHWA,
            externalSource = "MangaDex",
            externalId = "32d76d19-8a05-4db0-9fc2-e0b0648fe9d0"
        )
        assertEquals(DetailRefreshProvider.MANGADEX, DetailViewModel.resolveDetailRefreshPlan(mdManhwa).provider)

        val kitsuAnime = MediaEntry(
            title = "Frieren",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalSource = "Kitsu",
            externalId = "46474"
        )
        assertEquals(DetailRefreshProvider.KITSU, DetailViewModel.resolveDetailRefreshPlan(kitsuAnime).provider)

        val unlinkedMovieInAnimeCat = MediaEntry(
            title = "Your Name",
            mediaType = MediaType.MOVIE,
            status = MediaStatus.COMPLETED,
            customCategory = "Anime Movies"
        )
        val moviePlan = DetailViewModel.resolveDetailRefreshPlan(unlinkedMovieInAnimeCat)
        assertEquals(DetailRefreshProvider.TMDB, moviePlan.provider)
        assertTrue(moviePlan.isFindingAndLinking)

        val tachiyomiManhwa = MediaEntry(
            title = "TBATE",
            mediaType = MediaType.MANHWA,
            status = MediaStatus.WATCHING,
            externalSource = "TACHIYOMI",
            externalId = "/manga/tbate"
        )
        val tachiPlan = DetailViewModel.resolveDetailRefreshPlan(tachiyomiManhwa)
        assertEquals(DetailRefreshProvider.RESOLVE_IDS, tachiPlan.provider)
        assertTrue(tachiPlan.isFindingAndLinking)
    }

    @Test
    fun `buildOpenOptionsForEntry returns category-appropriate providers for every category`() {
        val anime = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Frieren", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING, externalId = "52991", externalSource = "MAL")
        )
        assertTrue(anime.any { it.title.contains("MyAnimeList") })
        assertTrue(anime.any { it.title.contains("AniList") })
        assertTrue(anime.any { it.title.contains("Kitsu") })

        val manga = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Vagabond", mediaType = MediaType.MANGA, status = MediaStatus.WATCHING)
        )
        assertTrue(manga.any { it.title.contains("MangaDex") })
        assertTrue(manga.any { it.title.contains("MyAnimeList") })
        assertTrue(manga.any { it.title.contains("AniList") })
        assertTrue(manga.any { it.title.contains("Kitsu") })

        val manhwa = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Solo Leveling", mediaType = MediaType.MANHWA, status = MediaStatus.WATCHING)
        )
        assertEquals(manga.map { it.title }, manhwa.map { it.title })

        val book = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Dune", mediaType = MediaType.BOOK, status = MediaStatus.PLAN_TO_WATCH, externalSource = "Open Library", externalId = "OL1W")
        )
        assertTrue(book.any { it.title.contains("Google Books") })
        assertTrue(book.any { it.title.contains("Open Library") })
        assertTrue(book.any { it.title.contains("Goodreads") })

        val lightNovel = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Mushoku Tensei", mediaType = MediaType.BOOK, status = MediaStatus.WATCHING, subCategory = "Light Novel", externalId = "55161", externalSource = "MAL")
        )
        assertTrue(lightNovel.any { it.title.contains("AniList") })
        assertTrue(lightNovel.any { it.title.contains("MyAnimeList") })
        assertTrue(lightNovel.any { it.title.contains("BookWalker") })
        assertTrue(lightNovel.any { it.title.contains("MangaDex") })

        val movie = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Inception", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED, externalId = "27205", externalSource = "TMDB")
        )
        assertTrue(movie.any { it.title.contains("TMDB") })
        assertTrue(movie.any { it.title.contains("IMDb") })
        assertTrue(movie.any { it.title.contains("Rotten Tomatoes") })

        val show = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Severance", mediaType = MediaType.SHOW, status = MediaStatus.WATCHING, externalId = "95396", externalSource = "TMDB")
        )
        assertEquals(movie.map { it.title }, show.map { it.title })

        val game = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Hollow Knight", mediaType = MediaType.GAME, status = MediaStatus.COMPLETED, externalId = "hollow-knight", externalSource = "IGDB")
        )
        assertTrue(game.any { it.title.contains("IGDB") })
        assertTrue(game.any { it.title.contains("RAWG") })

        val music = ExternalLinkHelper.buildOpenOptionsForEntry(
            MediaEntry(title = "Numb", creator = "Linkin Park", mediaType = MediaType.MUSIC, status = MediaStatus.COMPLETED)
        )
        assertTrue(music.any { it.title.contains("MusicBrainz") })
        assertTrue(music.any { it.title.contains("Apple Music") })
        assertTrue(music.any { it.title.contains("Spotify") })
        assertTrue(music.any { it.title.contains("YouTube Music") })
    }

    @Test
    fun `unreleased Music Game and Movie entries produce countdown schedule and release badges`() {
        val futureEpoch = System.currentTimeMillis() + 5L * 24 * 60 * 60 * 1000L

        val music = MediaEntry(
            title = "Upcoming Single",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.PLAN_TO_WATCH,
            airedStartDate = futureEpoch
        )
        assertTrue(music.isNotYetAiredOrPublished)
        assertEquals("UNRELEASED", music.releaseBadge())
        // WRD-08: lowercase "in " prefix
        assertTrue(music.getTimeUntilNextEpisode(prefixIn = true)?.startsWith("in ") == true)
        assertNotNull(music.formatAiringSchedule(short = false))

        val game = music.copy(mediaType = MediaType.GAME, title = "Upcoming Game")
        assertTrue(game.isNotYetAiredOrPublished)
        assertEquals("UNRELEASED", game.releaseBadge())
        assertTrue(game.getTimeUntilNextEpisode(prefixIn = true)?.startsWith("in ") == true)

        val movie = music.copy(mediaType = MediaType.MOVIE, title = "Upcoming Movie")
        assertTrue(movie.isNotYetAiredOrPublished)
        assertEquals("NYA", movie.releaseBadge())
        assertTrue(movie.getTimeUntilNextEpisode(prefixIn = true)?.startsWith("in ") == true)
    }

    @Test
    fun `BUG-32 rewatch start preserves dates, cancel restores exact state or totals, and finish fills pages and all tracked totals`() {
        val originalStart = 1_700_000_000_000L
        val originalFinish = 1_705_000_000_000L

        // 1. Page-tracked book: start -> cancel restores exact state; start -> finish fills currentPages & keeps dates
        val completedBook = MediaEntry(
            id = 501L,
            title = "Mistborn",
            mediaType = MediaType.BOOK,
            status = MediaStatus.COMPLETED,
            trackingUnit = TrackingUnit.PAGES,
            currentPages = 541,
            totalPages = 541,
            currentChapters = 38,
            totalChapters = 38,
            rewatchCount = 1,
            startDate = originalStart,
            finishDate = originalFinish
        )

        val startedBook = DetailViewModel.applyStartRewatch(completedBook, now = 1_800_000_000_000L)
        assertTrue(startedBook.isRewatching)
        assertEquals(MediaStatus.WATCHING, startedBook.status)
        assertEquals(0, startedBook.currentPages)
        assertEquals(0, startedBook.currentChapters)
        assertEquals(originalStart, startedBook.startDate)
        assertEquals(originalFinish, startedBook.finishDate)

        val cancelledBook = DetailViewModel.applyCancelRewatch(startedBook, now = 1_800_000_100_000L)
        assertFalse(cancelledBook.isRewatching)
        assertEquals(MediaStatus.COMPLETED, cancelledBook.status)
        assertEquals(541, cancelledBook.currentPages)
        assertEquals(38, cancelledBook.currentChapters)
        assertEquals(originalStart, cancelledBook.startDate)
        assertEquals(originalFinish, cancelledBook.finishDate)

        val restartedBook = DetailViewModel.applyStartRewatch(completedBook, now = 1_800_000_200_000L)
        val finishedBook = DetailViewModel.applyFinishRewatch(restartedBook, now = 1_800_000_300_000L)
        assertFalse(finishedBook.isRewatching)
        assertEquals(2, finishedBook.rewatchCount)
        assertEquals(MediaStatus.COMPLETED, finishedBook.status)
        assertEquals(541, finishedBook.currentPages)
        // WRD-09: prefix style pages ("Pg ...")
        assertEquals("Pg 541/541", finishedBook.displayProgress)
        assertEquals(38, finishedBook.currentChapters)
        assertEquals(originalStart, finishedBook.startDate)
        assertEquals(originalFinish, finishedBook.finishDate)

        // 2. Fallback cancel when no snapshot exists still restores totals & COMPLETED
        val rewatchingAnimeNoSnapshot = MediaEntry(
            id = 502L,
            title = "Monster",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            isRewatching = true,
            currentEpisodes = 12,
            totalEpisodes = 74
        )
        DetailViewModel.clearRewatchSnapshot(502L)
        val cancelledFallback = DetailViewModel.applyCancelRewatch(rewatchingAnimeNoSnapshot, now = 1_800_000_400_000L)
        assertFalse(cancelledFallback.isRewatching)
        assertEquals(MediaStatus.COMPLETED, cancelledFallback.status)
        assertEquals(74, cancelledFallback.currentEpisodes)

        // 3. Game Hours finish uses getEffectiveCustomUnitTotal()
        val rewatchingGame = MediaEntry(
            id = 503L,
            title = "Sekiro",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            isRewatching = true,
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Hours",
            customUnitCurrent = 12.0,
            customUnitTotal = 0.0,
            durationMinutes = 1800 // 30h
        )
        val finishedGame = DetailViewModel.applyFinishRewatch(rewatchingGame, now = 1_800_000_500_000L)
        assertEquals(MediaStatus.COMPLETED, finishedGame.status)
        assertEquals(100, finishedGame.gameProgressPercent)
        assertEquals(30.0, finishedGame.customUnitCurrent, 0.001)
    }

    @Test
    fun `BUG-33 never persists empty related list when fetch did not run or failed`() {
        assertFalse(DetailViewModel.shouldPersistRelatedJson(emptyList(), fetchAttempted = false, fetchSucceeded = true))
        assertFalse(DetailViewModel.shouldPersistRelatedJson(emptyList(), fetchAttempted = true, fetchSucceeded = false))
        assertTrue(DetailViewModel.shouldPersistRelatedJson(emptyList(), fetchAttempted = true, fetchSucceeded = true))
        assertTrue(
            DetailViewModel.shouldPersistRelatedJson(
                listOf(
                    com.lx.tracklist.data.model.RelatedMediaItem(
                        title = "Sequel",
                        relationship = "Sequel",
                        externalId = "123",
                        externalSource = "IGDB",
                        mediaType = MediaType.GAME
                    )
                ),
                fetchAttempted = false,
                fetchSucceeded = true
            )
        )
    }

    @Test
    fun `BUG-34 combined book display unit matches quick-edit setProgress unit`() {
        val combinedBook = MediaEntry(
            id = 601L,
            title = "Oathbringer",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.COMBINED,
            currentChapters = 12,
            totalChapters = 122,
            currentVolumes = 1,
            totalVolumes = 2,
            currentPages = 150,
            totalPages = 1243
        )
        assertEquals(TrackingUnit.CHAPTERS, combinedBook.effectivePrimaryReadingUnit())
        // WRD-09: prefix style pages ("Pg ...")
        assertEquals("Vol 1/2 • Ch 12/122 • Pg 150/1243", combinedBook.displayProgress)

        val editedBook = DetailViewModel.applySetProgress(combinedBook, 45.0, now = 1_800_000_000_000L)
        assertEquals(45, editedBook.currentChapters)
        assertEquals(1, editedBook.currentVolumes)
        assertEquals("Vol 1/2 • Ch 45/122 • Pg 150/1243", editedBook.displayProgress)
    }

    @Test
    fun `BUG-35 caches related and game completion checks with 7-day TTL across visits`() {
        DetailViewModel.clearDetailFetchCacheForTest()
        val t0 = 1_800_000_000_000L
        val thirtySecondsLater = t0 + 30_000L
        val sixDaysLater = t0 + 6L * 24 * 60 * 60 * 1000L
        val eightDaysLater = t0 + 8L * 24 * 60 * 60 * 1000L

        val emptyBook = MediaEntry(
            id = 701L,
            title = "Standalone Novel",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            relatedEntriesJson = "[]"
        )
        val emptyMusic = MediaEntry(
            id = 702L,
            title = "Standalone Single",
            mediaType = MediaType.MUSIC,
            status = MediaStatus.COMPLETED,
            relatedEntriesJson = "[]"
        )
        val gameMissingDuration = MediaEntry(
            id = 703L,
            title = "Indie Game",
            mediaType = MediaType.GAME,
            status = MediaStatus.WATCHING,
            relatedEntriesJson = "[]",
            durationMinutes = null
        )

        // First visit: no timestamp yet -> should fetch
        assertTrue(DetailViewModel.shouldFetchRelatedOnVisit(emptyBook, force = false, lastCheckedMs = null, now = t0))
        assertTrue(DetailViewModel.shouldFetchRelatedOnVisit(emptyMusic, force = false, lastCheckedMs = null, now = t0))
        assertTrue(DetailViewModel.shouldFetchGameCompletionTime(gameMissingDuration, lastCheckedMs = null, now = t0))

        // Record check timestamps (as DetailViewModel does when visit 1 completes)
        DetailViewModel.recordRelatedChecked(emptyBook.id, now = t0)
        DetailViewModel.recordRelatedChecked(emptyMusic.id, now = t0)
        DetailViewModel.recordGameCompletionChecked(gameMissingDuration.id, now = t0)

        // Second visit 30s later or 6 days later: skips Book, Music, and Game completion time lookups
        assertFalse(
            DetailViewModel.shouldFetchRelatedOnVisit(
                emptyBook,
                force = false,
                lastCheckedMs = DetailViewModel.getLastRelatedCheckAt(emptyBook.id),
                now = thirtySecondsLater
            )
        )
        assertFalse(
            DetailViewModel.shouldFetchRelatedOnVisit(
                emptyMusic,
                force = false,
                lastCheckedMs = DetailViewModel.getLastRelatedCheckAt(emptyMusic.id),
                now = sixDaysLater
            )
        )
        assertFalse(
            DetailViewModel.shouldFetchGameCompletionTime(
                gameMissingDuration,
                lastCheckedMs = DetailViewModel.getLastGameCompletionCheckAt(gameMissingDuration.id),
                now = sixDaysLater
            )
        )

        // Force retry bypasses TTL; after 8 days (> 7d TTL), automatic check is eligible again
        assertTrue(
            DetailViewModel.shouldFetchRelatedOnVisit(
                emptyBook,
                force = true,
                lastCheckedMs = DetailViewModel.getLastRelatedCheckAt(emptyBook.id),
                now = thirtySecondsLater
            )
        )
        assertTrue(
            DetailViewModel.shouldFetchRelatedOnVisit(
                emptyBook,
                force = false,
                lastCheckedMs = DetailViewModel.getLastRelatedCheckAt(emptyBook.id),
                now = eightDaysLater
            )
        )
        assertTrue(
            DetailViewModel.shouldFetchGameCompletionTime(
                gameMissingDuration,
                lastCheckedMs = DetailViewModel.getLastGameCompletionCheckAt(gameMissingDuration.id),
                now = eightDaysLater
            )
        )
    }

    @Test
    fun `BUG-35 skips redundant related fetch after refresh already handled related items`() {
        val sampleRelated = listOf(
            com.lx.tracklist.data.model.RelatedMediaItem(
                title = "Sequel",
                relationship = "Sequel",
                externalId = "99",
                externalSource = ExternalSources.TMDB,
                mediaType = MediaType.MOVIE
            )
        )
        val game = MediaEntry(title = "Game", mediaType = MediaType.GAME, status = MediaStatus.WATCHING, externalSource = ExternalSources.IGDB, externalId = "10")
        val tmdbMovieWithCollection = MediaEntry(title = "Toy Story", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED, externalSource = ExternalSources.TMDB, externalId = "862")
        val tmdbShow = MediaEntry(title = "Show", mediaType = MediaType.SHOW, status = MediaStatus.WATCHING, externalSource = ExternalSources.TMDB, externalId = "100")
        val anime = MediaEntry(title = "Anime", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING, externalSource = ExternalSources.ANILIST, externalId = "200")
        val book = MediaEntry(title = "Book", mediaType = MediaType.BOOK, status = MediaStatus.WATCHING, externalSource = ExternalSources.OPEN_LIBRARY, externalId = "OL1W")
        val music = MediaEntry(title = "Track", mediaType = MediaType.MUSIC, status = MediaStatus.COMPLETED, externalSource = "Apple Music", externalId = "300")

        // Games always fetch related items inside getGameDetails, even if empty
        assertTrue(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(game, emptyList()))
        assertTrue(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(game, sampleRelated))

        // TMDB/Anime skip when refresh wrote items; TMDB TV/collectionless movie also skips; movie WITH collection & empty recs still fetches collection
        assertTrue(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(tmdbMovieWithCollection, sampleRelated, hasCollectionHint = true))
        assertFalse(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(tmdbMovieWithCollection, emptyList(), hasCollectionHint = true))
        assertTrue(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(tmdbMovieWithCollection, emptyList(), hasCollectionHint = false))
        assertTrue(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(tmdbShow, emptyList()))
        assertTrue(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(anime, sampleRelated))
        assertFalse(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(anime, emptyList()))

        // Standard Book and Music refreshes don't carry full related lists unless prefetched
        assertFalse(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(book, null))
        assertFalse(DetailViewModel.shouldSkipRelatedFetchAfterRefresh(music, null))
    }
}
