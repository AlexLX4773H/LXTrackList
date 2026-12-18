package com.lx.tracklist.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareHoursTrackingTest {

    private fun sw(
        used: Double = 0.0,
        total: Double = 0.0,
        status: MediaStatus = MediaStatus.WATCHING,
        rewatching: Boolean = false,
        rewatchCount: Int = 0
    ) = MediaEntry(
        title = "Blender",
        mediaType = MediaType.SOFTWARE,
        status = status,
        trackingUnit = TrackingUnit.CUSTOM,
        customUnitLabel = "Hours",
        customUnitCurrent = used,
        customUnitTotal = total,
        isRewatching = rewatching,
        rewatchCount = rewatchCount
    )

    @Test fun defaultTotalAndDisplay() {
        assertEquals(100.0, sw().softwareTotalHours(), 0.0)
        assertEquals("0/100 Hours", sw().displayProgress)
        assertEquals("12.5/100 Hours", sw(12.5).displayProgress)
        assertEquals("35/250 Hours", sw(35.0, 250.0).displayProgress)
        assertEquals("35/100 Hours", sw(35.0).copy(customUnitLabel = "Levels").displayProgress) // label ignored
        assertEquals(0.35f, sw(35.0).progressFraction, 0.0001f)
        assertEquals("+5h", sw().progressStepLabel())
        assertEquals("+5h Progress", sw().progressStepContentDescription())
    }

    @Test fun incrementAndAutoComplete() {
        assertEquals(5.0, sw(0.0).incrementProgress().customUnitCurrent, 0.0)
        assertEquals(17.5, sw(12.5).incrementProgress().customUnitCurrent, 0.0)
        val done = sw(97.0).incrementProgress()
        assertEquals(100.0, done.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.COMPLETED, done.status)
        assertNotNull(done.finishDate)
        val revisit = sw(95.0, rewatching = true, rewatchCount = 1).incrementProgress()
        assertEquals(MediaStatus.COMPLETED, revisit.status)
        assertEquals(2, revisit.rewatchCount)
        assertFalse(revisit.isRewatching)
    }

    @Test fun incrementNeverReducesHoursAboveTotal() {
        val e = sw(120.0, 100.0).incrementProgress()
        assertEquals(120.0, e.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.COMPLETED, e.status)
        assertEquals("120/100 Hours", sw(120.0, 100.0).displayProgress)
        assertEquals(1f, sw(120.0, 100.0).progressFraction, 0.0f)
    }

    @Test fun decrementRules() {
        val back = sw(100.0, status = MediaStatus.COMPLETED).decrementProgress()
        assertEquals(95.0, back.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.WATCHING, back.status)
        val hold = sw(50.0, status = MediaStatus.ON_HOLD).decrementProgress()
        assertEquals(45.0, hold.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.ON_HOLD, hold.status)
        assertEquals(0.0, sw(3.0).decrementProgress().customUnitCurrent, 0.0)
    }

    @Test fun timeStats() {
        assertEquals((35.0 + 100.0) * 60.0, sw(35.0, rewatchCount = 1).calculateSpentTimeMinutes(), 0.001)
        assertEquals(65.0 * 60.0, sw(35.0).calculateRemainingTimeMinutes(), 0.001)
        assertEquals(0.0, sw(35.0, status = MediaStatus.DROPPED).calculateRemainingTimeMinutes(), 0.0)
        assertTrue(sw(status = MediaStatus.PLAN_TO_WATCH).shouldPromptStatusOnIncrement())
    }

    @Test fun normalizeSoftwareHours() {
        val n = MediaEntry(
            title = "X",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.CHAPTERS,
            customUnitCurrent = 150.0,
            customUnitTotal = 100.0
        ).normalizeSoftwareHours()
        assertEquals(TrackingUnit.CUSTOM, n.trackingUnit)
        assertEquals("Hours", n.customUnitLabel)
        assertEquals(150.0, n.customUnitTotal, 0.0)
        assertEquals(100.0, sw(total = 0.0).normalizeSoftwareHours().customUnitTotal, 0.0)
    }

    @Test fun softwarePlatformsAreNeverGameCanonicalized() {
        assertEquals(
            listOf("Windows", "macOS", "Linux", "iPadOS"),
            SoftwarePlatforms.fromProvider(listOf("GNU/Linux", "Microsoft Windows", "iPadOS", "macOS", "Solaris", "cross-platform", "Windows Phone"))
        )
        assertEquals("Windows, iOS, Steam Deck", SoftwarePlatforms.format(listOf("iOS", "Steam Deck", "windows"))) // user custom kept
        assertNull(SoftwarePlatforms.format(emptyList()))
        val e = sw().copy(gamePlatforms = "Windows, macOS, Linux")
        assertEquals(listOf("Windows", "macOS", "Linux"), e.getSoftwarePlatformList())
        assertEquals(
            "https://www.blender.org",
            sw().copy(description = "Body\n\nDeveloper: Blender Foundation\nWebsite: https://www.blender.org").softwareWebsiteUrl()
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Blender_(software)",
            sw().copy(description = "Body\n\nWikipedia: https://en.wikipedia.org/wiki/Blender_(software)").softwareWikipediaUrl()
        )
    }

    @Test fun completedHoursNeverReduce() {
        assertEquals(100.0, sw(40.0).withSoftwareCompletedHours().customUnitCurrent, 0.0)
        assertEquals(120.0, sw(120.0, 100.0).withSoftwareCompletedHours().customUnitCurrent, 0.0)
        assertEquals(100.0, sw(40.0, total = 0.0).withSoftwareCompletedHours().customUnitCurrent, 0.0) // 0 means 100
    }

    @Test fun storedZeroTotalMeansHundredEverywhere() {
        val back = sw(100.0, total = 0.0, status = MediaStatus.COMPLETED).decrementProgress()
        assertEquals(MediaStatus.WATCHING, back.status)
        assertEquals((35.0 + 100.0) * 60.0, sw(35.0, total = 0.0, rewatchCount = 1).calculateSpentTimeMinutes(), 0.001)
    }
}
