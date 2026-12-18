package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SoftwareMetadataProvidersTest {

    @Test
    fun seamDefaultsReturnEmptySearch() = runTest {
        val fake = fakeSoftwareProviders()
        val result = SoftwareMetadataManager.searchSoftwareInternal("blender", providers = fake)
        assertEquals(Result.success(emptyList<SoftwareSearchResult>()), result)
    }

    @Test
    fun allDetailFetchesFailingIsAFailureEvenWithAHit() = runTest {
        val hit = SoftwareSearchResult(
            externalId = "Q173136",
            externalSource = ExternalSources.WIKIDATA,
            title = "Blender",
            developer = "Blender Foundation",
            summary = "3D suite",
            wikidataId = "Q173136",
            flathubId = "org.blender.Blender"
        )
        val fake = fakeSoftwareProviders(
            wikidataEntity = { Result.failure(IOException("down")) },
            flathubApp = { Result.failure(IOException("down")) }
        )
        val result = SoftwareMetadataManager.fetchDetailsInternal(
            anchorTitle = "Blender",
            initialWdId = "Q173136",
            initialFhId = "org.blender.Blender",
            fallbackHit = hit,
            strict = false,
            providers = fake
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun strictPartialFailureIsAFailure() = runTest {
        val entity = sampleWikidataEntity(
            qid = "Q173136",
            label = "Blender",
            description = "3D suite",
            enwikiTitle = "Blender (software)"
        )
        val fake = fakeSoftwareProviders(
            wikidataEntity = { Result.success(entity) },
            wikipediaIntro = { Result.failure(IOException("wiki down")) }
        )
        val strictRes = SoftwareMetadataManager.fetchDetailsInternal(
            anchorTitle = "Blender",
            initialWdId = "Q173136",
            strict = true,
            providers = fake
        )
        assertTrue(strictRes.isFailure)

        val lenientRes = SoftwareMetadataManager.fetchDetailsInternal(
            anchorTitle = "Blender",
            initialWdId = "Q173136",
            strict = false,
            providers = fake
        )
        assertTrue(lenientRes.isSuccess)
        val details = lenientRes.getOrNull()!!
        assertEquals("Q173136", details.externalId)
        assertEquals("Blender", details.title)
        assertTrue(details.description!!.contains("3D suite"))
    }

    @Test
    fun syncResolveDoesNotFallBackToHitOnFailure() = runTest {
        val flathubHit = FlathubApp(
            appId = "org.blender.Blender",
            name = "Blender",
            summary = "3D creation suite",
            description = null,
            developerName = "Blender Foundation",
            license = "GPL-3.0",
            isFreeLicense = true,
            iconUrl = "https://dl.flathub.org/icon.png",
            categories = listOf("Graphics"),
            homepageUrl = null,
            latestVersion = null
        )
        val fake = fakeSoftwareProviders(
            flathubSearch = { _, _ -> Result.success(listOf(flathubHit)) },
            flathubApp = { Result.failure(IOException("down")) }
        )
        val entry = MediaEntry(
            title = "Blender",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING
        )
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(
            entry = entry,
            providers = fake
        )
        assertTrue(res.isFailure)
    }

    @Test
    fun notFoundIsNotAnError() = runTest {
        val flathubApp = FlathubApp(
            appId = "org.blender.Blender",
            name = "Blender",
            summary = "3D suite",
            description = "Full description",
            developerName = "Blender Foundation",
            license = "GPL-3.0",
            isFreeLicense = true,
            iconUrl = "https://dl.flathub.org/icon.png",
            categories = listOf("Graphics"),
            homepageUrl = "https://www.blender.org",
            latestVersion = "5.3"
        )
        val fake = fakeSoftwareProviders(
            wikidataEntity = { Result.success(null) },
            flathubApp = { Result.success(flathubApp) }
        )
        val res = SoftwareMetadataManager.fetchDetailsInternal(
            anchorTitle = "Blender",
            initialWdId = "Q999999",
            initialFhId = "org.blender.Blender",
            strict = true,
            providers = fake
        )
        assertTrue(res.isSuccess)
        val details = res.getOrNull()!!
        assertEquals("org.blender.Blender", details.externalId)
        assertEquals(ExternalSources.FLATHUB, details.externalSource)
        assertEquals(listOf("Blender Foundation"), details.developers)
    }

    @Test
    fun syncSkipsSameTitleHitFromDifferentDeveloper() = runTest {
        val q1 = sampleWikidataEntity(qid = "Q1", label = "Notes", developerIds = listOf("QDEV1"))
        val q2 = sampleWikidataEntity(qid = "Q2", label = "Notes", developerIds = listOf("QDEV2"))
        val fetchedQids = mutableListOf<String>()
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(q1, q2)) },
            wikidataLabels = { ids ->
                Result.success(
                    buildMap {
                        if ("QDEV1" in ids) put("QDEV1", "Google")
                        if ("QDEV2" in ids) put("QDEV2", "Apple Inc.")
                    }
                )
            },
            wikidataEntity = { qid ->
                fetchedQids.add(qid)
                when (qid) {
                    "Q1" -> Result.success(q1)
                    "Q2" -> Result.success(q2)
                    else -> Result.success(null)
                }
            }
        )
        val entry = MediaEntry(
            title = "Notes",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            creator = "Apple"
        )
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(
            entry = entry,
            providers = fake
        )
        assertTrue(res.isSuccess)
        assertEquals(listOf("Q2"), fetchedQids)
        assertEquals("Q2", res.getOrNull()?.externalId)
    }

    @Test
    fun syncWithNoCompatibleHitIsNoMatch() = runTest {
        val q1 = sampleWikidataEntity(qid = "Q1", label = "Notes", developerIds = listOf("QDEV1"))
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(q1)) },
            wikidataLabels = { Result.success(mapOf("QDEV1" to "Google")) }
        )
        val entry = MediaEntry(
            title = "Notes",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            creator = "Apple"
        )
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(
            entry = entry,
            providers = fake
        )
        assertEquals(Result.success<SoftwareDetails?>(null), res)
    }

    @Test
    fun blankCreatorStillMatchesTopHit() = runTest {
        val q1 = sampleWikidataEntity(qid = "Q1", label = "Notes", developerIds = listOf("QDEV1"))
        val q2 = sampleWikidataEntity(qid = "Q2", label = "Notes", developerIds = listOf("QDEV2"))
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(q1, q2)) },
            wikidataLabels = { ids ->
                Result.success(
                    buildMap {
                        if ("QDEV1" in ids) put("QDEV1", "Google")
                        if ("QDEV2" in ids) put("QDEV2", "Apple Inc.")
                    }
                )
            },
            wikidataEntity = { qid ->
                when (qid) {
                    "Q1" -> Result.success(q1)
                    "Q2" -> Result.success(q2)
                    else -> Result.success(null)
                }
            }
        )
        val entry = MediaEntry(
            title = "Notes",
            mediaType = MediaType.SOFTWARE,
            status = MediaStatus.WATCHING,
            creator = null
        )
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(
            entry = entry,
            providers = fake
        )
        assertTrue(res.isSuccess)
        assertEquals("Q1", res.getOrNull()?.externalId)
    }

    @Test
    fun syncMatchesHitByWikidataAlias() = runTest {
        val vlc = sampleWikidataEntity(qid = "Q171477", label = "VLC media player", aliases = listOf("VLC"))
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(vlc)) },
            wikidataEntity = { qid -> Result.success(vlc.takeIf { qid == "Q171477" }) }
        )
        val entry = MediaEntry(title = "VLC", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake)
        assertTrue(res.isSuccess)
        assertEquals("Q171477", res.getOrNull()?.externalId)
    }

    @Test
    fun syncPrefersExactTitleOverAliasMatch() = runTest {
        // The alias hit is listed first by the provider; the exact-title hit must still win.
        val aliasHit = sampleWikidataEntity(qid = "Q1", label = "Vortex Mod Manager Suite", aliases = listOf("Vortex"))
        val exactHit = sampleWikidataEntity(qid = "Q2", label = "Vortex")
        val entities = mapOf("Q1" to aliasHit, "Q2" to exactHit)
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(aliasHit, exactHit)) },
            wikidataEntity = { qid -> Result.success(entities[qid]) }
        )
        val entry = MediaEntry(title = "Vortex", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake)
        assertEquals("Q2", res.getOrNull()?.externalId)
    }

    @Test
    fun syncDoesNotMatchUnrelatedAlias() = runTest {
        val other = sampleWikidataEntity(qid = "Q5", label = "VLC media player", aliases = listOf("VideoLAN Client"))
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(other)) },
            wikidataEntity = { Result.success(other) }
        )
        val entry = MediaEntry(title = "VLC", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake)
        assertEquals(Result.success<SoftwareDetails?>(null), res)
    }

    @Test
    fun flathubOnlyMatchPicksUpWikidataThroughFlathubId() = runTest {
        val freecad = sampleWikidataEntity(qid = "Q251322", label = "FreeCAD", osIds = listOf("QWIN", "QMAC"))
        val statements = mutableListOf<Pair<String, String>>()
        val fake = fakeSoftwareProviders(
            flathubSearch = { _, _ -> Result.success(listOf(sampleFlathubApp("org.freecad.FreeCAD", "FreeCAD"))) },
            flathubApp = { id -> Result.success(sampleFlathubApp(id, "FreeCAD")) },
            wikidataByStatement = { prop, value ->
                statements += prop to value
                Result.success(if (prop == "P4655" && value == "org.freecad.FreeCAD") "Q251322" else null)
            },
            wikidataEntity = { qid -> Result.success(freecad.takeIf { qid == "Q251322" }) },
            wikidataLabels = { Result.success(mapOf("QWIN" to "Microsoft Windows", "QMAC" to "macOS")) }
        )
        val entry = MediaEntry(title = "FreeCAD", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val details = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake).getOrNull()!!
        assertEquals(listOf("P4655" to "org.freecad.FreeCAD"), statements)
        assertEquals("Q251322", details.externalId)
        assertEquals(ExternalSources.WIKIDATA, details.externalSource)
        assertEquals("org.freecad.FreeCAD", details.flathubId)
        assertEquals(listOf("Windows", "macOS", "Linux"), details.platforms)
    }

    @Test
    fun appStoreOnlyMatchPicksUpWikidataThroughAppStoreId() = runTest {
        val cricut = sampleWikidataEntity(qid = "Q9", label = "Design Space", osIds = listOf("QWIN"))
        val fake = fakeSoftwareProviders(
            appStoreSearch = { _, _, _ -> Result.success(listOf(sampleAppStoreApp("749471884", "Cricut Design Space"))) },
            appStoreLookup = { id, _ -> Result.success(sampleAppStoreApp(id, "Cricut Design Space")) },
            wikidataByStatement = { prop, value -> Result.success(if (prop == "P3861" && value == "749471884") "Q9" else null) },
            wikidataEntity = { qid -> Result.success(cricut.takeIf { qid == "Q9" }) },
            wikidataLabels = { Result.success(mapOf("QWIN" to "Microsoft Windows")) }
        )
        val entry = MediaEntry(title = "Cricut Design Space", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val details = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake).getOrNull()!!
        assertEquals("Q9", details.externalId)
        assertEquals(listOf("Windows", "iOS", "iPadOS"), details.platforms)
    }

    @Test
    fun storeHitAlsoUsesWikidataHitMatchedByAlias() = runTest {
        // The App Store hit matches the title exactly; Wikidata only knows the app as "Fusion 360" with an alias.
        val fusion = sampleWikidataEntity(
            qid = "Q110779090",
            label = "Fusion 360",
            aliases = listOf("Autodesk Fusion"),
            osIds = listOf("QWIN", "QMAC")
        )
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(listOf(fusion)) },
            wikidataEntity = { qid -> Result.success(fusion.takeIf { qid == "Q110779090" }) },
            wikidataLabels = { Result.success(mapOf("QWIN" to "Microsoft Windows", "QMAC" to "macOS")) },
            appStoreSearch = { _, _, _ -> Result.success(listOf(sampleAppStoreApp("991074843", "Autodesk Fusion"))) },
            appStoreLookup = { id, _ -> Result.success(sampleAppStoreApp(id, "Autodesk Fusion")) }
        )
        val entry = MediaEntry(title = "Autodesk Fusion", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val details = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake).getOrNull()!!
        assertEquals("Q110779090", details.externalId)
        assertEquals("991074843", details.appStoreId)
        assertEquals(listOf("Windows", "macOS", "iOS", "iPadOS"), details.platforms)
    }

    @Test
    fun storeOnlyMatchWithoutWikidataItemIsUnchanged() = runTest {
        val fake = fakeSoftwareProviders(
            flathubSearch = { _, _ -> Result.success(listOf(sampleFlathubApp("com.bambulab.BambuStudio", "Bambu Studio"))) },
            flathubApp = { id -> Result.success(sampleFlathubApp(id, "Bambu Studio")) },
            wikidataByStatement = { _, _ -> Result.success(null) }
        )
        val entry = MediaEntry(title = "Bambu Studio", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val details = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake).getOrNull()!!
        assertEquals("com.bambulab.BambuStudio", details.externalId)
        assertEquals(ExternalSources.FLATHUB, details.externalSource)
        assertEquals(listOf("Linux"), details.platforms)
    }

    @Test
    fun failedStatementLookupDoesNotFailTheSync() = runTest {
        val fake = fakeSoftwareProviders(
            flathubSearch = { _, _ -> Result.success(listOf(sampleFlathubApp("com.bambulab.BambuStudio", "Bambu Studio"))) },
            flathubApp = { id -> Result.success(sampleFlathubApp(id, "Bambu Studio")) },
            wikidataByStatement = { _, _ -> Result.failure(IOException("HTTP 429")) }
        )
        val entry = MediaEntry(title = "Bambu Studio", mediaType = MediaType.SOFTWARE, status = MediaStatus.WATCHING)
        val res = SoftwareMetadataManager.resolveSoftwareMetadataForSyncInternal(entry = entry, providers = fake)
        assertEquals("com.bambulab.BambuStudio", res.getOrNull()?.externalId)
    }

    @Test
    fun wikipediaInfoboxPlatformsAreMerged() = runTest {
        val git = sampleWikidataEntity(qid = "Q186055", label = "Git", enwikiTitle = "Git", osIds = listOf("QWIN"))
        val fake = fakeSoftwareProviders(
            wikidataEntity = { Result.success(git) },
            wikidataLabels = { Result.success(mapOf("QWIN" to "Microsoft Windows")) },
            wikipediaIntro = { Result.success(WikipediaIntro("Git is a version control system.", null, listOf("POSIX", "Linux", "macOS", "Windows"))) }
        )
        val details = SoftwareMetadataManager.fetchDetailsInternal(
            anchorTitle = "Git",
            initialWdId = "Q186055",
            providers = fake
        ).getOrNull()!!
        assertEquals(listOf("Windows", "macOS", "Linux"), details.platforms)
    }

    @Test
    fun mergedSearchHitKeepsAliases() {
        val flathub = SoftwareSearchResult(
            externalId = "org.videolan.VLC",
            externalSource = ExternalSources.FLATHUB,
            title = "VLC",
            flathubId = "org.videolan.VLC"
        )
        val wikidata = SoftwareSearchResult(
            externalId = "Q171477",
            externalSource = ExternalSources.WIKIDATA,
            title = "VLC media player",
            wikidataId = "Q171477",
            flathubId = "org.videolan.VLC",
            aliases = listOf("VLC", "VideoLAN Client")
        )
        val merged = SoftwareMetadataManager.mergeSearchResults("vlc", listOf(listOf(flathub), listOf(wikidata)), 10)
        assertEquals(listOf("VLC", "VideoLAN Client"), merged.single().aliases)
    }

    @Test
    fun searchLabelsAllIdsNotJustFifty() = runTest {
        val entities = (1..10).map { i ->
            sampleWikidataEntity(
                qid = "Q$i",
                label = "App $i",
                developerIds = listOf("QDEV_$i"),
                osIds = (1..5).map { j -> "QOS_${i}_$j" }
            )
        }
        val recordedIds = mutableListOf<String>()
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ -> Result.success(entities) },
            wikidataLabels = { ids ->
                recordedIds.addAll(ids)
                Result.success(ids.associateWith { id -> if (id.startsWith("QOS_")) "Linux" else "Dev $id" })
            }
        )
        val res = SoftwareMetadataManager.searchWikidataHits("App", providers = fake)
        assertTrue(res.isSuccess)
        val hits = res.getOrThrow()
        assertEquals(10, hits.size)
        assertEquals(60, recordedIds.distinct().size)
        assertTrue(hits[9].platforms.isNotEmpty())
    }

    private fun sampleFlathubApp(appId: String, name: String) = FlathubApp(
        appId = appId,
        name = name,
        summary = "$name summary",
        description = null,
        developerName = null,
        license = null,
        isFreeLicense = true,
        iconUrl = null,
        categories = emptyList(),
        homepageUrl = null,
        latestVersion = null
    )

    private fun sampleAppStoreApp(trackId: String, name: String) = AppStoreApp(
        trackId = trackId,
        name = name,
        developer = null,
        description = "$name description",
        artworkUrl = null,
        genres = emptyList(),
        rating = null,
        ratingCount = 0,
        version = null,
        releaseDateMillis = null,
        price = 0.0,
        viewUrl = null,
        sellerUrl = null,
        platforms = listOf("iOS", "iPadOS")
    )

    private fun sampleWikidataEntity(
        qid: String,
        label: String,
        description: String? = null,
        enwikiTitle: String? = null,
        developerIds: List<String> = emptyList(),
        osIds: List<String> = emptyList(),
        platformIds: List<String> = emptyList(),
        licenseIds: List<String> = emptyList(),
        aliases: List<String> = emptyList()
    ) = WikidataSoftwareEntity(
        qid = qid,
        label = label,
        description = description,
        aliases = aliases,
        enwikiTitle = enwikiTitle,
        developerIds = developerIds,
        publisherIds = emptyList(),
        licenseIds = licenseIds,
        osIds = osIds,
        platformIds = platformIds,
        instanceOfIds = listOf("Q7397"),
        genreIds = emptyList(),
        websiteUrl = null,
        logoFile = null,
        releaseDateMillis = null,
        latestVersion = null,
        flathubId = null,
        appStoreId = null,
        isSoftware = true
    )
}
