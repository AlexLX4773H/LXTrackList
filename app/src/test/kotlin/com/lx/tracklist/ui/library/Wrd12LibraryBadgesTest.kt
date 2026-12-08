package com.lx.tracklist.ui.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Tests WRD-12 Library filter badge labels, sheet chip parity, and explicit semantic color tones. */
class Wrd12LibraryBadgesTest {

    @Test
    fun `untracked, cover, and valid ID badges use positive inclusion wording and explicit tones`() {
        assertNull(resolveExternalTrackingBadgeSpec(InclusionFilterOption.ALL))
        assertEquals(
            FilterBadgeSpec("+Tracked", FilterBadgeTone.INCLUDE),
            resolveExternalTrackingBadgeSpec(InclusionFilterOption.INCLUDE_ONLY)
        )
        assertEquals(
            FilterBadgeSpec("+Untracked", FilterBadgeTone.WARNING),
            resolveExternalTrackingBadgeSpec(InclusionFilterOption.EXCLUDE)
        )

        assertNull(resolveCoverImageBadgeSpec(CoverImageFilterOption.ALL))
        assertEquals(
            FilterBadgeSpec("+Has Cover", FilterBadgeTone.INCLUDE),
            resolveCoverImageBadgeSpec(CoverImageFilterOption.HAS_COVER)
        )
        assertEquals(
            FilterBadgeSpec("+Broken Cover", FilterBadgeTone.WARNING),
            resolveCoverImageBadgeSpec(CoverImageFilterOption.BROKEN_COVER)
        )
        assertEquals(
            FilterBadgeSpec("+MAL Placeholder", FilterBadgeTone.WARNING),
            resolveCoverImageBadgeSpec(CoverImageFilterOption.MAL_PLACEHOLDER)
        )
        assertEquals(
            FilterBadgeSpec("+No Cover", FilterBadgeTone.WARNING),
            resolveCoverImageBadgeSpec(CoverImageFilterOption.NO_COVER)
        )

        assertNull(resolveValidExternalIdBadgeSpec(InclusionFilterOption.ALL))
        assertEquals(
            FilterBadgeSpec("+Valid ID", FilterBadgeTone.INCLUDE),
            resolveValidExternalIdBadgeSpec(InclusionFilterOption.INCLUDE_ONLY)
        )
        assertEquals(
            FilterBadgeSpec("-Valid ID", FilterBadgeTone.EXCLUDE),
            resolveValidExternalIdBadgeSpec(InclusionFilterOption.EXCLUDE)
        )

        assertNull(resolveAdultContentBadgeSpec(InclusionFilterOption.ALL))
        assertEquals(
            FilterBadgeSpec("+18+", FilterBadgeTone.INCLUDE),
            resolveAdultContentBadgeSpec(InclusionFilterOption.INCLUDE_ONLY)
        )
        assertEquals(
            FilterBadgeSpec("-18+", FilterBadgeTone.EXCLUDE),
            resolveAdultContentBadgeSpec(InclusionFilterOption.EXCLUDE)
        )
    }

    @Test
    fun `score, tag, and subcategory badge labels match filter sheet chip labels`() {
        assertEquals("★ 7+", formatScoreBadgeLabel(7))
        assertEquals("+Action", formatTagBadgeLabel("Action", excluded = false))
        assertEquals("-Horror", formatTagBadgeLabel("Horror", excluded = true))
        assertEquals("Subcategory: Reading Later", formatSubcategoryBadgeLabel("Reading Later"))
    }
}
