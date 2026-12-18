package com.lx.tracklist.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class Migration25To26Test {

    @Test
    fun `migration 25 to 26 adds isCoverLocked column defaulting to unlocked`() {
        val migration = LXTrackListDatabase.MIGRATION_25_26
        assertEquals(25, migration.startVersion)
        assertEquals(26, migration.endVersion)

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
            listOf("ALTER TABLE media_entries ADD COLUMN isCoverLocked INTEGER NOT NULL DEFAULT 0"),
            statements
        )
    }
}
