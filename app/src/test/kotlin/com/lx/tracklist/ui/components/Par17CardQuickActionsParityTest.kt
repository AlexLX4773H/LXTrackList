package com.lx.tracklist.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Par17CardQuickActionsParityTest {

    private fun readSource(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("app/$relativePath"))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate source file $relativePath")
        return file.readText()
    }

    @Test
    fun mediaCardRendersGateQuickProgressPlusButtonAcrossAllThemes() {
        val mediaCard = readSource("src/main/kotlin/com/lx/tracklist/ui/components/MediaCard.kt")
        val progressRow = mediaCard.substringAfter("Spacer(modifier = Modifier.width(8.dp))").substringBefore("Related Franchise Section")
        assertTrue(progressRow.contains("} else if (isGate) {"))
        assertFalse(progressRow.contains("if (!isGate)"))
        val gateBranch = progressRow.substringAfter("} else if (isGate) {").substringBefore("} else {")
        assertTrue(gateBranch.contains("onClick = onIncrement"))
        // WRD-17: contentDescription dynamically reflects real step size (+1 / +10 Pg / +5%)
        assertTrue(gateBranch.contains("contentDescription = stepContentDescription"))

        val readme = readSource("../README.md")
        assertTrue(readme.contains("The `−` button is only on the detail screen"))
    }
}
