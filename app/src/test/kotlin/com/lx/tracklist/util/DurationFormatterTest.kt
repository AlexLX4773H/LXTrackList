package com.lx.tracklist.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

class DurationFormatterTest {

    @Test
    fun `formatRuntime handles boundary minute values`() {
        assertEquals("0m", DurationFormatter.formatRuntime(0))
        assertEquals("59m", DurationFormatter.formatRuntime(59))
        assertEquals("1h", DurationFormatter.formatRuntime(60))
        assertEquals("1h 1m", DurationFormatter.formatRuntime(61))
        assertEquals("1h 30m", DurationFormatter.formatRuntime(90))
        assertEquals("2h", DurationFormatter.formatRuntime(120))
        assertEquals("0m", DurationFormatter.formatRuntime(null))
    }

    @Test
    fun `formatRuntimeSeconds formats seconds, minutes, and hours cleanly`() {
        assertEquals("0m", DurationFormatter.formatRuntimeSeconds(0))
        assertEquals("0m", DurationFormatter.formatRuntimeSeconds(null))
        assertEquals("45s", DurationFormatter.formatRuntimeSeconds(45))
        assertEquals("11m 11s", DurationFormatter.formatRuntimeSeconds(671))
        assertEquals("12m", DurationFormatter.formatRuntimeSeconds(720))
        assertEquals("1h", DurationFormatter.formatRuntimeSeconds(3600))
        assertEquals("1h 5s", DurationFormatter.formatRuntimeSeconds(3605))
        assertEquals("1h 15m 10s", DurationFormatter.formatRuntimeSeconds(4510))
    }

    @Test
    fun `formatPerEpisode and formatTrack match expected style`() {
        assertEquals("24 min/ep", DurationFormatter.formatPerEpisode(24))
        assertEquals("3:05", DurationFormatter.formatTrack(185))
        assertEquals("0:00", DurationFormatter.formatTrack(0))
    }

    @Test
    fun `formatHours handles sub-hour, boundaries, trailing zeros, and compact rounding`() {
        assertEquals("0 min", DurationFormatter.formatHours(0.0))
        assertEquals("30 min", DurationFormatter.formatHours(0.5))
        assertEquals("45 min", DurationFormatter.formatHours(0.75))
        assertEquals("1 hr", DurationFormatter.formatHours(1.0))
        assertEquals("1 day", DurationFormatter.formatHours(24.0))
        assertEquals("7 days", DurationFormatter.formatHours(6.96 * 24.0))
        assertEquals("1 wk", DurationFormatter.formatHours(7.0 * 24.0))
        assertEquals("1 mo", DurationFormatter.formatHours(30.44 * 24.0))
        assertEquals("1 yr", DurationFormatter.formatHours(365.25 * 24.0))

        // Compact rounding must round total minutes first so 1.999h is "2h", never "1h 60m"
        assertEquals("2h", DurationFormatter.formatHours(1.999, compact = true))
        assertEquals("30m", DurationFormatter.formatHours(0.5, compact = true))
    }

    private fun hoursOf(days: Long = 0, hours: Long = 0, minutes: Long = 0, seconds: Long = 0): Double =
        (((days * 24 + hours) * 60 + minutes) * 60 + seconds) / 3600.0

    @Test
    fun `formatHoursFull handles zero, invalid input, sub-day values and float noise`() {
        assertEquals("0m", DurationFormatter.formatHoursFull(0.0))
        assertEquals("0m", DurationFormatter.formatHoursFull(-5.0))
        assertEquals("0m", DurationFormatter.formatHoursFull(Double.NaN))
        assertEquals("0m", DurationFormatter.formatHoursFull(Double.POSITIVE_INFINITY))
        assertEquals("30m", DurationFormatter.formatHoursFull(0.5))
        assertEquals("1h", DurationFormatter.formatHoursFull(1.0))
        assertEquals("2h", DurationFormatter.formatHoursFull(1.9999999))
        assertEquals("3m 12s", DurationFormatter.formatHoursFull(hoursOf(minutes = 3, seconds = 12)))
        assertEquals("1d 1h", DurationFormatter.formatHoursFull(25.0))
    }

    @Test
    fun `formatHoursFull uses whole-day weeks, months and years and never shows 12mo`() {
        assertEquals("1w", DurationFormatter.formatHoursFull(hoursOf(days = 7)))
        assertEquals("4w 1d", DurationFormatter.formatHoursFull(hoursOf(days = 29)))
        assertEquals("1mo", DurationFormatter.formatHoursFull(hoursOf(days = 30)))
        assertEquals("1mo 1d", DurationFormatter.formatHoursFull(hoursOf(days = 31)))
        assertEquals("11mo 4w 2d", DurationFormatter.formatHoursFull(hoursOf(days = 360)))
        assertEquals("11mo 4w 6d", DurationFormatter.formatHoursFull(hoursOf(days = 364)))
        assertEquals("1y", DurationFormatter.formatHoursFull(hoursOf(days = 365)))
        assertEquals("1y 1mo", DurationFormatter.formatHoursFull(hoursOf(days = 395)))
        assertEquals("100y", DurationFormatter.formatHoursFull(hoursOf(days = 36_500)))
    }

    @Test
    fun `formatHoursFull spells out every non-zero unit`() {
        assertEquals(
            "1y 2mo 3w 12h 37m 56s",
            DurationFormatter.formatHoursFull(hoursOf(days = 365 + 60 + 21, hours = 12, minutes = 37, seconds = 56))
        )
        assertEquals(
            "1y 11mo 4w 6d 23h 59m 59s",
            DurationFormatter.formatHoursFull(hoursOf(days = 365 + 330 + 28 + 6, hours = 23, minutes = 59, seconds = 59))
        )
    }

    @Test
    fun `DateFormats parses and formats calendar dates in UTC regardless of device timezone`() {
        val originalTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
            val parsedIst = DateFormats.parseDateOnly("2026-06-01")
            assertNotNull(parsedIst)
            assertEquals("Jun 1, 2026", DateFormats.formatDateOnly(parsedIst!!))

            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
            val parsedPst = DateFormats.parseDateOnly("2026-06-01")
            assertEquals(parsedIst, parsedPst)
            assertEquals("Jun 1, 2026", DateFormats.formatDateOnly(parsedPst!!))

            assertNull(DateFormats.parseDateOnly(null))
            assertNull(DateFormats.parseDateOnly(""))
            assertNull(DateFormats.parseDateOnly("2026-02-30"))
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun `BUG-31 flexible date-only parsing, UTC formatting, and broadcast timezone parsing are consistent across UTC-8 and UTC+5_30`() {
        val originalTz = TimeZone.getDefault()
        try {
            val zones = listOf(
                TimeZone.getTimeZone("America/Los_Angeles"), // UTC-8
                TimeZone.getTimeZone("Asia/Kolkata") // UTC+5:30
            )
            val entryDates = zones.map { tz ->
                TimeZone.setDefault(tz)
                val releaseMillis = DateFormats.parseFlexibleDateOnly("2027-06-01")!!
                val partialMonth = DateFormats.parseFlexibleDateOnly("2027-06")!!
                val aniListDay = DateFormats.fromYearMonthDayUtc(2027, 6, 1)!!
                val entry = com.lx.tracklist.data.model.MediaEntry(
                    title = "Release Parity Film",
                    mediaType = com.lx.tracklist.data.model.MediaType.MOVIE,
                    status = com.lx.tracklist.data.model.MediaStatus.PLAN_TO_WATCH,
                    airedStartDate = releaseMillis
                )
                assertEquals(releaseMillis, aniListDay)
                assertEquals(releaseMillis, partialMonth)
                listOf(
                    DateFormats.formatDateOnly(releaseMillis), // Detail Dates card
                    entry.formatAiredDateRange(), // Iso card date range
                    entry.formatAiringSchedule(short = false)!!, // Detail release banner
                    entry.formatAiringSchedule(short = true)!! // Short card schedule
                )
            }
            assertEquals(entryDates[0], entryDates[1])
            assertEquals("Jun 1, 2027", entryDates[0][0])
            assertEquals("2027-06-01", entryDates[0][1])
            assertEquals("June 1, 2027", entryDates[0][2])
            assertEquals("Jun 1, 2027", entryDates[0][3])

            // Broadcast zone suffix parsing (JST, UTC, EST, EDT, PST, PDT, KST, CST, and absent -> JST fallback)
            assertEquals("Asia/Tokyo", DateFormats.parseBroadcastTimeZone("Sundays at 00:00 (JST)").id)
            assertEquals("UTC", DateFormats.parseBroadcastTimeZone("Mondays at 12:00 (UTC)").id)
            assertEquals("GMT-05:00", DateFormats.parseBroadcastTimeZone("Tuesdays at 20:00 EST").id)
            assertEquals("GMT-04:00", DateFormats.parseBroadcastTimeZone("Tuesdays at 20:00 (EDT)").id)
            assertEquals("GMT-08:00", DateFormats.parseBroadcastTimeZone("Wednesdays at 19:00 PST").id)
            assertEquals("GMT-07:00", DateFormats.parseBroadcastTimeZone("Wednesdays at 19:00 (PDT)").id)
            assertEquals("Asia/Seoul", DateFormats.parseBroadcastTimeZone("Fridays at 22:00 (KST)").id)
            assertEquals("GMT-06:00", DateFormats.parseBroadcastTimeZone("Saturdays at 21:00 (CST)").id)
            assertEquals("Asia/Tokyo", DateFormats.parseBroadcastTimeZone("Sundays at 17:30").id)
        } finally {
            TimeZone.setDefault(originalTz)
        }
    }
}
