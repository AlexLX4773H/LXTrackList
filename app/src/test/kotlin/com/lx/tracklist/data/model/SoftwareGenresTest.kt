package com.lx.tracklist.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SoftwareGenresTest {

    @Test
    fun namesAreUniqueAndGenresComeBeforeTags() {
        val names = SoftwareGenres.ALL.map { it.name.lowercase(Locale.ROOT) }
        assertEquals(names.distinct(), names)
        val firstTag = SoftwareGenres.ALL.indexOfFirst { it.kind == SoftwareGenreKind.TAG }
        assertTrue(firstTag > 0)
        assertTrue(SoftwareGenres.ALL.drop(firstTag).all { it.kind == SoftwareGenreKind.TAG })
    }

    @Test
    fun findIsCaseInsensitive() {
        assertEquals("Web Browser", SoftwareGenres.find("  web browser ")?.name)
        assertNull(SoftwareGenres.find("Not A Genre"))
    }

    @Test
    fun filterMatchesNameAndSubtitle() {
        assertEquals(listOf("Web Browser"), SoftwareGenres.filter("brows").map { it.name })
        assertTrue(SoftwareGenres.filter("").size == SoftwareGenres.ALL.size)
        // "slicer" is only in the 3D Printing subtitle.
        assertEquals(listOf("3D Printing"), SoftwareGenres.filter("slicer").map { it.name })
    }

    @Test
    fun wikidataClassesMapToGenresAndTags() {
        // web browser, free software, CAD
        assertEquals(
            listOf("CAD & Engineering", "Web Browser", "Open Source"),
            SoftwareGenres.fromWikidataClasses(listOf("Q6368", "Q341", "Q15548076", "Q7397"))
        )
        assertEquals(emptyList<String>(), SoftwareGenres.fromWikidataClasses(listOf("Q7397")))
    }

    @Test
    fun providerCategoriesMatchByKeyword() {
        // Flathub (humanized) and raw freedesktop names, App Store genre names.
        assertTrue(SoftwareGenres.hasGenre("Web Browser", listOf("Network", "Web Browser")))
        assertTrue(SoftwareGenres.hasGenre("Web Browser", listOf("WebBrowser")))
        assertTrue(SoftwareGenres.hasGenre("3D Graphics", listOf("3D Graphics")))
        assertTrue(SoftwareGenres.hasGenre("Graphics & Design", listOf("Graphics & Design")))
        assertTrue(SoftwareGenres.hasGenre("Developer Tools", listOf("Developer Tools")))
        assertTrue(SoftwareGenres.hasGenre("Communication", listOf("Social Networking")))
        assertFalse(SoftwareGenres.hasGenre("Web Browser", listOf("Graphics")))
        // A tag equal to the genre's own name always matches.
        assertTrue(SoftwareGenres.hasGenre("AI & Machine Learning", listOf("AI & Machine Learning")))
    }

    @Test
    fun unknownNameMatchesOnlyAnIdenticalTag() {
        assertTrue(SoftwareGenres.hasGenre("Astronomy", listOf("astronomy")))
        assertFalse(SoftwareGenres.hasGenre("Astronomy", listOf("Science")))
    }

    @Test
    fun licenseTagsFromSpdxAndWikidataLabels() {
        assertEquals(listOf("Open Source"), SoftwareGenres.licenseTags("GPL-3.0-or-later"))
        assertEquals(listOf("Open Source"), SoftwareGenres.licenseTags("MIT"))
        assertEquals(listOf("Open Source"), SoftwareGenres.licenseTags("GNU General Public License, MIT License"))
        assertEquals(listOf("Open Source"), SoftwareGenres.licenseTags("Apache License 2.0"))
        assertEquals(listOf("Proprietary"), SoftwareGenres.licenseTags("LicenseRef-proprietary"))
        assertEquals(listOf("Proprietary"), SoftwareGenres.licenseTags("proprietary license"))
        assertEquals(listOf("Freeware"), SoftwareGenres.licenseTags("freeware"))
        assertEquals(emptyList<String>(), SoftwareGenres.licenseTags(null))
        assertEquals(emptyList<String>(), SoftwareGenres.licenseTags("Commitment"))
    }

    @Test
    fun openSourceTagMatchesLicenseWithoutTag() {
        assertTrue(SoftwareGenres.hasGenre("Open Source", emptyList(), license = "MPL-2.0"))
        assertFalse(SoftwareGenres.hasGenre("Open Source", emptyList(), license = "LicenseRef-proprietary"))
    }

    @Test
    fun browseClassesIncludeBaseAndGenreClasses() {
        val all = SoftwareGenres.allBrowseClassIds()
        assertTrue("Q7397" in all)
        assertTrue("Q6368" in all)
        assertFalse(SoftwareGenres.VIDEO_GAME_CLASS_ID in all)
        assertNotNull(SoftwareGenres.find("Science & Education"))
        assertTrue(SoftwareGenres.find("Science & Education")!!.wikidataClassIds.isEmpty())
    }
}
