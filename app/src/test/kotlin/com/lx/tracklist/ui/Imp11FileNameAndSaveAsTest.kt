package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class Imp11FileNameAndSaveAsTest {

    @Test
    fun `content sniffing detects gzipped XML JSON with errors and CSV when filename lacks extension`() {
        val malXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <myanimelist>
                <anime>
                    <series_animedb_id>5114</series_animedb_id>
                    <series_title>Fullmetal Alchemist: Brotherhood</series_title>
                </anime>
            </myanimelist>
        """.trimIndent()
        val gzXml = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { it.write(malXml.toByteArray(Charsets.UTF_8)) }
            baos.toByteArray()
        }
        val gzResult = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = gzXml,
            fileName = "msf:1234",
            importAsFavorites = false
        )
        assertEquals(1, gzResult.entries.size)
        assertEquals("Fullmetal Alchemist: Brotherhood", gzResult.entries.first().title)

        // JSON with unknown mediaType error must report the JSON error rather than falling through to CSV
        val brokenJson = """[{"title":"Broken","mediaType":"UNKNOWN_CAT","status":"COMPLETED"}]"""
        val jsonResult = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = brokenJson.toByteArray(Charsets.UTF_8),
            fileName = "msf:9876",
            importAsFavorites = false
        )
        assertTrue(jsonResult.entries.isEmpty())
        assertTrue(jsonResult.errors.any { it.contains("UNKNOWN_CAT") })

        val csvPayload = "title,mediaType,status\n\"Inception\",MOVIE,COMPLETED"
        val csvResult = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = csvPayload.toByteArray(Charsets.UTF_8),
            fileName = "document",
            importAsFavorites = false
        )
        assertEquals(1, csvResult.entries.size)
        assertEquals(MediaType.MOVIE, csvResult.entries.first().mediaType)
    }

    @Test
    fun `export lost guard error message is defined for missing custom export selection`() {
        assertTrue(SettingsViewModel.PENDING_EXPORT_LOST_MESSAGE.contains("lost", ignoreCase = true))
        assertEquals("pending_export_category_keys", SettingsViewModel.KEY_PENDING_EXPORT_CATEGORY_KEYS)
    }
}
