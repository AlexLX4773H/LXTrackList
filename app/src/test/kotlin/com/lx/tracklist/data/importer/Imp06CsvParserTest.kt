package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class Imp06CsvParserTest {

    @Test
    fun `CSV parser strips UTF-8 BOM and preserves multiline quoted notes and escaped quotes`() {
        val csvWithBomAndMultiline = "\uFEFF" +
            "title,mediaType,status,score,notes,userComments\r\n" +
            "\"Frieren: Beyond Journey's End\",ANIME,COMPLETED,8.5,\"Line one of synopsis.\r\nLine two with \"\"quoted\"\" text.\",\"Enjoyed the pacing\nand soundtrack\"\r\n" +
            "\"Mob Psycho 100\",ANIME,WATCHING,0,\"Single line\",Rewatching"

        val report = CsvImporter.parseWithReport(
            ByteArrayInputStream(csvWithBomAndMultiline.toByteArray(Charsets.UTF_8))
        )
        assertTrue("Unexpected errors: ${report.errors}", report.errors.isEmpty())
        assertEquals(2, report.entries.size)

        val first = report.entries[0]
        assertEquals("Frieren: Beyond Journey's End", first.title)
        assertEquals(MediaType.ANIME, first.mediaType)
        assertEquals(MediaStatus.COMPLETED, first.status)
        assertEquals(9, first.score)
        assertEquals("Line one of synopsis.\r\nLine two with \"quoted\" text.", first.description)
        assertEquals("Enjoyed the pacing\nand soundtrack", first.userComments)

        val second = report.entries[1]
        assertEquals("Mob Psycho 100", second.title)
        assertNull(second.score)
    }

    @Test
    fun `CSV exact header matching avoids substring collisions regardless of column order`() {
        val csv = """
            totalEpisodes,episodes,totalVolumes,volumes,totalChapters,chapters,musicAlbumId,album,trackingUnit,trackNumber,is_rewatching,rewatchCount,title,mediaType,score
            24,12,10,5,100,45,alb-999,Random Access Memories,VOLUMES,3,false,2,"Instant Crush",MUSIC,7.5
            12,8,0,0,0,0,,,, ,true,4,"Odd Taxi",ANIME,0.4
        """.trimIndent()

        val report = CsvImporter.parseWithReport(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertTrue(report.errors.isEmpty())
        assertEquals(2, report.entries.size)

        val music = report.entries[0]
        assertEquals(12, music.currentEpisodes)
        assertEquals(24, music.totalEpisodes)
        assertEquals(5, music.currentVolumes)
        assertEquals(10, music.totalVolumes)
        assertEquals(45, music.currentChapters)
        assertEquals(100, music.totalChapters)
        assertEquals("alb-999", music.musicAlbumId)
        assertEquals("Random Access Memories", music.movieSeriesName)
        assertEquals(3, music.movieSeriesNumber)
        assertFalse(music.isRewatching)
        assertEquals(2, music.rewatchCount)
        assertEquals(8, music.score)

        val anime = report.entries[1]
        assertEquals(8, anime.currentEpisodes)
        assertEquals(12, anime.totalEpisodes)
        assertTrue(anime.isRewatching)
        assertEquals(4, anime.rewatchCount)
        assertNull(anime.score)
    }
}
