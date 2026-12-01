package com.lx.tracklist.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Imp13BackupSnapshotFolderTest {

    private val nameWithStamp = Regex("""^LX_PreImport_(.+)_\d{8}_\d{6}_\d{3}(_Encrypted)?\.json$""")

    @Test
    fun `writeSnapshotAndPrune creates backup directory and keeps only latest 5 snapshots`() {
        val tempRoot = Files.createTempDirectory("imp13_snapshot_test").toFile()
        try {
            val backupDir = File(tempRoot, "backup")
            val createdNames = mutableListOf<String>()

            for (i in 1..7) {
                val file = StorageHelper.writeSnapshotAndPrune(
                    backupDir = backupDir,
                    jsonContent = "{\"version\":2,\"snapshot\":$i}",
                    profileName = "Main",
                    encrypted = false,
                    timestampMillis = 1_700_000_000_000L + (i * 1_000L),
                    maxSnapshots = 5
                )
                createdNames.add(file.name)
                assertTrue(file.exists())
            }

            val remaining = backupDir.listFiles()?.map { it.name }?.sorted().orEmpty()
            assertEquals(5, remaining.size)
            // First 2 oldest snapshots should be pruned; latest 5 kept
            assertEquals(createdNames.drop(2).sorted(), remaining)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `snapshot names carry the full profile name and the encryption flag`() {
        val tempRoot = Files.createTempDirectory("imp13_snapshot_name_test").toFile()
        try {
            val plain = StorageHelper.writeSnapshotAndPrune(
                backupDir = tempRoot,
                jsonContent = "{}",
                profileName = "Main Profile",
                encrypted = false,
                timestampMillis = 1_700_000_000_000L
            )
            val encrypted = StorageHelper.writeSnapshotAndPrune(
                backupDir = tempRoot,
                jsonContent = "{}",
                profileName = "Kids / Anime",
                encrypted = true,
                timestampMillis = 1_700_000_001_000L
            )

            val plainMatch = nameWithStamp.matchEntire(plain.name)
            assertTrue(plain.name, plainMatch != null)
            assertEquals("Main Profile", plainMatch!!.groupValues[1])
            assertEquals("", plainMatch.groupValues[2])

            val encryptedMatch = nameWithStamp.matchEntire(encrypted.name)
            assertTrue(encrypted.name, encryptedMatch != null)
            assertEquals("Kids - Anime", encryptedMatch!!.groupValues[1])
            assertEquals("_Encrypted", encryptedMatch.groupValues[2])
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `pruning goes by the time in the name, not by the profile name`() {
        val tempRoot = Files.createTempDirectory("imp13_snapshot_order_test").toFile()
        try {
            val zeta = StorageHelper.writeSnapshotAndPrune(tempRoot, "{}", "Zeta", false, 1_700_000_001_000L, 2)
            val alpha = StorageHelper.writeSnapshotAndPrune(tempRoot, "{}", "Alpha", false, 1_700_000_002_000L, 2)
            val mid = StorageHelper.writeSnapshotAndPrune(tempRoot, "{}", "Mid", false, 1_700_000_003_000L, 2)

            assertEquals(setOf(alpha.name, mid.name), tempRoot.listFiles()!!.map { it.name }.toSet())
            assertTrue(!zeta.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `old LX_AutoSnapshot files count toward the limit and are pruned oldest first`() {
        val tempRoot = Files.createTempDirectory("imp13_snapshot_legacy_test").toFile()
        try {
            val legacy = listOf("20230101", "20230102", "20230103").map { day ->
                File(tempRoot, "LX_AutoSnapshot_${day}_000000_000.json").apply { writeText("{}") }
            }
            val unrelated = File(tempRoot, "notes.json").apply { writeText("{}") }

            val created = (1..3).map { i ->
                StorageHelper.writeSnapshotAndPrune(tempRoot, "{}", "Main", false, 1_700_000_000_000L + i * 1_000L, 4)
            }

            assertTrue(created.all { it.exists() })
            assertTrue(!legacy[0].exists())
            assertTrue(!legacy[1].exists())
            assertTrue(legacy[2].exists())
            assertTrue(unrelated.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
