package com.lx.tracklist.ui.settings

import com.lx.tracklist.data.importer.jellyfin.JellyfinBackupReader
import com.lx.tracklist.data.importer.jellyfin.JellyfinFixture
import com.lx.tracklist.data.importer.jellyfin.JellyfinLibrary
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class JellyfinImportPreviewTest {

    private fun preview() = JellyfinImportPreview.create(JellyfinBackupReader.read(JellyfinFixture.zipBytes()))

    @Test
    fun `create defaults to user with most history and selects all supported libraries`() {
        val p = preview()
        assertEquals("alice", p.backup.users.first { it.id == p.selectedUserId }.name)
        assertEquals(4, p.selectedLibraryIds.size)
        assertEquals(10, p.selectedCount)
        assertEquals(10, p.totalCount)
        assertFalse(p.libraryRows.first { it.library.name == "Books" }.isSupported)
    }

    @Test
    fun `switching user keeps library selection and updates counts`() {
        val p0 = preview()
        val songs = p0.backup.libraries.first { it.name == "Songs" }.id
        val p1 = p0.toggleLibrary(songs).withUser(p0.backup.users.first { it.name == "bob" }.id)
        assertFalse(songs in p1.selectedLibraryIds)
        assertEquals(8, p1.selectedCount)
        val films = p1.libraryRows.first { it.library.name == "Films" }
        assertEquals(1, films.completed)
        assertEquals(0, films.watching)
    }

    @Test
    fun `toggling an unsupported library does nothing and payload honours switch`() {
        val p = preview()
        val books = p.backup.libraries.first { it.name == "Books" }.id
        assertEquals(p.selectedLibraryIds, p.toggleLibrary(books).selectedLibraryIds)
        assertEquals(0, p.withAllLibrariesSelected(false).selectedCount)
        assertEquals(10, p.withAllLibrariesSelected(false).withAllLibrariesSelected(true).selectedCount)
        assertEquals(4, p.copy(keepLibrariesAsSubCategories = true).payload().subCategories.size)
        assertEquals(0, p.payload().subCategories.size)
    }

    @Test
    fun `formatting helpers`() {
        assertEquals("12.4", formatJellyfinVersion("12.4.0.0"))
        assertEquals("10.11.3", formatJellyfinVersion("10.11.3"))
        assertEquals("10.0", formatJellyfinVersion("10.0.0"))
        assertNull(formatJellyfinVersion(null))
        assertEquals("1 watched item", formatWatchedItems(1))
        assertEquals("131 watched items", formatWatchedItems(131))
        val lib = JellyfinLibrary("x", "Anime 1", "tvshows", MediaType.ANIME, emptySet())
        assertEquals("72 · 2 completed · 2 watching", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib, 72, 2, 2)))
        assertEquals("26 · 7 watching", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib, 26, 0, 7)))
        assertEquals("33", formatJellyfinLibrarySummary(JellyfinLibraryRow(lib, 33, 0, 0)))
        assertEquals(
            "Not supported",
            formatJellyfinLibrarySummary(JellyfinLibraryRow(lib.copy(targetType = null), 0, 0, 0))
        )
    }

    @Test
    fun `library detail line carries target category and counts under the name`() {
        val lib = JellyfinLibrary("x", "Anime 1", "tvshows", MediaType.ANIME, emptySet())
        assertEquals("→ Anime · 72 · 2 completed · 2 watching", formatJellyfinLibraryDetail(JellyfinLibraryRow(lib, 72, 2, 2)))
        assertEquals("→ Anime · 33", formatJellyfinLibraryDetail(JellyfinLibraryRow(lib, 33, 0, 0)))
        assertEquals("Not supported", formatJellyfinLibraryDetail(JellyfinLibraryRow(lib.copy(targetType = null), 0, 0, 0)))
    }
}
