package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.remote.mal.MalSyncManager
import com.lx.tracklist.ui.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import javax.xml.parsers.DocumentBuilder
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException

class Imp09MalXmlImporterTest {

    @Test
    fun `MAL XML maps anime Movie to ANIME with Movie tag and parses my_priority`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <myanimelist>
                <anime>
                    <series_animedb_id>32281</series_animedb_id>
                    <series_title>Your Name.</series_title>
                    <series_type>Movie</series_type>
                    <series_episodes>1</series_episodes>
                    <my_watched_episodes>1</my_watched_episodes>
                    <my_score>10</my_score>
                    <my_status>Completed</my_status>
                    <my_priority>High</my_priority>
                    <my_tags>romance, drama</my_tags>
                </anime>
                <manga>
                    <manga_mangadb_id>121496</manga_mangadb_id>
                    <manga_title>Solo Leveling</manga_title>
                    <manga_type>Manhwa</manga_type>
                    <manga_volumes>0</manga_volumes>
                    <manga_chapters>200</manga_chapters>
                    <my_read_volumes>0</my_read_volumes>
                    <my_read_chapters>200</my_read_chapters>
                    <my_score>9</my_score>
                    <my_status>Completed</my_status>
                    <my_priority>Low</my_priority>
                </manga>
            </myanimelist>
        """.trimIndent()

        val entries = MalXmlImporter.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        assertEquals(2, entries.size)

        val animeMovie = entries[0]
        assertEquals(MediaType.ANIME, animeMovie.mediaType)
        assertTrue(MalSyncManager.canBeExternallyTracked(animeMovie))
        assertTrue(animeMovie.tags?.contains("Movie") == true)
        assertTrue(animeMovie.tags?.contains("romance") == true)
        assertEquals(Priority.HIGH, animeMovie.priority)
        assertEquals(MediaStatus.COMPLETED, animeMovie.status)

        val manhwa = entries[1]
        assertEquals(MediaType.MANHWA, manhwa.mediaType)
        assertEquals(Priority.LOW, manhwa.priority)
    }

    @Test
    fun `MAL XML parser rejects DOCTYPE and external entity expansion`() {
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
        assertTrue("Expected DOCTYPE / XXE payload to be rejected", threw)
    }

    @Test
    fun `MAL XML parser handles gzip, UTF-8 BOM, CDATA, and Android stub DocumentBuilderFactory`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" ?>
            <!-- Created by XML Export feature at MyAnimeList.net -->
            <myanimelist>
                <anime>
                    <series_animedb_id>5762</series_animedb_id>
                    <series_title><![CDATA[Sample ☆ Title ♪]]></series_title>
                    <series_type>OVA</series_type>
                    <series_episodes>3</series_episodes>
                    <my_watched_episodes>3</my_watched_episodes>
                    <my_start_date>0000-00-00</my_start_date>
                    <my_finish_date>2019-07-11</my_finish_date>
                    <my_score>0</my_score>
                    <my_status>Completed</my_status>
                    <my_comments><![CDATA[Mentioned <!DOCTYPE inside comment text]]></my_comments>
                    <my_priority>LOW</my_priority>
                </anime>
            </myanimelist>
        """.trimIndent()

        val bomPlusXml = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + xml.toByteArray(Charsets.UTF_8)
        val gzBytes = ByteArrayOutputStream().use { out ->
            GZIPOutputStream(out).use { it.write(bomPlusXml) }
            out.toByteArray()
        }

        val entries = MalXmlImporter.parse(ByteArrayInputStream(gzBytes), androidStubFactory())
        assertEquals(1, entries.size)
        assertEquals("Sample ☆ Title ♪", entries.single().title)
        assertEquals("5762", entries.single().externalId)
        assertEquals(MediaStatus.COMPLETED, entries.single().status)

        val xxeXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE myanimelist [
                <!ENTITY secret SYSTEM "file:///nonexistent_secret.txt">
            ]>
            <myanimelist><anime><series_title>&secret;</series_title></anime></myanimelist>
        """.trimIndent()
        var threw = false
        try {
            MalXmlImporter.parse(ByteArrayInputStream(xxeXml.toByteArray(Charsets.UTF_8)), androidStubFactory())
        } catch (_: Exception) {
            threw = true
        }
        assertTrue("Expected DOCTYPE payload to be rejected even when setFeature is unsupported", threw)
    }

    @Test
    fun `real local MAL animelist xml_gz export imports cleanly across all routes`() {
        val sampleFile = listOf(
            File("data/input/MonsterLX47007/animelist_1793097101_-_8224004.xml.gz"),
            File("../data/input/MonsterLX47007/animelist_1793097101_-_8224004.xml.gz")
        ).firstOrNull { it.exists() }
        Assume.assumeTrue("Local sample xml.gz not present", sampleFile != null)

        val bytes = sampleFile!!.readBytes()

        val directEntries = MalXmlImporter.parse(ByteArrayInputStream(bytes), androidStubFactory())
        assertEquals(135, directEntries.size)
        assertEquals(56, directEntries.count { it.status == MediaStatus.COMPLETED })
        assertEquals(13, directEntries.count { it.status == MediaStatus.WATCHING })
        assertEquals(66, directEntries.count { it.status == MediaStatus.PLAN_TO_WATCH })
        assertTrue(directEntries.all { it.mediaType == MediaType.ANIME && it.externalSource == "MAL" })
        assertTrue(directEntries.all { it.title.isNotBlank() && !it.externalId.isNullOrBlank() })

        val viaExtension = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = bytes,
            fileName = sampleFile.name,
            importAsFavorites = false
        )
        assertTrue(viaExtension.errors.isEmpty())
        assertEquals(135, viaExtension.entries.size)

        val viaGzipSniff = SettingsViewModel.parseBytesWithContentSniffing(
            bytes = bytes,
            fileName = "export.gz",
            importAsFavorites = false
        )
        assertTrue(viaGzipSniff.errors.isEmpty())
        assertEquals(135, viaGzipSniff.entries.size)
    }

    /** Simulates Android's Harmony DocumentBuilderFactory behavior (`Unknown` / `0.0` on setXIncludeAware). */
    private fun androidStubFactory(): DocumentBuilderFactory {
        val delegate = DocumentBuilderFactory.newInstance()
        return object : DocumentBuilderFactory() {
            override fun newDocumentBuilder(): DocumentBuilder = delegate.newDocumentBuilder()
            override fun setAttribute(name: String?, value: Any?) = delegate.setAttribute(name, value)
            override fun getAttribute(name: String?): Any? = delegate.getAttribute(name)
            override fun setFeature(name: String?, value: Boolean): Unit =
                throw ParserConfigurationException("Feature not supported on Harmony: $name")
            override fun getFeature(name: String?): Boolean =
                throw ParserConfigurationException("Feature not supported on Harmony: $name")
            override fun setXIncludeAware(state: Boolean): Unit =
                throw UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\"")
            override fun isXIncludeAware(): Boolean = false
        }
    }
}
