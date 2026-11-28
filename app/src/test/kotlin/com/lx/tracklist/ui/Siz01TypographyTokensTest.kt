package com.lx.tracklist.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz01TypographyTokensTest {

    private fun resolveUiDir(): File {
        val candidates = listOf(
            File("src/main/kotlin/com/lx/tracklist/ui"),
            File("app/src/main/kotlin/com/lx/tracklist/ui")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate ui directory")
    }

    @Test
    fun `no hard-coded fontSize literals remain outside ui theme`() {
        val uiDir = resolveUiDir()
        val pattern = Regex("""fontSize\s*=\s*\d""")
        val violations = mutableListOf<String>()
        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && !it.path.replace('\\', '/').contains("/ui/theme/") }
            .forEach { file ->
                file.readLines().forEachIndexed { idx, line ->
                    if (pattern.containsMatchIn(line)) {
                        violations.add("${file.name}:${idx + 1}: ${line.trim()}")
                    }
                }
            }
        assertTrue(
            "Found hard-coded fontSize literals outside ui/theme/:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
