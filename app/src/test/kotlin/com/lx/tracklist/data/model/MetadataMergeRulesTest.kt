package com.lx.tracklist.data.model

import com.lx.tracklist.data.remote.JikanMediaDetails
import com.lx.tracklist.data.remote.JikanSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataMergeRulesTest {

    @Test
    fun `only a confirmed record can clear the 18+ flag`() {
        assertTrue(
            MetadataMergeRules.resolveAdultFlag(
                currentIsAdult = true, incomingIsAdult = false, appliedTags = "Comedy",
                mediaType = MediaType.ANIME, confirmedMatch = false
            )
        )
        assertFalse(
            MetadataMergeRules.resolveAdultFlag(
                currentIsAdult = true, incomingIsAdult = false, appliedTags = "Comedy",
                mediaType = MediaType.ANIME, confirmedMatch = true
            )
        )
        assertTrue(
            MetadataMergeRules.resolveAdultFlag(
                currentIsAdult = false, incomingIsAdult = false, appliedTags = "Hentai",
                mediaType = MediaType.ANIME, confirmedMatch = true
            )
        )
    }

    @Test
    fun `a confirmed record replaces alternate titles and any other record adds to them`() {
        val current = listOf("Old Alt", "Other Work")
        val incoming = listOf("Entry", "New Alt", "new alt")
        assertEquals(
            listOf("New Alt"),
            MetadataMergeRules.mergeAlternateTitles("Entry", current, incoming, confirmedMatch = true)
        )
        assertEquals(
            listOf("Old Alt", "Other Work", "New Alt"),
            MetadataMergeRules.mergeAlternateTitles("Entry", current, incoming, confirmedMatch = false)
        )
    }

    @Test
    fun `stored alternate titles are capped and kept when the merge leaves nothing`() {
        val many = (1..15).map { "Alt $it" }
        val merged = MetadataMergeRules.mergeStoredAlternateTitles("Entry", null, many, confirmedMatch = false)
        assertEquals(MetadataMergeRules.MAX_ALTERNATE_TITLES, MetadataMergeRules.splitTitleLines(merged).size)
        assertEquals("", MetadataMergeRules.mergeStoredAlternateTitles("Entry", "", listOf("Entry"), confirmedMatch = false))
    }

    @Test
    fun `background sync from a record with another title keeps a manually set 18+ flag`() {
        val entry = MediaEntry(
            id = 7L,
            title = "My Entry",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "100",
            externalSource = ExternalSources.MAL,
            isAdult = true,
            tags = "Drama"
        )
        val unrelated = JikanMediaDetails(
            malId = 100L,
            title = "A Different Work",
            tags = "Comedy",
            isAdult = false,
            sourceProvider = ExternalSources.MAL
        )
        val (updated, _) = JikanSyncManager.applyJikanMetadataToFresh(latest = entry, details = unrelated)
        assertTrue(updated.isAdult)
        assertEquals("Drama", updated.tags)
    }

    @Test
    fun `an unchanged record reports no changes`() {
        val entry = MediaEntry(
            id = 8L,
            title = "Same Work",
            mediaType = MediaType.ANIME,
            status = MediaStatus.WATCHING,
            externalId = "200",
            externalSource = ExternalSources.MAL,
            tags = "Action",
            creator = "Studio"
        )
        val details = JikanMediaDetails(
            malId = 200L,
            title = "Same Work",
            tags = "Action",
            authors = "Studio",
            sourceProvider = ExternalSources.MAL
        )
        val (_, hasChanges) = JikanSyncManager.applyJikanMetadataToFresh(latest = entry, details = details)
        assertFalse(hasChanges)
    }
}
