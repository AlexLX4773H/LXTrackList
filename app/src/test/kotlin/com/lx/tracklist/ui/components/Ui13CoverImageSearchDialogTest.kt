package com.lx.tracklist.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Ui13CoverImageSearchDialogTest {

    @Test
    fun `isAcceptedCoverImageUrl rejects data URIs and allows http https URLs`() {
        assertFalse(isAcceptedCoverImageUrl("data:image/png;base64,iVBORw0KGgo="))
        assertFalse(isAcceptedCoverImageUrl("   "))
        assertTrue(isAcceptedCoverImageUrl("https://cdn.example.com/cover.jpg"))
        assertTrue(isAcceptedCoverImageUrl("http://cdn.example.com/cover.png"))
    }

    @Test
    fun `CoverImageSearchDialog removes 50dp height clipping, destroys WebView, clips selection bar, and renames Clear Selection`() {
        val dialog = (File("src/main/kotlin/com/lx/tracklist/ui/components/CoverImageSearchDialog.kt")
            .takeIf { it.exists() }
            ?: File("app/src/main/kotlin/com/lx/tracklist/ui/components/CoverImageSearchDialog.kt"))
            .readText()

        assertFalse(dialog.contains(".height(50.dp)"))
        assertTrue(dialog.contains("onRelease = { webView ->"))
        assertTrue(dialog.contains("webView.destroy()"))
        assertTrue(dialog.contains(".clip(barShape)"))
        assertTrue(dialog.contains("\"Clear Selection\""))
    }
}
