package com.lx.tracklist.ui.home

import com.lx.tracklist.data.local.CustomCategoryDao
import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.local.SubCategoryDao
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class SubCategoryManagementTest {

    private fun testRepository(
        entries: MutableList<MediaEntry>,
        subCategories: MutableList<SubCategory>,
        customCategories: MutableList<CustomCategory> = mutableListOf()
    ): MediaRepository {
        val entryDao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "clearSubCategoryForBuiltIn" -> {
                    val userId = args[0] as Long
                    val mediaType = args[1] as MediaType
                    val name = args[2] as String
                    val updatedAt = args[3] as Long
                    for (i in entries.indices) {
                        val e = entries[i]
                        if (e.userId == userId &&
                            e.mediaType == mediaType &&
                            e.customCategory.isNullOrBlank() &&
                            e.subCategory.equals(name, ignoreCase = true)
                        ) {
                            entries[i] = e.copy(subCategory = null, updatedAt = updatedAt)
                        }
                    }
                    Unit
                }
                "clearSubCategoryForCustom" -> {
                    val userId = args[0] as Long
                    val customCategory = args[1] as String
                    val name = args[2] as String
                    val updatedAt = args[3] as Long
                    for (i in entries.indices) {
                        val e = entries[i]
                        if (e.userId == userId &&
                            e.customCategory.equals(customCategory, ignoreCase = true) &&
                            e.subCategory.equals(name, ignoreCase = true)
                        ) {
                            entries[i] = e.copy(subCategory = null, updatedAt = updatedAt)
                        }
                    }
                    Unit
                }
                else -> defaultDaoReturn(method.returnType)
            }
        } as MediaEntryDao

        val subDao = Proxy.newProxyInstance(
            SubCategoryDao::class.java.classLoader,
            arrayOf(SubCategoryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "deleteByName" -> {
                    val userId = args[0] as Long
                    val categoryKey = args[1] as String
                    val name = args[2] as String
                    subCategories.removeAll {
                        it.userId == userId &&
                            it.categoryKey.equals(categoryKey, ignoreCase = true) &&
                            it.name.equals(name, ignoreCase = true)
                    }
                    Unit
                }
                else -> defaultDaoReturn(method.returnType)
            }
        } as SubCategoryDao

        val customDao = Proxy.newProxyInstance(
            CustomCategoryDao::class.java.classLoader,
            arrayOf(CustomCategoryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getCategoryByName" -> {
                    val userId = args[0] as Long
                    val name = args[1] as String
                    customCategories.firstOrNull {
                        it.userId == userId && it.name.equals(name, ignoreCase = true)
                    }
                }
                else -> defaultDaoReturn(method.returnType)
            }
        } as CustomCategoryDao

        return MediaRepository(
            dao = entryDao,
            userProfileDao = null,
            customCategoryDao = customDao,
            subCategoryDao = subDao
        )
    }

    private fun defaultDaoReturn(returnType: Class<*>): Any? = when (returnType) {
        Boolean::class.javaPrimitiveType -> false
        Int::class.javaPrimitiveType -> 0
        Long::class.javaPrimitiveType -> 0L
        List::class.java -> emptyList<Any>()
        kotlinx.coroutines.flow.Flow::class.java -> emptyFlow<Any>()
        else -> null
    }

    @Test
    fun `derived subcategory tabs use zero createdAt and stay equal across entry progress updates`() {
        val savedDbSubCat = SubCategory(
            id = 7L,
            userId = 1L,
            categoryKey = "ANIME",
            name = "Shonen",
            createdAt = 1_700_000_000_000L
        )
        val initialEntries = listOf(
            MediaEntry(
                id = 1L,
                userId = 1L,
                title = "Anime 1",
                mediaType = MediaType.ANIME,
                status = MediaStatus.WATCHING,
                currentEpisodes = 3,
                totalEpisodes = 12,
                subCategory = "shonen" // collides case-insensitively with DB tab
            ),
            MediaEntry(
                id = 2L,
                userId = 1L,
                title = "Anime 2",
                mediaType = MediaType.ANIME,
                status = MediaStatus.WATCHING,
                currentEpisodes = 5,
                totalEpisodes = 24,
                subCategory = "Isekai"
            ),
            MediaEntry(
                id = 3L,
                userId = 1L,
                title = "Anime 3",
                mediaType = MediaType.ANIME,
                status = MediaStatus.PLAN_TO_WATCH,
                subCategory = "isekai"
            )
        )

        val tabsBefore = resolveHomeSubCategories(
            userId = 1L,
            activeKey = "ANIME",
            dbSubCategories = listOf(savedDbSubCat),
            categoryEntries = initialEntries
        )
        assertEquals(listOf("Shonen", "Isekai"), tabsBefore.map { it.name })
        val derivedBefore = tabsBefore.first { it.name == "Isekai" }
        assertEquals(0L, derivedBefore.createdAt)

        // Simulate incrementing progress on Anime 2 a moment later
        val updatedEntries = listOf(
            initialEntries[0],
            initialEntries[1].incrementProgress(),
            initialEntries[2]
        )
        val tabsAfter = resolveHomeSubCategories(
            userId = 1L,
            activeKey = "ANIME",
            dbSubCategories = listOf(savedDbSubCat),
            categoryEntries = updatedEntries
        )
        assertEquals(tabsBefore, tabsAfter)
        assertEquals(tabsBefore.hashCode(), tabsAfter.hashCode())
    }

    @Test
    fun `deleting a derived or saved subcategory removes DB row and scopes entry clearing by category`() = runBlocking {
        val entries = mutableListOf(
            MediaEntry(id = 1L, userId = 1L, title = "Anime Derived", mediaType = MediaType.ANIME, status = MediaStatus.WATCHING, subCategory = "Favorites"),
            MediaEntry(id = 2L, userId = 1L, title = "Manga Same Name", mediaType = MediaType.MANGA, status = MediaStatus.WATCHING, subCategory = "Favorites"),
            MediaEntry(id = 3L, userId = 1L, title = "Custom Donghua", mediaType = MediaType.ANIME, customCategory = "Donghua", status = MediaStatus.WATCHING, subCategory = "Favorites")
        )
        val dbSubs = mutableListOf(
            SubCategory(id = 10L, userId = 1L, categoryKey = "Donghua", name = "Favorites")
        )
        val customCats = mutableListOf(
            CustomCategory(id = 20L, userId = 1L, name = "Donghua", mediaType = MediaType.ANIME, isWatchType = true)
        )
        val repo = testRepository(entries, dbSubs, customCats)

        // Delete derived subcategory from built-in ANIME and clear from ANIME entries only
        repo.deleteSubCategoryByName(categoryKey = "ANIME", name = "favorites", userId = 1L, clearFromEntries = true)
        assertNull(entries.first { it.id == 1L }.subCategory)
        assertEquals("Favorites", entries.first { it.id == 2L }.subCategory)
        assertEquals("Favorites", entries.first { it.id == 3L }.subCategory)
        assertTrue(
            resolveHomeSubCategories(1L, "ANIME", dbSubs, entries.filter { it.mediaType == MediaType.ANIME && it.customCategory == null }).isEmpty()
        )

        // Delete custom category DB subcategory without clearing entries
        repo.deleteSubCategoryByName(categoryKey = "Donghua", name = "Favorites", userId = 1L, clearFromEntries = false)
        assertTrue(dbSubs.isEmpty())
        assertEquals("Favorites", entries.first { it.id == 3L }.subCategory)
    }
}
