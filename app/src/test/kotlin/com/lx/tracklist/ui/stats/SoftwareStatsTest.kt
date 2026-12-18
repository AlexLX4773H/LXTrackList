package com.lx.tracklist.ui.stats

import androidx.compose.ui.layout.ContentScale
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.ui.components.softwareCoverContentScale
import org.junit.Assert.assertEquals
import org.junit.Test

class SoftwareStatsTest {

    private fun sw(
        used: Double = 0.0,
        total: Double = 0.0,
        status: MediaStatus = MediaStatus.WATCHING,
        rewatchCount: Int = 0
    ) = MediaEntry(
        title = "Blender",
        mediaType = MediaType.SOFTWARE,
        status = status,
        trackingUnit = TrackingUnit.CUSTOM,
        customUnitLabel = "Hours",
        customUnitCurrent = used,
        customUnitTotal = total,
        rewatchCount = rewatchCount
    )

    @Test
    fun hoursUsedSumsSpentTime() {
        val entries = listOf(
            sw(35.0),
            sw(100.0, status = MediaStatus.COMPLETED, rewatchCount = 1),
            sw(0.0, status = MediaStatus.PLAN_TO_WATCH)
        )
        assertEquals(235.0, computeSoftwareHoursUsed(entries), 0.001) // 35 + (100 + 100)
    }

    @Test
    fun softwareSummaryUsesSoftwareLabels() {
        val s = summaryFor(MediaType.SOFTWARE)
        assertEquals("Using", s.getStatusLabel(MediaStatus.WATCHING))
        assertEquals("Plan to Use", s.getStatusLabel(MediaStatus.PLAN_TO_WATCH))
    }

    @Test
    fun coverContentScaleIsFitForSoftwareOnly() {
        assertEquals(ContentScale.Fit, softwareCoverContentScale(MediaType.SOFTWARE))
        assertEquals(ContentScale.Crop, softwareCoverContentScale(MediaType.GAME))
    }
}
