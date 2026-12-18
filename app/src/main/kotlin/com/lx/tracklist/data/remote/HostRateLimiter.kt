package com.lx.tracklist.data.remote

import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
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
 *
 * Jikan, AniList, Wikidata, and Wikipedia also get a pause after HTTP 429: the host is left
 * alone for as long as its `Retry-After` asks (without one, AniList pauses a minute while
 * Jikan, Wikidata, and Wikipedia default to 2 s, doubling per consecutive 429), so parallel
 * workers stop extending the block (see [recordRateLimited]).
 */
object HostRateLimiter {

    private const val TAG = "HostRateLimiter"

    const val JIKAN_HOST = "api.jikan.moe"
    const val ANILIST_HOST = "graphql.anilist.co"
    const val WIKIDATA_HOST = "www.wikidata.org"
    const val WIKIPEDIA_HOST = "en.wikipedia.org"

    /** Longest pause honored after a 429; AniList blocks a client for about a minute. */
    const val MAX_PAUSE_MS = 65_000L

    /** AniList's documented timeout when it answers 429 without `Retry-After`. */
    private const val ANILIST_DEFAULT_PAUSE_MS = 60_000L

    /** Jikan's first pause without `Retry-After`, doubled on each consecutive 429. */
    private const val JIKAN_BASE_PAUSE_MS = 2_000L

    /** Margin added to a `Retry-After`, which is rounded to whole seconds. */
    private const val RETRY_AFTER_MARGIN_MS = 250L

    /** Hosts paused after a 429. Every other host behaves as before. */
    private val PAUSE_ON_429_HOSTS = setOf(JIKAN_HOST, ANILIST_HOST, WIKIDATA_HOST, WIKIPEDIA_HOST)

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
    const val MIN_WIKIMEDIA_INTERVAL_MS = 350L
    const val MIN_FLATHUB_INTERVAL_MS = 300L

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
        "www.steamgriddb.com" to MIN_STEAMGRID_INTERVAL_MS,
        WIKIDATA_HOST to MIN_WIKIMEDIA_INTERVAL_MS,
        WIKIPEDIA_HOST to MIN_WIKIMEDIA_INTERVAL_MS,
        "flathub.org" to MIN_FLATHUB_INTERVAL_MS
    )

    private class HostSlot {
        val mutex = Mutex()
        val blockingLock = Any()
        @Volatile
        var nextAllowedAtMs: Long = 0L
        /** Guarded by [blockingLock]. */
        var pausedUntilMs: Long = 0L
        /** Guarded by [blockingLock]. */
        var consecutive429s: Int = 0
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

    private fun normalize(host: String): String = host.trim().lowercase(Locale.ROOT)

    fun pausesOn429(host: String): Boolean = normalize(host) in PAUSE_ON_429_HOSTS

    /**
     * The wait a 429 response asks for: `Retry-After` in seconds (plus a margin), else
     * `X-RateLimit-Reset` as epoch seconds, else null. Never negative.
     */
    fun parseRetryAfterMs(retryAfter: String?, rateLimitReset: String?, nowMs: Long): Long? {
        retryAfter?.trim()?.toLongOrNull()?.takeIf { it >= 0L }?.let {
            return it * 1000L + RETRY_AFTER_MARGIN_MS
        }
        rateLimitReset?.trim()?.toLongOrNull()?.takeIf { it > 0L }?.let {
            return (it * 1000L - nowMs).coerceAtLeast(0L) + RETRY_AFTER_MARGIN_MS
        }
        return null
    }

    /**
     * Pauses [host] after a 429 and returns the pause in ms. [retryAfterMs] is the wait the server
     * asked for; without one, AniList pauses a minute while Jikan, Wikidata, and Wikipedia start
     * at 2 s, doubling per consecutive 429. Every pause is capped at [MAX_PAUSE_MS]. Hosts outside
     * Jikan, AniList, Wikidata, and Wikipedia are not paused.
     */
    fun recordRateLimited(host: String, retryAfterMs: Long?): Long {
        val normalized = normalize(host)
        if (normalized !in PAUSE_ON_429_HOSTS) return 0L
        val slot = slots.getOrPut(normalized) { HostSlot() }
        val pauseMs: Long
        synchronized(slot.blockingLock) {
            slot.consecutive429s++
            val fallback = if (normalized == ANILIST_HOST) {
                ANILIST_DEFAULT_PAUSE_MS
            } else {
                JIKAN_BASE_PAUSE_MS shl (slot.consecutive429s - 1).coerceAtMost(5)
            }
            pauseMs = (retryAfterMs ?: fallback).coerceIn(0L, MAX_PAUSE_MS)
            slot.pausedUntilMs = maxOf(slot.pausedUntilMs, clockMs() + pauseMs)
        }
        try {
            Log.w(TAG, "$normalized answered HTTP 429; pausing it for ${pauseMs}ms")
        } catch (_: RuntimeException) {}
        return pauseMs
    }

    /** Any answer from [host] other than a 429 ends its run of consecutive 429s. */
    fun recordAnswered(host: String) {
        val normalized = normalize(host)
        if (normalized !in PAUSE_ON_429_HOSTS) return
        val slot = slots[normalized] ?: return
        synchronized(slot.blockingLock) { slot.consecutive429s = 0 }
    }

    /** Milliseconds left in [host]'s pause after a 429, or 0. */
    fun pausedForMs(host: String): Long {
        val slot = slots[normalize(host)] ?: return 0L
        return synchronized(slot.blockingLock) { (slot.pausedUntilMs - clockMs()).coerceAtLeast(0L) }
    }

    /** How long to wait before retrying after a 429: the longest pause among [hosts], at least [floorMs]. */
    fun retryWaitMs(hosts: Collection<String>, floorMs: Long): Long {
        val longest = hosts.maxOfOrNull { pausedForMs(it) } ?: 0L
        return maxOf(floorMs, longest).coerceAtMost(MAX_PAUSE_MS)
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
 * Thrown instead of sending a request to a host that answered 429 and is still paused. The
 * message names HTTP 429 and the rate limit, so callers treat it as the 429 it replaces.
 */
class HostRateLimitedException(host: String, retryInMs: Long) :
    IOException("$host rate limited (HTTP 429), retry in ${(retryInMs + 999L) / 1000L}s")

/**
 * OkHttp interceptor enforcing per-host request spacing via [HostRateLimiter]. For Jikan and
 * AniList it also records 429s and refuses requests while the host is paused.
 */
class HostRateLimitInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host
        if (request.tag(PreThrottledTag::class.java) == null) {
            HostRateLimiter.throttleBlocking(host)
        }
        if (!HostRateLimiter.pausesOn429(host)) return chain.proceed(request)

        val pausedForMs = HostRateLimiter.pausedForMs(host)
        if (pausedForMs > 0L) throw HostRateLimitedException(host, pausedForMs)
        val response = chain.proceed(request)
        if (response.code == 429) {
            HostRateLimiter.recordRateLimited(
                host,
                HostRateLimiter.parseRetryAfterMs(
                    response.header("Retry-After"),
                    response.header("X-RateLimit-Reset"),
                    HostRateLimiter.clockMs()
                )
            )
        } else {
            HostRateLimiter.recordAnswered(host)
        }
        return response
    }
}
