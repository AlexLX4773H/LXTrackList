package com.lx.tracklist.data.remote

import android.content.ContextWrapper
import com.lx.tracklist.util.NotificationHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/**
 * Regression tests for JOB-18 unified SyncJob display names and canceled spelling across
 * completion notification entry points.
 */
class Job18DisplayNameAndSpellingTest {

    private class DummyContext : ContextWrapper(null)

    @Before
    fun setUp() {
        NotificationHelper.onCompleteNotificationForTest = null
    }

    @After
    fun tearDown() {
        NotificationHelper.onCompleteNotificationForTest = null
    }

    @Test
    fun allSyncJobsHaveCanonicalDisplayNamesMatchingNotifications() {
        assertEquals("Anime & Manga Sync", SyncJob.JIKAN.displayName)
        assertEquals("Movies & TV Sync", SyncJob.TMDB.displayName)
        assertEquals("Books Sync", SyncJob.BOOKS.displayName)
        assertEquals("Games Sync", SyncJob.GAMES.displayName)
        assertEquals("Music Sync", SyncJob.MUSIC.displayName)
        assertEquals("Resolve IDs", SyncJob.RESOLVE_IDS.displayName)
        assertEquals("MyAnimeList Sync", SyncJob.MAL_ACCOUNT.displayName)

        val dispatched = mutableListOf<String>()
        NotificationHelper.onCompleteNotificationForTest = { title, _ -> dispatched.add(title) }
        val ctx = DummyContext()

        NotificationHelper.showJikanSyncComplete(ctx, 1, 1, 1, 0, null, isCancelled = false)
        NotificationHelper.showJikanSyncComplete(ctx, 1, 2, 1, 0, null, isCancelled = true)
        NotificationHelper.showTmdbSyncComplete(ctx, 1, 1, 1, 0, null, isCancelled = false)
        NotificationHelper.showBookSyncComplete(ctx, 1, 1, 1, 0, null, isCancelled = false)
        NotificationHelper.showGameSyncComplete(ctx, 0, 0, 0, 0, null, isCancelled = false, emptyMessage = "No game entries to sync")
        NotificationHelper.showMusicSyncComplete(ctx, 1, 2, 1, 0, null, isCancelled = true)
        NotificationHelper.showTachiyomiResolveComplete(ctx, 1, 1, 1, 0, 0, null, isCancelled = false)
        NotificationHelper.showMalAccountSyncComplete(ctx, 10, summaryMessage = "Synced 10 titles", isCancelled = false)

        assertEquals(
            listOf(
                "Anime & Manga Sync",
                "Anime & Manga Sync canceled",
                "Movies & TV Sync",
                "Books Sync",
                "Games Sync",
                "Music Sync canceled",
                "Resolve IDs",
                "MyAnimeList Sync"
            ),
            dispatched
        )
        assertFalse(dispatched.any { it.contains("cancelled", ignoreCase = true) })
    }
}
