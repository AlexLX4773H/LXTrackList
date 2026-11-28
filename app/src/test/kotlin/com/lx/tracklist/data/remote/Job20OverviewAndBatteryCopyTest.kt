package com.lx.tracklist.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for JOB-20 overview copy, complete provider list, single-mode battery badge,
 * and active-service copy wording.
 */
class Job20OverviewAndBatteryCopyTest {

    @Test
    fun overviewTitleMatchesSectionAndListsAllSupportedSources() {
        assertEquals("External Sync Jobs", SyncJobReadiness.SYNC_OVERVIEW_TITLE)
        val desc = SyncJobReadiness.SYNC_OVERVIEW_DESCRIPTION
        assertTrue(desc.contains("Kitsu"))
        assertTrue(desc.contains("SteamGridDB"))
        assertTrue(desc.contains("Cover Art Archive"))
        assertTrue(desc.contains("MyAnimeList"))
        assertTrue(desc.contains("TMDB"))
        assertTrue(desc.contains("IGDB"))
        assertTrue(desc.contains("RAWG"))
    }

    @Test
    fun batteryModeBadgeShowsExactlyOneStateAndActiveSentenceOnlyWhileRunning() {
        assertEquals(BatteryMode.UNRESTRICTED, SyncJobReadiness.resolveBatteryMode(true, false))
        assertEquals(BatteryMode.RESTRICTED, SyncJobReadiness.resolveBatteryMode(false, true))
        assertEquals(BatteryMode.OPTIMIZED, SyncJobReadiness.resolveBatteryMode(false, false))

        assertEquals("UNRESTRICTED", BatteryMode.UNRESTRICTED.badgeLabel)
        assertEquals("OPTIMIZED", BatteryMode.OPTIMIZED.badgeLabel)
        assertEquals("RESTRICTED", BatteryMode.RESTRICTED.badgeLabel)

        val idleUnrestrictedCopy = SyncJobReadiness.formatBatteryCardCopy(BatteryMode.UNRESTRICTED, isAnyJobRunning = false)
        assertFalse(idleUnrestrictedCopy.contains("are active", ignoreCase = true))

        val runningUnrestrictedCopy = SyncJobReadiness.formatBatteryCardCopy(BatteryMode.UNRESTRICTED, isAnyJobRunning = true)
        assertTrue(runningUnrestrictedCopy.contains("are active", ignoreCase = true))
    }
}
