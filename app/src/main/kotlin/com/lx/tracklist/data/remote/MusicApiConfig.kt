package com.lx.tracklist.data.remote

object MusicApiConfig {
    const val MUSICBRAINZ_BASE_URL = "https://musicbrainz.org/ws/2"
    const val COVER_ART_ARCHIVE_BASE_URL = "https://coverartarchive.org"
    const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"

    // MusicBrainz asks for descriptive User-Agent with app name, version, and project/contact URL
    val MUSICBRAINZ_USER_AGENT: String
        get() = TmdbDnsHelper.USER_AGENT
}
