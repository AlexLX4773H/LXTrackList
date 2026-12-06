package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.util.DateFormats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class Imp04CsvUnitsAndColumnsTest {

    @Test
    fun `CSV duration converts music minutes or mss to seconds and game hours to minutes`() {
        val csv = """
            title,mediaType,status,duration,hours
            "Papercut",MUSIC,COMPLETED,3.07,
            "Instant Crush",MUSIC,COMPLETED,5:37,
            "Elden Ring",GAME,WATCHING,,40
            "Frieren",ANIME,WATCHING,24,
            "Dune: Part Two",MOVIE,COMPLETED,166,
            "Dune Novel",BOOK,WATCHING,300,
        """.trimIndent()

        val entries = CsvImporter.parse(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertEquals(6, entries.size)

        val papercut = entries[0]
        assertEquals(MediaType.MUSIC, papercut.mediaType)
        assertEquals(184, papercut.trackDurationSeconds)
        assertNull(papercut.episodeLengthMinutes)

        val instantCrush = entries[1]
        assertEquals(337, instantCrush.trackDurationSeconds)

        val eldenRing = entries[2]
        assertEquals(2400, eldenRing.avgCompletionMinutes)
        assertNull(eldenRing.episodeLengthMinutes)

        val frieren = entries[3]
        assertEquals(24, frieren.episodeLengthMinutes)
        assertNull(frieren.durationMinutes)

        val duneMovie = entries[4]
        assertEquals(166, duneMovie.runtimeMinutes)
        assertNull(duneMovie.episodeLengthMinutes)

        val duneBook = entries[5]
        assertNull(duneBook.episodeLengthMinutes)
        assertNull(duneBook.durationMinutes)
    }

    @Test
    fun `CSV progress routes by mediaType and parses all documented extended columns`() {
        val csv = """
            title,alternateTitle,mediaType,customCategory,status,progress,currentPages,totalPages,totalSeasons,platforms,gameProgressPercent,originalLanguage,priority,startDate,finishDate,releaseDate,isFavorite,coverUrl,externalScore,externalScoreSource
            "Clean Code","Clean Code Alt",BOOK,,WATCHING,120,,464,, , ,English,HIGH,2026-01-10,,2008-08-01,true,https://covers.example/cc.jpg,8.7,Google Books
            "Berserk",,MANGA,,WATCHING,375,, , , , ,ja,HIGH,2025-05-01,,,false,,,
            "Portal 2","Portal Two",GAME,"Backlog",COMPLETED,100,,, ,"PC, PS3",,en,LOW,2026-02-01,2026-02-05,2011-04-18,true,https://images.example/p2.jpg,9.5,IGDB
            "Severance",,SHOW,,WATCHING,5,,,2,,,en,MEDIUM,2026-03-01,,,,,8.9,TMDB
        """.trimIndent()

        val entries = CsvImporter.parse(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertEquals(4, entries.size)

        val book = entries[0]
        assertEquals("Clean Code Alt", book.alternateTitle)
        assertEquals(120, book.currentPages)
        assertEquals(464, book.totalPages)
        assertEquals(TrackingUnit.PAGES, book.trackingUnit)
        assertEquals("en", book.originalLanguage)
        assertEquals(Priority.HIGH, book.priority)
        assertEquals(DateFormats.parseDateOnly("2026-01-10"), book.startDate)
        assertEquals(DateFormats.parseFlexibleDateOnly("2008-08-01"), book.airedStartDate)
        assertTrue(book.isFavorite)
        assertEquals("https://covers.example/cc.jpg", book.coverImageUri)
        assertEquals(8.7f, book.externalScore ?: 0f, 0.01f)
        assertEquals("Google Books", book.externalScoreSource)

        val manga = entries[1]
        assertEquals(375, manga.currentChapters)
        assertEquals(0, manga.currentEpisodes)
        assertEquals(TrackingUnit.CHAPTERS, manga.trackingUnit)

        val game = entries[2]
        assertEquals("Backlog", game.customCategory)
        assertEquals(100, game.gameProgressPercent)
        assertEquals("PC, PS3", game.gamePlatforms)
        assertEquals(Priority.LOW, game.priority)
        assertEquals(DateFormats.parseDateOnly("2026-02-05"), game.finishDate)

        val show = entries[3]
        assertEquals(5, show.currentEpisodes)
        assertEquals(2, show.totalSeasons)
    }

    @Test
    fun `CSV watch position parses mm ss and watchTimeSeconds without truncating seconds`() {
        val csv = """
            title,mediaType,status,watchTime,watchTimeSeconds
            "Frieren",ANIME,WATCHING,11:11,
            "Inception",MOVIE,WATCHING,,45
            "Short",MOVIE,WATCHING,15,
        """.trimIndent()

        val entries = CsvImporter.parse(ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)))
        assertEquals(3, entries.size)
        assertEquals(671, entries[0].currentTimeSeconds)
        assertEquals(11, entries[0].currentTimeMinutes)
        assertEquals(45, entries[1].currentTimeSeconds)
        assertNull(entries[1].currentTimeMinutes)
        assertEquals(900, entries[2].currentTimeSeconds)
        assertEquals(15, entries[2].currentTimeMinutes)
    }
}
