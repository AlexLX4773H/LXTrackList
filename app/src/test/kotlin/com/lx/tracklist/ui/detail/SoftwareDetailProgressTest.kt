package com.lx.tracklist.ui.detail

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.repository.softwareIdsNeedingHourFill
import org.junit.Assert.assertEquals
import org.junit.Test

class SoftwareDetailProgressTest {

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

    @Test
    fun setHours() {
        val base = sw(10.0)
        assertEquals(42.5, DetailViewModel.applySetProgress(base, 42.5).customUnitCurrent, 0.0)
        val full = DetailViewModel.applySetProgress(base, 250.0)
        assertEquals(100.0, full.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.COMPLETED, full.status)
        val back = DetailViewModel.applySetProgress(sw(100.0, status = MediaStatus.COMPLETED), 40.0)
        assertEquals(MediaStatus.WATCHING, back.status)
        assertEquals(0.0, DetailViewModel.applySetProgress(base, -3.0).customUnitCurrent, 0.0)
        // hours already above the target are never cut (upper bound = max(target, current))
        val legacy = DetailViewModel.applySetProgress(sw(120.0, 100.0, status = MediaStatus.COMPLETED), 130.0)
        assertEquals(120.0, legacy.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.COMPLETED, legacy.status)
    }

    @Test
    fun markCompletedFillsHours() {
        assertEquals(100.0, DetailViewModel.fillCompletedProgressTotals(sw(40.0)).customUnitCurrent, 0.0)
        assertEquals(250.0, DetailViewModel.fillCompletedProgressTotals(sw(40.0, 250.0)).customUnitCurrent, 0.0)
        assertEquals(120.0, DetailViewModel.fillCompletedProgressTotals(sw(120.0, 100.0)).customUnitCurrent, 0.0)
    }

    @Test
    fun statusPickerCompletedFillsHours() {
        val done = DetailViewModel.applyStatusChange(sw(40.0), MediaStatus.COMPLETED, todayStart = 1000L, now = 2000L)
        assertEquals(100.0, done.customUnitCurrent, 0.0)
        assertEquals(MediaStatus.COMPLETED, done.status)
        assertEquals(1000L, done.finishDate)
        val hold = DetailViewModel.applyStatusChange(sw(40.0), MediaStatus.ON_HOLD, 1000L, 2000L)
        assertEquals(40.0, hold.customUnitCurrent, 0.0) // only Completed fills
        val game = MediaEntry(title = "G", mediaType = MediaType.GAME, status = MediaStatus.WATCHING, gameProgressPercent = 40)
        assertEquals(40, DetailViewModel.applyStatusChange(game, MediaStatus.COMPLETED, 1000L, 2000L).gameProgressPercent) // Games unchanged
    }

    @Test
    fun batchCompletedPicksOnlySoftware() {
        val entries = listOf(
            sw(40.0).copy(id = 1),
            MediaEntry(id = 2, title = "G", mediaType = MediaType.GAME, status = MediaStatus.WATCHING)
        )
        assertEquals(listOf(1L), softwareIdsNeedingHourFill(entries, MediaStatus.COMPLETED))
        assertEquals(emptyList<Long>(), softwareIdsNeedingHourFill(entries, MediaStatus.ON_HOLD))
    }

    @Test
    fun heroInfo() {
        val info = resolveDetailProgressInfo(sw(35.0))
        assertEquals(35.0, info.current, 0.0)
        assertEquals(100.0, info.total, 0.0)
        assertEquals("Hours", info.unit)
        assertEquals("Hours used", info.description)
    }

    @Test
    fun heroNumberKeepsDecimals() {
        assertEquals("12.5", detailHeroCurrentText(sw(12.5), 12.5))
        assertEquals("35", detailHeroCurrentText(sw(35.0), 35.0))
        val anime = MediaEntry(title = "A", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING)
        assertEquals("7", detailHeroCurrentText(anime, 7.0))
    }
}
