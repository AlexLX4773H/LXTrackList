package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.util.ExternalLinkHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareSyncTest {

    @Test
    fun syncPreservesUserFields() {
        val user = MediaEntry(
            title = "My Blender",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.ON_HOLD,
            score = 9,
            customUnitCurrent = 42.0,
            customUnitTotal = 300.0,
            trackingUnit = TrackingUnit.CUSTOM,
            customUnitLabel = "Hours",
            gamePlatforms = "Windows",
            userComments = "mine",
            coverImageUri = "content://local/cover.png"
        )
        val d = SoftwareDetails(
            externalId = "Q173136",
            externalSource = "Wikidata",
            title = "Blender",
            description = "Body",
            developers = listOf("Blender Foundation"),
            iconUrl = "https://x/icon.png",
            platforms = listOf("macOS", "Linux"),
            tags = listOf("Graphics"),
            releaseDateMillis = 757468800000L
        )
        val out = SoftwareSyncManager.applySyncedSoftwareDetails(
            user,
            d,
            forceRefresh = true,
            replaceCustomCovers = false,
            now = 1L
        )
        assertEquals("My Blender", out.title)
        assertEquals(MediaStatus.ON_HOLD, out.status)
        assertEquals(9, out.score)
        assertEquals(42.0, out.customUnitCurrent, 0.0)
        assertEquals(300.0, out.customUnitTotal, 0.0)
        assertEquals("Windows, macOS, Linux", out.gamePlatforms)
        assertEquals("content://local/cover.png", out.coverImageUri) // custom cover kept
        assertEquals("Blender Foundation", out.creator)
        assertEquals("Q173136", out.externalId)
        assertTrue(out.alternateTitle!!.contains("Blender"))
        assertEquals(1L, out.lastMetadataSyncAt)
    }

    @Test
    fun fillOnlyWhenNotForced() {
        val e = MediaEntry(
            title = "Blender",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            creator = "Kept",
            description = "Kept desc"
        )
        val out = SoftwareSyncManager.applySyncedSoftwareDetails(
            e,
            SoftwareDetails("Q1", "Wikidata", "Blender", description = "New", developers = listOf("New Dev")),
            forceRefresh = false,
            replaceCustomCovers = false,
            now = 1L
        )
        assertEquals("Kept", out.creator)
        assertEquals("Kept desc", out.description)
    }

    @Test
    fun brokenCoverReplacesOnlyTheCover() {
        val entry = MediaEntry(
            title = "Blender",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            creator = "Me",
            description = "Mine",
            tags = "Mine",
            coverImageUri = "https://old.example/broken.png"
        )
        val details = SoftwareDetails(
            externalId = "Q173136",
            externalSource = "Wikidata",
            title = "Blender",
            description = "New description",
            developers = listOf("Blender Foundation"),
            iconUrl = "https://new.example/icon.png",
            tags = listOf("Graphics", "3D")
        )
        val out = SoftwareSyncManager.applySyncedSoftwareDetails(
            entry = entry,
            details = details,
            forceRefresh = false,
            isCoverBroken = true,
            now = 1L
        )
        assertEquals("https://new.example/icon.png", out.coverImageUri)
        assertEquals("Me", out.creator)
        assertEquals("Mine", out.description)
        assertEquals("Mine", out.tags)
    }

    @Test
    fun openOptions() {
        val opts = ExternalLinkHelper.buildSoftwareOpenOptions(
            "Blender",
            "Q173136",
            "Wikidata",
            "https://www.blender.org",
            "https://en.wikipedia.org/wiki/Blender_(software)"
        )
        assertEquals(listOf("Wikidata", "Wikipedia", "Flathub", "Official website"), opts.map { it.title })
        assertEquals("https://www.wikidata.org/wiki/Q173136", opts[0].url)
        assertEquals("https://en.wikipedia.org/wiki/Blender_(software)", opts[1].url)
        assertEquals("https://flathub.org/apps/search?q=Blender", opts[2].url)

        val store = ExternalLinkHelper.buildSoftwareOpenOptions("Notion", "1232780281", "App Store", null, null)
        assertEquals(listOf("Wikidata", "Flathub", "App Store"), store.map { it.title })
        assertEquals("https://apps.apple.com/app/id1232780281", store[2].url)
    }

    @Test
    fun eligibilityAndNeedsSync() {
        val e = MediaEntry(title = "Blender", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        org.junit.Assert.assertTrue(SoftwareSyncManager.isSoftwareSource(e))
        org.junit.Assert.assertTrue(SoftwareSyncManager.isSoftwareSource(e.copy(externalSource = "App Store", externalId = "1")))
        org.junit.Assert.assertFalse(SoftwareSyncManager.isSoftwareSource(e.copy(mediaType = MediaType.GAME)))
        org.junit.Assert.assertTrue(SoftwareSyncManager.needsSync(e, forceRefresh = false)) // no cover/creator/description
        val complete = e.copy(
            coverImageUri = "https://x",
            creator = "Blender Foundation",
            description = "d",
            externalId = "Q173136",
            externalSource = "Wikidata",
            lastMetadataSyncAt = System.currentTimeMillis()
        )
        org.junit.Assert.assertFalse(SoftwareSyncManager.needsSync(complete, forceRefresh = false))
        org.junit.Assert.assertTrue(SoftwareSyncManager.needsSync(complete, forceRefresh = true))
    }
}
