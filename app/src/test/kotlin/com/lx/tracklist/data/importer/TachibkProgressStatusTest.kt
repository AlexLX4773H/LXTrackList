package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * A .tachibk entry's status comes only from what was read: nothing read -> Plan to Read; every chapter read and
 * the series has ended (or its publication status is unknown) -> Completed; anything else -> Reading.
 * Tracker statuses and category names never decide it.
 */
class TachibkProgressStatusTest {

    // SManga publication status values (tachiyomiorg extensions-lib).
    private val unknown = 0L
    private val ongoing = 1L
    private val completed = 2L
    private val publishingFinished = 4L
    private val cancelled = 5L
    private val onHiatus = 6L

    private data class Ch(val number: Float, val read: Boolean, val scanlator: String = "Team A")

    private data class Track(
        val syncId: Long = 1L,
        val mediaId: Long = 1L,
        val lastRead: Float = 0f,
        val total: Long = 0L,
        val status: Long = 0L,
        val finishedAt: Long = 0L
    )

    private data class Manga(
        val title: String,
        val publication: Long = 0L,
        val chapters: List<Ch> = emptyList(),
        val categories: List<Long> = emptyList(),
        val trackers: List<Track> = emptyList()
    )

    private fun chapters(range: IntRange, readUpTo: Int): List<Ch> = range.map { Ch(it.toFloat(), read = it <= readUpTo) }

    @Test
    fun `tracked and categorised as completed but nothing read is plan to read`() {
        val e = importBackup(
            categories = listOf("Completed"),
            Manga(
                title = "Shut-In",
                publication = completed,
                chapters = chapters(1..3, readUpTo = 0),
                categories = listOf(0L),
                trackers = listOf(Track(status = 2L, total = 265L, finishedAt = 1_700_000_000_000L))
            )
        ).single()
        assertEquals(MediaStatus.PLAN_TO_WATCH, e.status)
        assertEquals(0, e.currentChapters)
        assertEquals(265, e.totalChapters)
        assertFalse(e.isAiring)
        assertNull(e.finishDate)
    }

    @Test
    fun `some read is reading even when tracker and category say completed`() {
        val e = importBackup(
            categories = listOf("Completed"),
            Manga(
                title = "Half Way",
                publication = completed,
                chapters = chapters(1..4, readUpTo = 2),
                categories = listOf(0L),
                trackers = listOf(Track(status = 2L))
            )
        ).single()
        assertEquals(MediaStatus.WATCHING, e.status)
        assertEquals(2, e.currentChapters)
        assertEquals(4, e.totalChapters)
    }

    @Test
    fun `tracker dropped or on hold status is ignored`() {
        val entries = importBackup(
            categories = emptyList(),
            Manga("Dropped", publication = ongoing, chapters = chapters(1..5, readUpTo = 3), trackers = listOf(Track(status = 4L))),
            Manga("On Hold", publication = ongoing, chapters = chapters(1..5, readUpTo = 0), trackers = listOf(Track(status = 3L)))
        )
        assertEquals(MediaStatus.WATCHING, entries[0].status)
        assertEquals(MediaStatus.PLAN_TO_WATCH, entries[1].status)
        assertTrue(entries.none { it.isRewatching })
    }

    @Test
    fun `all read and finished publication is completed`() {
        listOf(completed, publishingFinished, cancelled).forEach { publication ->
            val e = importBackup(
                emptyList(),
                Manga("Done $publication", publication = publication, chapters = chapters(1..5, readUpTo = 5))
            ).single()
            assertEquals("publication $publication", MediaStatus.COMPLETED, e.status)
            assertEquals(5, e.currentChapters)
            assertEquals(5, e.totalChapters)
            assertFalse("publication $publication", e.isAiring)
        }
    }

    @Test
    fun `caught up on an ongoing or hiatus series is reading`() {
        listOf(ongoing, onHiatus).forEach { publication ->
            val e = importBackup(
                emptyList(),
                Manga("Caught Up $publication", publication = publication, chapters = chapters(1..60, readUpTo = 60))
            ).single()
            assertEquals("publication $publication", MediaStatus.WATCHING, e.status)
            assertTrue("publication $publication", e.isAiring)
            assertEquals(60, e.currentChapters)
            assertEquals(60, e.airedChapters)
        }
    }

    @Test
    fun `all read with unknown publication status is completed`() {
        val e = importBackup(emptyList(), Manga("Unknown", publication = unknown, chapters = chapters(1..3, readUpTo = 3))).single()
        assertEquals(MediaStatus.COMPLETED, e.status)
        assertFalse(e.isAiring)
        // The listed chapters stand in for the unknown total: "Ch 3/3", not "Ch 3/?".
        assertEquals(3, e.totalChapters)
        assertEquals(3, e.currentChapters)
        assertEquals(1f, e.progressFraction, 0.001f)
    }

    @Test
    fun `imported bars follow chapters read, not the status`() {
        val entries = importBackup(
            emptyList(),
            Manga("Ongoing Partial", publication = ongoing, chapters = chapters(1..455, readUpTo = 4)),
            Manga("Ongoing Unread", publication = ongoing, chapters = chapters(1..170, readUpTo = 0)),
            Manga("Finished Partial", publication = completed, chapters = chapters(1..200, readUpTo = 180))
        )
        assertEquals(4f / 455f, entries[0].progressFraction, 0.001f)
        assertEquals(0f, entries[1].progressFraction, 0.001f)
        assertEquals(0.9f, entries[2].progressFraction, 0.001f)
    }

    @Test
    fun `copies of a chapter from different scanlators count once`() {
        val e = importBackup(
            emptyList(),
            Manga(
                title = "Two Teams",
                publication = completed,
                chapters = listOf(
                    Ch(1f, read = true, scanlator = "A"),
                    Ch(1f, read = false, scanlator = "B"),
                    Ch(2f, read = false, scanlator = "A"),
                    Ch(2f, read = true, scanlator = "B")
                )
            )
        ).single()
        assertEquals(MediaStatus.COMPLETED, e.status)
        assertEquals(2, e.currentChapters)
        assertEquals(2, e.totalChapters)
    }

    @Test
    fun `extra chapters like 10_5 do not keep a read through series open`() {
        val e = importBackup(
            emptyList(),
            Manga(
                title = "With Extra",
                publication = completed,
                chapters = chapters(1..10, readUpTo = 10) + Ch(10.5f, read = true)
            )
        ).single()
        assertEquals(MediaStatus.COMPLETED, e.status)
        assertEquals(e.totalChapters, e.currentChapters)
    }

    @Test
    fun `tracker knows more chapters than the source lists so it is still reading`() {
        val e = importBackup(
            emptyList(),
            Manga(
                title = "Partial Source",
                publication = completed,
                chapters = chapters(1..60, readUpTo = 60),
                trackers = listOf(Track(lastRead = 60f, total = 100L, status = 2L))
            )
        ).single()
        assertEquals(MediaStatus.WATCHING, e.status)
        assertEquals(60, e.currentChapters)
        assertEquals(100, e.totalChapters)
    }

    @Test
    fun `without a chapter list tracker progress decides`() {
        val entries = importBackup(
            emptyList(),
            Manga("Tracked Through", publication = completed, trackers = listOf(Track(lastRead = 20f, total = 20L))),
            Manga("Tracked Partly", publication = completed, trackers = listOf(Track(lastRead = 5f, total = 20L, status = 2L))),
            Manga("Untracked", publication = completed)
        )
        assertEquals(MediaStatus.COMPLETED, entries[0].status)
        assertEquals(MediaStatus.WATCHING, entries[1].status)
        assertEquals(MediaStatus.PLAN_TO_WATCH, entries[2].status)
    }

    @Test
    fun `finish date is kept only for completed entries`() {
        val finishedAt = 1_700_000_000_000L
        val entries = importBackup(
            emptyList(),
            Manga("Read Through", publication = completed, chapters = chapters(1..2, readUpTo = 2), trackers = listOf(Track(finishedAt = finishedAt))),
            Manga("Still Reading", publication = completed, chapters = chapters(1..2, readUpTo = 1), trackers = listOf(Track(finishedAt = finishedAt)))
        )
        assertEquals(finishedAt, entries[0].finishDate)
        assertNull(entries[1].finishDate)
    }

    @Test
    fun `json backups follow the same rules`() {
        val json = """
            {
              "backupCategories": [ { "name": "Completed", "order": 0 } ],
              "backupManga": [
                { "title": "Json Unread", "status": 2, "categories": [0],
                  "chapters": [ { "chapterNumber": 1.0, "read": false }, { "chapterNumber": 2.0, "read": false } ] },
                { "title": "Json Partial", "status": 2, "categories": [0],
                  "chapters": [ { "chapterNumber": 1.0, "read": true }, { "chapterNumber": 2.0, "read": false } ] },
                { "title": "Json Done", "status": 2,
                  "chapters": [ { "chapterNumber": 1.0, "read": true }, { "chapterNumber": 2.0, "read": true } ] },
                { "title": "Json Caught Up", "status": 1,
                  "chapters": [ { "chapterNumber": 1.0, "read": true }, { "chapterNumber": 2.0, "read": true } ] }
              ]
            }
        """.trimIndent()
        val entries = TachiyomiImporter.parse(ByteArrayInputStream(gzip(json.toByteArray(Charsets.UTF_8))))
        assertEquals(
            listOf(MediaStatus.PLAN_TO_WATCH, MediaStatus.WATCHING, MediaStatus.COMPLETED, MediaStatus.WATCHING),
            entries.map { it.status }
        )
    }

    // ---------------------------------------------------------------- tachibk builder

    private fun importBackup(categories: List<String>, vararg mangas: Manga): List<MediaEntry> {
        val root = ByteArrayOutputStream()
        categories.forEachIndexed { index, name ->
            val cat = ByteArrayOutputStream()
            writeString(cat, 1, name)
            writeVarintField(cat, 2, index.toLong())
            writeMessage(root, 2, cat.toByteArray())
        }
        mangas.forEach { m ->
            val out = ByteArrayOutputStream()
            writeString(out, 2, "/manga/${m.title}")
            writeString(out, 3, m.title)
            writeVarintField(out, 8, m.publication)
            m.chapters.forEachIndexed { i, ch ->
                val c = ByteArrayOutputStream()
                writeString(c, 1, "/chapter/$i")
                writeString(c, 2, "Chapter ${ch.number}")
                writeString(c, 3, ch.scanlator)
                writeVarintField(c, 4, if (ch.read) 1L else 0L)
                writeFloat(c, 9, ch.number)
                writeMessage(out, 16, c.toByteArray())
            }
            m.categories.forEach { writeVarintField(out, 17, it) }
            m.trackers.forEach { t ->
                val tr = ByteArrayOutputStream()
                writeVarintField(tr, 1, t.syncId)
                writeVarintField(tr, 2, t.mediaId)
                writeVarintField(tr, 3, t.mediaId)
                writeFloat(tr, 6, t.lastRead)
                writeVarintField(tr, 7, t.total)
                writeVarintField(tr, 9, t.status)
                if (t.finishedAt > 0L) writeVarintField(tr, 11, t.finishedAt)
                writeMessage(out, 18, tr.toByteArray())
            }
            writeMessage(root, 1, out.toByteArray())
        }
        val entries = TachiyomiImporter.parse(ByteArrayInputStream(gzip(root.toByteArray())))
        assertEquals(mangas.size, entries.size)
        return entries
    }

    private fun writeVarint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while ((v and 0x7FL.inv()) != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write((v and 0x7F).toInt())
    }

    private fun writeVarintField(out: ByteArrayOutputStream, field: Int, value: Long) {
        writeVarint(out, (field shl 3).toLong())
        writeVarint(out, value)
    }

    private fun writeString(out: ByteArrayOutputStream, field: Int, value: String) =
        writeMessage(out, field, value.toByteArray(Charsets.UTF_8))

    private fun writeMessage(out: ByteArrayOutputStream, field: Int, bytes: ByteArray) {
        writeVarint(out, ((field shl 3) or 2).toLong())
        writeVarint(out, bytes.size.toLong())
        out.write(bytes)
    }

    private fun writeFloat(out: ByteArrayOutputStream, field: Int, value: Float) {
        writeVarint(out, ((field shl 3) or 5).toLong())
        val bits = java.lang.Float.floatToIntBits(value)
        for (shift in 0 until 32 step 8) out.write((bits ushr shift) and 0xFF)
    }

    private fun gzip(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(data) }
        return out.toByteArray()
    }
}
