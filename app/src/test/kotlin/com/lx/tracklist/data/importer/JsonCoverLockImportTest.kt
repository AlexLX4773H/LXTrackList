package com.lx.tracklist.data.importer

import com.lx.tracklist.data.exporter.JsonExporter
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class JsonCoverLockImportTest {

    @Test
    fun `json import reads isCoverLocked when present and defaults old backups to false`() {
        val backupJson = """
            {
              "app": "LX Track List",
              "version": 2,
              "entries": [
                {
                  "title": "Locked Entry",
                  "mediaType": "ANIME",
                  "status": "WATCHING",
                  "coverImageUri": "https://example.com/locked.jpg",
                  "isCoverLocked": true
                },
                {
                  "title": "Legacy Entry",
                  "mediaType": "MANGA",
                  "status": "COMPLETED",
                  "coverImageUri": "https://example.com/legacy.jpg"
                }
              ]
            }
        """.trimIndent()

        val parsed = JsonImporter.parseWithReport(ByteArrayInputStream(backupJson.toByteArray(Charsets.UTF_8)))
        assertTrue("Unexpected parse errors: ${parsed.errors}", parsed.errors.isEmpty())
        assertEquals(2, parsed.entries.size)
        assertTrue(parsed.entries[0].isCoverLocked)
        assertEquals("https://example.com/locked.jpg", parsed.entries[0].coverImageUri)
        assertFalse(parsed.entries[1].isCoverLocked)
        assertEquals("https://example.com/legacy.jpg", parsed.entries[1].coverImageUri)
    }

    @Test
    fun `json export and import round-trip preserves isCoverLocked`() {
        val entries = listOf(
            MediaEntry(
                title = "Locked Cover",
                mediaType = MediaType.GAME,
                status = MediaStatus.WATCHING,
                coverImageUri = "https://cdn2.steamgriddb.com/grid/123.png",
                isCoverLocked = true
            ),
            MediaEntry(
                title = "Unlocked Cover",
                mediaType = MediaType.GAME,
                status = MediaStatus.PLAN_TO_WATCH,
                coverImageUri = "https://images.igdb.com/cover.jpg",
                isCoverLocked = false
            )
        )

        val json = JsonExporter.exportToJson(entries = entries)
        assertTrue(json.contains("\"isCoverLocked\": true"))

        val parsed = JsonImporter.parseWithReport(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        assertTrue(parsed.errors.isEmpty())
        assertEquals(2, parsed.entries.size)
        assertTrue(parsed.entries[0].isCoverLocked)
        assertFalse(parsed.entries[1].isCoverLocked)
    }
}
