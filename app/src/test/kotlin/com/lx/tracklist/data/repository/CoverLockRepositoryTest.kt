package com.lx.tracklist.data.repository

import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class CoverLockRepositoryTest {

    private fun baseEntry(
        coverImageUri: String? = "https://custom.example/locked.jpg",
        isCoverLocked: Boolean = true
    ) = MediaEntry(
        id = 7L,
        userId = 1L,
        title = "Frieren",
        mediaType = MediaType.ANIME,
        status = MediaStatus.WATCHING,
        coverImageUri = coverImageUri,
        isCoverLocked = isCoverLocked,
        totalEpisodes = 28,
        updatedAt = 1_000L,
        lastMetadataSyncAt = 500L
    )

    private fun fakeDao(initial: MediaEntry): Pair<MediaEntryDao, () -> MediaEntry> {
        var row = initial
        val dao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getEntryByIdSync" -> row
                "getAllEntriesByUserSync" -> listOf(row)
                "findAllByExternalId", "findAllByAnyExternalId" -> listOf(row)
                "findByTitleAndType" -> row
                "update" -> {
                    row = args!![0] as MediaEntry
                    Unit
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
        return dao to { row }
    }

    @Test
    fun `locked entry keeps existing non-blank cover on refresh while updating other metadata`() = runBlocking {
        val initial = baseEntry(coverImageUri = "https://custom.example/locked.jpg", isCoverLocked = true)
        val (dao, row) = fakeDao(initial)
        val repo = MediaRepository(dao)

        val onlyCoverChanged = repo.updateMetadataOnly(
            initial.copy(
                coverImageUri = "https://remote.example/new.jpg",
                updatedAt = 9_000L,
                lastMetadataSyncAt = 9_000L
            )
        )
        assertFalse(onlyCoverChanged)
        assertEquals("https://custom.example/locked.jpg", row().coverImageUri)
        assertEquals(1_000L, row().updatedAt)
        assertEquals(9_000L, row().lastMetadataSyncAt)

        val metadataAndCoverChanged = repo.updateMetadataOnly(
            initial.copy(
                coverImageUri = "https://remote.example/new.jpg",
                totalEpisodes = 29,
                updatedAt = 10_000L
            )
        )
        assertTrue(metadataAndCoverChanged)
        assertEquals("https://custom.example/locked.jpg", row().coverImageUri)
        assertEquals(29, row().totalEpisodes)
        assertEquals(10_000L, row().updatedAt)
        assertTrue(row().isCoverLocked)
    }

    @Test
    fun `unlocked entry replaces cover on refresh`() = runBlocking {
        val initial = baseEntry(coverImageUri = "https://old.example/old.jpg", isCoverLocked = false)
        val (dao, row) = fakeDao(initial)
        val repo = MediaRepository(dao)

        val changed = repo.updateMetadataOnly(
            initial.copy(coverImageUri = "https://remote.example/new.jpg", updatedAt = 9_000L)
        )

        assertTrue(changed)
        assertEquals("https://remote.example/new.jpg", row().coverImageUri)
        assertFalse(row().isCoverLocked)
    }

    @Test
    fun `locked entry allows cover change when allowCoverChange is true`() = runBlocking {
        val initial = baseEntry(coverImageUri = "https://custom.example/locked.jpg", isCoverLocked = true)
        val (dao, row) = fakeDao(initial)
        val repo = MediaRepository(dao)

        val changed = repo.updateMetadataOnly(
            initial.copy(coverImageUri = "https://user-picked.example/picked.jpg", updatedAt = 9_000L),
            allowCoverChange = true
        )

        assertTrue(changed)
        assertEquals("https://user-picked.example/picked.jpg", row().coverImageUri)
        assertTrue(row().isCoverLocked)
    }

    @Test
    fun `locked entry with blank stored cover gets filled by refresh`() = runBlocking {
        val initial = baseEntry(coverImageUri = "   ", isCoverLocked = true)
        val (dao, row) = fakeDao(initial)
        val repo = MediaRepository(dao)

        val changed = repo.updateMetadataOnly(
            initial.copy(coverImageUri = "https://remote.example/filled.jpg", updatedAt = 9_000L)
        )

        assertTrue(changed)
        assertEquals("https://remote.example/filled.jpg", row().coverImageUri)
        assertTrue(row().isCoverLocked)
    }

    @Test
    fun `stale refresh payload cannot lock or unlock the stored lock flag`() = runBlocking {
        val lockedInitial = baseEntry(coverImageUri = "https://custom.example/locked.jpg", isCoverLocked = true)
        val (lockedDao, lockedRow) = fakeDao(lockedInitial)
        val lockedRepo = MediaRepository(lockedDao)

        lockedRepo.updateMetadataOnly(
            lockedInitial.copy(
                isCoverLocked = false,
                coverImageUri = "https://remote.example/new.jpg",
                updatedAt = 9_000L
            )
        )
        assertTrue(lockedRow().isCoverLocked)
        assertEquals("https://custom.example/locked.jpg", lockedRow().coverImageUri)

        val unlockedInitial = baseEntry(coverImageUri = "https://old.example/old.jpg", isCoverLocked = false)
        val (unlockedDao, unlockedRow) = fakeDao(unlockedInitial)
        val unlockedRepo = MediaRepository(unlockedDao)

        unlockedRepo.updateMetadataOnly(
            unlockedInitial.copy(
                isCoverLocked = true,
                coverImageUri = "https://remote.example/new.jpg",
                updatedAt = 9_000L
            )
        )
        assertFalse(unlockedRow().isCoverLocked)
        assertEquals("https://remote.example/new.jpg", unlockedRow().coverImageUri)
    }

    @Test
    fun `mergeEntries respects cover lock on both existing and imported entries`() {
        val (dao, _) = fakeDao(baseEntry())
        val repo = MediaRepository(dao)

        val lockedLocal = baseEntry(coverImageUri = "file:///storage/emulated/0/custom.jpg", isCoverLocked = true)
        val unlockedWebImport = baseEntry(coverImageUri = "https://cdn.example/web.jpg", isCoverLocked = false)
        val mergedKeepLocal = repo.mergeEntries(lockedLocal, unlockedWebImport)
        assertEquals("file:///storage/emulated/0/custom.jpg", mergedKeepLocal.coverImageUri)
        assertTrue(mergedKeepLocal.isCoverLocked)

        val unlockedWeb = baseEntry(coverImageUri = "https://cdn.example/web.jpg", isCoverLocked = false)
        val lockedLocalImport = baseEntry(coverImageUri = "file:///storage/emulated/0/locked_import.jpg", isCoverLocked = true)
        val mergedUseLockedImport = repo.mergeEntries(unlockedWeb, lockedLocalImport)
        assertEquals("file:///storage/emulated/0/locked_import.jpg", mergedUseLockedImport.coverImageUri)
        assertTrue(mergedUseLockedImport.isCoverLocked)

        val lockedBlank = baseEntry(coverImageUri = null, isCoverLocked = true)
        val mergedFillBlank = repo.mergeEntries(lockedBlank, unlockedWebImport)
        assertEquals("https://cdn.example/web.jpg", mergedFillBlank.coverImageUri)
        assertTrue(mergedFillBlank.isCoverLocked)
    }

    @Test
    fun `authoritative MAL pull in OVERWRITE strategy preserves locked cover`() = runBlocking {
        val existing = baseEntry(
            coverImageUri = "https://custom.example/locked.jpg",
            isCoverLocked = true
        ).copy(externalId = "52991", externalSource = ExternalSources.MAL)
        val (dao, row) = fakeDao(existing)
        val repo = MediaRepository(dao)

        val malEntry = MediaEntry(
            title = "Frieren",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "52991",
            externalSource = ExternalSources.MAL,
            coverImageUri = "https://cdn.myanimelist.net/images/anime/frieren.jpg",
            isCoverLocked = false
        )

        repo.importEntries(
            entries = listOf(malEntry),
            strategy = ConflictStrategy.OVERWRITE,
            targetUserId = 1L,
            isAuthoritativePull = true
        )

        assertTrue(row().isCoverLocked)
        assertEquals("https://custom.example/locked.jpg", row().coverImageUri)
    }
}
