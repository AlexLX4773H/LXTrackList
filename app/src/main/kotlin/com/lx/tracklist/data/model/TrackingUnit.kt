package com.lx.tracklist.data.model

enum class TrackingUnit(val displayName: String) {
    CHAPTERS("Chapters"),
    VOLUMES("Volumes"),
    PAGES("Pages"),
    COMBINED("Combined"),
    PERCENTAGE("Percentage"),
    CUSTOM("Custom Unit");

    companion object {
        /** Tracking units supported for reading media types (Manga, Manhwa, Books/Light Novels). */
        val READING_UNITS: List<TrackingUnit> = listOf(CHAPTERS, VOLUMES, PAGES, COMBINED)

        /** Tracking units supported for video games. */
        val GAME_UNITS: List<TrackingUnit> = listOf(PERCENTAGE, CUSTOM)

        /** Tracking units supported for software. */
        val SOFTWARE_UNITS: List<TrackingUnit> = listOf(CUSTOM)

        /**
         * Coerces legacy or unsupported units to the default unit for [mediaType]
         * ([CHAPTERS] for reading types, [PERCENTAGE] for games, [CUSTOM] for software).
         */
        fun sanitizeForMediaType(unit: TrackingUnit, mediaType: MediaType): TrackingUnit = when {
            mediaType.isReadType && unit !in READING_UNITS -> CHAPTERS
            mediaType == MediaType.GAME && unit !in GAME_UNITS -> PERCENTAGE
            mediaType == MediaType.SOFTWARE -> CUSTOM
            else -> unit
        }

        fun fromString(value: String): TrackingUnit {
            return entries.firstOrNull { 
                it.name.equals(value, ignoreCase = true) || it.displayName.equals(value, ignoreCase = true) 
            } ?: CHAPTERS
        }
    }
}
