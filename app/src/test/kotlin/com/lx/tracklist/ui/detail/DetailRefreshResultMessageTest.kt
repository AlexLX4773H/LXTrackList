package com.lx.tracklist.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Test

/** A manual Detail refresh that returns identical data says so instead of claiming it refreshed. */
class DetailRefreshResultMessageTest {

    @Test
    fun `changed refresh reports the source it refreshed from`() {
        assertEquals(
            "Metadata refreshed from IGDB (Elden Ring)",
            detailRefreshResultMessage(changed = true, sourceLabel = "IGDB (Elden Ring)")
        )
    }

    @Test
    fun `unchanged refresh reports that the entry is already up to date`() {
        assertEquals(
            "Already up to date: no changes from IGDB (Elden Ring)",
            detailRefreshResultMessage(changed = false, sourceLabel = "IGDB (Elden Ring)")
        )
    }
}
