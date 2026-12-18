package com.lx.tracklist.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class WikidataBrowseParsingTest {

    @Test
    fun browseQueryCombinesClassesPlatformsAndExclusions() {
        val query = WikidataApiClient.buildBrowseQuery(
            classIds = listOf("Q6368", "Q845620", "Q6368"),
            includedPlatformIds = listOf("Q1406", "Q14116"),
            excludedPlatformIds = listOf("Q94"),
            excludedClassIds = listOf("Q131212")
        )
        assertEquals(
            "haswbstatement:P31=Q6368|P31=Q845620 " +
                "haswbstatement:P306=Q1406|P400=Q1406|P306=Q14116|P400=Q14116 " +
                "-haswbstatement:P31=Q131212 " +
                "-haswbstatement:P306=Q94|P400=Q94 " +
                "-haswbstatement:P31=Q7889|P31=Q14204246",
            query
        )
    }

    @Test
    fun browseQueryWithOnlyClasses() {
        assertEquals(
            "haswbstatement:P31=Q7397 -haswbstatement:P31=Q7889|P31=Q14204246",
            WikidataApiClient.buildBrowseQuery(listOf("Q7397"), emptyList(), emptyList(), emptyList())
        )
    }

    @Test
    fun browseQueryCanRequireAnOperatingSystem() {
        assertEquals(
            "haswbstatement:P31=Q7397 haswbstatement:P306 -haswbstatement:P31=Q7889|P31=Q14204246",
            WikidataApiClient.buildBrowseQuery(listOf("Q7397"), emptyList(), emptyList(), emptyList(), requireOperatingSystem = true)
        )
        // An included platform already requires P306/P400.
        assertEquals(
            "haswbstatement:P31=Q7397 haswbstatement:P306=Q388|P400=Q388 -haswbstatement:P31=Q7889|P31=Q14204246",
            WikidataApiClient.buildBrowseQuery(listOf("Q7397"), listOf("Q388"), emptyList(), emptyList(), requireOperatingSystem = true)
        )
    }

    @Test
    fun browseUrlRanksByPageViewsAndPages() {
        val url = WikidataApiClient.buildBrowseSearchUrl("haswbstatement:P31=Q6368", offset = 30, limit = 30)
        assertTrue(url.startsWith("https://www.wikidata.org/w/api.php?action=query&list=search&srsearch="))
        assertTrue(url.contains("&srsort=relevance&srqiprofile=popular_inclinks_pv"))
        assertTrue(url.contains("&srlimit=30&sroffset=30"))
        val srsearch = url.substringAfter("srsearch=").substringBefore("&")
        assertEquals("haswbstatement:P31=Q6368", URLDecoder.decode(srsearch, "UTF-8"))
    }

    @Test
    fun searchPageReadsQidsAndContinuation() {
        val page = WikidataApiClient.parseSearchPage(FIXTURE_BROWSE_PAGE)
        assertEquals(listOf("Q1575", "Q41242", "Q48524"), page.ids)
        assertTrue(page.hasMore)
        val last = WikidataApiClient.parseSearchPage("""{"query":{"search":[{"ns":0,"title":"Q1575"}]}}""")
        assertEquals(listOf("Q1575"), last.ids)
        assertFalse(last.hasMore)
        assertEquals(emptyList<String>(), WikidataApiClient.parseSearchPage("not json").ids)
    }

    @Test
    fun wikipediaYearSearchUrlLooksForTheInfoboxReleaseYear() {
        val url = WikidataApiClient.buildWikipediaYearSearchUrl(2015, offset = 0, limit = 30)
        assertTrue(url.startsWith("https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch="))
        val gsrsearch = URLDecoder.decode(url.substringAfter("gsrsearch=").substringBefore("&"), "UTF-8")
        assertEquals("hastemplate:\"Infobox software\" insource:\"released Start date and age 2015\"", gsrsearch)
        assertTrue(url.contains("&gsrnamespace=0&gsrlimit=30&gsroffset=0&gsrsort=relevance&gsrqiprofile=popular_inclinks_pv"))
        assertTrue(url.contains("&prop=pageprops&ppprop=wikibase_item"))
        assertTrue(url.contains("&formatversion=2"))
    }

    @Test
    fun wikipediaYearSearchReturnsQidsInRankOrder() {
        val page = WikidataApiClient.parseWikipediaYearSearch(FIXTURE_YEAR_SEARCH)
        // Pages come back unordered; "index" is the search rank. The page without an item is skipped.
        assertEquals(listOf("Q22907849", "Q202044", "Q19841877"), page.ids)
        assertTrue(page.hasMore)
    }

    @Test
    fun entitiesUrlCanAskForEverySitelink() {
        val filtered = WikidataApiClient.buildEntitiesUrl(listOf("Q1"), "sitelinks")
        assertTrue(filtered.contains("&sitefilter=enwiki"))
        val all = WikidataApiClient.buildEntitiesUrl(listOf("Q1"), "sitelinks", allSitelinks = true)
        assertFalse(all.contains("sitefilter"))
    }

    @Test
    fun entityCountsSitelinksAndStillReadsEnglishTitle() {
        val entity = WikidataApiClient.parseEntities(FIXTURE_SITELINKS).single()
        assertEquals(3, entity.sitelinkCount)
        assertEquals("Mozilla Firefox", entity.enwikiTitle)
    }

    private companion object {
        val FIXTURE_BROWSE_PAGE = """
            {"batchcomplete":"","continue":{"sroffset":6,"continue":"-||"},
             "query":{"searchinfo":{"totalhits":240},"search":[
               {"ns":0,"title":"Q1575","pageid":2038},
               {"ns":0,"title":"Q41242","pageid":43534},
               {"ns":0,"title":"Q48524","pageid":50500}]}}
        """.trimIndent()

        val FIXTURE_YEAR_SEARCH = """
            {"batchcomplete":true,"continue":{"gsroffset":3,"continue":"gsroffset||"},
             "query":{"pages":[
               {"pageid":20556944,"ns":0,"title":"Tor (network)","index":2,"pageprops":{"wikibase_item":"Q202044"}},
               {"pageid":46561507,"ns":0,"title":"Visual Studio Code","index":3,"pageprops":{"wikibase_item":"Q19841877"}},
               {"pageid":1,"ns":0,"title":"No item","index":4},
               {"pageid":49271581,"ns":0,"title":"Discord","index":1,"pageprops":{"wikibase_item":"Q22907849"}}]}}
        """.trimIndent()

        val FIXTURE_SITELINKS = """
            {"entities":{"Q698":{"id":"Q698","labels":{"en":{"language":"en","value":"Mozilla Firefox"}},
              "claims":{"P31":[{"rank":"normal","mainsnak":{"snaktype":"value","datavalue":{"value":{"id":"Q6368"}}}}]},
              "sitelinks":{
                "enwiki":{"site":"enwiki","title":"Mozilla Firefox"},
                "dewiki":{"site":"dewiki","title":"Mozilla Firefox"},
                "frwiki":{"site":"frwiki","title":"Mozilla Firefox"}}}}}
        """.trimIndent()
    }
}
