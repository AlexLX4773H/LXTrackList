package com.lx.tracklist.data.importer.jellyfin

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class JellyfinEntryBuilderTest {

    private val backup = JellyfinBackupReader.read(JellyfinFixture.zipBytes())
    private val alice = backup.users.first { it.name == "alice" }.id
    private val aliceEntries = JellyfinEntryBuilder.buildEntries(backup, alice).values.flatten()

    private fun entry(title: String): MediaEntry = aliceEntries.first { it.title == title }
    private fun millis(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `movie status favorite metadata and tmdb id`() {
        val alpha = entry("Alpha")
        assertEquals(MediaType.MOVIE, alpha.mediaType)
        assertEquals(MediaStatus.COMPLETED, alpha.status)
        assertTrue(alpha.isFavorite)
        assertEquals("Alfa", alpha.alternateTitle)
        assertEquals(120, alpha.durationMinutes)
        assertEquals("Drama, Comedy", alpha.tags)
        assertEquals("Studio A", alpha.creator)
        assertEquals("A movie.", alpha.description)
        assertEquals(millis("2020-05-01T00:00:00Z"), alpha.airedStartDate)
        assertEquals(ExternalSources.TMDB, alpha.externalSource)
        assertEquals("101", alpha.externalId)
        assertEquals(millis("2026-05-01T10:00:00Z"), alpha.finishDate)
        assertEquals(millis("2026-01-02T03:04:05.1234567Z"), alpha.createdAt)

        val beta = entry("Beta")
        assertEquals(MediaStatus.WATCHING, beta.status)
        assertEquals(30, beta.currentTimeMinutes)
        assertEquals(MediaStatus.PLAN_TO_WATCH, entry("Gamma").status)
    }

    @Test
    fun `anime counts regular episodes only and has no external id`() {
        val k = entry("Kaiju Days")
        assertEquals(MediaType.ANIME, k.mediaType)
        assertEquals(MediaStatus.WATCHING, k.status)
        assertEquals(2, k.currentEpisodes)
        assertEquals(3, k.totalEpisodes)
        assertEquals(10, k.currentTimeMinutes)
        assertTrue(k.isAiring)
        assertNull(k.externalId)
        assertEquals(millis("2026-02-01T00:00:00Z"), k.startDate)
        assertNull(k.finishDate)

        val r = entry("Robo Club")
        assertEquals(MediaStatus.COMPLETED, r.status)
        assertEquals(2, r.currentEpisodes)
        assertEquals(millis("2026-03-05T00:00:00Z"), r.finishDate)
    }

    @Test
    fun `multi season show uses season episode tracking`() {
        val s = entry("Space Trip")
        assertEquals(MediaType.SHOW, s.mediaType)
        assertEquals(MediaStatus.WATCHING, s.status)
        assertEquals("[2,3]", s.seasonEpisodesJson)
        assertEquals(2, s.totalSeasons)
        assertEquals(2, s.currentSeasons)
        assertEquals(1, s.currentEpisodes)
        assertEquals(3, s.getTotalWatchedEpisodes())
        assertEquals("900", s.externalId)

        val q = entry("Quiet Town")
        assertEquals(MediaStatus.PLAN_TO_WATCH, q.status)
        assertEquals(2, q.totalEpisodes)
        assertNull(q.seasonEpisodesJson)

        // Series flagged played, but its one known episode is unplayed (added after marking): not completed.
        val old = entry("Old Show")
        assertEquals(MediaStatus.WATCHING, old.status)
        assertEquals(0, old.currentEpisodes)
        assertNull(old.finishDate)
    }

    @Test
    fun `caught up on a still airing series is watching, not completed`() {
        val robo = backup.items.values.first { it.name == "Robo Club" }
        val airing = backup.copy(items = backup.items + (robo.id to robo.copy(seriesStatus = "Continuing")))
        val r = JellyfinEntryBuilder.buildEntries(airing, alice).values.flatten().first { it.title == "Robo Club" }
        assertEquals(MediaStatus.WATCHING, r.status)
        assertTrue(r.isAiring)
        assertEquals(2, r.currentEpisodes)
        assertEquals(2, r.totalEpisodes)
        assertNull(r.finishDate)
    }

    @Test
    fun `series played flag counts as completed only when the backup has no episodes for it`() {
        val oldEpisodes = backup.items.values.filter { ep ->
            ep.kind == JellyfinItemKind.EPISODE && backup.items[ep.seriesId]?.name == "Old Show"
        }.map { it.id }.toSet()
        assertTrue(oldEpisodes.isNotEmpty())
        val noEpisodes = backup.copy(items = backup.items - oldEpisodes)
        val old = JellyfinEntryBuilder.buildEntries(noEpisodes, alice).values.flatten().first { it.title == "Old Show" }
        assertEquals(MediaStatus.COMPLETED, old.status)
        assertEquals(millis("2026-01-15T00:00:00Z"), old.finishDate)
    }

    @Test
    fun `music tracks map album artist track number and seconds`() {
        val o = entry("Opening")
        assertEquals(MediaType.MUSIC, o.mediaType)
        assertEquals(MediaStatus.COMPLETED, o.status)
        assertEquals("Band X", o.creator)
        assertEquals("First Light", o.movieSeriesName)
        assertEquals(1, o.movieSeriesNumber)
        assertEquals(210, o.durationMinutes)
        assertEquals(millis("2026-04-01T00:00:00Z"), o.finishDate)

        val c = entry("Closing")
        assertEquals("Band X", c.creator)
        assertEquals(MediaStatus.PLAN_TO_WATCH, c.status)
    }

    @Test
    fun `updatedAt reflects the latest jellyfin activity and is zero without history`() {
        assertEquals(millis("2026-05-01T10:00:00Z"), entry("Alpha").updatedAt)
        assertEquals(millis("2026-02-04T00:00:00Z"), entry("Kaiju Days").updatedAt) // started E3 is the latest activity
        assertEquals(millis("2026-01-15T00:00:00Z"), entry("Old Show").updatedAt)   // series-level record
        assertEquals(0L, entry("Gamma").updatedAt)
        assertEquals(0L, entry("Quiet Town").updatedAt)
        assertEquals(0L, entry("Closing").updatedAt)
    }

    @Test
    fun `user without history gets everything as plan to watch`() {
        val built = JellyfinEntryBuilder.buildEntries(backup, backup.users.first { it.name == "empty" }.id)
        assertEquals(
            setOf("Films", "Cartoons JP", "Shows", "Songs"),
            built.keys.map { id -> backup.libraries.first { it.id == id }.name }.toSet()
        )
        assertEquals(10, built.values.sumOf { it.size })
        assertTrue(built.values.flatten().all { it.status == MediaStatus.PLAN_TO_WATCH && !it.isFavorite })
    }

    @Test
    fun `selectForImport filters libraries and adds sub-categories only when asked`() {
        val built = JellyfinEntryBuilder.buildEntries(backup, alice)
        val films = backup.libraries.first { it.name == "Films" }.id

        val plain = JellyfinEntryBuilder.selectForImport(backup, built, setOf(films), keepLibrariesAsSubCategories = false)
        assertEquals(3, plain.entries.size)
        assertTrue(plain.entries.all { it.subCategory == null })
        assertTrue(plain.subCategories.isEmpty())

        val kept = JellyfinEntryBuilder.selectForImport(backup, built, setOf(films), keepLibrariesAsSubCategories = true)
        assertTrue(kept.entries.all { it.subCategory == "Films" })
        assertEquals(listOf("MOVIE" to "Films"), kept.subCategories.map { it.categoryKey to it.name })
    }
}
