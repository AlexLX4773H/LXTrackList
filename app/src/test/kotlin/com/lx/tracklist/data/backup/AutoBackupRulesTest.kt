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
    fun `file names start with the full profile name and carry timestamp, profile id and encryption flag`() {
        val ts = at(2026, 11, 30, 10, 15)
        assertEquals(
            "LX_AutoBackup_Main Profile_20261130_101500_P1.json",
            AutoBackupRules.buildBackupFileName(ts, 1L, "Main Profile", encrypted = false, zone = zone)
        )
        assertEquals(
            "LX_AutoBackup_Kids Anime List_20261130_101500_P2_Encrypted.json",
            AutoBackupRules.buildBackupFileName(ts, 2L, "Kids Anime List", encrypted = true, zone = zone)
        )
    }

    @Test
    fun `profile names are kept in full and only characters a file name cannot hold are replaced`() {
        assertEquals("Main Profile", AutoBackupRules.fileSafeProfileName("Main Profile"))
        assertEquals("Anime - Manga 🎌", AutoBackupRules.fileSafeProfileName("  Anime / Manga 🎌 "))
        assertEquals("a-b-c-d-e-f-g-h-i", AutoBackupRules.fileSafeProfileName("a:b*c?d\"e<f>g|h\\i"))
        assertEquals("Tab Name", AutoBackupRules.fileSafeProfileName("Tab\tName\n"))
        assertEquals("Dots", AutoBackupRules.fileSafeProfileName("Dots..."))
        assertEquals("アニメ", AutoBackupRules.fileSafeProfileName("アニメ"))
        assertEquals("🎌🎌", AutoBackupRules.fileSafeProfileName("🎌🎌"))
        assertEquals("Profile", AutoBackupRules.fileSafeProfileName(""))
        assertEquals("Profile", AutoBackupRules.fileSafeProfileName("  ///  "))
        assertEquals("x".repeat(80), AutoBackupRules.fileSafeProfileName("x".repeat(80)))
    }

    @Test
    fun `very long profile names are cut between whole characters to fit a file name`() {
        val emoji = AutoBackupRules.fileSafeProfileName("🎌".repeat(60))
        assertTrue(emoji.toByteArray(Charsets.UTF_8).size <= 150)
        assertEquals("🎌".repeat(37), emoji)

        val japanese = AutoBackupRules.fileSafeProfileName("あ".repeat(100))
        assertEquals("あ".repeat(50), japanese)
    }

    @Test
    fun `pruning handles old and new file names together and is not fooled by ids inside profile names`() {
        val dir = Files.createTempDirectory("auto_backup_mixed_prune_test").toFile()
        try {
            val legacy = (1..2).map { day ->
                File(dir, "LX_AutoBackup_2026110${day}_090000_P1_Main.json").apply { writeText("{}") }
            }
            val current = (3..5).map { day ->
                File(dir, AutoBackupRules.buildBackupFileName(at(2026, 11, day, 9), 1L, "Main", false, zone))
                    .apply { writeText("{}") }
            }
            // Profile 2's name looks like an old-format profile 1 stamp; it must still count as profile 2.
            val tricky = File(
                dir,
                AutoBackupRules.buildBackupFileName(at(2026, 11, 1, 9), 2L, "20261101_090000_P1_x", false, zone)
            ).apply { writeText("{}") }

            assertEquals(
                (current.reversed() + legacy.reversed()).map { it.name },
                AutoBackupRules.listProfileBackups(dir, 1L).map { it.name }
            )
            assertEquals(listOf(tricky.name), AutoBackupRules.listProfileBackups(dir, 2L).map { it.name })

            val deleted = AutoBackupRules.pruneProfileBackups(dir, profileId = 1L, keep = 3)

            assertEquals(legacy.map { it.name }.toSet(), deleted.map { it.name }.toSet())
            assertTrue(current.all { it.exists() })
            assertTrue(tricky.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `moving backups to a new folder moves only automatic backups and skips name clashes`() {
        val root = Files.createTempDirectory("auto_backup_move_test").toFile()
        try {
            val from = File(root, "output/autobackup").apply { mkdirs() }
            val to = File(root, "autobackup").apply { mkdirs() }
            val legacy = File(from, "LX_AutoBackup_20261101_090000_P1_Main.json").apply { writeText("old") }
            val current = File(from, AutoBackupRules.buildBackupFileName(at(2026, 11, 2, 9), 2L, "Kids", true, zone))
                .apply { writeText("new") }
            val clash = File(from, "LX_AutoBackup_20261103_090000_P1_Main.json").apply { writeText("from") }
            File(to, clash.name).writeText("to")
            val notes = File(from, "notes.txt").apply { writeText("keep") }

            val moved = AutoBackupRules.moveBackups(from, to)

            assertEquals(setOf(legacy.name, current.name), moved.map { it.name }.toSet())
            assertTrue(moved.all { it.parentFile == to && it.exists() })
            assertEquals("old", File(to, legacy.name).readText())
            assertFalse(legacy.exists())
            assertFalse(current.exists())
            assertEquals("to", File(to, clash.name).readText())
            assertTrue(clash.exists())
            assertTrue(notes.exists())
            assertTrue(from.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `moving every backup out removes the emptied old folder`() {
        val root = Files.createTempDirectory("auto_backup_move_empty_test").toFile()
        try {
            val from = File(root, "output/autobackup").apply { mkdirs() }
            val to = File(root, "autobackup")
            File(from, "LX_AutoBackup_20261101_090000_P1_Main.json").writeText("{}")
            File(from, "LX_AutoBackup_20261101_090000_P1_Main.json.tmp").writeText("{")

            val moved = AutoBackupRules.moveBackups(from, to)

            assertEquals(1, moved.size)
            assertTrue(File(to, "LX_AutoBackup_20261101_090000_P1_Main.json").exists())
            assertFalse(from.exists())
            assertTrue(AutoBackupRules.moveBackups(from, to).isEmpty())
        } finally {
            root.deleteRecursively()
        }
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
