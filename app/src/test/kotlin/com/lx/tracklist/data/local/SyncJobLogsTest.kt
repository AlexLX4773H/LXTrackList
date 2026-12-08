package com.lx.tracklist.data.local

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncJobReadiness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

/** One text log per sync job run, written as it goes, and pruned per job. */
class SyncJobLogsTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val utc = TimeZone.getTimeZone("UTC")

    /** 2026-12-08 12:51:02 UTC. */
    private var now = 1_796_734_262_000L

    private fun start(folder: File?, job: SyncJob = SyncJob.JIKAN, mode: String = "Fetch Missing") =
        SyncJobLogs.start(job, mode, profileName = "Main Profile", folder = folder, clock = { now }, timeZone = utc, appVersion = "1.0.2 (1002)")

    private fun anime(id: Long, cover: String?, episodes: Int = 0) = MediaEntry(
        id = id,
        title = "Entry $id",
        mediaType = MediaType.ANIME,
        status = MediaStatus.WATCHING,
        externalSource = ExternalSources.MAL,
        externalId = "$id",
        coverImageUri = cover,
        totalEpisodes = episodes
    )

    @Test
    fun `each job's log is named after the job and the time it started`() {
        assertEquals("Anime_Manga_Sync", SyncJobLogs.fileStem(SyncJob.JIKAN))
        assertEquals("Movies_TV_Sync", SyncJobLogs.fileStem(SyncJob.TMDB))
        assertEquals("Books_Sync", SyncJobLogs.fileStem(SyncJob.BOOKS))
        assertEquals("Games_Sync", SyncJobLogs.fileStem(SyncJob.GAMES))
        assertEquals("Music_Sync", SyncJobLogs.fileStem(SyncJob.MUSIC))

        val log = start(temp.root)
        assertEquals("Anime_Manga_Sync_20261208_125102.txt", log.file!!.name)
        assertEquals("Anime_Manga_Sync_20261208_125102_2.txt", start(temp.root).file!!.name)
    }

    @Test
    fun `a run's log has a header, a line per entry and a footer`() {
        val log = start(temp.root)
        log.note("Eligible: 3 of 364 anime, manga and manhwa entries")
        now += 1_000
        log.entry(anime(1, null), SyncLogOutcome.UPDATED, "cover (MAL placeholder replaced), synopsis")
        log.entry(anime(2, null), SyncLogOutcome.UNCHANGED)
        log.entry("Untitled\nline", SyncLogOutcome.FAILED, "HTTP 429")
        now += 127_000
        log.finish(SyncJobReadiness.buildSyncResult(updated = 1, failed = 1, total = 3, lastError = "HTTP 429"))

        val lines = log.file!!.readLines()
        assertEquals("LX Track List · Anime & Manga Sync", lines[0])
        assertEquals("Mode:     Fetch Missing", lines[1])
        assertEquals("Profile:  Main Profile", lines[2])
        assertEquals("Started:  2026-12-08 12:51:02", lines[3])
        assertEquals("App:      1.0.2 (1002)", lines[4])
        assertEquals("12:51:02  Eligible: 3 of 364 anime, manga and manhwa entries", lines[6])
        assertEquals("12:51:03  UPDATED    Entry 1 [MAL #1] · cover (MAL placeholder replaced), synopsis", lines[7])
        assertEquals("12:51:03  NO CHANGE  Entry 2 [MAL #2]", lines[8])
        assertEquals("12:51:03  FAILED     Untitled line · HTTP 429", lines[9])
        assertEquals("Ended:    2026-12-08 12:53:10 (2m 8s)", lines[11])
        assertEquals("Entries:  1 updated, 1 no change, 1 failed", lines[12])
        assertEquals("Outcome:  Completed", lines[13])
        assertEquals(14, lines.size)
    }

    @Test
    fun `only the first finish writes, and nothing is logged after it`() {
        val log = start(temp.root)
        log.finish(SyncJobReadiness.buildSyncResult(isCancelled = true))
        log.entry("Late", SyncLogOutcome.UPDATED)
        log.finish(null)

        val text = log.file!!.readText()
        assertTrue(text.contains("Outcome:  Canceled"))
        assertTrue(text.contains("Message:  Sync canceled"))
        assertTrue(text.contains("Entries:  none"))
        assertFalse(text.contains("Late"))
        assertFalse(text.contains("Stopped before finishing"))
    }

    @Test
    fun `a run that never finished says so`() {
        val log = start(temp.root)
        log.finish(null)
        assertTrue(log.file!!.readText().contains("Outcome:  Stopped before finishing"))
    }

    @Test
    fun `each job keeps its newest 20 logs and other files are left alone`() {
        val folder = temp.root
        repeat(25) { i -> File(folder, "Anime_Manga_Sync_20261101_0000${"%02d".format(i)}.txt").writeText("old") }
        File(folder, "Movies_TV_Sync_20250101_000000.txt").writeText("other job")
        File(folder, "ID_Resolution_Report_20250101_000000.txt").writeText("report")
        File(folder, "notes.txt").writeText("user file")

        val log = start(folder)

        val animeLogs = folder.listFiles()!!.map { it.name }.filter { it.startsWith("Anime_Manga_Sync_") }.sorted()
        assertEquals(SyncJobLogs.MAX_RUNS_PER_JOB, animeLogs.size)
        assertEquals(log.file!!.name, animeLogs.last())
        assertEquals("Anime_Manga_Sync_20261101_000006.txt", animeLogs.first())
        assertTrue(File(folder, "Movies_TV_Sync_20250101_000000.txt").exists())
        assertTrue(File(folder, "ID_Resolution_Report_20250101_000000.txt").exists())
        assertTrue(File(folder, "notes.txt").exists())
    }

    @Test
    fun `a report's txt and json are pruned as one run`() {
        val folder = temp.root
        listOf("20260101_000000", "20260102_000000", "20260103_000000").forEach { stamp ->
            File(folder, "ID_Resolution_Report_$stamp.txt").writeText("t")
            File(folder, "ID_Resolution_Report_$stamp.json").writeText("j")
        }
        SyncJobLogs.prune(folder, SyncJobLogs.runFilePattern("ID_Resolution_Report", "txt", "json"), keep = 2)

        assertEquals(
            listOf(
                "ID_Resolution_Report_20260102_000000.json",
                "ID_Resolution_Report_20260102_000000.txt",
                "ID_Resolution_Report_20260103_000000.json",
                "ID_Resolution_Report_20260103_000000.txt"
            ),
            folder.listFiles()!!.map { it.name }.sorted()
        )
    }

    @Test
    fun `with no usable folder the log does nothing`() {
        val notAFolder = temp.newFile("plain-file")
        val log = start(notAFolder)
        log.note("Eligible: 1")
        log.entry("Entry", SyncLogOutcome.FAILED, "boom")
        log.finish(null)
        assertNull(log.file)

        val noFolder = start(folder = null)
        noFolder.finish(null)
        assertNull(noFolder.file)
    }

    @Test
    fun `the mode names what the run does`() {
        assertEquals("Fetch Missing", SyncJobLogs.modeLabel(forceRefresh = false))
        assertEquals("Re-fetch All", SyncJobLogs.modeLabel(forceRefresh = true))
        assertEquals("Re-fetch All, replacing custom covers", SyncJobLogs.modeLabel(forceRefresh = true, replaceCustomCovers = true))
        assertEquals("Fetch Missing", SyncJobLogs.modeLabel(forceRefresh = false, replaceCustomCovers = true))
        assertEquals("Re-fetch (3 selected entries)", SyncJobLogs.modeLabel(forceRefresh = true, selectedCount = 3))
        assertEquals("Fetch Missing (1 selected entry)", SyncJobLogs.modeLabel(forceRefresh = false, selectedCount = 1))
    }

    @Test
    fun `durations read in seconds, minutes or hours`() {
        assertEquals("0s", SyncJobLogs.formatDuration(0L))
        assertEquals("45s", SyncJobLogs.formatDuration(45_000L))
        assertEquals("2m 8s", SyncJobLogs.formatDuration(128_000L))
        assertEquals("1h 3m", SyncJobLogs.formatDuration(3_780_000L))
    }

    @Test
    fun `the diff lists what a sync changed`() {
        val placeholder = "https://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png"
        val before = anime(1, placeholder, episodes = 0)
        val after = before.copy(coverImageUri = "https://cdn.myanimelist.net/images/anime/8/4038l.jpg", totalEpisodes = 12, description = "New")

        assertEquals(
            listOf("cover (MAL placeholder replaced)", "synopsis", "episodes 0 → 12"),
            SyncLogDiff.changedFields(before, after)
        )
        assertEquals("cover added", SyncLogDiff.changedFields(anime(1, null), anime(1, "https://x/p.jpg")).single())
        assertNull(SyncLogDiff.describe(before, before.copy(updatedAt = 1L, lastMetadataSyncAt = 2L)))
    }

    @Test
    fun `an entry is labelled with its stored id when it has one`() {
        assertEquals("Entry 5 [MAL #5]", SyncJobLogs.label(anime(5, null)))
        assertEquals("Entry 5", SyncJobLogs.label(anime(5, null).copy(externalId = null)))
    }
}
