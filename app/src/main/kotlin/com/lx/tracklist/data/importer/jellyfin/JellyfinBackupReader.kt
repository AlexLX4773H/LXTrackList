package com.lx.tracklist.data.importer.jellyfin

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.lx.tracklist.data.model.MediaType
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackReader
import java.io.Reader
import java.time.Instant
import java.time.OffsetDateTime
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Reads a Jellyfin server backup zip (`manifest.json` + `Database/<Table>.json`) into a slim [JellyfinBackup].
 *
 * Tables are streamed with Gson's [JsonReader]; `BaseItems.json` can be tens of megabytes, so it is never
 * materialised as a String or DOM. Zip entry order is not fixed, so raw rows are collected in one pass and
 * joined afterwards. Only `Id` and `Username` are read from `Users.json` (it also holds password hashes).
 */
object JellyfinBackupReader {

    private const val MANIFEST = "manifest.json"
    private const val USERS = "Database/Users.json"
    private const val BASE_ITEMS = "Database/BaseItems.json"
    private const val USER_DATA = "Database/UserData.json"
    private const val PROVIDERS = "Database/BaseItemProviders.json"

    private val PROVIDER_WHITELIST = setOf("Tmdb", "AniDB", "Shoko Series")
    private val ANIME_PROVIDERS = setOf("AniDB", "Shoko Series")

    fun isJellyfinBackup(bytes: ByteArray): Boolean {
        if (!looksLikeZip(bytes)) return false
        var hasManifest = false
        var hasBaseItems = false
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    when (entryName(entry.name)) {
                        MANIFEST -> hasManifest = true
                        BASE_ITEMS -> hasBaseItems = true
                    }
                    if (hasManifest && hasBaseItems) return true
                }
            }
        }
        return hasManifest && hasBaseItems
    }

    /**
     * File variant used by the app: reads only the zip's central directory to detect a backup, so a
     * multi-gigabyte backup (metadata / trickplay included) is never loaded into memory.
     */
    fun isJellyfinBackup(file: File): Boolean {
        if (!looksLikeZip(file)) return false
        return runCatching {
            ZipFile(file).use { zip ->
                val names = zip.entries().asSequence().map { entryName(it.name) }.toSet()
                MANIFEST in names && BASE_ITEMS in names
            }
        }.getOrDefault(false)
    }

    fun read(bytes: ByteArray): JellyfinBackup {
        if (!isJellyfinBackup(bytes)) throw IllegalArgumentException("Not a supported backup file")
        val raw = RawTables()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                readTable(entryName(entry.name), zip, raw)
            }
        }
        return assemble(raw)
    }

    /** Streams only the needed tables out of [file]; other entries (images, trickplay, …) are never inflated. */
    fun read(file: File): JellyfinBackup {
        if (!isJellyfinBackup(file)) throw IllegalArgumentException("Not a supported backup file")
        val raw = RawTables()
        ZipFile(file).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && entryName(it.name) in TABLES }
                .forEach { entry -> zip.getInputStream(entry).use { readTable(entryName(entry.name), it, raw) } }
        }
        return assemble(raw)
    }

    private val TABLES = setOf(MANIFEST, USERS, BASE_ITEMS, USER_DATA, PROVIDERS)

    private fun readTable(name: String, stream: InputStream, raw: RawTables) {
        when (name) {
            MANIFEST -> raw.serverVersion = readManifestVersion(stream)
            USERS -> readRows(stream) { r -> readUser(r)?.let(raw.users::add) }
            BASE_ITEMS -> readRows(stream) { r -> readBaseItem(r)?.let(raw.items::add) }
            USER_DATA -> readRows(stream) { r -> readUserData(r)?.let(raw.userData::add) }
            PROVIDERS -> readRows(stream) { r -> readProvider(r)?.let(raw.providers::add) }
        }
    }

    // ---------------------------------------------------------------- assembly

    private fun assemble(raw: RawTables): JellyfinBackup {
        val folders = raw.items.filter { it.typeName == "CollectionFolder" && it.id != null }
        val contentItems = LinkedHashMap<String, JellyfinItem>()
        for (r in raw.items) {
            val item = r.toContentItem() ?: continue
            contentItems[item.id] = item
        }

        val providers = HashMap<String, MutableMap<String, String>>()
        for (p in raw.providers) {
            if (p.itemId !in contentItems) continue
            providers.getOrPut(p.itemId) { LinkedHashMap() }.putIfAbsent(p.providerId, p.value)
        }

        val untypedLibraries = folders.map { f ->
            val data = parseDataObject(f.data)
            val collectionType = data?.stringOrNull("CollectionType")
            val physical = data?.getAsJsonArray("PhysicalFolderIds")
                ?.mapNotNull { el -> runCatching { JellyfinIds.normalize(el.asString) }.getOrNull() }
                ?.toSet()
                .orEmpty()
            JellyfinLibrary(
                id = f.id!!,
                name = f.name?.trim().orEmpty().ifBlank { "Library" },
                collectionType = collectionType,
                targetType = null,
                physicalFolderIds = physical
            )
        }
        val folderToLibrary = HashMap<String, String>()
        untypedLibraries.forEach { lib ->
            folderToLibrary.putIfAbsent(lib.id, lib.id)
            lib.physicalFolderIds.forEach { folderToLibrary.putIfAbsent(it, lib.id) }
        }
        val seriesByLibrary = contentItems.values
            .filter { it.kind == JellyfinItemKind.SERIES }
            .groupBy { s -> s.topParentId?.let { folderToLibrary[it] } }

        val libraries = untypedLibraries.map { lib ->
            lib.copy(targetType = targetTypeFor(lib, seriesByLibrary[lib.id].orEmpty(), providers))
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

        val knownUsers = raw.users.distinctBy { it.id }
        val knownUserIds = knownUsers.map { it.id }.toSet()
        val userData = HashMap<String, HashMap<String, JellyfinUserData>>()
        for (row in raw.userData) {
            if (row.userId !in knownUserIds || row.itemId !in contentItems) continue
            val perUser = userData.getOrPut(row.userId) { HashMap() }
            perUser[row.itemId] = merge(perUser[row.itemId], row)
        }

        return JellyfinBackup(
            serverVersion = raw.serverVersion,
            users = knownUsers.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
            libraries = libraries,
            items = contentItems,
            userData = userData,
            providers = providers
        )
    }

    private fun targetTypeFor(
        library: JellyfinLibrary,
        series: List<JellyfinItem>,
        providers: Map<String, Map<String, String>>
    ): MediaType? = when (library.collectionType?.trim()?.lowercase()) {
        "movies" -> MediaType.MOVIE
        "music" -> MediaType.MUSIC
        "tvshows" -> {
            val animeSeries = series.count { s -> providers[s.id]?.keys?.any { it in ANIME_PROVIDERS } == true }
            if (2 * animeSeries > series.size || library.name.contains("anime", ignoreCase = true)) {
                MediaType.ANIME
            } else {
                MediaType.SHOW
            }
        }
        else -> null
    }

    private fun merge(existing: JellyfinUserData?, row: RawUserData): JellyfinUserData {
        if (existing == null) {
            return JellyfinUserData(row.itemId, row.played, row.positionTicks, row.isFavorite, row.lastPlayed)
        }
        val rowIsNewer = (row.lastPlayed ?: Long.MIN_VALUE) > (existing.lastPlayedDate ?: Long.MIN_VALUE)
        return JellyfinUserData(
            itemId = existing.itemId,
            played = existing.played || row.played,
            playbackPositionTicks = if (rowIsNewer) row.positionTicks else existing.playbackPositionTicks,
            isFavorite = existing.isFavorite || row.isFavorite,
            lastPlayedDate = listOfNotNull(existing.lastPlayedDate, row.lastPlayed).maxOrNull()
        )
    }

    // ---------------------------------------------------------------- row readers

    private class RawTables {
        var serverVersion: String? = null
        val users = mutableListOf<JellyfinUser>()
        val items = mutableListOf<RawItem>()
        val userData = mutableListOf<RawUserData>()
        val providers = mutableListOf<RawProvider>()
    }

    private class RawItem(
        val id: String?,
        val typeName: String?,
        val name: String?,
        val data: String?,
        val originalTitle: String?,
        val overview: String?,
        val genres: String?,
        val studios: String?,
        val premiereDate: String?,
        val endDate: String?,
        val dateCreated: String?,
        val runTimeTicks: Long?,
        val indexNumber: Int?,
        val parentIndexNumber: Int?,
        val isVirtual: Boolean,
        val isExtra: Boolean,
        val originalLanguage: String?,
        val album: String?,
        val artists: String?,
        val albumArtists: String?,
        val topParentId: String?,
        val seriesId: String?
    ) {
        fun toContentItem(): JellyfinItem? {
            val itemId = id ?: return null
            if (isVirtual || isExtra) return null
            val kind = when (typeName) {
                "Movie" -> JellyfinItemKind.MOVIE
                "Series" -> JellyfinItemKind.SERIES
                "Episode" -> JellyfinItemKind.EPISODE
                "Audio" -> JellyfinItemKind.AUDIO
                else -> return null
            }
            val title = name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return JellyfinItem(
                id = itemId,
                kind = kind,
                name = title,
                originalTitle = originalTitle?.trim()?.takeIf { it.isNotEmpty() },
                overview = overview?.trim()?.takeIf { it.isNotEmpty() },
                genres = splitPipes(genres),
                studios = splitPipes(studios),
                premiereDate = parseDate(premiereDate),
                endDate = parseDate(endDate),
                dateCreated = parseDate(dateCreated),
                runTimeTicks = runTimeTicks?.takeIf { it > 0 },
                indexNumber = indexNumber,
                parentIndexNumber = parentIndexNumber,
                originalLanguage = originalLanguage?.trim()?.takeIf { it.isNotEmpty() },
                album = album?.trim()?.takeIf { it.isNotEmpty() },
                artists = splitPipes(artists),
                albumArtists = splitPipes(albumArtists),
                topParentId = JellyfinIds.normalize(topParentId),
                seriesId = JellyfinIds.normalize(seriesId),
                seriesStatus = if (kind == JellyfinItemKind.SERIES) parseDataObject(data)?.stringOrNull("Status") else null
            )
        }
    }

    private class RawUserData(
        val userId: String,
        val itemId: String,
        val played: Boolean,
        val positionTicks: Long,
        val isFavorite: Boolean,
        val lastPlayed: Long?
    )

    private class RawProvider(val itemId: String, val providerId: String, val value: String)

    private fun readUser(r: JsonReader): JellyfinUser? {
        var id: String? = null
        var name: String? = null
        readObject(r) { field ->
            when (field) {
                "Id" -> id = JellyfinIds.normalize(r.stringOrNull())
                "Username" -> name = r.stringOrNull()?.trim()
                else -> r.skipValue()
            }
        }
        val userId = id ?: return null
        return JellyfinUser(userId, name?.takeIf { it.isNotEmpty() } ?: userId)
    }

    private fun readBaseItem(r: JsonReader): RawItem? {
        var id: String? = null
        var type: String? = null
        var name: String? = null
        var data: String? = null
        var originalTitle: String? = null
        var overview: String? = null
        var genres: String? = null
        var studios: String? = null
        var premiere: String? = null
        var end: String? = null
        var created: String? = null
        var ticks: Long? = null
        var index: Int? = null
        var parentIndex: Int? = null
        var virtual = false
        var extra = false
        var language: String? = null
        var album: String? = null
        var artists: String? = null
        var albumArtists: String? = null
        var topParent: String? = null
        var series: String? = null
        readObject(r) { field ->
            when (field) {
                "Id" -> id = JellyfinIds.normalize(r.stringOrNull())
                "Type" -> type = r.stringOrNull()?.substringAfterLast('.')
                "Data" -> if (type == null || type == "CollectionFolder" || type == "Series") data = r.stringOrNull() else r.skipValue()
                "Name" -> name = r.stringOrNull()
                "OriginalTitle" -> originalTitle = r.stringOrNull()
                "Overview" -> overview = r.stringOrNull()
                "Genres" -> genres = r.stringOrNull()
                "Studios" -> studios = r.stringOrNull()
                "PremiereDate" -> premiere = r.stringOrNull()
                "EndDate" -> end = r.stringOrNull()
                "DateCreated" -> created = r.stringOrNull()
                "RunTimeTicks" -> ticks = r.longOrNull()
                "IndexNumber" -> index = r.longOrNull()?.toInt()
                "ParentIndexNumber" -> parentIndex = r.longOrNull()?.toInt()
                "IsVirtualItem" -> virtual = r.booleanOrFalse()
                "ExtraType" -> if (r.stringOrNull() != null) extra = true
                "OwnerId" -> if (!JellyfinIds.isUnset(r.stringOrNull())) extra = true
                "OriginalLanguage" -> language = r.stringOrNull()
                "Album" -> album = r.stringOrNull()
                "Artists" -> artists = r.stringOrNull()
                "AlbumArtists" -> albumArtists = r.stringOrNull()
                "TopParentId" -> topParent = r.stringOrNull()
                "SeriesId" -> series = r.stringOrNull()
                else -> r.skipValue()
            }
        }
        val keep = type == "CollectionFolder" || type == "Movie" || type == "Series" || type == "Episode" || type == "Audio"
        if (!keep) return null
        return RawItem(
            id, type, name, data, originalTitle, overview, genres, studios, premiere, end, created, ticks,
            index, parentIndex, virtual, extra, language, album, artists, albumArtists, topParent, series
        )
    }

    private fun readUserData(r: JsonReader): RawUserData? {
        var user: String? = null
        var item: String? = null
        var played = false
        var position = 0L
        var favorite = false
        var last: String? = null
        readObject(r) { field ->
            when (field) {
                "UserId" -> user = JellyfinIds.normalize(r.stringOrNull())
                "ItemId" -> item = JellyfinIds.normalize(r.stringOrNull())
                "Played" -> played = r.booleanOrFalse()
                "PlaybackPositionTicks" -> position = r.longOrNull() ?: 0L
                "IsFavorite" -> favorite = r.booleanOrFalse()
                "LastPlayedDate" -> last = r.stringOrNull()
                else -> r.skipValue()
            }
        }
        return RawUserData(user ?: return null, item ?: return null, played, position.coerceAtLeast(0L), favorite, parseDate(last))
    }

    private fun readProvider(r: JsonReader): RawProvider? {
        var item: String? = null
        var provider: String? = null
        var value: String? = null
        readObject(r) { field ->
            when (field) {
                "ItemId" -> item = JellyfinIds.normalize(r.stringOrNull())
                "ProviderId" -> provider = r.stringOrNull()?.trim()
                "ProviderValue" -> value = r.stringOrNull()?.trim()
                else -> r.skipValue()
            }
        }
        val p = provider?.takeIf { it in PROVIDER_WHITELIST } ?: return null
        return RawProvider(item ?: return null, p, value?.takeIf { it.isNotEmpty() } ?: return null)
    }

    private fun readManifestVersion(stream: InputStream): String? {
        var version: String? = null
        jsonReader(stream).let { r ->
            if (r.peek() != JsonToken.BEGIN_OBJECT) return null
            readObject(r) { field ->
                if (field == "ServerVersion") version = r.stringOrNull()?.trim() else r.skipValue()
            }
        }
        return version?.takeIf { it.isNotEmpty() }
    }

    // ---------------------------------------------------------------- JSON helpers

    /** Streams a top-level JSON array of objects, calling [onRow] positioned inside each object. */
    private fun readRows(stream: InputStream, onRow: (JsonReader) -> Unit) {
        val r = jsonReader(stream)
        if (r.peek() != JsonToken.BEGIN_ARRAY) return
        r.beginArray()
        while (r.hasNext()) {
            if (r.peek() == JsonToken.BEGIN_OBJECT) onRow(r) else r.skipValue()
        }
        r.endArray()
    }

    private inline fun readObject(r: JsonReader, onField: (String) -> Unit) {
        r.beginObject()
        while (r.hasNext()) onField(r.nextName())
        r.endObject()
    }

    /** A lenient reader over a zip entry that neither closes the zip nor chokes on a UTF-8 BOM. */
    private fun jsonReader(stream: InputStream): JsonReader {
        val nonClosing = object : FilterInputStream(stream) {
            override fun close() = Unit
        }
        val reader: Reader = PushbackReader(BufferedReader(InputStreamReader(nonClosing, Charsets.UTF_8)), 1).apply {
            val first = read()
            if (first != -1 && first != '﻿'.code) unread(first)
        }
        return JsonReader(reader).apply { isLenient = true }
    }

    private fun JsonReader.stringOrNull(): String? = when (peek()) {
        JsonToken.NULL -> { nextNull(); null }
        JsonToken.STRING, JsonToken.NUMBER -> nextString()
        JsonToken.BOOLEAN -> nextBoolean().toString()
        else -> { skipValue(); null }
    }

    private fun JsonReader.longOrNull(): Long? = when (peek()) {
        JsonToken.NULL -> { nextNull(); null }
        JsonToken.NUMBER, JsonToken.STRING -> nextString().trim().let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
        else -> { skipValue(); null }
    }

    private fun JsonReader.booleanOrFalse(): Boolean = when (peek()) {
        JsonToken.BOOLEAN -> nextBoolean()
        JsonToken.STRING -> nextString().trim().equals("true", ignoreCase = true)
        JsonToken.NULL -> { nextNull(); false }
        else -> { skipValue(); false }
    }

    private fun parseDataObject(data: String?): JsonObject? {
        if (data.isNullOrBlank()) return null
        return runCatching { JsonParser.parseString(data).takeIf { it.isJsonObject }?.asJsonObject }.getOrNull()
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { get(key)?.takeIf { !it.isJsonNull }?.asString?.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun splitPipes(raw: String?): List<String> =
        raw?.split('|')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    private fun parseDate(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
    }

    fun looksLikeZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() && bytes[3] == 4.toByte()

    /** Checks the 4-byte zip signature without reading the rest of the file. */
    fun looksLikeZip(file: File): Boolean = runCatching {
        file.inputStream().use { input ->
            val header = ByteArray(4)
            var read = 0
            while (read < 4) {
                val n = input.read(header, read, 4 - read)
                if (n < 0) break
                read += n
            }
            read == 4 && looksLikeZip(header)
        }
    }.getOrDefault(false)

    private fun entryName(raw: String): String = raw.replace('\\', '/').trimStart('/').removePrefix("./")
}
