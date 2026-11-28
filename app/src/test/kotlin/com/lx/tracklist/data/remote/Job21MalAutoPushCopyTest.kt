package com.lx.tracklist.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for JOB-21 MAL auto-push status copy binding.
 */
class Job21MalAutoPushCopyTest {

    @Test
    fun malMenuAndCardReflectAutoPushSetting() {
        val enabledSub = SyncJobReadiness.formatMalMenuSubtitle(
            isConnected = true,
            username = "alex",
            isAutoPushEnabled = true
        )
        assertTrue(enabledSub.contains("Auto-push active"))

        val disabledSub = SyncJobReadiness.formatMalMenuSubtitle(
            isConnected = true,
            username = "alex",
            isAutoPushEnabled = false
        )
        assertFalse(disabledSub.contains("Auto-push active"))
        assertTrue(disabledSub.contains("Auto-push off"))

        val cardNoteDisabledWithHistory = SyncJobReadiness.formatMalCardSyncNote(
            lastSyncFormatted = "5m ago",
            isAutoPushEnabled = false
        )
        assertTrue(cardNoteDisabledWithHistory.contains("Auto-push off"))
        assertTrue(cardNoteDisabledWithHistory.contains("5m ago"))
        assertFalse(cardNoteDisabledWithHistory.contains("active"))

        val cardNoteEnabled = SyncJobReadiness.formatMalCardSyncNote(
            lastSyncFormatted = null,
            isAutoPushEnabled = true
        )
        assertTrue(cardNoteEnabled.contains("Live auto-sync active"))
    }
}
