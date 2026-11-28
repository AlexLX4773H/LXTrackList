package com.lx.tracklist.data.remote.mal

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Job08MalPullMappingTest {

    @Test
    fun `JOB-08 mapMalMangaItemToEntry maps manhwa and light_novel with authors airing and synonyms`() {
        val manhwaItem = MalMangaListItem(
            node = MalMangaNode(
                id = 121496L,
                title = "Solo Leveling",
                mediaType = "manhwa",
                status = "finished",
                numVolumes = 0,
                numChapters = 179,
                alternativeTitles = MalAlternativeTitles(
                    en = "Only I Level Up",
                    ja = "俺だけレベルアップな件",
                    synonyms = listOf("Na Honjaman Level Up", "Solo Leveling")
                ),
                authors = listOf(
                    MalAuthorEdge(node = MalAuthorPerson(id = 1, firstName = "Chugong", lastName = null), role = "Story"),
                    MalAuthorEdge(node = MalAuthorPerson(id = 2, firstName = "Sung-Rak", lastName = "Jang"), role = "Art")
                ),
                genres = listOf(MalGenre(1, "Action"), MalGenre(2, "Fantasy"))
            ),
            listStatus = MalMangaListStatus(status = "completed", score = 9, numChaptersRead = 179)
        )

        val lightNovelItem = MalMangaListItem(
            node = MalMangaNode(
                id = 104039L,
                title = "86",
                mediaType = "light_novel",
                status = "currently_publishing",
                numVolumes = 13,
                numChapters = 0,
                alternativeTitles = MalAlternativeTitles(
                    en = "86--Eighty-Six",
                    synonyms = listOf("Eighty Six")
                ),
                authors = listOf(
                    MalAuthorEdge(node = MalAuthorPerson(id = 3, firstName = "Asato", lastName = "Asato"), role = "Story")
                )
            ),
            listStatus = MalMangaListStatus(status = "reading", numVolumesRead = 5)
        )

        val manhwaEntry = MalSyncManager.mapMalMangaItemToEntry(manhwaItem, userId = 7L)
        assertEquals(MediaType.MANHWA, manhwaEntry.mediaType)
        assertNull(manhwaEntry.subCategory)
        assertEquals("Chugong, Sung-Rak Jang", manhwaEntry.creator)
        assertEquals("Only I Level Up\n俺だけレベルアップな件\nNa Honjaman Level Up", manhwaEntry.alternateTitle)
        assertFalse(manhwaEntry.isAiring)
        assertEquals(ExternalSources.MAL, manhwaEntry.externalSource)

        val lnEntry = MalSyncManager.mapMalMangaItemToEntry(lightNovelItem, userId = 7L)
        assertEquals(MediaType.BOOK, lnEntry.mediaType)
        assertEquals("Light Novel", lnEntry.subCategory)
        assertEquals("Asato Asato", lnEntry.creator)
        assertTrue(lnEntry.isAiring)
        assertEquals("86--Eighty-Six\nEighty Six", lnEntry.alternateTitle)
        assertTrue(MalSyncManager.canBeExternallyTracked(lnEntry))
    }

    @Test
    fun `JOB-08 mapMalAnimeItemToEntry maps studios duration airing synonyms and keeps movie as ANIME`() {
        val airingTv = MalAnimeListItem(
            node = MalAnimeNode(
                id = 52991L,
                title = "Sousou no Frieren",
                mediaType = "tv",
                status = "currently_airing",
                numEpisodes = 28,
                averageEpisodeDuration = 1440,
                mean = 9.3f,
                studios = listOf(MalStudio(11, "Madhouse")),
                alternativeTitles = MalAlternativeTitles(
                    en = "Frieren: Beyond Journey's End",
                    ja = "葬送のフリーレン",
                    synonyms = listOf("Frieren at the Funeral")
                ),
                genres = listOf(MalGenre(1, "Adventure"), MalGenre(2, "Fantasy"))
            ),
            listStatus = MalAnimeListStatus(status = "watching", score = 10, numEpisodesWatched = 20)
        )

        val movieAnime = MalAnimeListItem(
            node = MalAnimeNode(
                id = 32281L,
                title = "Kimi no Na wa.",
                mediaType = "movie",
                status = "finished_airing",
                numEpisodes = 1,
                averageEpisodeDuration = 6360,
                studios = listOf(MalStudio(291, "CoMix Wave Films")),
                genres = listOf(MalGenre(8, "Drama"))
            ),
            listStatus = MalAnimeListStatus(status = "completed", score = 9, numEpisodesWatched = 1)
        )

        val tvEntry = MalSyncManager.mapMalAnimeItemToEntry(airingTv, userId = 3L)
        assertEquals(MediaType.ANIME, tvEntry.mediaType)
        assertEquals("Madhouse", tvEntry.creator)
        assertEquals(24, tvEntry.episodeLengthMinutes)
        assertTrue(tvEntry.isAiring)
        assertEquals("Frieren: Beyond Journey's End\n葬送のフリーレン\nFrieren at the Funeral", tvEntry.alternateTitle)
        assertEquals(9.3f, tvEntry.externalScore)
        assertEquals(ExternalSources.MAL, tvEntry.externalScoreSource)

        val movieEntry = MalSyncManager.mapMalAnimeItemToEntry(movieAnime, userId = 3L)
        assertEquals(MediaType.ANIME, movieEntry.mediaType)
        assertTrue(MalSyncManager.canBeExternallyTracked(movieEntry))
        assertEquals(106, movieEntry.episodeLengthMinutes)
        assertEquals("CoMix Wave Films", movieEntry.creator)
        assertEquals("Movie, Drama", movieEntry.tags)
    }
}
