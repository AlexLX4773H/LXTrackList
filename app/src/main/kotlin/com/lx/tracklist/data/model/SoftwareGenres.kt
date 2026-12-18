package com.lx.tracklist.data.model

import java.util.Locale

enum class SoftwareGenreKind(val displayName: String) {
    /** What the software is for (Web Browser, CAD...). Several included genres match any of them. */
    GENRE("Genre"),

    /** How it is licensed (Open Source...). Every included tag must match. */
    TAG("Tag")
}

/**
 * A Software genre or tag for the Discover filter.
 *
 * [wikidataClassIds] are the Wikidata classes an item is an instance of (P31) or has as genre (P136);
 * browsing asks Wikidata for them. [keywords] match provider categories (Flathub's freedesktop
 * categories, App Store genres) after [SoftwareGenres.normalize], so "WebBrowser" and "Web Browser" are the same.
 */
data class SoftwareGenre(
    val name: String,
    val kind: SoftwareGenreKind,
    val wikidataClassIds: Set<String>,
    val keywords: Set<String>,
    val subtitle: String? = null
)

object SoftwareGenres {
    const val OPEN_SOURCE = "Open Source"
    const val PROPRIETARY = "Proprietary"
    const val FREEWARE = "Freeware"

    const val VIDEO_GAME_CLASS_ID = "Q7889"

    /** Broad software classes, browsed alongside every genre class when no genre is picked. */
    val BROWSE_BASE_CLASS_IDS: Set<String> = setOf(
        "Q7397",     // software
        "Q166142",   // application software
        "Q620615",   // mobile app
        "Q11320567", // desktop application
        "Q189210",   // web application
        "Q40056"     // computer program
    )

    private fun genre(name: String, classIds: Set<String>, keywords: Set<String>, subtitle: String? = null) =
        SoftwareGenre(name, SoftwareGenreKind.GENRE, classIds, keywords, subtitle)

    private val GENRES: List<SoftwareGenre> = listOf(
        genre("Web Browser", setOf("Q6368", "Q845620"), setOf("web browser", "browser")),
        genre("Text Editor", setOf("Q131212", "Q522972"), setOf("text editor", "text tools"), "Text & code editors"),
        genre("IDE", setOf("Q13741"), setOf("ide", "integrated development environment", "gui designer"), "Integrated Development Environment"),
        genre(
            "Developer Tools",
            setOf("Q1077784", "Q193231", "Q15618492", "Q1186723", "Q891055"),
            setOf(
                "development", "developer tools", "debugger", "revision control", "building", "profiling",
                "web development", "package manager"
            ),
            "Debuggers, version control, package managers"
        ),
        genre("Programming Language", setOf("Q9143", "Q1004415"), setOf("programming language"), "Languages & runtimes"),
        genre("Database", setOf("Q176165"), setOf("database")),
        genre(
            "Graphics & Design",
            setOf("Q2351962", "Q1155404"),
            setOf("graphics", "graphics & design", "2d graphics", "raster graphics", "vector graphics", "photography", "scanning", "publishing"),
            "Image & vector editors"
        ),
        genre("3D Graphics", setOf("Q229371", "Q23442338"), setOf("3d graphics", "3d modeling", "3d animation"), "Modeling & animation"),
        genre("CAD & Engineering", setOf("Q15548076"), setOf("cad", "engineering", "electronics"), "Computer-aided design"),
        genre("3D Printing", setOf("Q56660744"), setOf("3d printing", "slicer"), "Slicers & printer tools"),
        genre(
            "Media Player",
            setOf("Q210337", "Q1637192", "Q758895"),
            setOf("player", "media player", "audio player", "video player", "tv"),
            "Audio & video players"
        ),
        genre("Media Server", setOf("Q1645817"), setOf("media server"), "Stream your own library"),
        genre("Audio & Music", setOf("Q758870"), setOf("audio", "music", "midi", "mixer", "sequencer", "tuner"), "Audio editors & music tools"),
        genre(
            "Video & Streaming",
            setOf("Q1373429"),
            setOf("audio video editing", "video editing", "video", "photo & video", "recorder"),
            "Video editors, recorders & streaming"
        ),
        genre(
            "Office & Productivity",
            setOf("Q207170", "Q5155929"),
            setOf(
                "office", "productivity", "word processor", "spreadsheet", "presentation", "business",
                "calendar", "project management", "note-taking", "notes"
            ),
            "Office suites & notes"
        ),
        genre(
            "File Management",
            setOf("Q732970", "Q2158576"),
            setOf("file manager", "file tools", "filesystem", "archiving", "compression"),
            "File managers & archivers"
        ),
        genre("File Transfer", setOf("Q3503189", "Q21577192"), setOf("file transfer", "p2p"), "FTP, torrents & sharing"),
        genre("Remote Access", setOf("Q1200186", "Q29558845"), setOf("remote access"), "Remote desktop & SSH"),
        genre("Terminal", setOf("Q1071233"), setOf("terminal emulator", "terminal")),
        genre("VPN", setOf("Q170963", "Q56240391"), setOf("vpn")),
        genre(
            "Communication",
            setOf("Q2462003", "Q18922759", "Q570871"),
            setOf("chat", "instant messaging", "social networking", "email", "telephony", "video conference", "irc client"),
            "Messaging, email & calls"
        ),
        genre("Gaming & Launchers", setOf("Q81989119"), setOf("game", "games", "game launcher", "emulator"), "Game stores, launchers & emulators"),
        genre(
            "System Utilities",
            setOf("Q312466", "Q1165574", "Q2845269", "Q2164499"),
            setOf(
                "utility", "utilities", "system", "monitor", "disc burning", "settings", "hardware settings",
                "desktop settings", "accessibility"
            ),
            "Monitors, cleaners & disk tools"
        ),
        genre("Virtualization & Containers", setOf("Q122307299", "Q7935198"), setOf("virtualization", "containers", "container")),
        genre(
            "AI & Machine Learning",
            setOf("Q136688173", "Q870780", "Q117349473"),
            setOf("artificial intelligence", "ai", "machine learning"),
            "Chatbots & models"
        ),
        genre("Security & Privacy", setOf("Q93249", "Q1281199"), setOf("security", "password manager", "antivirus", "privacy")),
        genre(
            "Science & Education",
            emptySet(),
            setOf("science", "education", "math", "reference", "astronomy", "chemistry", "biology", "physics")
        )
    ).sortedBy { it.name.lowercase(Locale.ROOT) }

    private val TAGS: List<SoftwareGenre> = listOf(
        SoftwareGenre(
            OPEN_SOURCE, SoftwareGenreKind.TAG,
            setOf("Q506883", "Q341", "Q1130645"),
            setOf("open source", "free software", "foss", "free and open-source software", "open-source software")
        ),
        SoftwareGenre(PROPRIETARY, SoftwareGenreKind.TAG, setOf("Q218616"), setOf("proprietary", "proprietary software")),
        SoftwareGenre(FREEWARE, SoftwareGenreKind.TAG, setOf("Q178285"), setOf("freeware"))
    )

    /** Genres alphabetically, then the licence tags. */
    val ALL: List<SoftwareGenre> = GENRES + TAGS

    private val NORMALIZED_KEYWORDS: Map<String, Set<String>> = ALL.associate { g ->
        g.name to (g.keywords + g.name).map(::normalize).toSet()
    }

    private val OPEN_LICENSE_REGEX = Regex(
        "(?:\\bgpl|\\blgpl|\\bagpl|\\bgnu\\b|\\bmit\\b|\\bapache\\b|\\bbsd\\b|\\bmpl\\b|mozilla public|eclipse public|" +
            "\\bepl\\b|\\bisc\\b|unlicense|\\bzlib\\b|artistic license|\\bcc0\\b|open[ -]source|free software)"
    )
    private val PROPRIETARY_LICENSE_REGEX = Regex("proprietary")
    private val FREEWARE_LICENSE_REGEX = Regex("freeware")

    /** Lowercase letters and digits only, plus "&": "Web Browser", "WebBrowser" and "web-browser" all become "webbrowser". */
    fun normalize(raw: String): String =
        raw.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '&' }

    fun find(name: String): SoftwareGenre? {
        val clean = name.trim()
        return ALL.firstOrNull { it.name.equals(clean, ignoreCase = true) }
    }

    fun filter(query: String): List<SoftwareGenre> {
        val clean = query.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return ALL
        return ALL.filter {
            it.name.lowercase(Locale.ROOT).contains(clean) ||
                it.subtitle?.lowercase(Locale.ROOT)?.contains(clean) == true
        }
    }

    /** Genre and tag names for an item's Wikidata classes (P31 and P136), in [ALL] order. */
    fun fromWikidataClasses(ids: Collection<String>): List<String> {
        val idSet = ids.toSet()
        if (idSet.isEmpty()) return emptyList()
        return ALL.filter { g -> g.wikidataClassIds.any { it in idSet } }.map { it.name }
    }

    /** Licence tags read from a licence string: SPDX ids (Flathub) or licence labels (Wikidata). */
    fun licenseTags(license: String?): List<String> {
        val lower = license?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return emptyList()
        return when {
            PROPRIETARY_LICENSE_REGEX.containsMatchIn(lower) -> listOf(PROPRIETARY)
            FREEWARE_LICENSE_REGEX.containsMatchIn(lower) -> listOf(FREEWARE)
            OPEN_LICENSE_REGEX.containsMatchIn(lower) -> listOf(OPEN_SOURCE)
            else -> emptyList()
        }
    }

    /**
     * True when software with these [tags] (and [license]) belongs to the genre or tag [genreName].
     * A name that is not in the registry matches only an identical tag.
     */
    fun hasGenre(genreName: String, tags: Collection<String>, license: String? = null): Boolean {
        val known = find(genreName)
        val wanted = known?.let { NORMALIZED_KEYWORDS[it.name] } ?: setOf(normalize(genreName))
        if (tags.any { normalize(it) in wanted }) return true
        return known?.kind == SoftwareGenreKind.TAG && known.name in licenseTags(license)
    }

    /** Every class worth browsing when no genre is picked: the base software classes plus all genre and tag classes. */
    fun allBrowseClassIds(): Set<String> =
        BROWSE_BASE_CLASS_IDS + ALL.flatMap { it.wikidataClassIds }
}
