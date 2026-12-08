package com.lx.tracklist.data.remote

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Interceptor
import okhttp3.Response
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared per-host rate limiter usable from both coroutines (`suspend fun throttle`)
 * and OkHttp interceptors (`HostRateLimitInterceptor`).
 *
 * All minimum intervals follow the upstream API rate limits:
 * - Jikan v4 (`api.jikan.moe`): >= 350 ms (~3 req/sec)
 * - MusicBrainz (`musicbrainz.org`): >= 1100 ms (1 req/sec with safety margin)
 * - AniList (`graphql.anilist.co`): 350 ms
 * - Open Library (`openlibrary.org`): 300 ms
 * - IGDB (`api.igdb.com`), RAWG (`api.rawg.io`): 260-270 ms
 * - TMDB, Google Books, MangaDex, Kitsu, Apple Music, MAL API, SteamGridDB: 250-300 ms
 * - MAL web pages (`myanimelist.net`): 1000 ms
 */
object HostRateLimiter {

    const val MIN_JIKAN_INTERVAL_MS = 350L
    const val MIN_MUSICBRAINZ_INTERVAL_MS = 1100L
    const val MIN_ANILIST_INTERVAL_MS = 350L
    const val MIN_OPEN_LIBRARY_INTERVAL_MS = 300L
    const val MIN_IGDB_INTERVAL_MS = 260L
    const val MIN_RAWG_INTERVAL_MS = 270L
    const val MIN_ITUNES_INTERVAL_MS = 300L
    const val MIN_TMDB_INTERVAL_MS = 250L
    const val MIN_GOOGLE_BOOKS_INTERVAL_MS = 250L
    const val MIN_MANGADEX_INTERVAL_MS = 250L
    const val MIN_KITSU_INTERVAL_MS = 250L
    const val MIN_MAL_INTERVAL_MS = 250L
    /** MAL's web pages, read when AniList is stale; a page is far heavier than an API call. */
    const val MIN_MAL_PAGE_INTERVAL_MS = 1000L
    const val MIN_STEAMGRID_INTERVAL_MS = 250L

    private val HOST_INTERVALS_MS: Map<String, Long> = mapOf(
        "api.jikan.moe" to MIN_JIKAN_INTERVAL_MS,
        "musicbrainz.org" to MIN_MUSICBRAINZ_INTERVAL_MS,
        "graphql.anilist.co" to MIN_ANILIST_INTERVAL_MS,
        "openlibrary.org" to MIN_OPEN_LIBRARY_INTERVAL_MS,
        "api.igdb.com" to MIN_IGDB_INTERVAL_MS,
        "api.rawg.io" to MIN_RAWG_INTERVAL_MS,
        "itunes.apple.com" to MIN_ITUNES_INTERVAL_MS,
        "api.themoviedb.org" to MIN_TMDB_INTERVAL_MS,
        "api.tmdb.org" to MIN_TMDB_INTERVAL_MS,
        "www.googleapis.com" to MIN_GOOGLE_BOOKS_INTERVAL_MS,
        "api.mangadex.org" to MIN_MANGADEX_INTERVAL_MS,
        "kitsu.app" to MIN_KITSU_INTERVAL_MS,
        "api.myanimelist.net" to MIN_MAL_INTERVAL_MS,
        "myanimelist.net" to MIN_MAL_PAGE_INTERVAL_MS,
        "www.steamgriddb.com" to MIN_STEAMGRID_INTERVAL_MS
    )

    private class HostSlot {
        val mutex = Mutex()
        val blockingLock = Any()
        @Volatile
        var nextAllowedAtMs: Long = 0L
    }

    private val slots = ConcurrentHashMap<String, HostSlot>()

    @Volatile
    internal var clockMs: () -> Long = { System.currentTimeMillis() }

    @Volatile
    internal var sleepFn: (Long) -> Unit = { ms -> Thread.sleep(ms) }

    internal var suspendDelayFn: suspend (Long) -> Unit = { ms -> delay(ms) }

    fun minIntervalForHost(host: String): Long {
        val normalized = host.trim().lowercase(Locale.ROOT)
        return HOST_INTERVALS_MS[normalized] ?: 0L
    }

    /**
     * Reserves the next execution slot for [host] so concurrent coroutine callers
     * on the same host are spaced by at least [minIntervalMs]. Returns ms waited.
     */
    suspend fun throttle(
        host: String,
        minIntervalMs: Long = minIntervalForHost(host)
    ): Long {
        if (minIntervalMs <= 0L) return 0L
        val normalized = host.trim().lowercase(Locale.ROOT)
        val slot = slots.getOrPut(normalized) { HostSlot() }
        return slot.mutex.withLock {
            val waitMs: Long
            synchronized(slot.blockingLock) {
                val now = clockMs()
                val scheduledAt = maxOf(now, slot.nextAllowedAtMs)
                waitMs = (scheduledAt - now).coerceAtLeast(0L)
                slot.nextAllowedAtMs = scheduledAt + minIntervalMs
            }
            if (waitMs > 0L) {
                suspendDelayFn(waitMs)
            }
            waitMs
        }
    }

    /**
     * Blocking variant for OkHttp interceptors and synchronous HTTP clients.
     * Reserves the next permitted slot before releasing [blockingLock].
     */
    fun throttleBlocking(
        host: String,
        minIntervalMs: Long = minIntervalForHost(host)
    ): Long {
        if (minIntervalMs <= 0L) return 0L
        val normalized = host.trim().lowercase(Locale.ROOT)
        val slot = slots.getOrPut(normalized) { HostSlot() }
        val waitMs: Long
        synchronized(slot.blockingLock) {
            val now = clockMs()
            val scheduledAt = maxOf(now, slot.nextAllowedAtMs)
            waitMs = (scheduledAt - now).coerceAtLeast(0L)
            slot.nextAllowedAtMs = scheduledAt + minIntervalMs
        }
        if (waitMs > 0L) {
            try {
                sleepFn(waitMs)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        return waitMs
    }

    internal fun resetForTest() {
        slots.clear()
        clockMs = { System.currentTimeMillis() }
        sleepFn = { ms -> Thread.sleep(ms) }
        suspendDelayFn = { ms -> delay(ms) }
    }
}

/**
 * Marker tag attached to requests that already awaited [HostRateLimiter.throttle].
 */
internal object PreThrottledTag

/**
 * OkHttp interceptor enforcing per-host request spacing via [HostRateLimiter].
 */
class HostRateLimitInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.tag(PreThrottledTag::class.java) == null) {
            HostRateLimiter.throttleBlocking(request.url.host)
        }
        return chain.proceed(request)
    }
}
