package com.lx.tracklist.ui.search

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.remote.SoftwareSearchResult
import com.lx.tracklist.data.repository.MediaRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareSearchTest {

    private val hit = SoftwareSearchResult(
        externalId = "Q173136",
        externalSource = "Wikidata",
        title = "Blender",
        developer = "Blender Foundation",
        releaseDateMillis = 757468800000L,
        platforms = listOf("Windows", "macOS", "Linux", "iPadOS"),
        license = "GPL-3.0",
        wikidataId = "Q173136"
    )

    @Test
    fun cardSubtitleAndPreview() {
        val item = mapSoftwareToSearchResult(hit)
        assertEquals(
            "Developer: Blender Foundation • 1994 • Windows • macOS • Linux +1",
            formatSearchCardSubtitle(item)
        )
        assertEquals(
            "Windows • macOS • Linux • iPadOS • GPL-3.0",
            formatSearchPreviewUnits(item)
        )
    }

    @Test
    fun placeholderAndAttribution() {
        assertEquals(
            "Search software and apps (Wikidata / Flathub / App Store)...",
            formatSearchPlaceholder(SearchCategory.SOFTWARE)
        )
        assertEquals(
            "Results from Wikidata, Flathub & the App Store",
            formatSearchAttribution(SearchCategory.SOFTWARE, emptyList())
        )
    }

    @Test
    fun addMapsHoursDefaultsAndPlatforms() {
        val e = hit.toMediaEntry(status = MediaStatus.WATCHING)
        assertEquals(MediaType.SOFTWARE, e.mediaType)
        assertEquals("Blender Foundation", e.creator)
        assertEquals("Windows, macOS, Linux, iPadOS", e.gamePlatforms)
        assertEquals(TrackingUnit.CUSTOM, e.trackingUnit)
        assertEquals("Hours", e.customUnitLabel)
        assertEquals(0.0, e.customUnitCurrent, 0.0)
        assertEquals(100.0, e.customUnitTotal, 0.0)
        assertEquals("Wikidata", e.externalSource)
        assertEquals("Q173136", e.externalId)
        assertEquals(757468800000L, e.airedStartDate)
    }

    @Test
    fun addAsCompletedFillsHours() {
        val completed = hit.toMediaEntry(status = MediaStatus.COMPLETED)
        assertEquals(100.0, completed.customUnitCurrent, 0.0)
        assertEquals(100.0, completed.customUnitTotal, 0.0)

        val watching = hit.toMediaEntry(status = MediaStatus.WATCHING)
        assertEquals(0.0, watching.customUnitCurrent, 0.0)
    }

    @Test
    fun sameTitleDifferentDeveloperIsNotTheSameApp() {
        val notesA = MediaEntry(
            title = "Notes",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            creator = "Apple"
        )
        val notesB = notesA.copy(creator = "Google")
        assertFalse(MediaRepository.isSoftwareIdentityCompatible(notesA, notesB))
        assertTrue(MediaRepository.isSoftwareIdentityCompatible(notesA, notesA.copy(creator = "apple inc."))) // loose match
        assertTrue(MediaRepository.isSoftwareIdentityCompatible(notesA, notesA.copy(creator = null))) // blank never contradicts
        assertTrue(MediaRepository.isSoftwareIdentityCompatible(notesA, notesA.copy(mediaType = MediaType.GAME))) // not both Software
    }
}
