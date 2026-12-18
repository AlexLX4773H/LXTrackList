package com.lx.tracklist.data.model

import java.util.Locale

/**
 * Canonical software platform parsing, normalization and formatting.
 * Kept strictly separate from [MediaEntry.canonicalizeGamePlatform] so
 * Windows/macOS/Linux never collapse to "PC" and iOS/Android never collapse to "Mobile".
 */
object SoftwarePlatforms {
    val CANONICAL: List<String> = listOf(
        "Windows",
        "macOS",
        "Linux",
        "Android",
        "iOS",
        "iPadOS",
        "ChromeOS",
        "Web"
    )

    private val IOS_REGEX = Regex("(?:^|[^a-z])(?:ios|iphone)(?:$|[^a-z])")
    private val WEB_REGEX = Regex("(?:^|[^a-z])web(?:$|[^a-z])")

    fun canonicalize(raw: String): String? {
        val lower = raw.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return null
        return when {
            lower.contains("windows phone") || lower.contains("windows mobile") -> null
            lower.contains("windows") -> "Windows"
            lower.contains("macos") || lower.contains("mac os") || lower.contains("os x") -> "macOS"
            lower.contains("linux") || lower.contains("ubuntu") || lower.contains("debian") ||
                lower.contains("fedora") || lower.contains("flatpak") -> "Linux"
            lower.contains("android") -> "Android"
            lower.contains("ipados") || lower.contains("ipad") -> "iPadOS"
            IOS_REGEX.containsMatchIn(lower) -> "iOS"
            lower.contains("chromeos") || lower.contains("chrome os") -> "ChromeOS"
            WEB_REGEX.containsMatchIn(lower) || lower.contains("browser") -> "Web"
            else -> null
        }
    }

    /** Normalizes provider values: drops unrecognized/ignored items, dedupes, and sorts in [CANONICAL] order. */
    fun fromProvider(raw: List<String>): List<String> {
        val mapped = raw.mapNotNull { canonicalize(it) }.toSet()
        return CANONICAL.filter { it in mapped }
    }

    /**
     * Normalizes user-edited platform entries: canonicalizes recognized names, keeps custom values
     * verbatim, dedupes case-insensitively, sorts canonical first in [CANONICAL] order then custom
     * alphabetically, and returns `null` when empty.
     */
    fun format(platforms: List<String>): String? {
        val deduped = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        for (raw in platforms) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val value = canonicalize(clean) ?: clean
            if (seen.add(value.lowercase(Locale.US))) {
                deduped.add(value)
            }
        }
        if (deduped.isEmpty()) return null
        val sorted = deduped.sortedWith(Comparator { a, b ->
            val idxA = CANONICAL.indexOf(a)
            val idxB = CANONICAL.indexOf(b)
            when {
                idxA != -1 && idxB != -1 -> idxA.compareTo(idxB)
                idxA != -1 -> -1
                idxB != -1 -> 1
                else -> a.compareTo(b, ignoreCase = true).let { if (it != 0) it else a.compareTo(b) }
            }
        })
        return sorted.joinToString(", ")
    }

    /** Splits comma-separated platforms and dedupes case-insensitively without dropping custom values. */
    fun parse(raw: String?): List<String> {
        val result = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        raw?.split(",")?.forEach { part ->
            val clean = part.trim()
            val key = clean.lowercase(Locale.US)
            if (clean.isNotBlank() && seen.add(key)) {
                result.add(clean)
            }
        }
        return result
    }
}
