package com.lx.tracklist.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlathubAndAppStoreParsingTest {

    @Test fun flathubSearchAndAppstream() {
        assertEquals("{\"query\":\"blender\",\"hits_per_page\":10,\"page\":1}", FlathubApiClient.buildSearchBody("blender"))
        val hit = FlathubApiClient.parseSearchHits(FLATHUB_SEARCH).first()
        assertEquals("org.blender.Blender", hit.appId)
        assertEquals("Blender Foundation", hit.developerName)
        assertEquals("GPL-3.0", hit.license)
        assertTrue(hit.isFreeLicense)
        val app = FlathubApiClient.parseAppstream(FLATHUB_APPSTREAM)!!
        assertEquals("https://www.blender.org", app.homepageUrl)
        assertEquals("5.3", app.latestVersion)
        assertEquals(listOf("Graphics", "3D Graphics"), app.categories)
        assertEquals("Flathub", hit.toSearchResult().externalSource)
        assertEquals(listOf("Linux"), hit.toSearchResult().platforms)
        assertEquals("https://flathub.org/apps/org.blender.Blender", hit.toSearchResult().webUrl)
    }

    @Test fun flathubIconPicksLargest() {
        assertTrue(FlathubApiClient.parseAppstream(FLATHUB_APPSTREAM)!!.iconUrl!!.contains("128x128"))
    }

    @Test fun htmlToText() {
        assertEquals(
            "Blender is great.\n\n• Modeling\n• Rendering",
            FlathubApiClient.htmlToPlainText("<p>Blender is great.</p><ul><li>Modeling</li><li>Rendering</li></ul>")
        )
    }

    @Test fun appStoreResultUsesAppStoreSource() {
        assertEquals(
            "https://itunes.apple.com/search?term=notion&media=software&entity=software&limit=5&country=us",
            AppStoreSoftwareApiClient.buildSearchUrl("notion", AppStoreEntity.IOS)
        )
        val app = AppStoreSoftwareApiClient.parseResults(APPSTORE_NOTION, AppStoreEntity.IOS).single()
        assertEquals(1505416051000L, app.releaseDateMillis)
        assertEquals(listOf("iOS", "iPadOS"), app.platforms)
        val r = app.toSearchResult()
        assertEquals("App Store", r.externalSource)
        assertEquals(9.54606f, r.score!!, 0.0001f)
        assertEquals(SyncJob.SOFTWARE, SyncRouter.jobFor(r.toMediaEntry()))
    }

    @Test fun appStoreScoreNeedsFiveRatings() {
        assertNull(AppStoreSoftwareApiClient.parseResults(APPSTORE_FEW_RATINGS, AppStoreEntity.IOS).single().toSearchResult().score)
    }

    companion object {
        private val FLATHUB_SEARCH = """
            {
              "hits": [
                {
                  "id": "org_blender_Blender",
                  "app_id": "org.blender.Blender",
                  "name": "Blender",
                  "summary": "Free and open source 3D creation suite",
                  "developer_name": "Blender Foundation",
                  "project_license": "GPL-3.0",
                  "is_free_license": true,
                  "icon": "https://dl.flathub.org/media/org/blender/Blender/icon.png",
                  "categories": ["Graphics", "3DGraphics"]
                }
              ]
            }
        """.trimIndent()

        private val FLATHUB_APPSTREAM = """
            {
              "id": "org.blender.Blender",
              "name": "Blender",
              "summary": "Free and open source 3D creation suite",
              "description": "<p>Blender is the free and open source 3D creation suite.</p>",
              "developer_name": "Blender Foundation",
              "project_license": "GPL-3.0",
              "is_free_license": true,
              "icon": "https://dl.flathub.org/media/org/blender/Blender/icon.png",
              "icons": [
                {"url": "https://dl.flathub.org/media/org/blender/Blender/64x64/icon.png", "width": 64, "height": 64},
                {"url": "https://dl.flathub.org/media/org/blender/Blender/128x128/icon.png", "width": 128, "height": 128}
              ],
              "categories": ["Graphics", "3DGraphics"],
              "urls": {
                "homepage": "https://www.blender.org"
              },
              "releases": [
                {"version": "5.3", "type": "stable"},
                {"version": "5.0", "type": "stable"}
              ]
            }
        """.trimIndent()

        private val APPSTORE_NOTION = """
            {
              "resultCount": 1,
              "results": [
                {
                  "trackId": 1232780281,
                  "trackName": "Notion: Notes, Tasks, AI",
                  "sellerName": "Notion Labs, Incorporated",
                  "artistName": "Notion Labs, Inc.",
                  "description": "Write, plan, organize, and play.",
                  "artworkUrl512": "https://is1-ssl.mzstatic.com/image/thumb/Purple/512x512bb.jpg",
                  "genres": ["Productivity", "Utilities"],
                  "averageUserRating": 4.77303,
                  "userRatingCount": 90953,
                  "version": "2.4.0",
                  "releaseDate": "2017-09-14T19:07:31Z",
                  "price": 0.0,
                  "trackViewUrl": "https://apps.apple.com/us/app/notion-notes-tasks-ai/id1232780281?uo=4",
                  "sellerUrl": "https://www.notion.so",
                  "supportedDevices": ["iPhone15-iPhone15", "iPadPro11-iPadPro11"]
                }
              ]
            }
        """.trimIndent()

        private val APPSTORE_FEW_RATINGS = """
            {
              "resultCount": 1,
              "results": [
                {
                  "trackId": 999888,
                  "trackName": "Tiny App",
                  "sellerName": "Indie Dev",
                  "description": "Small tool",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/image/100x100bb.jpg",
                  "genres": ["Utilities"],
                  "averageUserRating": 5.0,
                  "userRatingCount": 3,
                  "releaseDate": "2024-01-10T00:00:00Z",
                  "supportedDevices": ["iPhone15-iPhone15"]
                }
              ]
            }
        """.trimIndent()
    }
}
