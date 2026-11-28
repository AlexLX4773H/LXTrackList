package com.lx.tracklist.ui

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.RelatedMediaItem
import com.lx.tracklist.ui.search.SearchResultItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class Wrd05CategoryNamingTest {

    @Test
    fun mediaTypeDisplayNameAndSingularHelpersMatchWrd05() {
        assertEquals("TV Shows", MediaType.SHOW.displayName)
        assertEquals("TV Show", MediaType.SHOW.singularName)
        assertEquals("Movie", MediaType.MOVIE.singularName)
        assertEquals("Track", MediaType.MUSIC.singularName)

        val movie = MediaEntry(title = "Dune", mediaType = MediaType.MOVIE, status = MediaStatus.COMPLETED)
        val ln = MediaEntry(
            title = "86",
            mediaType = MediaType.BOOK,
            subCategory = "Light Novel",
            externalSource = ExternalSources.ANILIST,
            status = MediaStatus.WATCHING
        )
        assertEquals("Movie", movie.singleItemCategoryLabel())
        assertEquals("Light Novel", ln.singleItemCategoryLabel())

        val relatedShow = RelatedMediaItem(
            title = "Spinoff",
            relationship = "Spinoff",
            externalId = "1",
            externalSource = ExternalSources.TMDB,
            mediaType = MediaType.SHOW
        )
        val relatedLn = RelatedMediaItem(
            title = "Novel",
            relationship = "Adaptation",
            externalId = "2",
            externalSource = ExternalSources.ANILIST,
            mediaType = MediaType.BOOK,
            subCategory = "Light Novel"
        )
        assertEquals("TV Show", relatedShow.singleItemCategoryLabel())
        assertEquals("Light Novel", relatedLn.singleItemCategoryLabel())

        val searchLn = SearchResultItem(
            externalId = "3",
            externalSource = ExternalSources.ANILIST,
            mediaType = MediaType.BOOK,
            title = "LN",
            isLightNovel = true
        )
        assertEquals("Light Novel", searchLn.singleItemCategoryLabel())
    }

    @Test
    fun noBareShowsOrVideoGamesShortUiLabelsRemain() {
        val uiRoot = listOf(File("src/main/kotlin/com/lx/tracklist/ui"), File("app/src/main/kotlin/com/lx/tracklist/ui"))
            .firstOrNull { it.exists() }
            ?: error("Could not locate ui source directory")

        val detailScreen = File(uiRoot, "detail/DetailScreen.kt").readText()
        val addRelated = File(uiRoot, "components/AddRelatedToLibraryDialog.kt").readText()
        val searchScreen = File(uiRoot, "search/SearchScreen.kt").readText()
        val libraryScreen = File(uiRoot, "library/LibraryScreen.kt").readText()

        assertFalse(detailScreen.contains("MediaType.SHOW -> \"Show\""))
        assertFalse(addRelated.contains("item.mediaType.displayName"))
        assertFalse(searchScreen.contains("item.mediaType.displayName"))
        assertFalse(libraryScreen.contains("Books and Novels"))
        assertFalse(libraryScreen.contains("Video Games are synced"))
    }
}
