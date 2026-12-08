package com.lx.tracklist.data.remote

import android.util.Log
import com.lx.tracklist.data.local.PlaceholderCovers
import com.lx.tracklist.data.remote.mal.MalApiClient

/**
 * Gives a record with a MAL id but no poster MAL's own picture. MAL's page and Jikan show guests
 * the site icon in place of an 18+ title's poster, and AniList or Kitsu may not list the title at
 * all; the official MAL API (with the build's client ID) returns the real picture.
 */
internal object MalPoster {

    private const val TAG = "MalPoster"

    /** The picture of MAL anime or manga `malId`; null when MAL has none. */
    internal var source: (malId: Long, isManga: Boolean) -> Result<String?> = { malId, isManga ->
        MalApiClient.fetchMainPictureByClientId(malId, isManga)
    }

    /** [details] with MAL's picture as its poster when it has no real one; otherwise [details] unchanged. */
    fun fillMissing(details: JikanMediaDetails, isManga: Boolean): JikanMediaDetails {
        if (PlaceholderCovers.realPosterOrNull(details.posterUrl) != null) return details
        val malId = details.malId?.takeIf { it > 0 } ?: return details
        val result = source(malId, isManga)
        val poster = PlaceholderCovers.realPosterOrNull(result.getOrNull())
        if (poster == null) {
            logDebug("No MAL picture for MAL #$malId (${result.exceptionOrNull()?.message ?: "none listed"})")
            return details
        }
        logDebug("Using MAL API picture for MAL #$malId")
        return details.copy(posterUrl = poster)
    }

    private fun logDebug(message: String) {
        try {
            Log.d(TAG, message)
        } catch (_: RuntimeException) {}
    }
}
