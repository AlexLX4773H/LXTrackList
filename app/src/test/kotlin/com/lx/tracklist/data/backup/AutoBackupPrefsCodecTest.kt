package com.lx.tracklist.data.backup

import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.CUSTOM_FOLDER
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.ENABLED
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.INTERVAL
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.LAST_BACKUP_AT
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.LAST_ERROR
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.LAST_FAILURE_AT
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.LAST_FILE
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.MAX_BACKUPS
import com.lx.tracklist.data.backup.AutoBackupPrefsCodec.key
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Automatic backup settings are stored per profile; a profile without its own settings is Off. */
class AutoBackupPrefsCodecTest {

    @Test
    fun `each profile decodes its own settings`() {
        val all = mapOf(
            key(ENABLED, 1L) to true,
            key(INTERVAL, 1L) to AutoBackupInterval.WEEKLY.name,
            key(MAX_BACKUPS, 1L) to 3,
            key(CUSTOM_FOLDER, 1L) to "  /sdcard/Backups  ",
            key(LAST_BACKUP_AT, 1L) to 1_000L,
            key(ENABLED, 2L) to false,
            key(LAST_FAILURE_AT, 2L) to 500L,
            key(LAST_ERROR, 2L) to "disk full"
        )
        val decoded = AutoBackupPrefsCodec.decodeAll(all)

        assertEquals(
            AutoBackupSettings(
                enabled = true,
                interval = AutoBackupInterval.WEEKLY,
                maxBackups = 3,
                customFolderPath = "/sdcard/Backups",
                lastBackupAt = 1_000L
            ),
            decoded[1L]
        )
        val second = decoded.getValue(2L)
        assertFalse(second.enabled)
        assertEquals(500L, second.lastFailureAt)
        assertEquals("disk full", second.lastError)
        assertEquals(AutoBackupInterval.DAILY, second.interval)
    }

    @Test
    fun `the last backup file is remembered per profile`() {
        val decoded = AutoBackupPrefsCodec.decodeAll(
            mapOf(
                key(LAST_FILE, 1L) to "/storage/emulated/0/LXTrackList/autobackup/LX_AutoBackup_Main_20261201_001829_P1.json",
                key(LAST_FILE, 2L) to "  "
            )
        )
        assertEquals(
            "/storage/emulated/0/LXTrackList/autobackup/LX_AutoBackup_Main_20261201_001829_P1.json",
            decoded.getValue(1L).lastBackupFile
        )
        assertNull(decoded.getValue(2L).lastBackupFile)
        assertTrue(AutoBackupPrefsCodec.keysFor(1L).contains(key(LAST_FILE, 1L)))
    }

    @Test
    fun `a profile without settings is off`() {
        val state = AutoBackupState(profiles = AutoBackupPrefsCodec.decodeAll(mapOf(key(ENABLED, 1L) to true)))
        assertTrue(state.settingsFor(1L).enabled)
        assertFalse(state.settingsFor(2L).enabled)
        assertEquals(AutoBackupSettings(), state.settingsFor(2L))
    }

    @Test
    fun `out of range counts are clamped and blank folders ignored`() {
        val decoded = AutoBackupPrefsCodec.decodeAll(
            mapOf(key(MAX_BACKUPS, 4L) to 500, key(CUSTOM_FOLDER, 4L) to "   ", key(MAX_BACKUPS, 5L) to 0)
        )
        assertEquals(AutoBackupRules.MAX_BACKUPS_RANGE.last, decoded.getValue(4L).maxBackups)
        assertNull(decoded.getValue(4L).customFolderPath)
        assertEquals(AutoBackupRules.MAX_BACKUPS_RANGE.first, decoded.getValue(5L).maxBackups)
    }

    @Test
    fun `unrelated and legacy keys are not read as profile settings`() {
        val decoded = AutoBackupPrefsCodec.decodeAll(
            mapOf(ENABLED to true, "something_p1" to true, "enabled_px" to true, "enabled_1" to true)
        )
        assertTrue(decoded.isEmpty())
    }

    @Test
    fun `legacy app wide settings move to the active profile only`() {
        val legacy = mapOf(
            ENABLED to true,
            INTERVAL to AutoBackupInterval.EVERY_2_DAYS.name,
            MAX_BACKUPS to 10,
            LAST_BACKUP_AT to 42L,
            key(ENABLED, 3L) to false
        )
        val edits = AutoBackupPrefsCodec.legacyMigration(legacy, activeProfileId = 2L)

        assertEquals(true, edits[key(ENABLED, 2L)])
        assertEquals(AutoBackupInterval.EVERY_2_DAYS.name, edits[key(INTERVAL, 2L)])
        assertEquals(10, edits[key(MAX_BACKUPS, 2L)])
        assertEquals(42L, edits[key(LAST_BACKUP_AT, 2L)])
        listOf(ENABLED, INTERVAL, MAX_BACKUPS, LAST_BACKUP_AT).forEach { name ->
            assertTrue("$name removed", edits.containsKey(name) && edits[name] == null)
        }
        assertFalse(edits.containsKey(key(ENABLED, 3L)))

        val migrated = AutoBackupPrefsCodec.decodeAll(applyEdits(legacy, edits))
        assertTrue(migrated.getValue(2L).enabled)
        assertFalse(migrated.getValue(3L).enabled)
        assertFalse(AutoBackupState(profiles = migrated).settingsFor(1L).enabled)
    }

    @Test
    fun `migration does not overwrite settings the profile already has and is empty when nothing is legacy`() {
        val edits = AutoBackupPrefsCodec.legacyMigration(mapOf(ENABLED to true, key(ENABLED, 1L) to false), 1L)
        assertFalse(edits.containsKey(key(ENABLED, 1L)))
        assertTrue(edits.containsKey(ENABLED))

        assertTrue(AutoBackupPrefsCodec.legacyMigration(mapOf(key(ENABLED, 1L) to true), 1L).isEmpty())
    }

    @Test
    fun `keysFor lists every setting of one profile`() {
        val keys = AutoBackupPrefsCodec.keysFor(7L)
        assertEquals(AutoBackupPrefsCodec.SETTING_NAMES.size, keys.size)
        assertTrue(keys.all { it.endsWith("_p7") })
    }

    private fun applyEdits(all: Map<String, Any?>, edits: Map<String, Any?>): Map<String, Any?> {
        val result = all.toMutableMap()
        edits.forEach { (k, v) -> if (v == null) result.remove(k) else result[k] = v }
        return result
    }
}
