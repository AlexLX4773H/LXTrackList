package com.lx.tracklist.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Siz09CardShapeTokensTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        return candidates.firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relativePath")
    }

    private val base = "src/main/kotlin/com/lx/tracklist/ui/"

    /** Returns the argument text of every top-level `Card(` call in [src]. */
    private fun cardArgs(src: String): List<String> =
        Regex("""(?<![A-Za-z.])Card\(""").findAll(src).map { m ->
            var i = m.range.last + 1
            var depth = 1
            while (depth > 0) {
                when (src[i]) { '(' -> depth++; ')' -> depth-- }
                i++
            }
            src.substring(m.range.last + 1, i - 1)
        }.toList()

    @Test
    fun `theme helpers read card corner radius and border width from the active theme`() {
        val theme = readSource(base + "theme/AppTheme.kt")
        assertTrue(theme.contains("fun lxCardShape(): RoundedCornerShape = RoundedCornerShape(LocalLXColors.current.cardCornerRadius)"))
        assertTrue(theme.contains("fun lxCardBorderWidth(): Dp = LocalLXColors.current.cardBorderWidth"))
    }

    @Test
    fun `settings stats themes detail and library cards use the theme card shape`() {
        listOf(
            "settings/SettingsScreen.kt",
            "stats/StatsScreen.kt",
            "settings/ThemesContent.kt",
            "detail/DetailScreen.kt",
            "library/LibraryScreen.kt"
        ).forEach { path ->
            val cards = cardArgs(readSource(base + path))
            assertTrue("$path has no Card calls", cards.isNotEmpty())
            cards.forEach { args ->
                assertTrue(
                    "$path: Card still hard-codes its shape: ${args.take(120)}",
                    !Regex("""shape\s*=\s*RoundedCornerShape\(\d+\.dp\)""").containsMatchIn(args)
                )
            }
        }
        assertTrue(!readSource(base + "stats/StatsScreen.kt").contains(".clip(RoundedCornerShape(12.dp))"))
    }
}
