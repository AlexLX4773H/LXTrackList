package com.lx.tracklist.ui

import com.lx.tracklist.data.model.MediaStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Wrd04OnHoldTest {

    @Test
    fun noOnHoldHyphenatedStringRemainsInUiCodeOrReadme() {
        assertEquals("On Hold", MediaStatus.ON_HOLD.defaultLabel)
        assertEquals("On Hold", MediaStatus.ON_HOLD.getNeutralLabel())

        val uiRoot = listOf(File("src/main/kotlin/com/lx/tracklist/ui"), File("app/src/main/kotlin/com/lx/tracklist/ui"))
            .firstOrNull { it.exists() }
            ?: error("Could not locate ui source directory")
        val stringOffenders = mutableListOf<String>()
        uiRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            file.readLines().forEachIndexed { idx, line ->
                if (!line.trimStart().startsWith("//") && line.contains("\"On-Hold\"")) {
                    stringOffenders.add("${file.name}:${idx + 1}: ${line.trim()}")
                }
            }
        }
        assertEquals(emptyList<String>(), stringOffenders)

        val readme = listOf(File("../README.md"), File("README.md")).firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate README.md")
        assertFalse(readme.contains("On-Hold"))
    }
}
