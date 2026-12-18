package com.lx.tracklist.data.local

import com.lx.tracklist.data.backup.AutoBackupRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ManualExportFileNameTest {

    @Test
    fun `manual export file name includes cleaned profile name, stamp, and optional encrypted suffix`() {
        assertEquals(
            "LX_Track_List_Backup_Main Profile_20261218_101500.json",
            StorageHelper.buildManualExportFileName(
                profileName = "Main Profile",
                stamp = "20261218_101500",
                encrypted = false
            )
        )

        assertEquals(
            "LX_Track_List_Backup_Anime - Manga_20261218_101500.json",
            StorageHelper.buildManualExportFileName(
                profileName = "Anime / Manga",
                stamp = "20261218_101500",
                encrypted = false
            )
        )

        assertEquals(
            "LX_Track_List_Backup_Main Profile_20261218_101500_Encrypted.json",
            StorageHelper.buildManualExportFileName(
                profileName = "Main Profile",
                stamp = "20261218_101500",
                encrypted = true
            )
        )

        assertEquals(
            "LX_Track_List_Backup_${AutoBackupRules.FALLBACK_PROFILE_NAME}_20261218_101500.json",
            StorageHelper.buildManualExportFileName(
                profileName = "   ",
                stamp = "20261218_101500",
                encrypted = false
            )
        )
    }

    @Test
    fun `manual export stamp formats yyyyMMdd_HHmmss and does not match auto backup patterns`() {
        val stamp = StorageHelper.manualExportStamp(1_700_000_000_000L)
        assertTrue("Expected yyyyMMdd_HHmmss stamp, got $stamp", Regex("""^\d{8}_\d{6}$""").matches(stamp))

        val dir = Files.createTempDirectory("manual_export_pattern_test").toFile()
        try {
            val manualFile = File(
                dir,
                StorageHelper.buildManualExportFileName("Main Profile", stamp, encrypted = false)
            ).apply { writeText("{}") }
            val manualEncrypted = File(
                dir,
                StorageHelper.buildManualExportFileName("Anime / Manga", stamp, encrypted = true)
            ).apply { writeText("{}") }

            assertTrue(AutoBackupRules.listProfileBackups(dir, 1L).isEmpty())
            assertTrue(AutoBackupRules.pruneProfileBackups(dir, 1L, keep = 1).isEmpty())
            assertTrue(manualFile.exists())
            assertTrue(manualEncrypted.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
