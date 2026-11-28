package com.lx.tracklist.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Shared UTC date-only formatters, parsers, and broadcast zone helpers to keep calendar dates
 * identical across device time zones.
 */
object DateFormats {
    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")
    private val JST: TimeZone = TimeZone.getTimeZone("Asia/Tokyo")

    private val BROADCAST_ZONE_TOKENS: List<Pair<Regex, String>> = listOf(
        Regex("""(?<![A-Za-z])JST(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "Asia/Tokyo",
        Regex("""(?<![A-Za-z])Tokyo(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "Asia/Tokyo",
        Regex("""(?<![A-Za-z])KST(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "Asia/Seoul",
        Regex("""(?<![A-Za-z])Seoul(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "Asia/Seoul",
        Regex("""(?<![A-Za-z])UTC(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "UTC",
        Regex("""(?<![A-Za-z])GMT(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "UTC",
        Regex("""(?<![A-Za-z])EDT(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "GMT-04:00",
        Regex("""(?<![A-Za-z])EST(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "GMT-05:00",
        Regex("""(?<![A-Za-z])PDT(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "GMT-07:00",
        Regex("""(?<![A-Za-z])PST(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "GMT-08:00",
        Regex("""(?<![A-Za-z])CDT(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "GMT-05:00",
        Regex("""(?<![A-Za-z])CST(?![A-Za-z])""", RegexOption.IGNORE_CASE) to "GMT-06:00"
    )
    private val AVAILABLE_TZ_IDS: Set<String> by lazy { TimeZone.getAvailableIDs().toHashSet() }
    private val ISO_DATE_PREFIX_REGEX = Regex("""^\d{4}-\d{2}-\d{2}""")

    /** Formats an epoch timestamp as a UTC calendar date ("MMM d, yyyy"). */
    fun formatDateOnly(epochMillis: Long, locale: Locale = Locale.US): String =
        formatDateOnly(epochMillis, "MMM d, yyyy", locale)

    /** Formats an epoch timestamp using [pattern] in UTC so calendar dates never shift with device zone. */
    fun formatDateOnly(epochMillis: Long, pattern: String, locale: Locale = Locale.US): String {
        val sdf = SimpleDateFormat(pattern, locale).apply {
            timeZone = UTC
        }
        return sdf.format(Date(epochMillis))
    }

    /** Formats an epoch timestamp as ISO-8601 `"yyyy-MM-dd"` in UTC. */
    fun formatIsoDateOnly(epochMillis: Long): String = formatDateOnly(epochMillis, "yyyy-MM-dd", Locale.US)

    /** Parses an ISO date-only string ("yyyy-MM-dd") as UTC midnight epoch milliseconds, or null if invalid. */
    fun parseDateOnly(dateString: String?): Long? {
        val trimmed = dateString?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = UTC
            isLenient = false
        }
        return try {
            sdf.parse(trimmed)?.time
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses `"yyyy-MM-dd"` (including ISO datetimes starting with `"yyyy-MM-dd"`), `"yyyy-MM"`,
     * or `"yyyy"` in UTC.
     */
    fun parseFlexibleDateOnly(dateString: String?): Long? {
        val trimmed = dateString?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (ISO_DATE_PREFIX_REGEX.containsMatchIn(trimmed)) {
            return parseDateOnly(trimmed.substring(0, 10))
        }
        val pattern = when {
            trimmed.matches(Regex("""^\d{4}$""")) -> "yyyy"
            trimmed.matches(Regex("""^\d{4}-\d{2}$""")) -> "yyyy-MM"
            else -> return null
        }
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = UTC
            isLenient = false
        }
        return try {
            sdf.parse(trimmed)?.time
        } catch (_: Exception) {
            null
        }
    }

    /** Converts a calendar `(year, monthOneBased, day)` triplet into UTC midnight epoch milliseconds. */
    fun fromYearMonthDayUtc(year: Int, monthOneBased: Int = 1, day: Int = 1): Long? {
        if (year <= 0 || monthOneBased !in 1..12 || day !in 1..31) return null
        val cal = Calendar.getInstance(UTC).apply {
            isLenient = false
            clear()
            set(year, monthOneBased - 1, day, 0, 0, 0)
        }
        return try {
            cal.timeInMillis
        } catch (_: Exception) {
            null
        }
    }

    /** Returns a UTC [Calendar] initialized to [epochMillis]. */
    fun toUtcCalendar(epochMillis: Long): Calendar = Calendar.getInstance(UTC).apply {
        timeInMillis = epochMillis
    }

    /** Maps the user's current local calendar date `(Y, M, D)` to canonical UTC midnight. */
    fun localTodayAsUtcDateMillis(localCal: Calendar = Calendar.getInstance()): Long {
        val y = localCal.get(Calendar.YEAR)
        val m = localCal.get(Calendar.MONTH) + 1
        val d = localCal.get(Calendar.DAY_OF_MONTH)
        return fromYearMonthDayUtc(y, m, d) ?: localCal.timeInMillis
    }

    /** Resolves broadcast timezone suffix (e.g. `JST`, `UTC`, `EST`/`EDT`, `PST`/`PDT`, `KST`, `CST`, or IANA ID), defaulting to JST when absent. */
    fun parseBroadcastTimeZone(broadcastStr: String): TimeZone {
        val trimmed = broadcastStr.trim()
        if (trimmed.isEmpty()) return JST
        for ((regex, tzId) in BROADCAST_ZONE_TOKENS) {
            if (regex.containsMatchIn(trimmed)) {
                return TimeZone.getTimeZone(tzId)
            }
        }
        val parenMatches = Regex("""\(([^)]+)\)""").findAll(trimmed)
        for (m in parenMatches) {
            val candidate = m.groupValues[1].trim()
            if (candidate in AVAILABLE_TZ_IDS) {
                return TimeZone.getTimeZone(candidate)
            }
        }
        return JST
    }
}
