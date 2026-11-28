package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class Job05NeedsSyncTest {

    @Before
    fun setUp() {
        com.lx.tracklist.data.local.FailedCoverTracker.resetForTest()
    }

    @After
    fun tearDown() {
        com.lx.tracklist.data.local.FailedCoverTracker.resetForTest()
    }

    @Test
    fun `JOB-05 MangaDex webtoon without volumes score or related items settles after initial sync`() {
        val t0 = 1_800_000_000_000L
        val fiveMinLater = t0 + 5L * 60_000L
        val threeDaysLater = t0 + 3L * 24 * 60 * 60_000L

        val webtoon = MediaEntry(
            id = 1L,
            title = "Tower of God",
            mediaType = MediaType.MANHWA,
            status = MediaStatus.COMPLETED,
            externalSource = ExternalSources.MANGADEX,
            externalId = "32d76d19-8a05-4db0-9fc2-e0b0648fe9d0",
            coverImageUri = "https://uploads.mangadex.org/covers/tog.jpg",
            description = "Twenty-Fifth Bam enters the Tower.",
            totalChapters = 600,
            totalVolumes = 0,
            externalScore = null,
            relatedEntriesJson = null,
            isAiring = false,
            lastMetadataSyncAt = null
        )

        // Never synced -> needsSync
        assertTrue(JikanSyncManager.needsSync(webtoon, forceRefresh = false, now = t0))

        // After Fetch Missing run 1 stamps lastMetadataSyncAt = t0 -> run 2 and even >24h skip it
        val afterFirstSync = webtoon.copy(lastMetadataSyncAt = t0)
        assertFalse(JikanSyncManager.needsSync(afterFirstSync, forceRefresh = false, now = fiveMinLater))
        assertFalse(JikanSyncManager.needsSync(afterFirstSync, forceRefresh = false, now = threeDaysLater))
    }

    @Test
    fun `JOB-05 airing anime settles within 24h and only re-fetches once older than 24h`() {
        val t0 = 1_800_000_000_000L
        val oneHourLater = t0 + 60L * 60_000L
        val twentyFiveHoursLater = t0 + 25L * 60 * 60_000L

        val airingAnime = MediaEntry(
            id = 2L,
            title = "Weekly Anime",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalSource = ExternalSources.MAL,
            externalId = "52991",
            coverImageUri = "https://cdn.myanimelist.net/anime.jpg",
            description = "Airing series",
            totalEpisodes = 24,
            episodeLengthMinutes = 24,
            isAiring = true,
            lastMetadataSyncAt = t0
        )

        assertFalse(JikanSyncManager.needsSync(airingAnime, forceRefresh = false, now = oneHourLater))
        assertTrue(JikanSyncManager.needsSync(airingAnime, forceRefresh = false, now = twentyFiveHoursLater))
    }

    @Test
    fun `JOB-05 single-season TMDB show without score or related settles and still stamps lastMetadataSyncAt when unchanged`() {
        val t0 = 1_800_000_000_000L
        val tenSecLater = t0 + 10_000L
        val twoDaysLater = t0 + 48L * 60 * 60_000L

        val singleSeasonShow = MediaEntry(
            id = 3L,
            title = "Chernobyl",
            mediaType = MediaType.SHOW,
            status = MediaStatus.COMPLETED,
            externalSource = ExternalSources.TMDB,
            externalId = "87108",
            coverImageUri = "https://image.tmdb.org/t/p/w500/chernobyl.jpg",
            description = "Dramatization of the 1986 disaster.",
            totalSeasons = 1,
            totalEpisodes = 5,
            episodeLengthMinutes = 60,
            seasonEpisodesJson = MediaEntry.formatSeasonEpisodes(listOf(5)),
            externalScore = null,
            relatedEntriesJson = null,
            isAiring = false,
            lastMetadataSyncAt = t0
        )

        assertFalse(TmdbSyncManager.needsSync(singleSeasonShow, forceRefresh = false, now = tenSecLater))
        assertFalse(TmdbSyncManager.needsSync(singleSeasonShow, forceRefresh = false, now = twoDaysLater))

        // No-op apply still stamps lastMetadataSyncAt = now
        val noOpDetails = TmdbMediaDetails(
            tmdbId = 87108L,
            title = "Chernobyl",
            posterUrl = singleSeasonShow.coverImageUri,
            type = "TV",
            totalSeasons = 1,
            totalEpisodes = 5,
            durationMinutes = 60
        )
        val (updated, hasChanges) = TmdbSyncManager.applyTmdbMetadataToFresh(
            latest = singleSeasonShow.copy(lastMetadataSyncAt = null),
            details = noOpDetails,
            tmdbIdWasMissing = false,
            forceRefresh = false,
            now = t0
        )
        assertEquals(t0, updated.lastMetadataSyncAt)
        assertFalse(hasChanges)
    }

    @Test
    fun `JOB-05 books check creator once settle window elapsed and stamp lastMetadataSyncAt even on no-op`() {
        val t0 = 1_800_000_000_000L
        val fiveMinLater = t0 + 5L * 60_000L
        val twoDaysLater = t0 + 48L * 60 * 60_000L

        val completeBook = MediaEntry(
            id = 4L,
            title = "Dune",
            mediaType = MediaType.BOOK,
            status = MediaStatus.COMPLETED,
            externalSource = ExternalSources.OPEN_LIBRARY,
            externalId = "OL12345W",
            coverImageUri = "https://covers.openlibrary.org/b/id/1-L.jpg",
            description = "Desert planet Arrakis.",
            creator = "Frank Herbert",
            totalPages = 412,
            lastMetadataSyncAt = t0
        )

        assertFalse(BookSyncManager.needsSync(completeBook, forceRefresh = false, now = fiveMinLater))
        assertFalse(BookSyncManager.needsSync(completeBook, forceRefresh = false, now = twoDaysLater))

        // Missing creator settles during 24h window and re-syncs only after 24h
        val missingCreatorBook = completeBook.copy(creator = null)
        assertFalse(BookSyncManager.needsSync(missingCreatorBook, forceRefresh = false, now = fiveMinLater))
        assertTrue(BookSyncManager.needsSync(missingCreatorBook, forceRefresh = false, now = twoDaysLater))

        val (stamped, _) = BookSyncManager.applyBookMetadataToFresh(
            latest = completeBook.copy(lastMetadataSyncAt = null),
            bookDetails = BookDetails(id = "OL12345W", title = "Dune", pageCount = 412, sourceProvider = "Open Library"),
            now = t0
        )
        assertEquals(t0, stamped.lastMetadataSyncAt)
    }
}
