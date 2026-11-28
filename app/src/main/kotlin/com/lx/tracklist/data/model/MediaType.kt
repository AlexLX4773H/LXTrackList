package com.lx.tracklist.data.model

enum class MediaType(
    val displayName: String,
    val singularName: String,
    val isWatchType: Boolean,
    val isReadType: Boolean,
    val isPlayType: Boolean = false,
    val isListenType: Boolean = false
) {
    ANIME("Anime", "Anime", true, false),
    MANGA("Manga", "Manga", false, true),
    MANHWA("Manhwa", "Manhwa", false, true),
    MOVIE("Movies", "Movie", true, false),
    SHOW("TV Shows", "TV Show", true, false),
    BOOK("Books", "Book", false, true),
    GAME("Games", "Game", false, false, true),
    MUSIC("Music", "Track", false, false, false, true);

    fun getCreatorRoleLabel(): String = when (this) {
        MUSIC -> "Artist"
        ANIME -> "Studio"
        MANGA, MANHWA, BOOK -> "Author"
        GAME -> "Developer"
        MOVIE -> "Director"
        SHOW -> "Creator / Network"
    }

    /** Present-tense base verb for consuming this media type (Watch / Read / Play / Listen). */
    fun consumeVerb(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Watch"
        MANGA, MANHWA, BOOK -> "Read"
        GAME -> "Play"
        MUSIC -> "Listen"
    }

    /** Past-tense verb for consuming this media type (Watched / Read / Played / Listened). */
    fun consumeVerbPast(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Watched"
        MANGA, MANHWA, BOOK -> "Read"
        GAME -> "Played"
        MUSIC -> "Listened"
    }

    /** Progressive (-ing) verb for active consumption (Watching / Reading / Playing / Listening). */
    fun consumeVerbIng(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Watching"
        MANGA, MANHWA, BOOK -> "Reading"
        GAME -> "Playing"
        MUSIC -> "Listening"
    }

    /** Base repeat verb (Rewatch / Reread / Replay / Relisten). */
    fun repeatVerb(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Rewatch"
        MANGA, MANHWA, BOOK -> "Reread"
        GAME -> "Replay"
        MUSIC -> "Relisten"
    }

    /** Progressive repeat label (Rewatching / Rereading / Replaying / Relistening). */
    fun repeatingLabel(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Rewatching"
        MANGA, MANHWA, BOOK -> "Rereading"
        GAME -> "Replaying"
        MUSIC -> "Relistening"
    }

    /** Past-tense repeat label (Rewatched / Reread / Replayed / Relistened). */
    fun repeatedLabel(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Rewatched"
        MANGA, MANHWA, BOOK -> "Reread"
        GAME -> "Replayed"
        MUSIC -> "Relistened"
    }

    /** Repeat-count label (Times Rewatched / Times Reread / Times Replayed / Times Relistened). */
    fun timesRepeatedLabel(): String = when (this) {
        ANIME, MOVIE, SHOW -> "Times Rewatched"
        MANGA, MANHWA, BOOK -> "Times Reread"
        GAME -> "Times Replayed"
        MUSIC -> "Times Relistened"
    }

    /** Personal dates section label (My Watching Dates / My Reading Dates / ...). */
    fun personalDatesLabel(): String = when (this) {
        ANIME, MOVIE, SHOW -> "My Watching Dates"
        MANGA, MANHWA, BOOK -> "My Reading Dates"
        GAME -> "My Playing Dates"
        MUSIC -> "My Listening Dates"
    }

    /** Short uppercase badge for unreleased items (NYA / NYP / UNRELEASED). */
    fun unreleasedBadge(): String = when (this) {
        ANIME, SHOW, MOVIE -> "NYA"
        MANGA, MANHWA, BOOK -> "NYP"
        GAME, MUSIC -> "UNRELEASED"
    }

    /** Short uppercase badge for ongoing items (AIRING / PUBLISHING / null). */
    fun ongoingBadge(): String? = when (this) {
        ANIME, SHOW -> "AIRING"
        MANGA, MANHWA, BOOK -> "PUBLISHING"
        MOVIE, GAME, MUSIC -> null
    }

    /** Title-Case label for unreleased items in running text and filters. */
    fun unreleasedLabel(): String = when (this) {
        ANIME, SHOW, MOVIE -> "Not Yet Aired"
        MANGA, MANHWA, BOOK -> "Not Yet Published"
        GAME, MUSIC -> "Unreleased"
    }

    /** Title-Case label for ongoing items in running text and filters. */
    fun ongoingLabel(): String? = when (this) {
        ANIME, SHOW -> "Airing"
        MANGA, MANHWA, BOOK -> "Publishing"
        MOVIE, GAME, MUSIC -> null
    }

    /** Category-specific placeholder examples when creating a new Subcategory. */
    fun subcategoryPlaceholderExample(categoryName: String? = null): String {
        if (categoryName?.contains("light novel", ignoreCase = true) == true) {
            return "e.g. Favorites, Isekai, Ongoing..."
        }
        return when (this) {
            ANIME -> "e.g. Favorites, Shonen, Isekai..."
            MANGA -> "e.g. Favorites, Seinen, One-Shot..."
            MANHWA -> "e.g. Action, Regression, Tower..."
            MOVIE -> "e.g. Classics, Sci-Fi, Rewatch..."
            SHOW -> "e.g. Sitcoms, Mini-Series, Docuseries..."
            BOOK -> "e.g. Classics, Fantasy, Non-Fiction..."
            GAME -> "e.g. Backlog, Co-op, Indie..."
            MUSIC -> "e.g. Instrumental, Live, Remix..."
        }
    }

    /** Category-specific placeholder examples for alternate title inputs. */
    fun alternateTitlePlaceholderExample(categoryName: String? = null): String {
        if (categoryName?.contains("light novel", ignoreCase = true) == true) {
            return "e.g. Romaji or Japanese title"
        }
        return when (this) {
            ANIME, MANGA -> "e.g. Romaji or Japanese title"
            MANHWA -> "e.g. Korean or alternate English title"
            MOVIE, SHOW -> "e.g. Original language or localized title"
            BOOK -> "e.g. Original language or subtitle"
            GAME -> "e.g. Regional title or edition name"
            MUSIC -> "e.g. Featured artist or remix title"
        }
    }

    /** Formats the initial cover-search query using title + category singular name. */
    fun formatCoverSearchSeed(title: String, categoryLabel: String = singularName): String {
        val cleanTitle = title.trim()
        val cleanLabel = categoryLabel.trim().ifEmpty { singularName }
        return if (cleanTitle.isNotEmpty()) "$cleanTitle $cleanLabel cover" else "$cleanLabel cover"
    }

    companion object {
        fun fromStringOrNull(value: String?): MediaType? {
            val clean = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val normalized = clean
                .uppercase()
                .replace('_', ' ')
                .replace('-', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
            return when (normalized) {
                "ANIME" -> ANIME
                "MANGA" -> MANGA
                "MANHWA", "MANHUA", "WEBTOON", "WEBTOONS" -> MANHWA
                "MOVIE", "MOVIES", "FILM", "FILMS" -> MOVIE
                "SHOW", "SHOWS", "TV", "TV SHOW", "TV SHOWS", "SERIES", "DRAMA", "DRAMAS" -> SHOW
                "BOOK", "BOOKS", "LIGHT NOVEL", "LIGHT NOVELS", "LIGHTNOVEL", "NOVEL", "NOVELS", "LN" -> BOOK
                "GAME", "GAMES", "VIDEO GAME", "VIDEO GAMES" -> GAME
                "MUSIC", "SONG", "SONGS", "TRACK", "TRACKS", "ALBUM", "ALBUMS" -> MUSIC
                else -> entries.firstOrNull {
                    it.name.equals(clean, ignoreCase = true) ||
                        it.displayName.equals(clean, ignoreCase = true) ||
                        it.singularName.equals(clean, ignoreCase = true)
                }
            }
        }

        fun fromString(value: String): MediaType = fromStringOrNull(value) ?: ANIME
    }
}
