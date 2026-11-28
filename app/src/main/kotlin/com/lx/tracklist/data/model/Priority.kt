package com.lx.tracklist.data.model

enum class Priority(val displayName: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    companion object {
        fun fromString(value: String): Priority {
            val clean = value.trim()
            return entries.firstOrNull {
                it.name.equals(clean, ignoreCase = true)
            } ?: when (clean) {
                "0" -> LOW
                "1" -> MEDIUM
                "2" -> HIGH
                else -> MEDIUM
            }
        }
    }
}
