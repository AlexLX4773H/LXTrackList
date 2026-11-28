package com.lx.tracklist.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties

class Src04EnvFallbackTest {

    private fun cleanConfigValue(raw: String?): String? =
        raw?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim()?.takeIf { it.isNotBlank() }

    private fun resolveConfig(
        envProperties: Properties,
        sysEnv: Map<String, String>,
        vararg keys: String
    ): String {
        for (key in keys) {
            cleanConfigValue(envProperties.getProperty(key))?.let { return it }
            cleanConfigValue(sysEnv[key])?.let { return it }
        }
        return ""
    }

    @Test
    fun `empty and quoted env properties fall through to env vars and TMDB_API_KEY`() {
        val props = Properties().apply {
            setProperty("TMDB_READ_ACCESS_TOKEN", "")
            setProperty("TMDB_API_KEY", "\"abc123\"")
            setProperty("MAL_CLIENT_ID", "   ")
            setProperty("JIKAN_BASE_URL", "'https://jikan.example/v4'")
        }
        val sysEnv = mapOf(
            "MAL_CLIENT_ID" to "ci_mal_id"
        )

        assertEquals("abc123", resolveConfig(props, sysEnv, "TMDB_READ_ACCESS_TOKEN", "TMDB_API_KEY"))
        assertEquals("ci_mal_id", resolveConfig(props, sysEnv, "MAL_CLIENT_ID"))
        assertEquals("https://jikan.example/v4", resolveConfig(props, sysEnv, "JIKAN_BASE_URL"))
        assertEquals("", resolveConfig(props, sysEnv, "RAWG_API_KEY"))
    }

    @Test
    fun `build gradle uses blank filtering and quote unwrapping instead of raw getProperty`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/build.gradle.kts").exists() }
            ?: error("Could not locate repo root")
        val gradleText = File(repoRoot, "app/build.gradle.kts").readText()

        assertTrue(gradleText.contains("removeSurrounding(\"\\\"\")"))
        assertTrue(gradleText.contains("takeIf { it.isNotBlank() }"))
        assertFalse(gradleText.contains("envProperties.getProperty(\"TMDB_READ_ACCESS_TOKEN\")"))
    }
}
