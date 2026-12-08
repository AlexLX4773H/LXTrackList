package com.lx.tracklist.data.remote

import android.util.Log
import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.remote.JikanApiClient.Lookup
import com.lx.tracklist.data.remote.mal.MalApiClient

/**
 * Checks an anime record from AniList (or another non-MAL source) against MyAnimeList when it
 * looks stale, and lets MAL win for status, episodes and dates.
 *
 * AniList is asked first for every MAL id and often lags on new or adult titles: anime 64530
 * stayed "releasing" with no episode count on AniList after MAL listed it finished with 3.
 * Jikan, the usual way to reach MAL's data, is not always up, so MAL is read directly.
 */
internal object MalAnimeFacts {

    private const val TAG = "MalAnimeFacts"

    /** In order: the official MAL API (needs the build's client ID), then the anime's MAL page. */
    internal var sources: (malId: Long) -> List<Lookup> = { malId ->
        listOf(
            Lookup("MAL API") { MalApiClient.fetchAnimeFactsByClientId(malId) },
            Lookup("MAL page") { MalWebPageClient.fetch(JikanApiClient.okHttpClient, malId, isManga = false) }
        )
    }

    /**
     * A non-MAL record with a MAL id is checked when it lacks an episode count, says airing with
     * no next-episode time, or says finished with no end date.
     */
    fun needsMalCheck(details: JikanMediaDetails): Boolean {
        if (ExternalSources.canonical(details.sourceProvider) == ExternalSources.MAL) return false
        if ((details.malId ?: 0L) <= 0L) return false
        val noEpisodeCount = (details.totalEpisodes ?: 0) <= 0
        val airingWithoutSchedule = details.isAiring == true && details.nextAiringEpoch == null
        val finishedWithoutEnd = details.isAiring == false && details.airedStartDate != null && details.airedEndDate == null
        return noEpisodeCount || airingWithoutSchedule || finishedWithoutEnd
    }

    /**
     * [mal]'s status, episode count, dates, type and schedule replace [base]'s where MAL has
     * them; a finished work has aired all its episodes. [mal]'s picture fills a missing poster.
     * Everything else stays [base]'s.
     */
    fun overlay(base: JikanMediaDetails, mal: JikanMediaDetails): JikanMediaDetails {
        val isAiring = mal.isAiring ?: base.isAiring
        val totalEpisodes = mal.totalEpisodes ?: base.totalEpisodes
        val stillAiring = isAiring == true
        return base.copy(
            posterUrl = PlaceholderCovers.realPosterOrNull(base.posterUrl) ?: PlaceholderCovers.realPosterOrNull(mal.posterUrl),
            isAiring = isAiring,
            totalEpisodes = totalEpisodes,
            airedStartDate = mal.airedStartDate ?: base.airedStartDate,
            airedEndDate = mal.airedEndDate ?: base.airedEndDate,
            type = mal.type ?: base.type,
            broadcastTime = if (stillAiring) mal.broadcastTime ?: base.broadcastTime else mal.broadcastTime,
            nextAiringEpoch = if (stillAiring) mal.nextAiringEpoch ?: base.nextAiringEpoch else null,
            airedEpisodes = if (stillAiring) mal.airedEpisodes ?: base.airedEpisodes else totalEpisodes ?: base.airedEpisodes,
            isAdult = if (base.isAdult == true || mal.isAdult == true) true else base.isAdult ?: mal.isAdult
        )
    }

    /**
     * [details] for an anime, checked against MAL when [needsMalCheck] says so. When no MAL
     * source answers, [details] comes back unchanged.
     */
    fun enrichAnime(details: JikanMediaDetails): JikanMediaDetails {
        if (!needsMalCheck(details)) return details
        val malId = details.malId ?: return details
        val failures = mutableListOf<String>()
        for (lookup in sources(malId)) {
            val result = lookup.run()
            val mal = result.getOrNull()
            if (mal != null && (mal.isAiring != null || (mal.totalEpisodes ?: 0) > 0)) {
                logDebug("Using ${lookup.source} for MAL #$malId over ${details.sourceProvider} data")
                return overlay(details, mal)
            }
            failures += "${lookup.source}: ${result.exceptionOrNull()?.message ?: "no status or episode count"}"
        }
        logWarn("No MAL facts for MAL #$malId (${failures.joinToString("; ")}); keeping ${details.sourceProvider} data")
        return details
    }

    private fun logDebug(message: String) {
        try {
            Log.d(TAG, message)
        } catch (_: RuntimeException) {}
    }

    private fun logWarn(message: String) {
        try {
            Log.w(TAG, message)
        } catch (_: RuntimeException) {}
    }
}
