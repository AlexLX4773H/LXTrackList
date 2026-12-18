package com.lx.tracklist.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WikidataSoftwareParsingTest {

    @Test fun searchUrlAndUserAgent() {
        assertEquals(
            "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=Blender%203D&language=en&uselang=en&type=item&limit=10&format=json",
            WikidataApiClient.buildSearchUrl("Blender 3D")
        )
    }

    @Test fun requestsCarryAppUserAgent() {
        assertEquals(
            TmdbDnsHelper.USER_AGENT,
            WikidataApiClient.newRequest("https://www.wikidata.org/w/api.php").header("User-Agent")
        )
        assertTrue(HostRateLimiter.minIntervalForHost("www.wikidata.org") >= 350L)
        assertTrue(HostRateLimiter.minIntervalForHost("en.wikipedia.org") >= 350L)
        assertEquals(300L, HostRateLimiter.minIntervalForHost("itunes.apple.com")) // shared with Music, unchanged
    }

    @Test fun thinSoftwareItemsAreKept() {
        // Entity with only P31 = Q7397 (software), a description and an enwiki sitelink → isSoftware == true
        assertTrue(WikidataApiClient.parseEntities(FIXTURE_THIN_SOFTWARE).single().isSoftware)
    }

    @Test fun parsesSoftwareEntityAndFiltersNonSoftware() {
        val entities = WikidataApiClient.parseEntities(FIXTURE_ENTITIES)
        val blender = entities.single { it.qid == "Q173136" }
        assertTrue(blender.isSoftware)
        assertFalse(entities.single { it.qid == "Q506791" }.isSoftware)
        assertEquals("Blender (software)", blender.enwikiTitle)
        assertEquals("https://www.blender.org", blender.websiteUrl)
        assertEquals("5.3", blender.latestVersion)
        assertEquals("org.blender.Blender", blender.flathubId)
        assertEquals(listOf("Q883799"), blender.developerIds)
        assertEquals(757468800000L, blender.releaseDateMillis) // +1994-01-02, precision 11
    }

    @Test fun videoGamesAreNotSoftware() {
        // Entity with P31 = Q7889 and P178/P400 present → isSoftware == false
        assertFalse(WikidataApiClient.parseEntities(FIXTURE_GAME).single().isSoftware)
    }

    @Test fun descriptionExclusionRule() {
        assertFalse(WikidataApiClient.isVideoGameDescription("video game digital distribution service"))
        assertFalse(WikidataApiClient.isVideoGameDescription("video game console emulator"))
        assertFalse(WikidataApiClient.isVideoGameDescription("game engine developed by Unity Technologies"))
        assertFalse(WikidataApiClient.isVideoGameDescription("free and open-source 3D computer graphics software"))
        assertTrue(WikidataApiClient.isVideoGameDescription("2015 video game"))
        assertTrue(WikidataApiClient.isVideoGameDescription("video game developed by Valve"))
        assertTrue(WikidataApiClient.isVideoGameDescription("action role-playing video game series"))
        assertFalse(WikidataApiClient.isVideoGameDescription("platform game for Nintendo Switch"))
        assertFalse(WikidataApiClient.isVideoGameDescription(null))
    }

    @Test fun timePrecision() {
        assertEquals(757468800000L, WikidataApiClient.parseWikidataTime("+1994-01-02T00:00:00Z", 11))
        assertEquals(1049155200000L, WikidataApiClient.parseWikidataTime("+2003-04-00T00:00:00Z", 10))
        assertEquals(1041379200000L, WikidataApiClient.parseWikidataTime("+2003-00-00T00:00:00Z", 9))
        assertNull(WikidataApiClient.parseWikidataTime("garbage", 11))
    }

    @Test fun labelsIntroAndLogo() {
        assertEquals(
            mapOf("Q883799" to "Blender Foundation", "Q1406" to "Microsoft Windows"),
            WikidataApiClient.parseLabels(FIXTURE_LABELS)
        )
        val intro = WikidataApiClient.parseWikipediaIntro(FIXTURE_INTRO)!!
        assertTrue(intro.extract.startsWith("Blender is a free and open-source 3D computer graphics software suite."))
        assertEquals(
            "https://commons.wikimedia.org/wiki/Special:FilePath/Blender_logo_no_text.svg?width=512",
            WikidataApiClient.commonsFileUrl("Blender logo no text.svg")
        )
    }

    @Test fun entitiesUrlRequestsEnglishAndMultilingual() {
        assertEquals(
            "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=Q171477|Q8041&props=labels&languages=en|mul&sitefilter=enwiki&format=json",
            WikidataApiClient.buildEntitiesUrl(listOf("Q171477", "Q8041"), "labels")
        )
    }

    @Test fun entityFallsBackToMultilingualLabelDescriptionAndAliases() {
        // Live shape of Q171477 (2026-12-18): name only under "mul", no "en" label
        val vlc = WikidataApiClient.parseEntities(FIXTURE_MUL_ONLY).single()
        assertEquals("VLC media player", vlc.label)
        assertEquals("free and open-source media player", vlc.description)
        assertEquals(listOf("VLC"), vlc.aliases)
    }

    @Test fun entityPrefersEnglishOverMultilingual() {
        val e = WikidataApiClient.parseEntities(FIXTURE_EN_AND_MUL).single()
        assertEquals("PuTTY (en)", e.label)
        assertEquals("SSH and telnet client", e.description)
        assertEquals(listOf("putty-en", "putty-mul"), e.aliases)
    }

    @Test fun labelsFallBackToMultilingual() {
        assertEquals(
            mapOf("Q1584393" to "VideoLAN", "Q1406" to "Microsoft Windows"),
            WikidataApiClient.parseLabels(FIXTURE_LABELS_MUL)
        )
    }

    @Test fun statementSearchUrlAndParse() {
        assertEquals(
            "https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=haswbstatement%3AP4655%3Dorg.freecad.FreeCAD&srlimit=1&srprop=&format=json",
            WikidataApiClient.buildStatementSearchUrl("P4655", "org.freecad.FreeCAD")
        )
        assertEquals("Q251322", WikidataApiClient.parseStatementSearch(FIXTURE_STATEMENT_HIT))
        assertNull(WikidataApiClient.parseStatementSearch("""{"query":{"searchinfo":{"totalhits":0},"search":[]}}"""))
        assertNull(WikidataApiClient.parseStatementSearch("not json"))
    }

    @Test fun wikipediaIntroUrlAlsoRequestsInfobox() {
        assertEquals(
            "https://en.wikipedia.org/w/api.php?action=query&prop=extracts|pageimages|revisions&exintro=1&explaintext=1&exchars=1200&piprop=thumbnail&pithumbsize=512" +
                "&rvprop=content&rvslots=main&rvsection=0&format=json&formatversion=2&titles=Cura%20%28software%29",
            WikidataApiClient.buildWikipediaIntroUrl("Cura (software)")
        )
    }

    @Test fun infoboxOperatingSystemsSingleLineWithLinksAndRefs() {
        val wikitext = """
            {{Infobox software
            | name = Fusion 360
            | operating_system = [[Windows]], [[macOS]], [[web browser]],<ref name="FO">{{cite web |url=https://x |title=Fusion Online}}</ref> [[Android (operating system)|Android]], [[iOS]]<ref>{{cite web |url=https://y}}</ref>
            | license = [[Proprietary software|Proprietary]]
            }}
        """.trimIndent()
        assertEquals(
            listOf("Windows", "macOS", "web browser", "Android", "iOS"),
            WikidataApiClient.parseInfoboxPlatforms(wikitext)
        )
    }

    @Test fun infoboxOperatingSystemsBreaksPipedLinksAndPlatformField() {
        val wikitext = """
            {{Infobox software
            | operating_system = [[Linux]]<br />[[macOS]]<br />[[Unix]]<br />[[Microsoft Windows|Windows]]
            | platform = [[x86-64]], [[ARM architecture family|ARM]]
            }}
        """.trimIndent()
        assertEquals(
            listOf("Linux", "macOS", "Unix", "Windows", "x86-64", "ARM"),
            WikidataApiClient.parseInfoboxPlatforms(wikitext)
        )
    }

    @Test fun infoboxOperatingSystemsMultiLineList() {
        val wikitext = """
            {{Infobox software
            | operating_system = {{Plainlist|
            * [[Microsoft Windows|Windows]]
            * [[macOS]]
            * {{nowrap|[[Linux]]}}
            }}
            | genre = [[Media player (software)|Media player]]
            }}
        """.trimIndent()
        assertEquals(listOf("Windows", "macOS", "Linux"), WikidataApiClient.parseInfoboxPlatforms(wikitext))
    }

    @Test fun infoboxListTemplateSeparatesItemsWithPipes() {
        // Live shape of the Steam article (2026-12-18)
        val wikitext = "{{Infobox website\n| platform = {{Unbulleted list|[[Windows]]|[[macOS]]|[[Linux]]|[[iOS]]|[[Android (operating system)|Android]]}}\n| language_count = 29\n}}"
        assertEquals(listOf("Windows", "macOS", "Linux", "iOS", "Android"), WikidataApiClient.parseInfoboxPlatforms(wikitext))
    }

    @Test fun infoboxWithoutOperatingSystemIsEmpty() {
        assertEquals(emptyList<String>(), WikidataApiClient.parseInfoboxPlatforms("{{Infobox software\n| name = Postman\n}}"))
        assertEquals(emptyList<String>(), WikidataApiClient.parseInfoboxPlatforms(""))
    }

    @Test fun wikipediaIntroCarriesInfoboxPlatforms() {
        val intro = WikidataApiClient.parseWikipediaIntro(FIXTURE_INTRO_WITH_INFOBOX)!!
        assertTrue(intro.extract.startsWith("Cura is"))
        assertEquals(listOf("Windows", "macOS", "Linux"), intro.platforms)
    }

    @Test fun descriptionBuilderStripsOldMetadata() {
        val d = buildSoftwareDescriptionWithMetadata(
            "Body\n\nDeveloper: Old\nWebsite: https://old\nWikipedia: https://old",
            listOf("Blender Foundation"),
            emptyList(),
            "GPL-3.0",
            "5.3",
            "https://www.blender.org",
            wikipediaArticleUrl("Blender (software)")
        )
        assertEquals(
            "Body\n\nDeveloper: Blender Foundation\nLicense: GPL-3.0\nLatest version: 5.3\nWebsite: https://www.blender.org\n" +
                "Wikipedia: https://en.wikipedia.org/wiki/Blender_(software)",
            d
        )
    }

    companion object {
        private val FIXTURE_THIN_SOFTWARE = """
            {
              "entities": {
                "Q999001": {
                  "id": "Q999001",
                  "labels": {"en": {"language": "en", "value": "FeatherPad"}},
                  "descriptions": {"en": {"language": "en", "value": "lightweight text editor"}},
                  "aliases": {},
                  "claims": {
                    "P31": [
                      {
                        "rank": "normal",
                        "mainsnak": {
                          "snaktype": "value",
                          "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q7397"}}
                        }
                      }
                    ]
                  },
                  "sitelinks": {"enwiki": {"site": "enwiki", "title": "FeatherPad"}}
                }
              }
            }
        """.trimIndent()

        private val FIXTURE_ENTITIES = """
            {
              "entities": {
                "Q173136": {
                  "id": "Q173136",
                  "labels": {"en": {"language": "en", "value": "Blender"}},
                  "descriptions": {"en": {"language": "en", "value": "3D computer graphics software suite"}},
                  "aliases": {"en": [{"language": "en", "value": "Blender 3D"}]},
                  "claims": {
                    "P178": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q883799"}}}}],
                    "P275": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q27016752"}}}}],
                    "P306": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q1406"}}}}],
                    "P856": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "string", "value": "https://www.blender.org"}}}],
                    "P154": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "string", "value": "Blender logo no text.svg"}}}],
                    "P577": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "time", "value": {"time": "+1994-01-02T00:00:00Z", "precision": 11}}}}],
                    "P348": [
                      {"rank": "deprecated", "mainsnak": {"snaktype": "value", "datavalue": {"type": "string", "value": "3.6.6"}}},
                      {"rank": "preferred", "mainsnak": {"snaktype": "value", "datavalue": {"type": "string", "value": "5.3"}}},
                      {"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "string", "value": "5.0"}}}
                    ],
                    "P4655": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "string", "value": "org.blender.Blender"}}}]
                  },
                  "sitelinks": {"enwiki": {"site": "enwiki", "title": "Blender (software)"}}
                },
                "Q506791": {
                  "id": "Q506791",
                  "labels": {"en": {"language": "en", "value": "Blender"}},
                  "descriptions": {"en": {"language": "en", "value": "municipality in Lower Saxony, Germany"}},
                  "aliases": {},
                  "claims": {
                    "P31": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q262166"}}}}]
                  },
                  "sitelinks": {}
                }
              }
            }
        """.trimIndent()

        private val FIXTURE_GAME = """
            {
              "entities": {
                "Q29469297": {
                  "id": "Q29469297",
                  "labels": {"en": {"language": "en", "value": "Celeste"}},
                  "descriptions": {"en": {"language": "en", "value": "2018 platforming game"}},
                  "aliases": {},
                  "claims": {
                    "P31": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q7889"}}}}],
                    "P178": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q123"}}}}],
                    "P400": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q1406"}}}}]
                  },
                  "sitelinks": {}
                }
              }
            }
        """.trimIndent()

        private val FIXTURE_LABELS = """
            {
              "entities": {
                "Q883799": {"id": "Q883799", "labels": {"en": {"language": "en", "value": "Blender Foundation"}}},
                "Q1406": {"id": "Q1406", "labels": {"en": {"language": "en", "value": "Microsoft Windows"}}}
              }
            }
        """.trimIndent()

        private val FIXTURE_MUL_ONLY = """
            {
              "entities": {
                "Q171477": {
                  "id": "Q171477",
                  "labels": {"mul": {"language": "mul", "value": "VLC media player"}},
                  "descriptions": {"mul": {"language": "mul", "value": "free and open-source media player"}},
                  "aliases": {"mul": [{"language": "mul", "value": "VLC"}]},
                  "claims": {
                    "P31": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q7397"}}}}]
                  },
                  "sitelinks": {"enwiki": {"site": "enwiki", "title": "VLC media player"}}
                }
              }
            }
        """.trimIndent()

        private val FIXTURE_EN_AND_MUL = """
            {
              "entities": {
                "Q210435": {
                  "id": "Q210435",
                  "labels": {
                    "mul": {"language": "mul", "value": "PuTTY"},
                    "en": {"language": "en", "value": "PuTTY (en)"}
                  },
                  "descriptions": {"en": {"language": "en", "value": "SSH and telnet client"}},
                  "aliases": {
                    "en": [{"language": "en", "value": "putty-en"}],
                    "mul": [{"language": "mul", "value": "putty-mul"}, {"language": "mul", "value": "PUTTY-EN"}]
                  },
                  "claims": {
                    "P31": [{"rank": "normal", "mainsnak": {"snaktype": "value", "datavalue": {"type": "wikibase-entityid", "value": {"id": "Q7397"}}}}]
                  },
                  "sitelinks": {}
                }
              }
            }
        """.trimIndent()

        private val FIXTURE_LABELS_MUL = """
            {
              "entities": {
                "Q1584393": {"id": "Q1584393", "labels": {"mul": {"language": "mul", "value": "VideoLAN"}}},
                "Q1406": {"id": "Q1406", "labels": {"en": {"language": "en", "value": "Microsoft Windows"}, "mul": {"language": "mul", "value": "Windows"}}}
              }
            }
        """.trimIndent()

        private val FIXTURE_STATEMENT_HIT = """
            {"batchcomplete":"","query":{"searchinfo":{"totalhits":1},"search":[{"ns":0,"title":"Q251322","pageid":243940}]}}
        """.trimIndent()

        private val FIXTURE_INTRO_WITH_INFOBOX = """
            {
              "query": {
                "pages": [
                  {
                    "pageid": 1,
                    "title": "Cura (software)",
                    "extract": "Cura is an open source slicing application for 3D printers.",
                    "revisions": [
                      {"slots": {"main": {"content": "{{Infobox software\n| name = Cura\n| operating_system = [[Microsoft Windows|Windows]], [[macOS]], [[Linux]]\n}}\n'''Cura''' is"}}}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        private val FIXTURE_INTRO = """
            {
              "query": {
                "pages": [
                  {
                    "pageid": 368221,
                    "title": "Blender (software)",
                    "extract": "Blender is a free and open-source 3D computer graphics software suite.",
                    "thumbnail": {"source": "https://upload.wikimedia.org/wikipedia/commons/thumb/0/0c/Blender_logo.png/512px-Blender_logo.png"}
                  }
                ]
              }
            }
        """.trimIndent()
    }
}
