package com.lx.tracklist.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncJobReadinessTest {

    @Test
    fun `JOB-02 game and TMDB badges report KEY NEEDED when keys are missing and READY when present`() {
        assertEquals(SyncJobBadgeState.KEY_NEEDED, SyncJobReadiness.gameBadge(isRunning = false, isIgdbConfigured = false, isRawgConfigured = false))
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.gameBadge(isRunning = false, isIgdbConfigured = true, isRawgConfigured = false))
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.gameBadge(isRunning = false, isIgdbConfigured = false, isRawgConfigured = true))
        assertEquals(SyncJobBadgeState.SYNCING, SyncJobReadiness.gameBadge(isRunning = true, isIgdbConfigured = false, isRawgConfigured = false))

        assertEquals(SyncJobBadgeState.KEY_NEEDED, SyncJobReadiness.tmdbBadge(isRunning = false, isTmdbConfigured = false))
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.tmdbBadge(isRunning = false, isTmdbConfigured = true))
        assertEquals(SyncJobBadgeState.SYNCING, SyncJobReadiness.tmdbBadge(isRunning = true, isTmdbConfigured = true))
    }

    @Test
    fun `JOB-02 keyless jobs always report READY when idle and main menu includes Resolve IDs and MAL pull`() {
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.jikanBadge(isRunning = false))
        assertEquals(SyncJobBadgeState.SYNCING, SyncJobReadiness.jikanBadge(isRunning = true))
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.bookBadge(isRunning = false))
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.musicBadge(isRunning = false))
        assertEquals(SyncJobBadgeState.READY, SyncJobReadiness.resolveIdsBadge(isRunning = false))
        assertEquals(SyncJobBadgeState.RESOLVING, SyncJobReadiness.resolveIdsBadge(isRunning = true))

        val idle = SyncJobReadiness.mainMenuSummary(
            isJikanRunning = false,
            isTmdbRunning = false,
            isBookRunning = false,
            isGameRunning = false,
            isMusicRunning = false,
            isResolveIdsRunning = false,
            isMalPullRunning = false
        )
        assertEquals("READY", idle.badgeText)
        assertFalse(idle.isActive)

        val resolving = SyncJobReadiness.mainMenuSummary(
            isJikanRunning = false,
            isTmdbRunning = false,
            isBookRunning = false,
            isGameRunning = false,
            isMusicRunning = false,
            isResolveIdsRunning = true,
            isMalPullRunning = false
        )
        assertEquals("RESOLVING", resolving.badgeText)
        assertTrue(resolving.isActive)

        val malPulling = SyncJobReadiness.mainMenuSummary(
            isJikanRunning = false,
            isTmdbRunning = false,
            isBookRunning = false,
            isGameRunning = false,
            isMusicRunning = false,
            isResolveIdsRunning = false,
            isMalPullRunning = true
        )
        assertEquals("SYNCING", malPulling.badgeText)
        assertTrue(malPulling.isActive)
    }

    @Test
    fun `JOB-01 maps all 7 sync cards onto unified SyncJobUiState badges and progress summaries`() {
        // 1. MAL card states: KEY_NEEDED, NOT_LINKED, READY, SYNCING (indeterminate & determinate), ERROR
        val malNoConfig = SyncJobReadiness.malUiState(
            com.lx.tracklist.data.remote.mal.MalSyncProgress(),
            isConfigured = false,
            isConnected = false
        )
        assertEquals(SyncJobBadgeState.KEY_NEEDED, malNoConfig.badge)

        val malNotLinked = SyncJobReadiness.malUiState(
            com.lx.tracklist.data.remote.mal.MalSyncProgress(),
            isConfigured = true,
            isConnected = false
        )
        assertEquals(SyncJobBadgeState.NOT_LINKED, malNotLinked.badge)

        val malReady = SyncJobReadiness.malUiState(
            com.lx.tracklist.data.remote.mal.MalSyncProgress(isCompleted = true, statusMessage = "Synced 10 titles"),
            isConfigured = true,
            isConnected = true
        )
        assertEquals(SyncJobBadgeState.READY, malReady.badge)
        assertEquals("Synced 10 titles", malReady.lastRunSummary)

        val malRunningZeroTotal = SyncJobReadiness.malUiState(
            com.lx.tracklist.data.remote.mal.MalSyncProgress(isRunning = true, totalCount = 0, statusMessage = "Connecting to MyAnimeList..."),
            isConfigured = true,
            isConnected = true
        )
        assertEquals(SyncJobBadgeState.SYNCING, malRunningZeroTotal.badge)
        assertEquals("Connecting to MyAnimeList...", malRunningZeroTotal.progressSummaryText)

        val malRunningWithTotals = SyncJobReadiness.malUiState(
            com.lx.tracklist.data.remote.mal.MalSyncProgress(
                isRunning = true,
                completedCount = 12,
                totalCount = 40,
                updatedCount = 5,
                failedCount = 1
            ),
            isConfigured = true,
            isConnected = true
        )
        assertEquals("12 / 40 • 5 updated • 1 failed", malRunningWithTotals.progressSummaryText)
        assertEquals(0.3f, malRunningWithTotals.progressFraction, 0.001f)

        val malError = SyncJobReadiness.malUiState(
            com.lx.tracklist.data.remote.mal.MalSyncProgress(errorMessage = "Token expired"),
            isConfigured = true,
            isConnected = true
        )
        assertEquals(SyncJobBadgeState.ERROR, malError.badge)

        // 2. Resolve IDs uses indeterminate message until total > 0 (never "0/0") and "linked" verb once known
        val resolvePreparing = SyncJobReadiness.resolveIdsUiState(
            TachiyomiResolveProgress(isRunning = true, totalCount = 0)
        )
        assertEquals(SyncJobBadgeState.RESOLVING, resolvePreparing.badge)
        assertEquals("Preparing...", resolvePreparing.progressSummaryText)

        val resolveActive = SyncJobReadiness.resolveIdsUiState(
            TachiyomiResolveProgress(
                isRunning = true,
                completedCount = 3,
                totalCount = 10,
                resolvedCount = 2,
                skippedCount = 1,
                failedCount = 0
            )
        )
        assertEquals("3 / 10 • 2 linked • 0 failed", resolveActive.progressSummaryText)

        // 3. Partial failures with updated items stay READY (not ERROR), while total failure reports ERROR
        val jikanPartial = SyncJobReadiness.jikanUiState(
            JikanSyncProgress(isCompleted = true, totalCount = 10, updatedCount = 8, failedCount = 2, lastErrorMessage = "404")
        )
        assertEquals(SyncJobBadgeState.READY, jikanPartial.badge)

        val gameTotalFailure = SyncJobReadiness.gameUiState(
            GameSyncProgress(isCompleted = true, totalCount = 4, updatedCount = 0, failedCount = 4, lastErrorMessage = "HTTP 500"),
            isIgdbConfigured = true,
            isRawgConfigured = false
        )
        assertEquals(SyncJobBadgeState.ERROR, gameTotalFailure.badge)

        val bookEmptyInfo = SyncJobReadiness.bookUiState(
            BookSyncProgress(isCompleted = true, totalCount = 0, lastErrorMessage = "No eligible book or novel entries found to sync.")
        )
        assertEquals(SyncJobBadgeState.READY, bookEmptyInfo.badge)

        val musicIdle = SyncJobReadiness.musicUiState(MusicSyncProgress())
        val tmdbIdleNoKey = SyncJobReadiness.tmdbUiState(TmdbSyncProgress(), isTmdbConfigured = false)
        assertEquals(SyncJobBadgeState.READY, musicIdle.badge)
        assertEquals(SyncJobBadgeState.KEY_NEEDED, tmdbIdleNoKey.badge)
        assertEquals(SyncJobReadiness.MISSING_KEY_HINT, tmdbIdleNoKey.warningHint)
    }

    @Test
    fun `JOB-03 formats SyncResult relative age, updated-failed counts, and fatal errors onto cards`() {
        val now = 1_800_000_000_000L
        val fiveMinAgo = now - 5L * 60_000L

        val partialResult = SyncResult(
            finishedAt = fiveMinAgo,
            updated = 12,
            failed = 1,
            skipped = 0,
            message = null,
            isError = false
        )
        assertEquals(
            "Last run 5 min ago • 12 updated • 1 failed",
            SyncJobReadiness.formatLastRunSummary(partialResult, now = now)
        )

        val tmdbState = SyncJobReadiness.tmdbUiState(
            progress = TmdbSyncProgress(isRunning = false, isCompleted = true),
            isTmdbConfigured = true,
            lastResult = partialResult,
            now = now
        )
        assertEquals(SyncJobBadgeState.READY, tmdbState.badge)
        assertEquals("Last run 5 min ago • 12 updated • 1 failed", tmdbState.lastRunSummary)
        assertEquals(null, tmdbState.errorMessage)

        val noWorkResult = SyncJobReadiness.buildSyncResult(
            updated = 0,
            failed = 0,
            total = 0,
            emptyOrInfoMessage = "No game entries need syncing.",
            finishedAt = now - 20_000L
        )
        val gameNoWork = SyncJobReadiness.gameUiState(
            progress = GameSyncProgress(isCompleted = true),
            isIgdbConfigured = true,
            isRawgConfigured = false,
            lastResult = noWorkResult,
            now = now
        )
        assertEquals(SyncJobBadgeState.READY, gameNoWork.badge)
        assertEquals("Last run just now • No game entries need syncing.", gameNoWork.lastRunSummary)

        val fatalResult = SyncJobReadiness.buildSyncResult(
            updated = 0,
            failed = 4,
            total = 4,
            lastError = "HTTP 429 rate limited",
            finishedAt = fiveMinAgo
        )
        assertTrue(fatalResult.isError)
        val musicFailed = SyncJobReadiness.musicUiState(
            progress = MusicSyncProgress(isCompleted = true, failedCount = 4, totalCount = 4, lastErrorMessage = "HTTP 429 rate limited"),
            lastResult = fatalResult,
            now = now
        )
        assertEquals(SyncJobBadgeState.ERROR, musicFailed.badge)
        assertEquals("HTTP 429 rate limited", musicFailed.errorMessage)
        assertEquals(null, musicFailed.lastRunSummary)

        val resolvedResult = SyncJobReadiness.buildSyncResult(
            updated = 7,
            failed = 1,
            skipped = 3,
            total = 11,
            finishedAt = now - 2L * 3_600_000L
        )
        val resolveState = SyncJobReadiness.resolveIdsUiState(
            progress = TachiyomiResolveProgress(isCompleted = true, lastReportPath = "/LXTrackList/data/report.json"),
            lastResult = resolvedResult,
            now = now
        )
        assertEquals(
            "Last run 2 h ago • 7 linked • 1 failed • 3 skipped\nLast Report: /LXTrackList/data/report.json",
            resolveState.lastRunSummary
        )
    }
}
