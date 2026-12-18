package com.lx.tracklist.data.remote

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SoftwareMetadataProvidersTest {

    @Test
    fun seamDefaultsReturnEmptySearch() = runTest {
        val fake = fakeSoftwareProviders()
        val result = SoftwareMetadataManager.searchSoftwareInternal("blender", providers = fake)
        assertEquals(Result.success(emptyList<SoftwareSearchResult>()), result)
    }
}
