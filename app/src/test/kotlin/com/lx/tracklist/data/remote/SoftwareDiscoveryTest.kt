package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.Calendar
import java.util.TimeZone

class SoftwareDiscoveryTest {

    private data class BrowseCall(val srsearch: String, val offset: Int, val limit: Int)

    @Test
    fun mostPopularWithoutFiltersBrowsesEverySoftwareClass() = runTest {
        val calls = mutableListOf<BrowseCall>()
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { q, offset, limit ->
                calls.add(BrowseCall(q, offset, limit))
                Result.success(WikidataBrowsePage(emptyList(), hasMore = false))
            }
        )
        val page = SoftwareMetadataManager.discoverSoftwareInternal(SoftwareDiscoveryRequest(), fake).getOrThrow()
        assertEquals(emptyList<SoftwareSearchResult>(), page.hits)
        assertFalse(page.hasMore)
        val call = calls.single()
        assertTrue(call.srsearch.startsWith("haswbstatement:P31="))
        assertTrue(call.srsearch.contains("P31=Q7397"))
        assertTrue(call.srsearch.contains("P31=Q6368"))
        assertTrue(call.srsearch.contains(" haswbstatement:P306 "))
        assertTrue(call.srsearch.endsWith("-haswbstatement:P31=Q7889|P31=Q14204246"))
        assertEquals(0, call.offset)
        assertEquals(SoftwareMetadataManager.DISCOVERY_PAGE_SIZE, call.limit)
    }

    @Test
    fun genreAndPlatformFiltersGoIntoTheQuery() = runTest {
        val calls = mutableListOf<BrowseCall>()
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { q, offset, limit ->
                calls.add(BrowseCall(q, offset, limit))
                Result.success(WikidataBrowsePage(emptyList(), hasMore = false))
            }
        )
        SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(
                includedTags = setOf("Web Browser", "Open Source"),
                excludedTags = setOf("Text Editor"),
                includedPlatforms = setOf("Windows", "Web"),
                excludedPlatforms = setOf("Android"),
                page = 2
            ),
            fake
        )
        val expected = WikidataApiClient.buildBrowseQuery(
            classIds = listOf("Q6368", "Q845620"),
            includedPlatformIds = listOf("Q1406"),
            excludedPlatformIds = listOf("Q94"),
            excludedClassIds = listOf("Q131212", "Q522972")
        )
        assertEquals(expected, calls.single().srsearch)
        assertEquals(SoftwareMetadataManager.DISCOVERY_PAGE_SIZE, calls.single().offset)
    }

    @Test
    fun includedPlatformWithoutQidIsNotSentButStillFiltersLocally() = runTest {
        var query = ""
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { q, _, _ ->
                query = q
                Result.success(
                    WikidataBrowsePage(
                        listOf(
                            entity("Q1", "Web App", osIds = listOf("QWEB")),
                            entity("Q2", "Desktop App", osIds = listOf("Q1406"))
                        ),
                        hasMore = true
                    )
                )
            },
            wikidataLabels = { Result.success(mapOf("QWEB" to "web browser", "Q1406" to "Microsoft Windows")) }
        )
        val page = SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(includedPlatforms = setOf("Web")),
            fake
        ).getOrThrow()
        assertFalse(query.contains("P306"))
        assertEquals(listOf("Web App"), page.hits.map { it.title })
        assertTrue(page.hasMore)
    }

    @Test
    fun hitsCarryGenreTagsPlatformsAndPopularity() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { _, _, _ ->
                Result.success(
                    WikidataBrowsePage(
                        listOf(
                            entity(
                                "Q698", "Mozilla Firefox",
                                instanceOfIds = listOf("Q6368", "Q341"),
                                osIds = listOf("Q1406", "Q388"),
                                developerIds = listOf("Q9661"),
                                sitelinkCount = 162
                            )
                        ),
                        hasMore = false
                    )
                )
            },
            wikidataLabels = {
                Result.success(mapOf("Q1406" to "Microsoft Windows", "Q388" to "Linux", "Q9661" to "Mozilla Foundation"))
            }
        )
        val hit = SoftwareMetadataManager.discoverSoftwareInternal(SoftwareDiscoveryRequest(), fake).getOrThrow().hits.single()
        assertEquals(ExternalSources.WIKIDATA, hit.externalSource)
        assertEquals(listOf("Web Browser", "Open Source"), hit.tags)
        assertEquals(listOf("Windows", "Linux"), hit.platforms)
        assertEquals("Mozilla Foundation", hit.developer)
        assertEquals(SoftwarePopularity.fromSitelinks(162), hit.popularity)
    }

    @Test
    fun resultsAreFilteredLocallyAndKeepTheirRankWithObscureItemsLast() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { _, _, _ ->
                Result.success(
                    WikidataBrowsePage(
                        listOf(
                            entity("Q0", "Obscure", osIds = listOf("Q1406"), sitelinkCount = 1),
                            entity("Q1", "Small", osIds = listOf("Q1406"), sitelinkCount = 5),
                            entity("Q2", "Big", osIds = listOf("Q1406"), sitelinkCount = 100),
                            entity("Q3", "Linux Only", osIds = listOf("Q388"), sitelinkCount = 50)
                        ),
                        hasMore = true
                    )
                )
            },
            wikidataLabels = { Result.success(mapOf("Q1406" to "Microsoft Windows", "Q388" to "Linux")) }
        )
        val page = SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(includedPlatforms = setOf("Windows")),
            fake
        ).getOrThrow()
        assertEquals(listOf("Small", "Big", "Obscure"), page.hits.map { it.title })
        assertTrue(page.hasMore)
    }

    @Test
    fun includedTagsMustAllMatchWhileGenresMatchAny() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { _, _, _ ->
                Result.success(
                    WikidataBrowsePage(
                        listOf(
                            entity("Q1", "Free Browser", instanceOfIds = listOf("Q6368", "Q506883")),
                            entity("Q2", "Closed Browser", instanceOfIds = listOf("Q6368", "Q218616")),
                            entity("Q3", "Free Editor", instanceOfIds = listOf("Q131212", "Q506883")),
                            entity("Q4", "Free Player", instanceOfIds = listOf("Q210337", "Q506883"))
                        ),
                        hasMore = false
                    )
                )
            }
        )
        val page = SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(includedTags = setOf("Web Browser", "Text Editor", "Open Source")),
            fake
        ).getOrThrow()
        assertEquals(listOf("Free Browser", "Free Editor"), page.hits.map { it.title })
    }

    @Test
    fun byYearSearchesEachYearNewestFirstAndInterleaves() = runTest {
        val years = mutableListOf<Int>()
        val fake = fakeSoftwareProviders(
            wikidataBrowseReleasedIn = { year, offset, _ ->
                years.add(year)
                assertEquals(0, offset)
                val list = when (year) {
                    2024 -> listOf(entity("Q1", "New", sitelinkCount = 10), entity("Q2", "Shared", sitelinkCount = 40))
                    else -> listOf(entity("Q2", "Shared", sitelinkCount = 40), entity("Q3", "Older", sitelinkCount = 90))
                }
                Result.success(WikidataBrowsePage(list, hasMore = year == 2023))
            },
            wikidataBrowse = { _, _, _ -> error("By Year must not use the popularity browse") }
        )
        val page = SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(byYear = true, startYear = 2023, endYear = 2024),
            fake
        ).getOrThrow()
        assertEquals(listOf(2024, 2023), years)
        assertEquals(listOf("New", "Shared", "Older"), page.hits.map { it.title })
        assertTrue(page.hasMore)
    }

    @Test
    fun byYearKeepsAppsAndDropsOtherInfoboxSubjects() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataBrowseReleasedIn = { _, _, _ ->
                Result.success(
                    WikidataBrowsePage(
                        listOf(
                            entity("Q1", "App", instanceOfIds = listOf("Q620615")),
                            entity("Q2", "Design Language", instanceOfIds = listOf("Q1172480")),
                            entity("Q3", "Tool With OS", instanceOfIds = listOf("Q999"), osIds = listOf("Q1406")),
                            entity("Q4", "Older Release", releaseDateMillis = millisOf(2023)),
                            entity("Q5", "Same Year", releaseDateMillis = millisOf(2025))
                        ),
                        hasMore = false
                    )
                )
            }
        )
        val page = SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(byYear = true, startYear = 2025, endYear = 2025),
            fake
        ).getOrThrow()
        assertEquals(listOf("App", "Tool With OS", "Same Year"), page.hits.map { it.title })
    }

    @Test
    fun byYearCapsTheRangeToTheMostRecentYears() = runTest {
        val years = mutableListOf<Int>()
        val fake = fakeSoftwareProviders(
            wikidataBrowseReleasedIn = { year, _, _ ->
                years.add(year)
                Result.success(WikidataBrowsePage(emptyList(), hasMore = false))
            }
        )
        SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(byYear = true, startYear = 2000, endYear = 2024, page = 3),
            fake
        )
        assertEquals((2024 downTo 2024 - SoftwareMetadataManager.MAX_DISCOVERY_YEARS + 1).toList(), years)
    }

    @Test
    fun byYearPagesUseAnOffsetPerYear() = runTest {
        val offsets = mutableListOf<Pair<Int, Int>>()
        val fake = fakeSoftwareProviders(
            wikidataBrowseReleasedIn = { year, offset, limit ->
                offsets.add(year to offset)
                assertEquals(SoftwareMetadataManager.DISCOVERY_PAGE_SIZE, limit)
                Result.success(WikidataBrowsePage(emptyList(), hasMore = false))
            }
        )
        SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(byYear = true, startYear = 2015, endYear = 2015, page = 2),
            fake
        )
        assertEquals(listOf(2015 to SoftwareMetadataManager.DISCOVERY_PAGE_SIZE), offsets)
    }

    @Test
    fun browseFailureIsAFailure() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataBrowse = { _, _, _ -> Result.failure(IOException("down")) }
        )
        val result = SoftwareMetadataManager.discoverSoftwareInternal(SoftwareDiscoveryRequest(), fake)
        assertTrue(result.isFailure)
    }

    @Test
    fun byYearFailsOnlyWhenEveryYearFails() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataBrowseReleasedIn = { year, _, _ ->
                if (year == 2024) Result.failure(IOException("down"))
                else Result.success(WikidataBrowsePage(listOf(entity("Q3", "Older")), hasMore = false))
            }
        )
        val ok = SoftwareMetadataManager.discoverSoftwareInternal(
            SoftwareDiscoveryRequest(byYear = true, startYear = 2023, endYear = 2024),
            fake
        )
        assertEquals(listOf("Older"), ok.getOrThrow().hits.map { it.title })

        val allDown = fakeSoftwareProviders(
            wikidataBrowseReleasedIn = { _, _, _ -> Result.failure(IOException("down")) }
        )
        assertTrue(
            SoftwareMetadataManager.discoverSoftwareInternal(
                SoftwareDiscoveryRequest(byYear = true, startYear = 2024, endYear = 2024),
                allDown
            ).isFailure
        )
    }

    @Test
    fun searchHitsAlsoCarryTagsAndPopularity() = runTest {
        val fake = fakeSoftwareProviders(
            wikidataSearch = { _, _ ->
                Result.success(listOf(entity("Q251322", "FreeCAD", instanceOfIds = listOf("Q15548076"), sitelinkCount = 33)))
            }
        )
        val hit = SoftwareMetadataManager.searchWikidataHits("freecad", fake).getOrThrow().single()
        assertEquals(listOf("CAD & Engineering"), hit.tags)
        assertEquals(SoftwarePopularity.fromSitelinks(33), hit.popularity)
    }

    @Test
    fun popularityScalesOnALogScale() {
        assertEquals(0.0, SoftwarePopularity.fromSitelinks(0)!!, 1e-9)
        assertEquals(1.0, SoftwarePopularity.fromSitelinks(300)!!, 1e-9)
        assertEquals(1.0, SoftwarePopularity.fromSitelinks(5000)!!, 1e-9)
        assertTrue(SoftwarePopularity.fromSitelinks(30)!! < SoftwarePopularity.fromSitelinks(100)!!)
        assertEquals(1.0, SoftwarePopularity.fromInstalls(1_000_000)!!, 1e-9)
        assertEquals(1.0, SoftwarePopularity.fromRatingCount(10_000_000)!!, 1e-9)
        assertNull(SoftwarePopularity.fromInstalls(null))
        assertNull(SoftwarePopularity.fromRatingCount(0))
    }

    @Test
    fun storeHitsCarryPopularity() {
        val flathub = FlathubApp(
            appId = "org.freecad.FreeCAD", name = "FreeCAD", summary = null, description = null,
            developerName = null, license = null, isFreeLicense = true, iconUrl = null,
            categories = emptyList(), homepageUrl = null, latestVersion = null, installsLastMonth = 28780
        )
        assertEquals(SoftwarePopularity.fromInstalls(28780), flathub.toSearchResult().popularity)

        val appStore = AppStoreApp(
            trackId = "1", name = "Fusion", developer = null, description = null, artworkUrl = null,
            genres = emptyList(), rating = 4.5f, ratingCount = 2500, version = null, releaseDateMillis = null,
            price = 0.0, viewUrl = null, sellerUrl = null, platforms = listOf("iOS")
        )
        assertEquals(SoftwarePopularity.fromRatingCount(2500), appStore.toSearchResult().popularity)
    }

    @Test
    fun flathubSearchHitReadsInstallsLastMonth() {
        val apps = FlathubApiClient.parseSearchHits(
            """{"hits":[{"app_id":"org.freecad.FreeCAD","name":"FreeCAD","installs_last_month":28780}]}"""
        )
        assertEquals(28780L, apps.single().installsLastMonth)
    }

    @Test
    fun mergedHitKeepsTheHighestPopularity() {
        val wd = SoftwareSearchResult(
            externalId = "Q251322", externalSource = ExternalSources.WIKIDATA, title = "FreeCAD",
            wikidataId = "Q251322", flathubId = "org.freecad.FreeCAD", popularity = 0.4
        )
        val fh = SoftwareSearchResult(
            externalId = "org.freecad.FreeCAD", externalSource = ExternalSources.FLATHUB, title = "FreeCAD",
            flathubId = "org.freecad.FreeCAD", popularity = 0.7
        )
        val merged = SoftwareMetadataManager.mergeSearchResults("freecad", listOf(listOf(wd), listOf(fh)), 10).single()
        assertEquals(0.7, merged.popularity!!, 1e-9)
    }

    private fun entity(
        qid: String,
        label: String,
        instanceOfIds: List<String> = listOf("Q7397"),
        osIds: List<String> = emptyList(),
        developerIds: List<String> = emptyList(),
        sitelinkCount: Int = 0,
        releaseDateMillis: Long? = null
    ) = WikidataSoftwareEntity(
        qid = qid,
        label = label,
        description = null,
        aliases = emptyList(),
        enwikiTitle = null,
        developerIds = developerIds,
        publisherIds = emptyList(),
        licenseIds = emptyList(),
        osIds = osIds,
        platformIds = emptyList(),
        instanceOfIds = instanceOfIds,
        genreIds = emptyList(),
        websiteUrl = null,
        logoFile = null,
        releaseDateMillis = releaseDateMillis,
        latestVersion = null,
        flathubId = null,
        appStoreId = null,
        isSoftware = true,
        sitelinkCount = sitelinkCount
    )

    private fun millisOf(year: Int): Long = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(year, Calendar.JUNE, 1)
    }.timeInMillis
}
