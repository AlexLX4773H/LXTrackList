package com.lx.tracklist.ui

import com.lx.tracklist.data.remote.SyncJobBadgeState
import com.lx.tracklist.data.remote.SyncJobReadiness
import com.lx.tracklist.data.remote.mal.MalSyncProgress
import com.lx.tracklist.ui.settings.ImportGuideCopy
import com.lx.tracklist.ui.settings.SettingsSubMenu
import com.lx.tracklist.ui.settings.resolveThemeSummaryBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests WRD-20 Settings vocabulary consistency across badges, sub-menus, MAL hints, and backup copy. */
class Wrd20SettingsVocabularyTest {

    @Test
    fun `theme summary badges match across settings menu and themes header`() {
        assertEquals("PRESET", resolveThemeSummaryBadge(hasCustomBg = false, isCustomTheme = false))
        assertEquals("CUSTOM", resolveThemeSummaryBadge(hasCustomBg = true, isCustomTheme = false))
        assertEquals("CUSTOM", resolveThemeSummaryBadge(hasCustomBg = false, isCustomTheme = true))
        assertEquals("CUSTOM", resolveThemeSummaryBadge(hasCustomBg = true, isCustomTheme = true))
    }

    @Test
    fun `mal readiness uses user-friendly missing client ID copy and JOB-01 badges`() {
        val unconfigured = SyncJobReadiness.malUiState(
            progress = MalSyncProgress(),
            isConfigured = false,
            isConnected = false
        )
        assertEquals(SyncJobBadgeState.KEY_NEEDED, unconfigured.badge)
        assertEquals("MyAnimeList login isn't available in this build (missing client ID).", unconfigured.warningHint)
        assertFalse(unconfigured.warningHint.orEmpty().contains("MAL_CLIENT_ID"))

        assertEquals("READY", SyncJobReadiness.malBadge(isRunning = false, isConfigured = true, isConnected = true).label)
        assertEquals("NOT LINKED", SyncJobReadiness.malBadge(isRunning = false, isConfigured = true, isConnected = false).label)
    }

    @Test
    fun `settings menu titles and backup guides use Backup & Restore, Import File, and About LX Track List`() {
        assertEquals("Backup & Restore", SettingsSubMenu.STORAGE.title)
        assertEquals("About LX Track List", SettingsSubMenu.ABOUT.title)
        assertEquals("Import File\u2026", ImportGuideCopy.PICK_FILE_BUTTON_LABEL)
        assertTrue(ImportGuideCopy.MAL_IMPORT_STEP.contains("Backup & Restore"))
        assertTrue(ImportGuideCopy.TACHIYOMI_IMPORT_STEP.contains("Backup & Restore"))
    }
}
