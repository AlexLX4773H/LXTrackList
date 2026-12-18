package com.lx.tracklist.data.remote

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftwareMetadataMergeTest {

    private fun hit(
        src: String,
        id: String,
        title: String,
        dev: String? = null,
        wd: String? = null,
        fh: String? = null,
        asId: String? = null,
        icon: String? = null
    ) = SoftwareSearchResult(
        externalId = id,
        externalSource = src,
        title = title,
        developer = dev,
        wikidataId = wd,
        flathubId = fh,
        appStoreId = asId,
        iconUrl = icon
    )

    @Test fun mergesByCrossIdsAndKeepsWikidataAnchor() {
        val wd = hit("Wikidata", "Q173136", "Blender", "Blender Foundation", wd = "Q173136", fh = "org.blender.Blender")
        val fh = hit("Flathub", "org.blender.Blender", "Blender", "Blender Foundation", fh = "org.blender.Blender", icon = "https://dl.flathub.org/icon.png")
        val merged = SoftwareMetadataManager.mergeSearchResults("blender", listOf(listOf(wd), listOf(fh), emptyList()), 20)
        assertEquals(1, merged.size)
        assertEquals("Wikidata", merged[0].externalSource)
        assertEquals("https://dl.flathub.org/icon.png", merged[0].iconUrl)
    }

    @Test fun titleMergeNeedsCompatibleDeveloper() {
        val a = hit("Flathub", "a", "Notes", "Alpha Inc")
        val b = hit("App Store", "1", "Notes", "Beta LLC")
        assertEquals(2, SoftwareMetadataManager.mergeSearchResults("notes", listOf(listOf(a), listOf(b)), 20).size)
        val c = hit("App Store", "2", "Notes™", "alpha inc")
        assertEquals(1, SoftwareMetadataManager.mergeSearchResults("notes", listOf(listOf(a), listOf(c)), 20).size)
        val blank = hit("App Store", "3", "Notes", null)
        assertEquals(2, SoftwareMetadataManager.mergeSearchResults("notes", listOf(listOf(a), listOf(blank)), 20).size)
    }

    @Test fun rankingPutsExactTitleFirst() {
        val r = SoftwareMetadataManager.mergeSearchResults(
            "obs studio",
            listOf(
                listOf(hit("Wikidata", "Q1", "OBS Studio Tools", wd = "Q1")),
                listOf(hit("Flathub", "com.obsproject.Studio", "OBS Studio"))
            ),
            20
        )
        assertEquals("OBS Studio", r.first().title)
        assertEquals("blender", SoftwareMetadataManager.normalizeTitle("Blender® - 3D Creation Suite"))
    }

    @Test fun searchSurvivesOneProviderFailing() = runTest {
        val res = SoftwareMetadataManager.searchWith(
            "blender",
            20,
            wikidata = { Result.failure(java.io.IOException("429")) },
            flathub = { Result.success(listOf(hit("Flathub", "org.blender.Blender", "Blender"))) },
            appStore = { Result.success(emptyList()) }
        )
        assertEquals(1, res.getOrThrow().size)
    }

    @Test fun allProvidersFailingIsAnError() = runTest {
        val res = SoftwareMetadataManager.searchWith(
            "x",
            20,
            { Result.failure(Exception()) },
            { Result.failure(Exception()) },
            { Result.failure(Exception()) }
        )
        assertEquals(
            "Couldn't reach Wikidata, Flathub, or the App Store. Please check your connection and try again.",
            res.exceptionOrNull()?.message
        )
    }

    @Test fun detailsFieldPriority() {
        val wd = WikidataSoftwareEntity(
            qid = "Q173136",
            label = "Blender",
            description = "3D suite",
            aliases = listOf("Blender 3D"),
            enwikiTitle = "Blender (software)",
            developerIds = listOf("Q883799"),
            publisherIds = emptyList(),
            licenseIds = listOf("Q27016752"),
            osIds = listOf("Q1406", "Q14116"),
            platformIds = emptyList(),
            instanceOfIds = listOf("Q7397"),
            genreIds = emptyList(),
            websiteUrl = "https://www.blender.org",
            logoFile = "Blender.svg",
            releaseDateMillis = 757468800000L,
            latestVersion = "5.3",
            flathubId = "org.blender.Blender",
            appStoreId = null,
            isSoftware = true
        )
        val labels = mapOf(
            "Q883799" to "Blender Foundation",
            "Q27016752" to "GNU General Public License, version 2.0 or later",
            "Q1406" to "Microsoft Windows",
            "Q14116" to "macOS",
            "Q7397" to "software"
        )
        val intro = WikipediaIntro(
            extract = "Blender is a free and open-source 3D computer graphics software suite.",
            thumbnailUrl = "https://upload.wikimedia.org/thumb.png"
        )
        val fh = FlathubApp(
            appId = "org.blender.Blender",
            name = "Blender",
            summary = "3D creation suite",
            description = "Flathub desc",
            developerName = "Blender Foundation",
            license = "GPL-3.0",
            isFreeLicense = true,
            iconUrl = "https://dl.flathub.org/128x128/icon.png",
            categories = listOf("Graphics", "3D Graphics"),
            homepageUrl = "https://www.blender.org",
            latestVersion = "5.3"
        )

        val d = SoftwareMetadataManager.mergeDetails("Blender", wd, labels, intro, fh, null)!!
        assertEquals(listOf("Blender Foundation"), d.developers)
        assertTrue(d.description!!.startsWith("Blender is"))
        assertTrue(d.description!!.contains("\nLicense: GNU General Public License, version 2.0 or later"))
        assertEquals(listOf("Windows", "macOS", "Linux"), d.platforms)
        assertTrue(d.iconUrl!!.contains("128x128"))
        assertEquals(listOf("Graphics", "3D Graphics", "Open Source"), d.tags)
        assertEquals("Wikidata", d.externalSource)
        assertEquals("Q173136", d.externalId)
        assertTrue(d.description!!.endsWith("Wikipedia: https://en.wikipedia.org/wiki/Blender_(software)"))
    }
}
