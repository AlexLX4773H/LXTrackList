package com.lx.tracklist.data.importer.jellyfin

import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class JellyfinBackupReaderTest {

    private fun backup() = JellyfinBackupReader.read(JellyfinFixture.zipBytes())

    @Test
    fun `detects jellyfin zip and rejects other zips`() {
        assertTrue(JellyfinBackupReader.isJellyfinBackup(JellyfinFixture.zipBytes()))
        assertFalse(JellyfinBackupReader.isJellyfinBackup(JellyfinFixture.notJellyfinZip()))
        assertFalse(JellyfinBackupReader.isJellyfinBackup("title\nA".toByteArray()))
    }

    @Test
    fun `reads users libraries and target types`() {
        val b = backup()
        assertEquals("12.4.0.0", b.serverVersion)
        assertEquals(listOf("alice", "bob", "empty"), b.users.map { it.name })
        assertEquals(listOf("Books", "Broken", "Cartoons JP", "Films", "Shows", "Songs"), b.libraries.map { it.name })
        val t = b.libraries.associate { it.name to it.targetType }
        assertEquals(MediaType.ANIME, t["Cartoons JP"])
        assertEquals(MediaType.SHOW, t["Shows"])
        assertEquals(MediaType.MOVIE, t["Films"])
        assertEquals(MediaType.MUSIC, t["Songs"])
        assertNull(t["Books"])
        assertNull(t["Broken"])
    }

    @Test
    fun `drops virtual items extras and albums and maps items to libraries across physical folders`() {
        val b = backup()
        val names = b.items.values.map { it.name }
        assertFalse("Ghost" in names)
        assertFalse("Making Of" in names)
        assertFalse("First Light" in names)
        assertEquals(3, b.items.values.count { it.kind == JellyfinItemKind.MOVIE })
        assertEquals("Shows", b.libraryOf(b.items.values.first { it.name == "Old Show" })!!.name)
        assertEquals("Shows", b.libraryOf(b.items.values.first { it.name == "Space Trip" })!!.name)
        assertEquals("Cartoons JP", b.libraryOf(b.items.values.first { it.name == "Kaiju E1" })!!.name)
    }

    @Test
    fun `merges duplicate user data rows and ignores placeholder`() {
        val b = backup()
        val alice = b.users.first { it.name == "alice" }.id
        val alpha = b.items.values.first { it.name == "Alpha" }.id
        val ud = b.userData.getValue(alice).getValue(alpha)
        assertTrue(ud.played)
        assertTrue(ud.isFavorite)
        assertEquals(Instant.parse("2026-05-01T10:00:00Z").toEpochMilli(), ud.lastPlayedDate)
        assertEquals(13, b.watchedItemCount(alice))
        assertEquals(1, b.watchedItemCount(b.users.first { it.name == "bob" }.id))
        assertEquals(0, b.watchedItemCount(b.users.first { it.name == "empty" }.id))
    }

    @Test
    fun `keeps only whitelisted providers and parses fields`() {
        val b = backup()
        val alpha = b.items.values.first { it.name == "Alpha" }
        assertEquals(mapOf("Tmdb" to "101"), b.providers[alpha.id])
        assertEquals(listOf("Drama", "Comedy"), alpha.genres)
        assertEquals(listOf("Studio A"), alpha.studios)
        assertEquals(Instant.parse("2026-01-02T03:04:05.1234567Z").toEpochMilli(), alpha.dateCreated)
        assertEquals(72_000_000_000L, alpha.runTimeTicks)
        assertEquals("Continuing", b.items.values.first { it.name == "Kaiju Days" }.seriesStatus)
    }

    @Test
    fun `reads the same backup from a file via the zip directory`() {
        val dir = java.nio.file.Files.createTempDirectory("jf-reader").toFile()
        try {
            val jellyfin = java.io.File(dir, "jellyfin-backup.zip").apply { writeBytes(JellyfinFixture.zipBytes()) }
            val other = java.io.File(dir, "other.zip").apply { writeBytes(JellyfinFixture.notJellyfinZip()) }
            val csv = java.io.File(dir, "list.csv").apply { writeText("title\nA") }
            assertTrue(JellyfinBackupReader.isJellyfinBackup(jellyfin))
            assertFalse(JellyfinBackupReader.isJellyfinBackup(other))
            assertFalse(JellyfinBackupReader.isJellyfinBackup(csv))
            assertEquals(backup(), JellyfinBackupReader.read(jellyfin))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `read rejects non jellyfin zip`() {
        JellyfinBackupReader.read(JellyfinFixture.notJellyfinZip())
    }
}
