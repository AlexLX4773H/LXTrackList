package com.lx.tracklist.data.remote

import com.lx.tracklist.data.remote.JikanApiClient.Lookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The order [JikanApiClient.resolveByMalId] picks a record in, with fake lookups in place of HTTP. */
class MalIdResolutionOrderTest {

    private val ran = mutableListOf<String>()

    private fun hit(source: String, title: String, withPoster: Boolean = true) = Lookup(source) {
        ran += source
        Result.success(
            JikanMediaDetails(
                malId = 61049L,
                title = title,
                posterUrl = if (withPoster) "https://cdn.example/poster.jpg" else null,
                sourceProvider = source
            )
        )
    }

    private fun miss(source: String) = Lookup(source) {
        ran += source
        Result.failure(Exception("not found"))
    }

    private fun resolve(
        requestedTitle: String?,
        sameType: List<Lookup> = emptyList(),
        byTitle: List<Lookup> = emptyList(),
        malPage: Lookup? = null,
        crossType: List<Lookup> = emptyList()
    ): Result<JikanMediaDetails> =
        JikanApiClient.resolveByMalId(61049L, requestedTitle, sameType, byTitle, malPage, crossType)

    private val Result<JikanMediaDetails>.source get() = getOrThrow().sourceProvider

    @Test
    fun `a matching id hit with a poster wins before any search runs`() {
        val res = resolve(
            requestedTitle = "Frieren",
            sameType = listOf(hit("AniList id", "Frieren"), hit("Jikan id", "Frieren")),
            byTitle = listOf(hit("AniList by title", "Frieren"))
        )
        assertEquals("AniList id", res.source)
        assertEquals(listOf("AniList id"), ran)
    }

    @Test
    fun `a title search with a poster beats a matching id hit without one`() {
        val res = resolve(
            requestedTitle = "Frieren",
            sameType = listOf(hit("AniList id", "Frieren", withPoster = false)),
            byTitle = listOf(hit("Kitsu by title", "Frieren"))
        )
        assertEquals("Kitsu by title", res.source)
    }

    @Test
    fun `anime 61049 keeps its posterless record instead of manga 61049`() {
        val res = resolve(
            requestedTitle = "Akuyaku Reijou Tensei Ojisan Mini",
            sameType = listOf(hit("AniList id", "Akuyaku Reijou Tensei Ojisan Mini", withPoster = false)),
            byTitle = listOf(miss("AniList by title")),
            malPage = hit("MAL page", "Akuyaku Reijou Tensei Ojisan Mini"),
            crossType = listOf(hit("AniList cross-type", "Butou Shoujo-hime Sakuraki"))
        )
        assertEquals("AniList id", res.source)
        assertTrue("MAL page" !in ran && "AniList cross-type" !in ran)
    }

    @Test
    fun `the MAL page answers only when no same-type lookup did`() {
        val missed = resolve(
            requestedTitle = null,
            sameType = listOf(miss("AniList id"), miss("Jikan id")),
            malPage = hit("MAL page", "Akuyaku Reijou Tensei Ojisan Mini")
        )
        assertEquals("MAL page", missed.source)

        ran.clear()
        val unmatched = resolve(
            requestedTitle = "Akuyaku Reijou Tensei Ojisan Mini",
            sameType = listOf(hit("AniList id", "Butou Shoujo-hime Sakuraki")),
            malPage = hit("MAL page", "Akuyaku Reijou Tensei Ojisan Mini")
        )
        assertEquals("AniList id", unmatched.source)
        assertTrue("MAL page" !in ran)
    }

    @Test
    fun `an other-type hit is taken only when its title matches`() {
        val sameType = listOf(hit("AniList id", "Akuyaku Reijou Tensei Ojisan Mini"))

        val misclassified = resolve(
            requestedTitle = "Butou Shoujo-hime Sakuraki",
            sameType = sameType,
            crossType = listOf(hit("AniList cross-type", "Butou Shoujo-hime Sakuraki"))
        )
        assertEquals("AniList cross-type", misclassified.source)

        val unrelated = resolve(
            requestedTitle = "Butou Shoujo-hime Sakuraki",
            sameType = sameType,
            crossType = listOf(hit("AniList cross-type", "Some Other Work"))
        )
        assertEquals("AniList id", unrelated.source)
    }

    @Test
    fun `nothing found is a failure naming each lookup`() {
        val res = resolve(
            requestedTitle = null,
            sameType = listOf(miss("AniList id"), miss("Jikan id")),
            malPage = miss("MAL page")
        )
        assertTrue(res.isFailure)
        assertEquals("AniList id: not found; Jikan id: not found", res.exceptionOrNull()?.message)
    }

    @Test
    fun `an id hit carrying MAL's placeholder tile counts as having no poster`() {
        val placeholderHit = Lookup("Jikan id") {
            ran += "Jikan id"
            Result.success(
                JikanMediaDetails(
                    malId = 61049L,
                    title = "Frieren",
                    posterUrl = "https://cdn.myanimelist.net/img/sp/icon/apple-touch-icon-256.png",
                    sourceProvider = "Jikan id"
                )
            )
        }
        val res = resolve(
            requestedTitle = "Frieren",
            sameType = listOf(miss("AniList id"), placeholderHit),
            byTitle = listOf(hit("AniList by title", "Frieren"))
        )
        assertEquals("AniList by title", res.source)
    }
}
