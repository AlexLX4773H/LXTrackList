package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Job11ScoreSourcePairingTest {

    @Test
    fun `JOB-11 resolveScorePair pairs score and source atomically and never leaves dangling source`() {
        // 1. Existing score preserved along with its OWN source when forceRefresh = false
        val (keptScore, keptSource) = SyncJobReadiness.resolveScorePair(
            existingScore = 8.7f,
            existingScoreSource = "Goodreads",
            incomingScore = 7.4f,
            incomingScoreSource = "Google Books",
            forceRefresh = false
        )
        assertEquals(8.7f, keptScore)
        assertEquals("Goodreads", keptSource)

        // 2. When remote score is null even with forceRefresh = true, keeps existing score + existing source together
        val (keptOnNullRemote, keptSrcOnNullRemote) = SyncJobReadiness.resolveScorePair(
            existingScore = 9.1f,
            existingScoreSource = "MAL",
            incomingScore = null,
            incomingScoreSource = "MangaDex",
            forceRefresh = true
        )
        assertEquals(9.1f, keptOnNullRemote)
        assertEquals("MAL", keptSrcOnNullRemote)

        // 3. When both existing and incoming scores are null, scoreSource is ALSO null (no dangling source)
        val (nullScore, nullSrc) = SyncJobReadiness.resolveScorePair(
            existingScore = null,
            existingScoreSource = "TMDB",
            incomingScore = null,
            incomingScoreSource = "TMDB",
            forceRefresh = true
        )
        assertNull(nullScore)
        assertNull(nullSrc)

        // 4. When incoming score is taken, source is canonicalized and written as a pair
        val (newScore, newSrc) = SyncJobReadiness.resolveScorePair(
            existingScore = 7.5f,
            existingScoreSource = "MAL",
            incomingScore = 8.4f,
            incomingScoreSource = "ANILIST",
            forceRefresh = true
        )
        assertEquals(8.4f, newScore)
        assertEquals(ExternalSources.ANILIST, newSrc)
    }

    @Test
    fun `JOB-11 BookSyncManager and GameSyncManager never relabel existing score with mismatched source`() {
        val bookWithPriorScore = MediaEntry(
            id = 1L,
            title = "Dune",
            mediaType = MediaType.BOOK,
            status = MediaStatus.COMPLETED,
            externalId = "vol-1",
            externalSource = ExternalSources.GOOGLE_BOOKS,
            externalScore = 9.2f,
            externalScoreSource = ExternalSources.MAL
        )
        val openLibDetails = BookDetails(
            id = "vol-1",
            title = "Dune",
            averageScore = 7.8f,
            sourceProvider = "Open Library"
        )
        val (syncedBook, _) = BookSyncManager.applyBookMetadataToFresh(
            latest = bookWithPriorScore,
            bookDetails = openLibDetails,
            forceRefresh = false
        )
        assertEquals(9.2f, syncedBook.externalScore)
        assertEquals(ExternalSources.MAL, syncedBook.externalScoreSource)

        // Game without existing or remote rating must keep externalScoreSource null
        val gameNoScore = MediaEntry(
            id = 2L,
            title = "Indie Game",
            mediaType = MediaType.GAME,
            status = MediaStatus.PLAN_TO_WATCH,
            externalId = "10",
            externalSource = ExternalSources.IGDB
        )
        val noScoreGameDetails = GameDetails(
            externalId = "10",
            externalSource = ExternalSources.IGDB,
            title = "Indie Game",
            rating = null,
            ratingSource = "IGDB"
        )
        val syncedGame = GameSyncManager.applySyncedGameDetails(
            entry = gameNoScore,
            details = noScoreGameDetails,
            forceRefresh = false
        )
        assertNull(syncedGame.externalScore)
        assertNull(syncedGame.externalScoreSource)

        // BookDetails with null averageScore must not set dangling externalScoreSource
        val unscoredEntry = BookDetails(
            id = "vol-2",
            title = "Unrated Book",
            averageScore = null,
            sourceProvider = "Google Books"
        ).toMediaEntry(userId = 1L, status = MediaStatus.PLAN_TO_WATCH)
        assertNull(unscoredEntry.externalScore)
        assertNull(unscoredEntry.externalScoreSource)
    }
}
