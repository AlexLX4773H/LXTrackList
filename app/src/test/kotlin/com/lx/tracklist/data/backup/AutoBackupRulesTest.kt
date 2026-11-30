package com.lx.tracklist.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.time.ZoneId

class AutoBackupRulesTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `never backed up is always due`() {
        AutoBackupInterval.entries.forEach { interval ->
            assertTrue(AutoBackupRules.isBackupDue(0L, at(2026, 11, 30, 10), interval, zone))
        }
    }

    @Test
    fun `daily is due on the next calendar day even if less than 24 hours passed`() {
        val last = at(2026, 11, 30, 23)
        assertFalse(AutoBackupRules.isBackupDue(last, at(2026, 11, 30, 23, 59), AutoBackupInterval.DAILY, zone))
        assertTrue(AutoBackupRules.isBackupDue(last, at(2026, 12, 1, 8), AutoBackupInterval.DAILY, zone))
    }

    @Test
    fun `every two days and weekly count calendar days`() {
        val last = at(2026, 11, 30, 9)
        assertFalse(AutoBackupRules.isBackupDue(last, at(2026, 12, 1, 22), AutoBackupInterval.EVERY_2_DAYS, zone))
        assertTrue(AutoBackupRules.isBackupDue(last, at(2026, 12, 2, 0, 5), AutoBackupInterval.EVERY_2_DAYS, zone))
        assertFalse(AutoBackupRules.isBackupDue(last, at(2026, 12, 6, 23), AutoBackupInterval.WEEKLY, zone))
        assertTrue(AutoBackupRules.isBackupDue(last, at(2026, 12, 7, 1), AutoBackupInterval.WEEKLY, zone))
    }

    @Test
    fun `clock set backwards is not due`() {
        assertFalse(AutoBackupRules.isBackupDue(at(2026, 11, 30, 9), at(2026, 11, 20, 9), AutoBackupInterval.DAILY, zone))
    }

    @Test
    fun `a recent failure delays the next attempt by an hour`() {
        val now = at(2026, 12, 1, 10)
        val last = at(2026, 11, 29, 10)
        assertFalse(AutoBackupRules.shouldAttempt(false, last, 0L, now, AutoBackupInterval.DAILY, zone))
        assertTrue(AutoBackupRules.shouldAttempt(true, last, 0L, now, AutoBackupInterval.DAILY, zone))
        assertFalse(AutoBackupRules.shouldAttempt(true, last, now - 10 * 60_000L, now, AutoBackupInterval.DAILY, zone))
        assertTrue(AutoBackupRules.shouldAttempt(true, last, now - 61 * 60_000L, now, AutoBackupInterval.DAILY, zone))
        assertFalse(AutoBackupRules.shouldAttempt(true, now - 60_000L, 0L, now, AutoBackupInterval.DAILY, zone))
    }

    @Test
    fun `file names start with the timestamp and carry profile id, safe name and encryption flag`() {
        val ts = at(2026, 11, 30, 10, 15)
        assertEquals(
            "LX_AutoBackup_20261130_101500_P1_Main-Profile.json",
            AutoBackupRules.buildBackupFileName(ts, 1L, "Main Profile", encrypted = false, zone = zone)
        )
        assertEquals(
            "LX_AutoBackup_20261130_101500_P2_Kids_Encrypted.json",
            AutoBackupRules.buildBackupFileName(ts, 2L, "Kids", encrypted = true, zone = zone)
        )
        assertEquals("Anime-Manga", AutoBackupRules.sanitizeProfileName("  Anime / Manga 🎌 "))
        assertEquals("アニメ", AutoBackupRules.sanitizeProfileName("アニメ"))
        assertEquals("Profile", AutoBackupRules.sanitizeProfileName("🎌🎌"))
        assertEquals(40, AutoBackupRules.sanitizeProfileName("x".repeat(80)).length)
    }

    @Test
    fun `pruning keeps the newest backups per profile and leaves other files alone`() {
        val dir = Files.createTempDirectory("auto_backup_prune_test").toFile()
        try {
            val profileOne = (1..9).map { day ->
                val name = if (day == 9) "Renamed" else "Main"
                File(dir, AutoBackupRules.buildBackupFileName(at(2026, 11, day, 9), 1L, name, false, zone))
                    .apply { writeText("{}") }
            }
            val profileTwo = (1..3).map { day ->
                File(dir, AutoBackupRules.buildBackupFileName(at(2026, 11, day, 9), 2L, "Kids", true, zone))
                    .apply { writeText("{}") }
            }
            val profileEleven = File(dir, AutoBackupRules.buildBackupFileName(at(2026, 11, 1, 9), 11L, "Other", false, zone))
                .apply { writeText("{}") }
            val manualExport = File(dir, "LX_Track_List_Backup_20261101_090000.json").apply { writeText("{}") }
            val snapshot = File(dir, "LX_AutoSnapshot_20261101_090000_000.json").apply { writeText("{}") }

            val deleted = AutoBackupRules.pruneProfileBackups(dir, profileId = 1L, keep = 7)

            assertEquals(profileOne.take(2).map { it.name }.toSet(), deleted.map { it.name }.toSet())
            assertEquals(profileOne.drop(2).map { it.name }, AutoBackupRules.listProfileBackups(dir, 1L).map { it.name }.reversed())
            assertTrue(profileTwo.all { it.exists() })
            assertTrue(profileEleven.exists())
            assertTrue(manualExport.exists())
            assertTrue(snapshot.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `leftover temp files are removed`() {
        val dir = Files.createTempDirectory("auto_backup_tmp_test").toFile()
        try {
            val tmp = File(dir, "LX_AutoBackup_20261130_101500_P1_Main.json.tmp").apply { writeText("{") }
            val other = File(dir, "notes.tmp").apply { writeText("x") }
            AutoBackupRules.deleteLeftoverTempFiles(dir)
            assertFalse(tmp.exists())
            assertTrue(other.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
