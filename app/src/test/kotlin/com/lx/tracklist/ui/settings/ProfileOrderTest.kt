package com.lx.tracklist.ui.settings

import androidx.sqlite.db.SupportSQLiteDatabase
import com.lx.tracklist.data.local.LXTrackListDatabase
import com.lx.tracklist.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/** Settings → Profile Order: the ordering rules, the stored order and the Settings row. */
class ProfileOrderTest {

    private fun profile(id: Long, name: String = "P$id") = UserProfile(id = id, name = name)

    private fun readSource(rel: String): String {
        val direct = File(rel)
        return if (direct.exists()) direct.readText() else File("app/$rel").readText()
    }

    @Test
    fun `moved moves one element and keeps the rest in order`() {
        val items = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "A", "D"), ProfileOrdering.moved(items, 0, 2))
        assertEquals(listOf("D", "A", "B", "C"), ProfileOrdering.moved(items, 3, 0))
        assertEquals(listOf("A", "C", "B", "D"), ProfileOrdering.moved(items, 1, 2))
        assertEquals(items, ProfileOrdering.moved(items, 1, 1))
        assertEquals(items, ProfileOrdering.moved(items, -1, 2))
        assertEquals(items, ProfileOrdering.moved(items, 0, 4))
    }

    @Test
    fun `a dragged row moves one slot past half a step and stops at the ends`() {
        val step = 100f
        assertEquals(2, ProfileOrdering.dragTargetIndex(2, 49f, step, 5))
        assertEquals(3, ProfileOrdering.dragTargetIndex(2, 51f, step, 5))
        assertEquals(1, ProfileOrdering.dragTargetIndex(2, -60f, step, 5))
        assertEquals(4, ProfileOrdering.dragTargetIndex(2, 230f, step, 5))
        assertEquals(5, ProfileOrdering.dragTargetIndex(2, 900f, step, 5))
        assertEquals(0, ProfileOrdering.dragTargetIndex(2, -900f, step, 5))
        assertEquals(2, ProfileOrdering.dragTargetIndex(2, 300f, 0f, 5))
    }

    @Test
    fun `creation order is id order, and reset puts profiles back in it`() {
        assertTrue(ProfileOrdering.isCreationOrder(listOf(profile(1), profile(2), profile(5))))
        assertTrue(ProfileOrdering.isCreationOrder(listOf(profile(1))))
        assertFalse(ProfileOrdering.isCreationOrder(listOf(profile(2), profile(1), profile(5))))
        assertEquals(listOf(1L, 2L, 5L), ProfileOrdering.creationOrderIds(listOf(profile(5), profile(1), profile(2))))
    }

    @Test
    fun `the Settings row lists profile names in order`() {
        assertEquals(
            "LX Manhwa • Main Profile • Tt",
            profileOrderSubtitle(listOf(profile(8, "LX Manhwa"), profile(1, "Main Profile"), profile(3, "Tt")))
        )
        assertEquals("Set the order of profiles in Switch Profile", profileOrderSubtitle(listOf(profile(1))))
        assertEquals("Profile Order", SettingsSubMenu.PROFILE_ORDER.title)
    }

    @Test
    fun `Profile Order sits under Content and Organization, after Custom Categories`() {
        val screen = readSource("src/main/kotlin/com/lx/tracklist/ui/settings/SettingsScreen.kt")
        val section = screen.substringAfter("SettingsSectionHeader(\"Content & Organization\")")
            .substringBefore("SettingsSectionHeader(")
        assertTrue(section.indexOf("title = \"Custom Categories\"") in 0 until section.indexOf("title = \"Profile Order\""))
        assertTrue(screen.contains("SettingsSubMenu.PROFILE_ORDER -> ProfileOrderContent("))
        assertTrue(screen.contains("SettingsSubMenu.PROFILE_ORDER -> {"))
    }

    @Test
    fun `profiles are listed by their saved order, then by creation`() {
        val dao = readSource("src/main/kotlin/com/lx/tracklist/data/local/UserProfileDao.kt")
        assertEquals(2, Regex("ORDER BY sortOrder ASC, id ASC").findAll(dao).count())
        assertFalse(dao.contains("ORDER BY id ASC\""))
    }

    @Test
    fun `migration 24 to 25 adds sortOrder and keeps the creation order`() {
        val migration = LXTrackListDatabase.MIGRATION_24_25
        assertEquals(24, migration.startVersion)
        assertEquals(25, migration.endVersion)

        val statements = mutableListOf<String>()
        val dbProxy = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty() && args[0] is String) {
                statements.add(args[0] as String)
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        migration.migrate(dbProxy)
        assertEquals(
            listOf(
                "ALTER TABLE user_profiles ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0",
                "UPDATE user_profiles SET sortOrder = id"
            ),
            statements
        )
    }
}
