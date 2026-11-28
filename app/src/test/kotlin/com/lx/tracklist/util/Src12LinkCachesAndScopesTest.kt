package com.lx.tracklist.util

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Src12LinkCachesAndScopesTest {

    @After
    fun tearDown() {
        ExternalLinkHelper.clearCachesForTest()
    }

    @Test
    fun `kitsuCache evicts past 200 entries and never caches failed lookup fallbacks`() {
        ExternalLinkHelper.clearCachesForTest()

        // Failed / null slug resolution does not enter the cache
        val failed = ExternalLinkHelper.cacheKitsuResolvedSlug("anime:0:FailureTitle:0", "anime", null)
        assertNull(failed)
        assertEquals(0, ExternalLinkHelper.getKitsuCacheSize())
        assertNull(ExternalLinkHelper.getCachedKitsuUrl("anime:0:FailureTitle:0"))

        val blank = ExternalLinkHelper.cacheKitsuResolvedSlug("anime:0:BlankSlug:0", "anime", "   ")
        assertNull(blank)
        assertEquals(0, ExternalLinkHelper.getKitsuCacheSize())

        // Populate beyond LruCache(200) capacity
        for (i in 1..250) {
            ExternalLinkHelper.cacheKitsuResolvedSlug("k$i", "anime", "slug-$i")
        }
        assertEquals(ExternalLinkHelper.MAX_CACHE_ENTRIES, ExternalLinkHelper.getKitsuCacheSize())
        assertNull(ExternalLinkHelper.getCachedKitsuUrl("k1"))
        assertEquals("https://kitsu.app/anime/slug-250", ExternalLinkHelper.getCachedKitsuUrl("k250"))
    }

    @Test
    fun `ExternalLinkHelper avoids ad-hoc CoroutineScope(Dispatchers IO) and uses appContext`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/kotlin").exists() }
            ?: error("Could not locate repo root")

        val text = File(repoRoot, "app/src/main/kotlin/com/lx/tracklist/util/ExternalLinkHelper.kt").readText()
        assertFalse(text.contains("CoroutineScope(Dispatchers.IO)"))
        assertTrue(text.contains("SupervisorJob() + Dispatchers.IO"))
        assertTrue(text.contains("LruCache<String, String>(MAX_CACHE_ENTRIES)"))
        assertTrue(text.contains("context.applicationContext"))
    }
}
