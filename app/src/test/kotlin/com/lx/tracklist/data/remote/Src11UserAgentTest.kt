package com.lx.tracklist.data.remote

import com.lx.tracklist.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Src11UserAgentTest {

    @Test
    fun `unified User-Agent includes BuildConfig VERSION_NAME and current GitHub repo URL`() {
        val ua = TmdbDnsHelper.USER_AGENT
        assertTrue(ua.contains("LXTrackList/${BuildConfig.VERSION_NAME}"))
        assertTrue(ua.contains(TmdbDnsHelper.REPO_URL))
        assertTrue(MusicApiConfig.MUSICBRAINZ_USER_AGENT == ua)
    }

    @Test
    fun `no stale 1_0 AnymeX or contact@lxtracklist_app User-Agent strings remain`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/kotlin").exists() }
            ?: error("Could not locate repo root")

        val srcDir = File(repoRoot, "app/src/main/kotlin")
        val offenders = srcDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("contact@lxtracklist.app") ||
                    text.contains("RyanYuuki/AnymeX") ||
                    text.contains("\"LXTrackList/1.0")
            }
            .map { it.name }
            .toList()

        assertTrue("Found stale User-Agent references in: $offenders", offenders.isEmpty())
        // The old hard-coded agent was "LXTrackList/1.0 (...)"; version 1.0.0 legitimately starts the same way.
        assertFalse(MusicApiConfig.MUSICBRAINZ_USER_AGENT.startsWith("LXTrackList/1.0 "))
    }
}
