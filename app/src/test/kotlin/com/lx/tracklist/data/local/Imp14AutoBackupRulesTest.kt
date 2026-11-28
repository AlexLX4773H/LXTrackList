package com.lx.tracklist.data.local

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Imp14AutoBackupRulesTest {

    private fun resolveAppFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("app", relativePath)
        )
        return candidates.firstOrNull { it.exists() } ?: File(relativePath)
    }

    @Test
    fun `manifest and backup xml rules include database and prefs while excluding cover cache and MAL tokens`() {
        val manifest = resolveAppFile("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:allowBackup=\"true\""))
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""))
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))

        val backupRules = resolveAppFile("src/main/res/xml/backup_rules.xml").readText()
        assertTrue(backupRules.contains("domain=\"database\""))
        assertTrue(backupRules.contains("domain=\"sharedpref\""))
        assertTrue(backupRules.contains("path=\"cover_cache\""))
        assertTrue(backupRules.contains("path=\"backup\""))
        assertTrue(backupRules.contains("lx_mal_auth_secure_prefs.xml"))
        assertTrue(backupRules.contains("lx_mal_auth_prefs.xml"))

        val extractionRules = resolveAppFile("src/main/res/xml/data_extraction_rules.xml").readText()
        assertTrue(extractionRules.contains("<cloud-backup>"))
        assertTrue(extractionRules.contains("<device-transfer>"))
        assertTrue(extractionRules.contains("path=\"cover_cache\""))
        assertTrue(extractionRules.contains("lx_mal_auth_secure_prefs.xml"))
        assertTrue(extractionRules.contains("lx_mal_auth_prefs.xml"))

        val cacheMgr = resolveAppFile("src/main/kotlin/com/lx/tracklist/data/local/CoverCacheManager.kt").readText()
        assertTrue(cacheMgr.contains("context.noBackupFilesDir"))
        assertFalse(cacheMgr.contains("existingCacheDir(context): File =\n        File(context.filesDir"))
    }
}
