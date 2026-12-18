package com.lx.tracklist.ui.edit

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.remote.SoftwareDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareAddEditTest {

    private fun softwareState(
        title: String = "Blender",
        used: Double = 0.0,
        total: Double? = null,
        platforms: String = ""
    ) = AddEditUiState(
        title = title,
        mediaType = MediaType.SOFTWARE,
        trackingUnit = TrackingUnit.CUSTOM,
        customUnitLabel = "Hours",
        customUnitCurrent = used,
        customUnitTotal = total,
        gamePlatforms = platforms
    )

    private fun gameState(
        title: String = "Blender",
        unit: TrackingUnit = TrackingUnit.PERCENTAGE,
        label: String = "",
        used: Double = 0.0,
        total: Double? = null,
        platforms: String = ""
    ) = AddEditUiState(
        title = title,
        mediaType = MediaType.GAME,
        trackingUnit = unit,
        customUnitLabel = label,
        customUnitCurrent = used,
        customUnitTotal = total,
        gamePlatforms = platforms
    )

    private fun animeState(
        title: String = "Blender"
    ) = AddEditUiState(
        title = title,
        mediaType = MediaType.ANIME,
        trackingUnit = TrackingUnit.CHAPTERS
    )

    @Test
    fun totalBelowHoursUsedIsRejected() {
        assertEquals("Total hours must be at least the hours used (120h)", validateSoftwareHours(120.0, 100.0))
        assertNull(validateSoftwareHours(50.0, null)) // blank -> 100 default
        assertEquals("Total hours must be at least the hours used (12.5h)", validateSoftwareHours(12.5, 10.0))
        assertEquals("Total hours must be greater than 0.", validateSoftwareHours(0.0, 0.0))
        assertEquals("Total hours must be greater than 0.", validateSoftwareHours(0.0, -5.0))
        assertEquals("Total hours must be at most 99999.", validateSoftwareHours(0.0, 100000.0))
        assertNull(validateSoftwareHours(0.0, 99999.0))
    }

    @Test
    fun blankTotalSavesHundred() {
        val saved = applyEdits(original = null, s = softwareState(used = 5.0, total = null))
        assertEquals(100.0, saved.customUnitTotal, 0.0)
        assertEquals("Hours", saved.customUnitLabel)
        assertEquals(TrackingUnit.CUSTOM, saved.trackingUnit)
    }

    @Test
    fun savingKeepsSoftwarePlatforms() {
        val saved = applyEdits(original = null, s = softwareState(platforms = "Windows, macOS, Linux"))
        assertEquals("Windows, macOS, Linux", saved.gamePlatforms)
        assertEquals(listOf("Windows", "macOS", "Linux"), saved.getSoftwarePlatformList())
    }

    @Test
    fun categorySwitchRules() {
        val fromAnime = applyCategorySwitch(animeState(), MediaType.SOFTWARE)
        assertEquals(TrackingUnit.CUSTOM, fromAnime.trackingUnit)
        assertEquals("Hours", fromAnime.customUnitLabel)
        assertEquals(0.0, fromAnime.customUnitCurrent, 0.0)
        assertEquals(100.0, fromAnime.customUnitTotal!!, 0.0)
        assertTrue(
            describeCategorySwitchChanges(animeState(), MediaType.SOFTWARE)
                .contains("Tracking will switch to Hours (100h target)")
        )

        // Game with a custom "Hours" unit -> Software keeps hours and total, clears platforms
        val gameHours = gameState(
            unit = TrackingUnit.CUSTOM,
            label = "Hours",
            used = 40.0,
            total = 200.0,
            platforms = "Windows"
        )
        val fromGame = applyCategorySwitch(gameHours, MediaType.SOFTWARE)
        assertEquals(40.0, fromGame.customUnitCurrent, 0.0)
        assertEquals(200.0, fromGame.customUnitTotal!!, 0.0)
        assertEquals("", fromGame.gamePlatforms)
        assertEquals(
            listOf("Platforms will clear"),
            describeCategorySwitchChanges(gameHours, MediaType.SOFTWARE)
                .filter { it.contains("Platforms") || it.contains("Hours") || it.contains("Tracking") }
        )

        val toGame = applyCategorySwitch(
            softwareState(used = 40.0, total = 200.0, platforms = "Windows"),
            MediaType.GAME
        )
        assertEquals(TrackingUnit.CUSTOM, toGame.trackingUnit)
        assertEquals("Hours", toGame.customUnitLabel)
        assertEquals(40.0, toGame.customUnitCurrent, 0.0)
        assertEquals(200.0, toGame.customUnitTotal!!, 0.0)
        assertEquals("", toGame.gamePlatforms)
        val toGameWarnings = describeCategorySwitchChanges(
            softwareState(used = 40.0, platforms = "Windows"),
            MediaType.GAME
        )
        assertTrue(toGameWarnings.contains("Platforms will clear"))
        assertFalse(toGameWarnings.any { it.contains("Percentage") || it.contains("Hours progress will reset") })

        val toBook = describeCategorySwitchChanges(
            softwareState(used = 40.0, platforms = "Windows"),
            MediaType.BOOK
        )
        assertTrue(toBook.contains("Hours progress will reset"))
        assertTrue(toBook.contains("Platforms will clear"))
    }

    @Test
    fun applySoftwareSelectionPreservesUserFieldsAndMergesMetadata() {
        val initial = softwareState(
            title = "Blender 3D",
            used = 12.5,
            total = 150.0,
            platforms = "Linux"
        ).copy(status = MediaStatus.ON_HOLD, coverImageUri = "file:///local/cover.png")

        val details = SoftwareDetails(
            externalId = "Q173136",
            externalSource = ExternalSources.WIKIDATA,
            title = "Blender",
            description = "3D creation suite",
            developers = listOf("Blender Foundation"),
            iconUrl = "https://example.org/icon.png",
            releaseDateMillis = 123456L,
            platforms = listOf("Windows", "macOS", "Linux"),
            tags = listOf("Graphics", "3D"),
            score = 9.2f,
            scoreSource = ExternalSources.APP_STORE
        )

        val updated = applySoftwareSelection(initial, details)
        assertEquals("Blender 3D", updated.title)
        assertTrue(updated.alternateTitles.contains("Blender"))
        assertEquals(12.5, updated.customUnitCurrent, 0.0)
        assertEquals(150.0, updated.customUnitTotal!!, 0.0)
        assertEquals(MediaStatus.ON_HOLD, updated.status)
        assertEquals("file:///local/cover.png", updated.coverImageUri) // local cover kept
        assertEquals("Blender Foundation", updated.creator)
        assertEquals("Linux, Windows, macOS", updated.gamePlatforms)
        assertEquals(ExternalSources.WIKIDATA, updated.externalSource)
        assertEquals("Q173136", updated.externalId)
        assertEquals(9.2f, updated.externalScore!!, 0.01f)
        assertEquals(ExternalSources.APP_STORE, updated.externalScoreSource)
        assertEquals(123456L, updated.airedStartDate)
    }
}
