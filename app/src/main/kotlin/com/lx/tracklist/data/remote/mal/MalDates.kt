package com.lx.tracklist.data.remote.mal

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** A MAL API date (`yyyy-MM-dd`, `yyyy-MM` or `yyyy`) as UTC midnight of its first day. */
internal fun parseMalDateToMillis(dateStr: String?): Long? {
    if (dateStr.isNullOrBlank()) return null
    val trimmed = dateStr.trim()
    val patterns = listOf("yyyy-MM-dd", "yyyy-MM", "yyyy")
    for (pattern in patterns) {
        try {
            val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = sdf.parse(trimmed)
            if (date != null) return date.time
        } catch (_: Exception) {}
    }
    return null
}
