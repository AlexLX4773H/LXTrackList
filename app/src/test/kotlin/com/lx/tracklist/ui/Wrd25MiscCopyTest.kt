package com.lx.tracklist.ui

import com.lx.tracklist.ui.detail.formatDetailSourceLinkLabel
import com.lx.tracklist.ui.detail.formatRelatedRelationshipChip
import com.lx.tracklist.util.plural
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Wrd25MiscCopyTest {

    @Test
    fun `detail source link label uses Linked to and relationship chip normalizes alt versions`() {
        assertEquals("Linked to TMDB (ID: 42)", formatDetailSourceLinkLabel("TMDB", "42"))
        assertEquals("Linked to Tachiyomi", formatDetailSourceLinkLabel("TACHIYOMI", null))
        assertNull(formatDetailSourceLinkLabel("  ", "1"))

        assertEquals("Alternative Version", formatRelatedRelationshipChip("ALT VERSION"))
        assertEquals("Alternative Version", formatRelatedRelationshipChip("Alternative Version"))
    }

    @Test
    fun `misc copy fixes across ViewModels and passkey dialog match WRD-25`() {
        assertEquals("1 try left", "${plural(1, "try", "tries")} left")
        assertEquals("3 tries left", "${plural(3, "try", "tries")} left")

        val detailVm = File("src/main/kotlin/com/lx/tracklist/ui/detail/DetailViewModel.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/detail/DetailViewModel.kt")
        val detailVmText = detailVm.readText()
        assertFalse(detailVmText.contains("Tap to retry."))
        assertTrue(detailVmText.contains("Couldn't load related entries. Retry?"))

        val homeVm = File("src/main/kotlin/com/lx/tracklist/ui/home/HomeViewModel.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/home/HomeViewModel.kt")
        val homeVmText = homeVm.readText()
        assertFalse(homeVmText.contains("Syncing TV Shows / Movies"))
        assertTrue(homeVmText.contains("Syncing Movies & TV Shows..."))
    }
}
