package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataMergeTest {

    private val entry = MediaEntry(
        id = 1L,
        title = "Frieren",
        mediaType = MediaType.ANIME,
        status = MediaStatus.WATCHING,
        description = "Stored description",
        creator = "Stored Studio",
        tags = "Hentai",
        isAdult = true,
        originalLanguage = "ja",
        airedEndDate = 2_000L
    )

    @Test
    fun `a plain sync only fills empty fields`() {
        val merged = MetadataMerge.merge(
            entry.copy(airedStartDate = null),
            IncomingMetadata(description = "Fetched", creator = "Madhouse", airedStartDate = 1_000L),
            MergePolicy(),
            now = 5L
        )
        assertEquals("Stored description", merged.description)
        assertEquals("Stored Studio", merged.creator)
        assertEquals(1_000L, merged.airedStartDate)
        assertEquals(5L, merged.lastMetadataSyncAt)
    }

    @Test
    fun `a forced sync replaces every supplied field but never the language`() {
        val merged = MetadataMerge.merge(
            entry,
            IncomingMetadata(description = "Fetched", creator = "Madhouse", originalLanguage = "en"),
            MergePolicy(overwrite = true),
            now = 5L
        )
        assertEquals("Fetched", merged.description)
        assertEquals("Madhouse", merged.creator)
        assertEquals("ja", merged.originalLanguage)
    }

    @Test
    fun `only a record whose title matches may clear 18+ and replace tags`() {
        val clean = IncomingMetadata(title = "Frieren", tags = "Fantasy", isAdult = false)

        val confirmed = MetadataMerge.merge(entry, clean, MergePolicy(repairOnTitleMatch = true), now = 5L)
        assertFalse(confirmed.isAdult)
        assertEquals("Fantasy", confirmed.tags)

        val otherWork = MetadataMerge.merge(
            entry,
            clean.copy(title = "Something Else"),
            MergePolicy(repairOnTitleMatch = true),
            now = 5L
        )
        assertTrue(otherWork.isAdult)
        assertEquals("Hentai", otherWork.tags)

        val noRepair = MetadataMerge.merge(entry, clean, MergePolicy(), now = 5L)
        assertTrue(noRepair.isAdult)
    }

    @Test
    fun `a work still airing has no end date`() {
        val merged = MetadataMerge.merge(entry, IncomingMetadata(isAiring = true), MergePolicy(), now = 5L)
        assertNull(merged.airedEndDate)
        assertTrue(merged.isAiring)
    }

    @Test
    fun `the fetched title joins the alternate titles and the score source is canonical`() {
        val merged = MetadataMerge.merge(
            entry.copy(alternateTitle = null),
            IncomingMetadata(
                title = "Sousou no Frieren",
                alternateTitles = listOf("Frieren: Beyond Journey's End"),
                score = 9.1f,
                scoreSource = "anilist"
            ),
            MergePolicy(),
            now = 5L
        )
        assertEquals("Sousou no Frieren\nFrieren: Beyond Journey's End", merged.alternateTitle)
        assertEquals(9.1f, merged.externalScore!!, 0.001f)
        assertEquals(ExternalSources.ANILIST, merged.externalScoreSource)
    }
}
