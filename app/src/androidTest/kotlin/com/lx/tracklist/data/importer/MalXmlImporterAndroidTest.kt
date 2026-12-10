package com.lx.tracklist.data.importer

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.ui.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

@RunWith(AndroidJUnit4::class)
class MalXmlImporterAndroidTest {

    @Test
    fun parsesGzippedMalExportOnRealAndroidArtParser() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <!-- Created by XML Export feature at MyAnimeList.net -->
            <myanimelist>
                <anime>
                    <series_animedb_id>32281</series_animedb_id>
                    <series_title><![CDATA[Your Name.]]></series_title>
                    <series_type>Movie</series_type>
                    <series_episodes>1</series_episodes>
                    <my_watched_episodes>1</my_watched_episodes>
                    <my_score>10</my_score>
                    <my_status>Completed</my_status>
                    <my_priority>HIGH</my_priority>
                    <my_tags><![CDATA[romance, drama]]></my_tags>
                </anime>
            </myanimelist>
        """.trimIndent()

        val gzBytes = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(xml.toByteArray(Charsets.UTF_8)) }
            out.toByteArray()
        }

        val entries = MalXmlImporter.parse(ByteArrayInputStream(gzBytes))
        assertEquals(1, entries.size)
        assertEquals("Your Name.", entries.single().title)
        assertEquals(MediaType.ANIME, entries.single().mediaType)
        assertEquals(MediaStatus.COMPLETED, entries.single().status)

        val sniffed = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = gzBytes,
            fileName = "animelist.xml.gz",
            importAsFavorites = false
        )
        assertTrue(sniffed.errors.isEmpty())
        assertEquals(1, sniffed.entries.size)
    }

    @Test
    fun rejectsDoctypePayloadOnRealAndroidArtParser() {
        val xxeXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE myanimelist [
                <!ENTITY secret SYSTEM "file:///nonexistent_secret.txt">
            ]>
            <myanimelist>
                <anime>
                    <series_animedb_id>1</series_animedb_id>
                    <series_title>&secret;</series_title>
                </anime>
            </myanimelist>
        """.trimIndent()

        var threw = false
        try {
            MalXmlImporter.parse(ByteArrayInputStream(xxeXml.toByteArray(Charsets.UTF_8)))
        } catch (_: Exception) {
            threw = true
        }
        assertTrue("Expected DOCTYPE / XXE payload to be rejected on Android ART", threw)
    }

    @Test
    fun importsTransientSampleAnimelistXmlGzOnRealAndroidArt() {
        val sampleFile = File("/data/local/tmp/animelist_test.xml.gz")
        Assume.assumeTrue("Transient sample xml.gz not pushed to /data/local/tmp/animelist_test.xml.gz", sampleFile.exists())

        val bytes = sampleFile.readBytes()
        val directEntries = MalXmlImporter.parse(ByteArrayInputStream(bytes))
        assertEquals(135, directEntries.size)
        assertEquals(56, directEntries.count { it.status == MediaStatus.COMPLETED })
        assertEquals(13, directEntries.count { it.status == MediaStatus.WATCHING })
        assertEquals(66, directEntries.count { it.status == MediaStatus.PLAN_TO_WATCH })

        val sniffed = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = bytes,
            fileName = "animelist_1793097101_-_8224004.xml.gz",
            importAsFavorites = false
        )
        assertTrue(sniffed.errors.isEmpty())
        assertEquals(135, sniffed.entries.size)
    }
}
