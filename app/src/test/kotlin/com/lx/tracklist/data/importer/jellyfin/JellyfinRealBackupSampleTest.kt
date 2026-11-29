package com.lx.tracklist.data.importer.jellyfin

import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Opt-in check against a real Jellyfin backup in `data/input/` (git-ignored, never committed).
 * Skipped when no `jellyfin-backup-*.zip` is present. Expected values come from the design spec's
 * sample table for user `lx`.
 */
class JellyfinRealBackupSampleTest {

    private fun sampleFile(): File? = listOf(File("../data/input"), File("data/input"))
        .firstOrNull { it.isDirectory }
        ?.listFiles { f -> f.isFile && f.name.startsWith("jellyfin-backup-") && f.name.endsWith(".zip") }
        ?.minByOrNull { it.name }

    @Test
    fun `real sample backup matches the spec inventory for user lx`() {
        val file = sampleFile()
        assumeTrue("No Jellyfin sample backup in data/input", file != null)

        val b = JellyfinBackupReader.read(file!!.readBytes())
        assertEquals(setOf("alex", "lx", "inju", "guest_1", "guest_2", "Mine"), b.users.map { it.name }.toSet())
        val lx = b.users.first { it.name == "lx" }.id
        assertEquals(131, b.watchedItemCount(lx))

        val targets = b.libraries.associate { it.name to it.targetType }
        listOf("Anime 0", "Anime 1", "Anime 2", "Anime U2").forEach { assertEquals(it, MediaType.ANIME, targets[it]) }
        listOf("Shows English", "Comedy").forEach { assertEquals(it, MediaType.SHOW, targets[it]) }
        listOf("Movies English", "Movies Hindi", "Movies Malayalam").forEach { assertEquals(it, MediaType.MOVIE, targets[it]) }
        assertEquals(MediaType.MUSIC, targets["Music Lossless"])

        val built = JellyfinEntryBuilder.buildEntries(b, lx)
        val expected = mapOf(
            "Anime 0" to Triple(0, 7, 26), "Anime 1" to Triple(2, 2, 72), "Anime 2" to Triple(0, 1, 1),
            "Anime U2" to Triple(0, 4, 11), "Shows English" to Triple(0, 2, 10), "Comedy" to Triple(0, 0, 2),
            "Movies English" to Triple(16, 3, 696), "Movies Hindi" to Triple(0, 0, 20),
            "Movies Malayalam" to Triple(0, 1, 7), "Music Lossless" to Triple(0, 0, 33)
        )
        val actual = b.libraries.filter { it.targetType != null }.associate { lib ->
            val entries = built[lib.id].orEmpty()
            lib.name to Triple(
                entries.count { it.status == MediaStatus.COMPLETED },
                entries.count { it.status == MediaStatus.WATCHING },
                entries.size
            )
        }
        assertEquals(expected, actual)
        assertEquals(878, built.values.sumOf { it.size })
    }
}
