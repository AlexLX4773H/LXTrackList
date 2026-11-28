package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.remote.mal.MalSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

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
}
