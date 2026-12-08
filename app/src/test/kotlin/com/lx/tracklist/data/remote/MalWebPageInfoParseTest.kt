package com.lx.tracklist.data.remote

import com.lx.tracklist.data.model.ExternalSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** [MalWebPageClient.parse] reads the Information sidebar of a MyAnimeList anime page. */
class MalWebPageInfoParseTest {

    private fun utc(year: Int, month: Int, day: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day)
        }.timeInMillis

    private fun field(label: String, valueHtml: String) = """
        <div class="spaceit_pad">
          <span class="dark_text">$label:</span>
          $valueHtml
          </div>
    """

    private fun page(vararg fields: String) = """
        <html><head>
        <meta property="og:title" content="Mujikaku na Osananajimi to Kyoumi Honi de Yatte Mitara THE ANIMATION">
        <meta property="og:image" content="https://cdn.myanimelist.net/images/anime/1/64530.jpg">
        <meta property="og:url" content="https://myanimelist.net/anime/64530/Mujikaku_na_Osananajimi">
        </head><body>
        <h2>Information</h2>
        ${fields.joinToString("\n")}
        </body></html>
    """.trimIndent()

    private fun parse(html: String) =
        MalWebPageClient.parse(html, 64530L, isManga = false, pageUrl = "https://myanimelist.net/anime/64530")!!

    /** The sidebar of anime 64530 as MAL serves it, with the link around the type. */
    private val finishedOva = page(
        field("Type", """<a href="https://myanimelist.net/topanime.php?type=ova">OVA</a>"""),
        field("Episodes", "3"),
        field("Status", "Finished Airing"),
        field("Aired", "Sep 25, 2026 to Oct 30, 2026"),
        field("Duration", "22 min. per ep."),
        field("Rating", "Rx - Hentai")
    )

    @Test
    fun `a finished OVA gives its episode count, dates and adult rating`() {
        val details = parse(finishedOva)
        assertEquals("OVA", details.type)
        assertEquals(3, details.totalEpisodes)
        assertEquals(false, details.isAiring)
        assertEquals(utc(2026, 9, 25), details.airedStartDate)
        assertEquals(utc(2026, 10, 30), details.airedEndDate)
        assertEquals(22, details.durationMinutes)
        assertEquals(true, details.isAdult)
        assertNull(details.nextAiringEpoch)
    }

    @Test
    fun `a running weekly show keeps its broadcast and has no end date`() {
        val details = parse(
            page(
                field("Type", "TV"),
                field("Episodes", "Unknown"),
                field("Status", "Currently Airing"),
                field("Aired", "Oct 2026 to ?"),
                field("Broadcast", "Sundays at 23:00 (JST)"),
                field("Rating", "PG-13 - Teens 13 or older")
            )
        )
        assertEquals(true, details.isAiring)
        assertNull(details.totalEpisodes)
        assertEquals(utc(2026, 10, 1), details.airedStartDate)
        assertNull(details.airedEndDate)
        assertEquals("Sundays at 23:00 (JST)", details.broadcastTime)
        assertNotNull(details.nextAiringEpoch)
        assertEquals(false, details.isAdult)
    }

    @Test
    fun `a finished work with one release date ends on that date`() {
        val details = parse(
            page(
                field("Type", "Movie"),
                field("Episodes", "1"),
                field("Status", "Finished Airing"),
                field("Aired", "Sep 13, 2022")
            )
        )
        assertEquals(utc(2022, 9, 13), details.airedStartDate)
        assertEquals(utc(2022, 9, 13), details.airedEndDate)
    }

    @Test
    fun `a year-only start and an unannounced work parse without dates they lack`() {
        val yearOnly = parse(page(field("Status", "Not yet aired"), field("Aired", "2027 to ?")))
        assertEquals(false, yearOnly.isAiring)
        assertEquals(utc(2027, 1, 1), yearOnly.airedStartDate)
        assertNull(yearOnly.airedEndDate)

        val unknown = parse(page(field("Status", "Not yet aired"), field("Aired", "Not available")))
        assertNull(unknown.airedStartDate)
        assertNull(unknown.airedEndDate)
    }

    @Test
    fun `a page without the sidebar still gives its title and nothing invented`() {
        val details = parse(page())
        assertEquals("Mujikaku na Osananajimi to Kyoumi Honi de Yatte Mitara THE ANIMATION", details.title)
        assertNull(details.totalEpisodes)
        assertNull(details.isAiring)
        assertNull(details.airedStartDate)
        assertFalse(details.isAdult == true)
        assertEquals(ExternalSources.MAL, details.sourceProvider)
    }
}
