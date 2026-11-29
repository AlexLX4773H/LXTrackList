package com.lx.tracklist.ui.settings

import com.lx.tracklist.data.importer.jellyfin.JellyfinFixture
import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.local.StorageHelper
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.repository.ConflictStrategy
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class JellyfinImportRoutingTest {

    @Test
    fun `non jellyfin zip yields clear error and no entries`() {
        val r = SettingsViewModel.parseBytesWithContentSniffing(
            JellyfinFixture.notJellyfinZip(), "export.zip", importAsFavorites = false
        )
        assertTrue(r.entries.isEmpty())
        assertEquals(listOf("Not a supported backup file"), r.errors)

        val sniffed = SettingsViewModel.parseBytesWithContentSniffing(
            JellyfinFixture.notJellyfinZip(), "export.bin", importAsFavorites = false
        )
        assertTrue(sniffed.entries.isEmpty())
        assertEquals(listOf("Not a supported backup file"), sniffed.errors)
    }

    @Test
    fun `jellyfin zip produces preview and others do not`() {
        assertNotNull(SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.zipBytes()))
        assertNull(SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.notJellyfinZip()))
        assertNull(SettingsViewModel.readJellyfinPreviewOrNull("title\nA".toByteArray()))
    }

    @Test
    fun `confirm payload for jellyfin uses selection user id and switch`() {
        val jf = SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.zipBytes())!!
        val state = ImportPreviewState(
            sourceName = "b.zip",
            allEntries = emptyList(),
            categoryGroups = emptyList(),
            jellyfin = jf.copy(keepLibrariesAsSubCategories = true)
        )
        val (entries, subs) = SettingsViewModel.entriesAndSubCategoriesForImport(state, targetUserId = 7L)
        assertEquals(10, entries.size)
        assertTrue(entries.all { it.userId == 7L && it.id == 0L })
        assertEquals(4, subs.size)
        assertEquals(10, state.selectedCount)
        assertEquals(10, state.totalCount)
    }

    @Test
    fun `confirm payload for regular imports is unchanged`() {
        val anime = MediaEntry(id = 5L, title = "A", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)
        val movie = MediaEntry(id = 6L, title = "M", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED)
        val sub = SubCategory(categoryKey = "ANIME", name = "X")
        val state = ImportPreviewState(
            sourceName = "x.json",
            allEntries = listOf(anime, movie),
            categoryGroups = buildCategoryGroups(listOf(anime, movie)),
            selectedCategoryKeys = setOf("TYPE:ANIME"),
            subCategories = listOf(sub)
        )
        val (entries, subs) = SettingsViewModel.entriesAndSubCategoriesForImport(state, targetUserId = 7L)
        assertEquals(listOf("A"), entries.map { it.title })
        assertTrue(entries.all { it.userId == 7L && it.id == 0L })
        assertEquals(listOf(sub), subs)
        assertEquals(1, state.selectedCount)
    }

    @Test
    fun `storage helper lists zip as jellyfin backup`() {
        assertTrue(StorageHelper.isSupportedFormat("jellyfin-backup-1.zip"))
        assertEquals("Jellyfin Backup (.zip)", StorageHelper.detectType("jellyfin-backup-1.zip"))
        assertEquals("Tachiyomi (.tachibk)", StorageHelper.detectType("a.tachibk"))
    }

    /** MediaRepository over an in-memory DAO that supports the lookups importEntries/findExistingEntry use. */
    private fun fakeRepo(saved: MutableList<MediaEntry>): MediaRepository {
        val dao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAllEntriesByUserSync" -> saved.toList()
                "insert" -> {
                    val item = (args!![0] as MediaEntry).copy(id = (saved.size + 1).toLong())
                    saved.add(item)
                    item.id
                }
                "update" -> {
                    val item = args!![0] as MediaEntry
                    saved.replaceAll { if (it.id == item.id) item else it }
                    Unit
                }
                "findAllByExternalId" -> saved.filter {
                    it.externalId == args!![1] && it.externalSource.equals(args[2] as String, ignoreCase = true)
                }
                "findAllByAnyExternalId" -> saved.filter { it.externalId == args!![1] }
                "findByTitleAndType" -> saved.firstOrNull {
                    it.title.equals(args!![1] as String, ignoreCase = true) && it.mediaType == args[2]
                }
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    List::class.java -> emptyList<Any>()
                    else -> null
                }
            }
        } as MediaEntryDao
        return MediaRepository(dao = dao, userProfileDao = null)
    }

    private fun millis(iso: String) = java.time.Instant.parse(iso).toEpochMilli()

    @Test
    fun `merge import keeps existing statuses the jellyfin user never touched`() {
        val saved = mutableListOf(
            MediaEntry(
                id = 1L, userId = 1L, title = "Gamma", mediaType = MediaType.MOVIE,
                status = MediaStatus.COMPLETED, updatedAt = millis("2025-06-01T00:00:00Z")
            ),
            MediaEntry(
                id = 2L, userId = 1L, title = "Kaiju Days", mediaType = MediaType.ANIME,
                status = MediaStatus.ON_HOLD, currentEpisodes = 1, updatedAt = millis("2025-06-01T00:00:00Z")
            ),
            MediaEntry(
                id = 3L, userId = 1L, title = "Alpha", mediaType = MediaType.MOVIE,
                status = MediaStatus.PLAN_TO_WATCH, updatedAt = millis("2025-01-01T00:00:00Z")
            )
        )
        val repo = fakeRepo(saved)
        val jf = SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.zipBytes())!!
        val state = ImportPreviewState(sourceName = "b.zip", allEntries = emptyList(), categoryGroups = emptyList(), jellyfin = jf)
        val (entries, subs) = SettingsViewModel.entriesAndSubCategoriesForImport(state, targetUserId = 1L)
        runBlocking {
            repo.importEntries(entries = entries, strategy = ConflictStrategy.MERGE, targetUserId = 1L, importedSubCategories = subs)
        }
        assertEquals(MediaStatus.COMPLETED, saved.first { it.title == "Gamma" }.status)     // never played on Jellyfin
        assertEquals(MediaStatus.WATCHING, saved.first { it.title == "Kaiju Days" }.status) // newer Jellyfin activity wins
        assertEquals(MediaStatus.COMPLETED, saved.first { it.title == "Alpha" }.status)     // watched on Jellyfin after LX edit
    }

    @Test
    fun `different songs sharing a title are not merged`() {
        val saved = mutableListOf<MediaEntry>()
        val repo = fakeRepo(saved)
        fun track(album: String, artist: String) = MediaEntry(
            title = "Intro", mediaType = MediaType.MUSIC, status = MediaStatus.PLAN_TO_WATCH,
            creator = artist, movieSeriesName = album
        )
        runBlocking {
            val (inserted, _) = repo.importEntries(
                entries = listOf(track("Album A", "Band X"), track("Album B", "Band X"), track("Album A", "Other Artist")),
                strategy = ConflictStrategy.MERGE,
                targetUserId = 1L
            )
            assertEquals(3, inserted)
            val (again, _) = repo.importEntries(
                entries = listOf(track("Album A", "Band X")),
                strategy = ConflictStrategy.MERGE,
                targetUserId = 1L
            )
            assertEquals(0, again)
            val (looser, _) = repo.importEntries(
                entries = listOf(track("Album B", "Band X, Guest Singer")),
                strategy = ConflictStrategy.MERGE,
                targetUserId = 1L
            )
            assertEquals(0, looser)
        }
        assertEquals(3, saved.size)
    }

    @Test
    fun `zip files are classified from the file without reading it into memory`() {
        val dir = java.nio.file.Files.createTempDirectory("jf-route").toFile()
        try {
            val jellyfin = java.io.File(dir, "jellyfin-backup.zip").apply { writeBytes(JellyfinFixture.zipBytes()) }
            val other = java.io.File(dir, "other.zip").apply { writeBytes(JellyfinFixture.notJellyfinZip()) }
            val csv = java.io.File(dir, "list.csv").apply { writeText("title\nA") }
            assertTrue(SettingsViewModel.isZipFile(jellyfin))
            assertTrue(SettingsViewModel.isZipFile(other))
            assertFalse(SettingsViewModel.isZipFile(csv))
            assertEquals(10, SettingsViewModel.readJellyfinPreviewOrNull(jellyfin)!!.totalCount)
            assertNull(SettingsViewModel.readJellyfinPreviewOrNull(other))
            assertNull(SettingsViewModel.readJellyfinPreviewOrNull(csv))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `re-importing the same jellyfin payload inserts nothing new`() {
        val saved = mutableListOf<MediaEntry>()
        val repo = fakeRepo(saved)

        val jf = SettingsViewModel.readJellyfinPreviewOrNull(JellyfinFixture.zipBytes())!!
        val state = ImportPreviewState(sourceName = "b.zip", allEntries = emptyList(), categoryGroups = emptyList(), jellyfin = jf)

        runBlocking {
            val (firstEntries, firstSubs) = SettingsViewModel.entriesAndSubCategoriesForImport(state, targetUserId = 1L)
            val (firstInserted, _) = repo.importEntries(
                entries = firstEntries, strategy = ConflictStrategy.MERGE, targetUserId = 1L,
                importedSubCategories = firstSubs
            )
            assertEquals(10, firstInserted)

            val (secondEntries, secondSubs) = SettingsViewModel.entriesAndSubCategoriesForImport(state, targetUserId = 1L)
            val (secondInserted, secondUpdated) = repo.importEntries(
                entries = secondEntries, strategy = ConflictStrategy.MERGE, targetUserId = 1L,
                importedSubCategories = secondSubs
            )
            assertEquals(0, secondInserted)
            assertEquals(10, secondUpdated)
        }
        assertEquals(10, saved.size)
    }
}
