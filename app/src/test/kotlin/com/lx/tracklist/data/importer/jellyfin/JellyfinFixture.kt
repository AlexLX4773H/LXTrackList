package com.lx.tracklist.data.importer.jellyfin

import com.google.gson.GsonBuilder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Synthetic Jellyfin backup zip mirroring the real backup layout (Jellyfin 12.4, backup engine 0.2.0):
 * `manifest.json` + `Database/<Table>.json` arrays. Ids are dashed GUIDs everywhere except
 * `CollectionFolder.Data.PhysicalFolderIds`, which are undashed — exactly like the real export.
 */
object JellyfinFixture {

    private val gson = GsonBuilder().serializeNulls().create()

    private fun guid(n: Int): String = String.format("%08x-0000-4000-8000-%012x", n, n)
    private fun undashed(id: String): String = id.replace("-", "")

    val ALICE = guid(1)
    val BOB = guid(2)
    val EMPTY = guid(3)

    private val P_MOV = guid(201)
    private val P_ANI = guid(202)
    private val P_TV1 = guid(203)
    private val P_TV2 = guid(204)
    private val P_MUS = guid(205)
    private val P_BOOK = guid(206)

    private val ALPHA = guid(1001)
    private val BETA = guid(1002)
    private val GAMMA = guid(1003)
    private val GHOST = guid(1004)
    private val EXTRA = guid(1005)

    private val KAIJU = guid(1100)
    private val KAIJU_E1 = guid(1101)
    private val KAIJU_E2 = guid(1102)
    private val KAIJU_E3 = guid(1103)
    private val KAIJU_SP1 = guid(1104)
    private val ROBO = guid(1110)
    private val ROBO_E1 = guid(1111)
    private val ROBO_E2 = guid(1112)

    private val SPACE = guid(1200)
    private val SPACE_S1E1 = guid(1201)
    private val SPACE_S1E2 = guid(1202)
    private val SPACE_S2E1 = guid(1203)
    private val SPACE_S2E2 = guid(1204)
    private val SPACE_S2E3 = guid(1205)
    private val QUIET = guid(1210)
    private val QUIET_E1 = guid(1211)
    private val QUIET_E2 = guid(1212)
    private val OLD = guid(1220)
    private val OLD_E1 = guid(1221)

    private val ALBUM = guid(1300)
    private val OPENING = guid(1301)
    private val CLOSING = guid(1302)
    private val BOOK = guid(1400)

    private const val PLACEHOLDER = "00000000-0000-0000-0000-000000000001"

    private const val T = "MediaBrowser.Controller.Entities."

    fun zipBytes(): ByteArray = zip(
        "manifest.json" to gson.toJson(
            mapOf("ServerVersion" to "12.4.0.0", "BackupEngineVersion" to "0.2.0", "Options" to mapOf("Database" to true))
        ),
        "Database/Users.json" to "﻿" + gson.toJson(users()),
        "Database/UserData.json" to gson.toJson(userData()),
        "Database/BaseItems.json" to gson.toJson(baseItems()),
        "Database/BaseItemProviders.json" to gson.toJson(providers())
    )

    fun notJellyfinZip(): ByteArray = zip("notes.txt" to "hello")

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun users(): List<Map<String, Any?>> = listOf(
        "bob" to BOB, "alice" to ALICE, "empty" to EMPTY
    ).map { (name, id) ->
        mapOf(
            "Id" to id,
            "Username" to name,
            "Password" to "\$PBKDF2-SHA512\$iterations=210000\$SECRET",
            "Extra" to mapOf("x" to listOf(1, 2)),
            "Preferences" to emptyList<Any>()
        )
    }

    private fun item(id: String, type: String, name: String, top: String?, vararg extra: Pair<String, Any?>): Map<String, Any?> =
        linkedMapOf<String, Any?>(
            "Id" to id,
            "Type" to T + type,
            "Data" to null,
            "Name" to name,
            "TopParentId" to top,
            "IsVirtualItem" to false,
            "ExtraType" to null,
            "OwnerId" to null,
            "CommunityRating" to 7.5,
            "UnknownFutureField" to mapOf("nested" to listOf(1, 2, 3))
        ).apply { extra.forEach { (k, v) -> put(k, v) } }

    private fun library(id: Int, name: String, type: String?, vararg folders: String): Map<String, Any?> {
        val data = if (type == null) null else gson.toJson(
            mapOf("PhysicalFolderIds" to folders.map { undashed(it) }, "CollectionType" to type, "IsRoot" to false)
        )
        return item(guid(id), "CollectionFolder", name, null, "Data" to data)
    }

    private fun episode(id: String, series: String, top: String, season: Int?, index: Int?, name: String): Map<String, Any?> =
        item(id, "TV.Episode", name, top, "SeriesId" to series, "ParentIndexNumber" to season, "IndexNumber" to index)

    private fun baseItems(): List<Map<String, Any?>> = listOf(
        item(guid(90), "AggregateFolder", "root", null),
        item(guid(91), "UserRootFolder", "Media Folders", null),
        library(101, "Films", "movies", P_MOV),
        library(102, "Cartoons JP", "tvshows", P_ANI),
        library(103, "Shows", "tvshows", P_TV1, P_TV2),
        library(104, "Songs", "music", P_MUS),
        library(105, "Books", "books", P_BOOK),
        library(106, "Broken", null),

        item(
            ALPHA, "Movies.Movie", "Alpha", P_MOV,
            "OriginalTitle" to "Alfa",
            "RunTimeTicks" to 72_000_000_000L,
            "Genres" to "Drama|Comedy",
            "Studios" to "Studio A|",
            "DateCreated" to "2026-01-02T03:04:05.1234567Z",
            "PremiereDate" to "2020-05-01T00:00:00Z",
            "Overview" to "A movie."
        ),
        item(BETA, "Movies.Movie", "Beta", P_MOV),
        item(GAMMA, "Movies.Movie", "Gamma", P_MOV),
        item(GHOST, "Movies.Movie", "Ghost", P_MOV, "IsVirtualItem" to true),
        item(EXTRA, "Video", "Making Of", P_MOV, "ExtraType" to 10, "OwnerId" to ALPHA),

        item(KAIJU, "TV.Series", "Kaiju Days", P_ANI, "Data" to gson.toJson(mapOf("Status" to "Continuing"))),
        item(guid(1190), "TV.Season", "Specials", P_ANI, "SeriesId" to KAIJU, "IndexNumber" to 0),
        episode(KAIJU_E1, KAIJU, P_ANI, 1, 1, "Kaiju E1"),
        episode(KAIJU_E2, KAIJU, P_ANI, 1, 2, "Kaiju E2"),
        episode(KAIJU_E3, KAIJU, P_ANI, 1, 3, "Kaiju E3"),
        episode(KAIJU_SP1, KAIJU, P_ANI, 0, 1, "Kaiju SP1"),
        item(ROBO, "TV.Series", "Robo Club", P_ANI, "Data" to gson.toJson(mapOf("Status" to "Ended"))),
        episode(ROBO_E1, ROBO, P_ANI, 1, 1, "Robo E1"),
        episode(ROBO_E2, ROBO, P_ANI, 1, 2, "Robo E2"),

        item(SPACE, "TV.Series", "Space Trip", P_TV1, "Data" to gson.toJson(mapOf("Status" to "Ended"))),
        episode(SPACE_S1E1, SPACE, P_TV1, 1, 1, "Space S1E1"),
        episode(SPACE_S1E2, SPACE, P_TV1, 1, 2, "Space S1E2"),
        episode(SPACE_S2E1, SPACE, P_TV1, 2, 1, "Space S2E1"),
        episode(SPACE_S2E2, SPACE, P_TV1, 2, 2, "Space S2E2"),
        episode(SPACE_S2E3, SPACE, P_TV1, 2, 3, "Space S2E3"),
        item(QUIET, "TV.Series", "Quiet Town", P_TV2),
        episode(QUIET_E1, QUIET, P_TV2, 1, 1, "Quiet E1"),
        episode(QUIET_E2, QUIET, P_TV2, 1, 2, "Quiet E2"),
        item(OLD, "TV.Series", "Old Show", P_TV2),
        episode(OLD_E1, OLD, P_TV2, 1, 1, "Old E1"),

        item(ALBUM, "Audio.MusicAlbum", "First Light", P_MUS),
        item(
            OPENING, "Audio.Audio", "Opening", P_MUS,
            "IndexNumber" to 1, "Album" to "First Light", "Artists" to "Band X", "RunTimeTicks" to 2_100_000_000L
        ),
        item(
            CLOSING, "Audio.Audio", "Closing", P_MUS,
            "IndexNumber" to 2, "Album" to "First Light", "Artists" to null, "AlbumArtists" to "Band X"
        ),
        item(BOOK, "Book", "Some Book", P_BOOK)
    )

    private fun ud(
        user: String,
        item: String,
        played: Boolean,
        last: String? = null,
        position: Long = 0L,
        favorite: Boolean = false,
        key: String = item
    ): Map<String, Any?> = mapOf(
        "CustomDataKey" to key,
        "Rating" to null,
        "PlaybackPositionTicks" to position,
        "PlayCount" to if (played) 1 else 0,
        "IsFavorite" to favorite,
        "LastPlayedDate" to last,
        "Played" to played,
        "ItemId" to item,
        "Item" to null,
        "UserId" to user,
        "User" to null
    )

    private fun userData(): List<Map<String, Any?>> = listOf(
        ud(ALICE, ALPHA, played = true, last = "2026-05-01T10:00:00Z", key = ALPHA),
        ud(ALICE, ALPHA, played = true, last = "2026-05-01T10:00:00Z", favorite = true, key = "101"),
        ud(ALICE, ALPHA, played = false, last = "2026-05-01T10:00:00Z", key = "tt1"),
        ud(ALICE, BETA, played = false, position = 18_000_000_000L, last = "2026-05-02T10:00:00Z"),
        ud(ALICE, KAIJU_E1, played = true, last = "2026-02-01T00:00:00Z"),
        ud(ALICE, KAIJU_E2, played = true, last = "2026-02-03T00:00:00Z"),
        ud(ALICE, KAIJU_E3, played = false, position = 6_000_000_000L, last = "2026-02-04T00:00:00Z"),
        ud(ALICE, KAIJU_SP1, played = true),
        ud(ALICE, ROBO_E1, played = true, last = "2026-03-01T00:00:00Z"),
        ud(ALICE, ROBO_E2, played = true, last = "2026-03-05T00:00:00Z"),
        ud(ALICE, SPACE_S1E1, played = true, last = "2026-04-10T00:00:00Z"),
        ud(ALICE, SPACE_S1E2, played = true, last = "2026-04-11T00:00:00Z"),
        ud(ALICE, SPACE_S2E1, played = true, last = "2026-04-12T00:00:00Z"),
        ud(ALICE, OLD, played = true, last = "2026-01-15T00:00:00Z"),
        ud(ALICE, OPENING, played = true, last = "2026-04-01T00:00:00Z"),
        ud(ALICE, PLACEHOLDER, played = true, last = "2026-01-01T00:00:00Z", key = "shoko://series/1"),
        ud(BOB, BETA, played = true, last = "2026-06-01T00:00:00Z")
    )

    private fun prov(item: String, provider: String, value: String): Map<String, Any?> =
        mapOf("ItemId" to item, "Item" to null, "ProviderId" to provider, "ProviderValue" to value)

    private fun providers(): List<Map<String, Any?>> = listOf(
        prov(ALPHA, "Tmdb", "101"),
        prov(ALPHA, "Imdb", "tt1"),
        prov(BETA, "Tmdb", "102"),
        prov(KAIJU, "AniDB", "500"),
        prov(KAIJU, "Shoko Series", "9"),
        prov(ROBO, "AniDB", "501"),
        prov(SPACE, "Tmdb", "900"),
        prov(QUIET, "Tmdb", "901")
    )
}
