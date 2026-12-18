package com.lx.tracklist.data.model

import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncRouter
import com.lx.tracklist.ui.search.SearchCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class SoftwareCategoryTest {

    @Test fun softwareLabelsAndVerbs() {
        assertEquals(MediaType.SOFTWARE, MediaType.entries.last())
        assertEquals("Software", MediaType.SOFTWARE.displayName)
        assertEquals("Software", MediaType.SOFTWARE.singularName)
        assertFalse(MediaType.SOFTWARE.isWatchType || MediaType.SOFTWARE.isReadType ||
            MediaType.SOFTWARE.isPlayType || MediaType.SOFTWARE.isListenType)
        assertEquals("Developer", MediaType.SOFTWARE.getCreatorRoleLabel())
        assertEquals(listOf("Use", "Used", "Using"),
            listOf(MediaType.SOFTWARE.consumeVerb(), MediaType.SOFTWARE.consumeVerbPast(), MediaType.SOFTWARE.consumeVerbIng()))
        assertEquals(listOf("Revisit", "Revisiting", "Revisited", "Times Revisited"),
            listOf(MediaType.SOFTWARE.repeatVerb(), MediaType.SOFTWARE.repeatingLabel(),
                MediaType.SOFTWARE.repeatedLabel(), MediaType.SOFTWARE.timesRepeatedLabel()))
        assertEquals("My Usage Dates", MediaType.SOFTWARE.personalDatesLabel())
        assertEquals("UNRELEASED", MediaType.SOFTWARE.unreleasedBadge())
        assertNull(MediaType.SOFTWARE.ongoingBadge())
        assertEquals(listOf("Using", "Plan to Use", "Completed", "On Hold", "Dropped"),
            MediaStatus.entries.map { it.getDisplayLabel(MediaType.SOFTWARE) })
    }

    @Test fun softwareTypeAndStatusAliases() {
        listOf("SOFTWARE", "software", "Softwares", "app", "Apps", "application", "Applications", "program", "PROGRAMS")
            .forEach { assertEquals(it, MediaType.SOFTWARE, MediaType.fromStringOrNull(it)) }
        assertNull(MediaType.fromStringOrNull("tool"))
        assertEquals(MediaStatus.WATCHING, MediaStatus.fromStringOrNull("USING"))
        assertEquals(MediaStatus.COMPLETED, MediaStatus.fromStringOrNull("used"))
        assertEquals(MediaStatus.PLAN_TO_WATCH, MediaStatus.fromStringOrNull("Plan to Use"))
        assertEquals(MediaStatus.PLAN_TO_WATCH, MediaStatus.fromStringOrNull("want_to_use"))
    }

    @Test fun softwareUnitsSourcesRoutingAndCategory() {
        assertEquals(TrackingUnit.CUSTOM, TrackingUnit.sanitizeForMediaType(TrackingUnit.CHAPTERS, MediaType.SOFTWARE))
        assertEquals(TrackingUnit.CUSTOM, TrackingUnit.sanitizeForMediaType(TrackingUnit.PERCENTAGE, MediaType.SOFTWARE))
        assertEquals("Software • Hours", CustomCategory(name = "Work Apps", mediaType = MediaType.SOFTWARE).summarySubtitle())
        assertEquals("\"Software\" is a reserved category name.", validateCustomCategoryName("Software"))
        assertEquals(listOf("Wikidata", "Flathub", "App Store"), ExternalSources.editableDatabaseSourcesFor(MediaType.SOFTWARE))
        assertEquals(SyncJob.SOFTWARE, SyncRouter.jobFor(MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)))
        assertEquals("Software Sync", SyncJob.SOFTWARE.displayName)
        assertEquals(MediaType.SOFTWARE, SearchCategory.SOFTWARE.toMediaType())
        assertEquals("Wikidata / Flathub / App Store", SearchCategory.SOFTWARE.sourceName)
    }

    @Test fun appStoreSourceIsNotAppleMusic() {
        assertEquals("Wikidata", ExternalSources.canonical("wikidata"))
        assertEquals("Flathub", ExternalSources.canonical("FLATHUB"))
        assertEquals("App Store", ExternalSources.canonical("app store"))
        assertEquals("App Store", ExternalSources.canonical("APPSTORE"))
        assertEquals("App Store", ExternalSources.canonical("APP_STORE"))
        assertEquals("Apple Music", ExternalSources.canonical("iTunes")) // unchanged
    }
}
