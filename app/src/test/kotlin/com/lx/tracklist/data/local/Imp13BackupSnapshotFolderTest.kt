package com.lx.tracklist.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Imp13BackupSnapshotFolderTest {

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
}
