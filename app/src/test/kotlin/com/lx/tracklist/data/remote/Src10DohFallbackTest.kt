package com.lx.tracklist.data.remote

import okhttp3.Dns
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.UnknownHostException

class Src10DohFallbackTest {

    @After
    fun tearDown() {
        TmdbDnsHelper.resetForTest()
    }

    @Test
    fun `FallbackDns falls back from failing Cloudflare DoH to Google DoH then system DNS`() {
        val googleIp = InetAddress.getByAddress(byteArrayOf(8, 8, 4, 4))
        val systemIp = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val attempts = mutableListOf<String>()

        val blockedCloudflare = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                attempts.add("cloudflare")
                throw UnknownHostException("1.1.1.1 unreachable")
            }
        }
        val googleDoH = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                attempts.add("google")
                if (hostname == "dns-only-system.example") {
                    throw UnknownHostException("Google DoH missed")
                }
                return listOf(googleIp)
            }
        }
        val systemDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                attempts.add("system")
                return listOf(systemIp)
            }
        }

        val fallback = TmdbDnsHelper.FallbackDns(listOf(blockedCloudflare, googleDoH, systemDns))

        val resolvedViaGoogle = fallback.lookup("api.themoviedb.org")
        assertEquals(listOf(googleIp), resolvedViaGoogle)
        assertEquals(listOf("cloudflare", "google"), attempts)

        attempts.clear()
        val resolvedViaSystem = fallback.lookup("dns-only-system.example")
        assertEquals(listOf(systemIp), resolvedViaSystem)
        assertEquals(listOf("cloudflare", "google", "system"), attempts)

        // Shared base client delegates through sharedDns dynamically
        TmdbDnsHelper.setResolverForTest(fallback)
        assertSame(TmdbDnsHelper.sharedDns, TmdbDnsHelper.baseOkHttpClient.dns)
        assertEquals(listOf(googleIp), TmdbDnsHelper.baseOkHttpClient.dns.lookup("api.themoviedb.org"))
    }

    @Test
    fun `all remote clients and cover probe derive from TmdbDnsHelper instead of standalone OkHttpClient`() {
        val repoRoot = generateSequence(File(System.getProperty("user.dir")).canonicalFile) { it.parentFile }
            .firstOrNull { File(it, "app/src/main/kotlin").exists() }
            ?: error("Could not locate repo root")

        val remoteDir = File(repoRoot, "app/src/main/kotlin/com/lx/tracklist/data/remote")
        val kotlinFiles = remoteDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val standaloneBuilders = kotlinFiles.filter { file ->
            file.name != "TmdbDnsHelper.kt" && file.readText().contains("OkHttpClient.Builder()")
        }.map { it.name }

        assertTrue(
            "Expected all remote clients to use TmdbDnsHelper.newClientBuilder(), found standalone OkHttpClient.Builder(): $standaloneBuilders",
            standaloneBuilders.isEmpty()
        )

        val probeText = File(repoRoot, "app/src/main/kotlin/com/lx/tracklist/data/local/FailedCoverTracker.kt").readText()
        assertFalse(probeText.contains("= OkHttpClient.Builder()"))
        assertTrue(probeText.contains("TmdbDnsHelper.newClientBuilder()"))
    }
}
