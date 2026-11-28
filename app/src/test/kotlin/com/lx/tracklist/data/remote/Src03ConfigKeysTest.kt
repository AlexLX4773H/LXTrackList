package com.lx.tracklist.data.remote

import com.lx.tracklist.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Src03ConfigKeysTest {

    @Test
    fun `JikanApiClient resolves default base URL from BuildConfig and trims trailing slash`() {
        assertEquals("https://api.jikan.moe/v4", JikanApiClient.resolveBaseUrl(null))
        assertEquals("https://api.jikan.moe/v4", JikanApiClient.resolveBaseUrl("   "))
        assertEquals("https://custom.jikan.local/v4", JikanApiClient.resolveBaseUrl(" https://custom.jikan.local/v4/ "))
        assertTrue(JikanApiClient.DEFAULT_BASE_URL.startsWith("https://"))
        assertEquals(JikanApiClient.resolveBaseUrl(BuildConfig.JIKAN_BASE_URL), JikanApiClient.DEFAULT_BASE_URL)
    }

    @Test
    fun `env example keys and build gradle buildConfigFields match active sources only`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, ".env.example").exists() && File(it, "app/build.gradle.kts").exists() }
            ?: error("Could not locate repo root")

        val envText = File(repoRoot, ".env.example").readText()
        val gradleText = File(repoRoot, "app/build.gradle.kts").readText()

        assertFalse(envText.contains("FANART_API_KEY"))
        assertFalse(envText.contains("OMDB_API_KEY"))
        assertFalse(envText.contains("Hero Art"))
        assertTrue(envText.contains("Custom Vertical Posters"))
        assertFalse(gradleText.contains("""buildConfigField("String", "TMDB_API_KEY""""))

        val envKeys = envText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
            .map { it.substringBefore("=").trim() }
            .toSet()

        assertEquals(
            setOf(
                "JIKAN_BASE_URL",
                "MAL_CLIENT_ID",
                "TMDB_API_KEY",
                "TMDB_READ_ACCESS_TOKEN",
                "GOOGLE_BOOKS_API_KEY",
                "IGDB_CLIENT_ID",
                "IGDB_CLIENT_SECRET",
                "RAWG_API_KEY",
                "STEAMGRIDDB_API_KEY"
            ),
            envKeys
        )
        envKeys.forEach { key ->
            assertTrue("Expected $key to be read in app/build.gradle.kts", gradleText.contains("\"$key\""))
        }
    }
}
