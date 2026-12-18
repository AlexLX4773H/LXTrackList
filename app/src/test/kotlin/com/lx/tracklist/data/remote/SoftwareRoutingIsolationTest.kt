package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.ui.detail.DetailRefreshProvider
import com.lx.tracklist.ui.detail.DetailViewModel
import com.lx.tracklist.ui.edit.AddEditViewModel
import com.lx.tracklist.ui.edit.ExternalDbSource
import com.lx.tracklist.ui.edit.defaultTrackingUnitFor
import com.lx.tracklist.ui.library.supportsOngoingAiringFilter
import com.lx.tracklist.ui.search.SearchResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SoftwareRoutingIsolationTest {

    private val sw = MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)

    @Test fun addEditSourcesAreSoftwareOnly() {
        assertEquals(
            listOf(ExternalDbSource.WIKIDATA, ExternalDbSource.FLATHUB, ExternalDbSource.APP_STORE),
            AddEditViewModel.externalSyncSourcesFor(MediaType.SOFTWARE)
        )
        assertEquals(
            ExternalDbSource.WIKIDATA,
            AddEditViewModel.getDefaultSourceForType(MediaType.SOFTWARE, null, false, false)
        )
        assertEquals(TrackingUnit.CUSTOM, defaultTrackingUnitFor(MediaType.SOFTWARE))
    }

    @Test fun resolversSkipSoftware() {
        assertFalse(TachiyomiResolverManager.isEligibleForResolution(sw))
        assertFalse(TachiyomiResolverManager.isEligibleForResolution(sw.copy(externalId = null)))
    }

    @Test fun searchItemLinksNeverPointAtMal() {
        fun item(src: String, id: String) =
            SearchResultItem(externalId = id, externalSource = src, mediaType = MediaType.SOFTWARE, title = "Blender")

        assertEquals("https://www.wikidata.org/wiki/Q173136", item("Wikidata", "Q173136").webUrl)
        assertEquals("Open Wikidata", item("Wikidata", "Q173136").openWebLabel)
        assertEquals("https://flathub.org/apps/org.blender.Blender", item("Flathub", "org.blender.Blender").webUrl)
        assertEquals("Open Flathub", item("Flathub", "org.blender.Blender").openWebLabel)
        assertEquals("https://apps.apple.com/app/id1232780281", item("App Store", "1232780281").webUrl)
        assertEquals("Open App Store", item("App Store", "1232780281").openWebLabel)
    }

    @Test fun singleReleaseDateAndNoAiringFilter() {
        assertFalse(MediaType.SOFTWARE.supportsOngoingAiringFilter())
    }

    @Test fun relatedEntriesSkipAnimeProvidersForSoftware() {
        val plan = DetailViewModel.resolveDetailRefreshPlan(sw)
        assertEquals(DetailRefreshProvider.SOFTWARE, plan.provider)
        assertFalse(DetailViewModel.shouldSearchAnimeProvidersForRelated(plan, sw))
    }
}
