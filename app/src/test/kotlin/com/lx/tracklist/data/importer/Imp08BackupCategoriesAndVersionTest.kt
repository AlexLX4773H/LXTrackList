package com.lx.tracklist.data.importer

import com.lx.tracklist.data.exporter.JsonExporter
import com.lx.tracklist.data.local.CustomCategoryDao
import com.lx.tracklist.data.local.MediaEntryDao
import com.lx.tracklist.data.local.SubCategoryDao
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.repository.ConflictStrategy
import com.lx.tracklist.data.repository.MediaRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.lang.reflect.Proxy

class Imp08BackupCategoriesAndVersionTest {

    @Test
    fun `v2 export wipe import round-trip restores customCategories with colors base types and subCategories`() {
        val donghuaCat = CustomCategory(
            id = 10L,
            userId = 1L,
            name = "Donghua",
            mediaType = MediaType.ANIME,
            isWatchType = true,
            trackingUnit = TrackingUnit.CHAPTERS,
            colorHex = "#FF6B6B"
        )
        val lightNovelsCat = CustomCategory(
            id = 11L,
            userId = 1L,
            name = "Physical Books",
            mediaType = MediaType.BOOK,
            isWatchType = false,
            trackingUnit = TrackingUnit.PAGES,
            colorHex = "#4ECDC4"
        )
        val subCat = SubCategory(
            id = 20L,
            userId = 1L,
            categoryKey = "Donghua",
            name = "Cultivation",
            colorHex = "#FFD166"
        )
        val entries = listOf(
            MediaEntry(
                id = 1L,
                userId = 1L,
                title = "Link Click",
                mediaType = MediaType.ANIME,
                customCategory = "Donghua",
                subCategory = "Cultivation",
                status = MediaStatus.COMPLETED
            ),
            MediaEntry(
                id = 2L,
                userId = 1L,
                title = "Project Hail Mary",
                mediaType = MediaType.BOOK,
                customCategory = "Physical Books",
                trackingUnit = TrackingUnit.PAGES,
                currentPages = 210,
                totalPages = 496,
                status = MediaStatus.WATCHING
            )
        )

        val json = JsonExporter.exportToJson(
            entries = entries,
            customCategories = listOf(donghuaCat, lightNovelsCat),
            subCategories = listOf(subCat)
        )
        assertTrue(json.contains("\"version\": 2"))
        assertTrue(json.contains("\"customCategories\""))
        assertTrue(json.contains("\"subCategories\""))
        assertTrue(json.contains("#FF6B6B"))
        assertTrue(json.contains("#FFD166"))

        // Parse into a freshly wiped library
        val parsed = JsonImporter.parseWithReport(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        assertTrue("Unexpected parse errors: ${parsed.errors}", parsed.errors.isEmpty())
        assertEquals(2, parsed.entries.size)
        assertEquals(2, parsed.customCategories.size)
        assertEquals(1, parsed.subCategories.size)

        val savedEntries = mutableListOf<MediaEntry>()
        val savedCustomCategories = mutableListOf<CustomCategory>()
        val savedSubCategories = mutableListOf<SubCategory>()

        val entryDao = Proxy.newProxyInstance(
            MediaEntryDao::class.java.classLoader,
            arrayOf(MediaEntryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAllEntriesByUserSync" -> savedEntries.toList()
                "insert" -> {
                    val item = (args!![0] as MediaEntry).copy(id = (savedEntries.size + 1).toLong())
                    savedEntries.add(item)
                    item.id
                }
                "findAllByExternalId", "findAllByAnyExternalId" -> emptyList<MediaEntry>()
                else -> when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    List::class.java -> emptyList<Any>()
                    else -> null
                }
            }
        } as MediaEntryDao

        val customDao = Proxy.newProxyInstance(
            CustomCategoryDao::class.java.classLoader,
            arrayOf(CustomCategoryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getAllCategoriesSync" -> savedCustomCategories.toList()
                "getCategoryByName" -> savedCustomCategories.firstOrNull {
                    it.name == args!![1] as String
                }
                "insert" -> {
                    val cat = (args!![0] as CustomCategory).copy(id = (savedCustomCategories.size + 1).toLong())
                    savedCustomCategories.add(cat)
                    cat.id
                }
                else -> when (method.returnType) {
                    kotlinx.coroutines.flow.Flow::class.java -> flowOf(savedCustomCategories.toList())
                    else -> null
                }
            }
        } as CustomCategoryDao

        val subDao = Proxy.newProxyInstance(
            SubCategoryDao::class.java.classLoader,
            arrayOf(SubCategoryDao::class.java)
        ) { _, method, args ->
            when (method.name) {
                "getSubCategory" -> savedSubCategories.firstOrNull {
                    it.categoryKey.equals(args!![1] as String, ignoreCase = true) &&
                        it.name.equals(args[2] as String, ignoreCase = true)
                }
                "getAllSubCategoriesSync" -> savedSubCategories.toList()
                "insert" -> {
                    val sub = (args!![0] as SubCategory).copy(id = (savedSubCategories.size + 1).toLong())
                    savedSubCategories.add(sub)
                    sub.id
                }
                else -> null
            }
        } as SubCategoryDao

        val repo = MediaRepository(
            dao = entryDao,
            customCategoryDao = customDao,
            subCategoryDao = subDao,
            userProfileDao = null
        )

        runBlocking {
            val (inserted, _) = repo.importEntries(
                entries = parsed.entries,
                strategy = ConflictStrategy.MERGE,
                targetUserId = 1L,
                importedCustomCategories = parsed.customCategories,
                importedSubCategories = parsed.subCategories
            )
            assertEquals(2, inserted)
        }

        val restoredDonghua = savedCustomCategories.firstOrNull { it.name == "Donghua" }
        assertNotNull(restoredDonghua)
        assertEquals(MediaType.ANIME, restoredDonghua!!.mediaType)
        assertTrue(restoredDonghua.isWatchType)
        assertEquals("#FF6B6B", restoredDonghua.colorHex)

        val restoredBooks = savedCustomCategories.firstOrNull { it.name == "Physical Books" }
        assertNotNull(restoredBooks)
        assertEquals(MediaType.BOOK, restoredBooks!!.mediaType)
        assertEquals(TrackingUnit.PAGES, restoredBooks.trackingUnit)
        assertEquals("#4ECDC4", restoredBooks.colorHex)

        val restoredSub = savedSubCategories.firstOrNull { it.name == "Cultivation" }
        assertNotNull(restoredSub)
        assertEquals("Donghua", restoredSub!!.categoryKey)
        assertEquals("#FFD166", restoredSub.colorHex)
    }

    @Test
    fun `v1 JSON backups without customCategories or subCategories still import cleanly`() {
        val v1Json = """
            {
              "app": "LX Track List",
              "version": 1,
              "entries": [
                { "title": "Steins;Gate", "mediaType": "ANIME", "status": "COMPLETED", "score": 10 }
              ]
            }
        """.trimIndent()
        val parsed = JsonImporter.parseWithReport(ByteArrayInputStream(v1Json.toByteArray(Charsets.UTF_8)))
        assertTrue(parsed.errors.isEmpty())
        assertEquals(1, parsed.entries.size)
        assertTrue(parsed.customCategories.isEmpty())
        assertTrue(parsed.subCategories.isEmpty())
    }
}
