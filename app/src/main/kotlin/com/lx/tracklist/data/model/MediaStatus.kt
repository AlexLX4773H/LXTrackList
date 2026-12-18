package com.lx.tracklist.data.model

enum class MediaStatus(val defaultLabel: String) {
    WATCHING("Watching"),
    PLAN_TO_WATCH("Plan to Watch"),
    COMPLETED("Completed"),
    ON_HOLD("On Hold"),
    DROPPED("Dropped");

    fun getDisplayLabel(mediaType: MediaType): String {
        return when (this) {
            WATCHING -> mediaType.consumeVerbIng()
            PLAN_TO_WATCH -> "Plan to ${mediaType.consumeVerb()}"
            COMPLETED -> "Completed"
            ON_HOLD -> "On Hold"
            DROPPED -> "Dropped"
        }
    }

    /** Neutral status label for mixed-category views (e.g. All tab, mixed batch dialogs). */
    fun getNeutralLabel(): String = when (this) {
        WATCHING -> "In Progress"
        PLAN_TO_WATCH -> "Planned"
        COMPLETED -> "Completed"
        ON_HOLD -> "On Hold"
        DROPPED -> "Dropped"
    }

    /**
     * Returns the category-specific display label if [types] resolves to a single [MediaType],
     * or [getNeutralLabel] when [types] is empty or spans multiple media types.
     */
    fun labelFor(types: Collection<MediaType>): String {
        val distinct = types.distinct()
        return if (distinct.size == 1) getDisplayLabel(distinct.first()) else getNeutralLabel()
    }

    companion object {
        fun fromStringOrNull(value: String?): MediaStatus? {
            val clean = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val normalized = clean
                .uppercase()
                .replace('_', ' ')
                .replace('-', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
            return when (normalized) {
                "WATCHING", "READING", "PLAYING", "LISTENING", "USING", "CURRENT", "IN PROGRESS" -> WATCHING
                "COMPLETED", "COMPLETE", "FINISHED", "DONE", "WATCHED", "READ", "PLAYED", "LISTENED", "USED" -> COMPLETED
                "ON HOLD", "HOLD", "PAUSED", "PAUSE" -> ON_HOLD
                "DROPPED", "DROP", "ABANDONED", "ABANDON" -> DROPPED
                "PLAN TO WATCH", "PLAN TO READ", "PLAN TO PLAY", "PLAN TO LISTEN", "PLAN TO USE",
                "PLANNED", "PLAN", "WANT TO READ", "WANT TO WATCH", "WANT TO PLAY", "WANT TO LISTEN", "WANT TO USE",
                "BACKLOG", "WISHLIST" -> PLAN_TO_WATCH
                else -> when {
                    normalized.startsWith("PLAN TO ") -> PLAN_TO_WATCH
                    else -> null
                }
            }
        }

        fun fromString(value: String): MediaStatus = fromStringOrNull(value) ?: WATCHING

        fun fromMalStatus(status: Int): MediaStatus {
            return when (status) {
                1, 7 -> WATCHING
                2 -> COMPLETED
                3 -> ON_HOLD
                4 -> DROPPED
                6 -> PLAN_TO_WATCH
                else -> PLAN_TO_WATCH
            }
        }

        fun toMalStatus(status: MediaStatus): Int {
            return when (status) {
                WATCHING -> 1
                COMPLETED -> 2
                ON_HOLD -> 3
                DROPPED -> 4
                PLAN_TO_WATCH -> 6
            }
        }
    }
}
