package com.lx.tracklist.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Src05SecretsAndSigningTest {

    @Test
    fun `build gradle removes hardcoded keystore fallback and fails release without signing env vars`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/build.gradle.kts").exists() }
            ?: error("Could not locate repo root")
        val gradleText = File(repoRoot, "app/build.gradle.kts").readText()

        assertFalse(gradleText.contains("lxtracklist123"))
        assertFalse(gradleText.contains("""signingConfigs.getByName("debug")"""))
        assertTrue(gradleText.contains("Release build aborted: missing signing configuration"))
        assertTrue(gradleText.contains("PUBLIC_RELEASE"))
        assertTrue(gradleText.contains("KEYSTORE_PATH"))
        assertTrue(gradleText.contains("KEYSTORE_PASSWORD"))
        assertTrue(gradleText.contains("KEY_ALIAS"))
        assertTrue(gradleText.contains("KEY_PASSWORD"))
    }

    @Test
    fun `README documents KEYSTORE variables and public release behavior under Building from Source`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "README.md").exists() }
            ?: error("Could not locate repo root")
        val readmeText = File(repoRoot, "README.md").readText()

        assertTrue(readmeText.contains("### Building from source", ignoreCase = true))
        assertTrue(readmeText.contains("KEYSTORE_PATH"))
        assertTrue(readmeText.contains("KEYSTORE_PASSWORD"))
        assertTrue(readmeText.contains("KEY_ALIAS"))
        assertTrue(readmeText.contains("KEY_PASSWORD"))
        assertTrue(readmeText.contains("PUBLIC_RELEASE"))
    }
}
