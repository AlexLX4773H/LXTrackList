package com.lx.tracklist.data.importer

import com.lx.tracklist.data.exporter.JsonExporter
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoftwareImportExportTest {

    @Test
    fun csvSoftwareRow() {
        val csv = "title,type,status,progress,totalhours\nBlender,App,Using,42.5,200\nKrita,software,plan to use,,\n"
        val entries = CsvImporter.parse(csv.byteInputStream())
        val b = entries.first { it.title == "Blender" }
        assertEquals(MediaType.SOFTWARE, b.mediaType)
        assertEquals(MediaStatus.WATCHING, b.status)
        assertEquals(42.5, b.customUnitCurrent, 0.0)
        assertEquals(200.0, b.customUnitTotal, 0.0)
        val k = entries.first { it.title == "Krita" }
        assertEquals(MediaStatus.PLAN_TO_WATCH, k.status)
        assertEquals(100.0, k.customUnitTotal, 0.0)
        assertEquals(TrackingUnit.CUSTOM, k.trackingUnit)
    }

    @Test
    fun importRaisesTotalToHoursUsed() {
        val csv = "title,type,status,progress,totalhours\nGIMP,software,completed,150,100\n"
        assertEquals(150.0, CsvImporter.parse(csv.byteInputStream()).single().customUnitTotal, 0.0)
    }

    @Test
    fun headerVariantsMap() {
        // Header keys are normalized by stripping spaces, "_" and "-"
        val csv = "Title,Type,Status,Hours Used,Total_Hours\nInkscape,Software,On Hold,7.5,50\n"
        val e = CsvImporter.parse(csv.byteInputStream()).single()
        assertEquals(MediaStatus.ON_HOLD, e.status)
        assertEquals(7.5, e.customUnitCurrent, 0.0)
        assertEquals(50.0, e.customUnitTotal, 0.0)
    }

    @Test
    fun hoursColumnDoesNotAffectSoftware() {
        val csv = "title,type,status,hours\nOBS Studio,Software,Using,12\n"
        val obs = CsvImporter.parse(csv.byteInputStream()).single()
        assertEquals(0.0, obs.customUnitCurrent, 0.0)
        assertEquals(100.0, obs.customUnitTotal, 0.0)
        assertNull(obs.durationMinutes)
    }

    @Test
    fun jsonRoundTrip() {
        val e = MediaEntry(
            title = "Blender",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Hours",
            customUnitCurrent = 12.5,
            customUnitTotal = 100.0,
            gamePlatforms = "Windows, Linux",
            externalId = "Q173136",
            externalSource = "Wikidata"
        )
        val back = JsonImporter.parse(JsonExporter.exportToJson(listOf(e)).byteInputStream()).single()
        assertEquals(MediaType.SOFTWARE, back.mediaType)
        assertEquals(12.5, back.customUnitCurrent, 0.0)
        assertEquals("Windows, Linux", back.gamePlatforms)
        assertEquals("Wikidata", back.externalSource)
    }

    @Test
    fun csvCompletedWithoutHoursFillsToTotal() {
        val csv = """
            title,type,status,hoursused,totalhours
            Obsidian,software,completed,,
            Zed,software,completed,,250
            GIMP,software,completed,40,100
        """.trimIndent()
        val entries = CsvImporter.parse(csv.byteInputStream())
        val obsidian = entries.first { it.title == "Obsidian" }
        assertEquals(100.0, obsidian.customUnitCurrent, 0.0)
        assertEquals(100.0, obsidian.customUnitTotal, 0.0)

        val zed = entries.first { it.title == "Zed" }
        assertEquals(250.0, zed.customUnitCurrent, 0.0)
        assertEquals(250.0, zed.customUnitTotal, 0.0)

        val gimp = entries.first { it.title == "GIMP" }
        assertEquals(40.0, gimp.customUnitCurrent, 0.0)
        assertEquals(100.0, gimp.customUnitTotal, 0.0)
    }

    @Test
    fun jsonKeepsStoredHours() {
        val e = MediaEntry(
            title = "GIMP",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.COMPLETED,
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Hours",
            customUnitCurrent = 40.0,
            customUnitTotal = 100.0
        )
        val back = JsonImporter.parse(JsonExporter.exportToJson(listOf(e)).byteInputStream()).single()
        assertEquals(MediaStatus.COMPLETED, back.status)
        assertEquals(40.0, back.customUnitCurrent, 0.0)
        assertEquals(100.0, back.customUnitTotal, 0.0)
    }
}
