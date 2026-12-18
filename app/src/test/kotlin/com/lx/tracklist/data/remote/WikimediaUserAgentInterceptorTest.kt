package com.lx.tracklist.data.remote

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WikimediaUserAgentInterceptorTest {

    private fun userAgentSentFor(url: String, presetUserAgent: String? = null): String? {
        var captured: Request? = null
        val client = OkHttpClient.Builder()
            .addInterceptor(WikimediaUserAgentInterceptor("LXTrackList/test (Android; repo)"))
            .addInterceptor { chain ->
                captured = chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("".toResponseBody(null))
                    .build()
            }
            .build()
        val request = Request.Builder().url(url).apply {
            presetUserAgent?.let { header("User-Agent", it) }
        }.build()
        client.newCall(request).execute().close()
        return captured?.header("User-Agent")
    }

    @Test
    fun wikimediaImageHostsGetTheAppUserAgent() {
        listOf(
            "https://commons.wikimedia.org/wiki/Special:FilePath/WinSCP_Logo.png?width=512",
            "https://upload.wikimedia.org/wikipedia/commons/d/de/WinSCP_Logo.png",
            "https://thumb.wikimedia.org/wikipedia/commons/thumb/c/c6/x.png/960px-x.png",
            "https://en.wikipedia.org/w/api.php",
            "https://www.wikidata.org/w/api.php"
        ).forEach { url ->
            assertEquals(url, "LXTrackList/test (Android; repo)", userAgentSentFor(url))
        }
    }

    @Test
    fun otherHostsAreLeftAlone() {
        assertNull(userAgentSentFor("https://dl.flathub.org/media/com/google/Chrome/icon.png"))
        assertNull(userAgentSentFor("https://notwikimedia.org/logo.png"))
    }

    @Test
    fun anExplicitUserAgentIsKept() {
        assertEquals(
            "Custom/1.0",
            userAgentSentFor("https://upload.wikimedia.org/x.png", presetUserAgent = "Custom/1.0")
        )
    }
}
