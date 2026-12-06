package com.lx.tracklist.data.importer

import com.google.gson.JsonParser
import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.TrackingUnit
import java.io.ByteArrayInputStream
import java.io.EOFException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.math.roundToInt

data class TachiyomiChapter(
    val url: String = "",
    val name: String = "",
    val scanlator: String? = null,
    val read: Boolean = false,
    val bookmark: Boolean = false,
    val lastPageRead: Long = 0L,
    val dateFetch: Long = 0L,
    val dateUpload: Long = 0L,
    val chapterNumber: Float = 0f,
    val sourceOrder: Long = 0L
)

data class TachiyomiTracking(
    val syncId: Int = 0,
    val libraryId: Long = 0L,
    val mediaIdInt: Int = 0,
    val mediaId: Long = 0L,
    val trackingUrl: String? = null,
    val title: String? = null,
    val lastChapterRead: Float = 0f,
    val totalChapters: Int = 0,
    val score: Float = 0f,
    val status: Int = 0,
    val startedReadingDate: Long = 0L,
    val finishedReadingDate: Long = 0L
)

data class TachiyomiHistory(
    val url: String = "",
    val lastRead: Long = 0L
)

data class TachiyomiCategory(
    val name: String = "",
    val order: Long = 0L,
    val id: Long = 0L
)

data class TachiyomiSource(
    val id: Long = 0L,
    val name: String = ""
)

data class TachiyomiManga(
    val source: Long = 0L,
    val url: String = "",
    val title: String = "",
    val artist: String? = null,
    val author: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val status: Int = 0,
    val thumbnailUrl: String? = null,
    val dateAdded: Long = 0L,
    val viewer: Int = 0,
    val chapters: List<TachiyomiChapter> = emptyList(),
    val categories: List<Long> = emptyList(),
    val tracking: List<TachiyomiTracking> = emptyList(),
    val history: List<TachiyomiHistory> = emptyList(),
    val favorite: Boolean = false
)

internal class ProtoReader(
    private val bytes: ByteArray,
    private var offset: Int = 0,
    private val limit: Int = bytes.size
) {
    fun hasMore(): Boolean = offset < limit

    fun readTag(): Int {
        if (offset >= limit) return 0
        return readVarint32()
    }

    fun readVarint64(): Long {
        var result = 0L
        var shift = 0
        while (shift < 64) {
            if (offset >= limit) throw EOFException("Unexpected EOF while reading varint")
            val b = bytes[offset++].toInt()
            result = result or ((b.toLong() and 0x7FL) shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        throw IllegalArgumentException("Malformed varint exceeds 64 bits")
    }

    fun readVarint32(): Int = readVarint64().toInt()

    fun readBoolean(): Boolean = readVarint64() != 0L

    fun readFixed32(): Int {
        if (offset + 4 > limit) throw EOFException("Unexpected EOF while reading fixed32")
        val b0 = bytes[offset++].toInt() and 0xFF
        val b1 = bytes[offset++].toInt() and 0xFF
        val b2 = bytes[offset++].toInt() and 0xFF
        val b3 = bytes[offset++].toInt() and 0xFF
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun readFloat(): Float = Float.fromBits(readFixed32())

    fun readFixed64(): Long {
        if (offset + 8 > limit) throw EOFException("Unexpected EOF while reading fixed64")
        var result = 0L
        for (i in 0 until 8) {
            val b = bytes[offset++].toLong() and 0xFFL
            result = result or (b shl (i * 8))
        }
        return result
    }

    fun readDouble(): Double = Double.fromBits(readFixed64())

    fun readString(): String {
        val length = readVarint32()
        if (length < 0 || offset + length > limit) {
            throw EOFException("Invalid string length: $length (offset=$offset, limit=$limit)")
        }
        val str = String(bytes, offset, length, Charsets.UTF_8)
        offset += length
        return str
    }

    fun readBytes(): ByteArray {
        val length = readVarint32()
        if (length < 0 || offset + length > limit) {
            throw EOFException("Invalid byte length: $length")
        }
        val sub = bytes.copyOfRange(offset, offset + length)
        offset += length
        return sub
    }

    fun subReader(): ProtoReader {
        val length = readVarint32()
        if (length < 0 || offset + length > limit) {
            throw EOFException("Invalid sub-message length: $length")
        }
        val sub = ProtoReader(bytes, offset, offset + length)
        offset += length
        return sub
    }

    fun skipField(wireType: Int) {
        when (wireType) {
            0 -> readVarint64()
            1 -> {
                if (offset + 8 > limit) throw EOFException("Unexpected EOF")
                offset += 8
            }
            2 -> {
                val len = readVarint32()
                if (len < 0 || offset + len > limit) throw EOFException("Unexpected EOF")
                offset += len
            }
            5 -> {
                if (offset + 4 > limit) throw EOFException("Unexpected EOF")
                offset += 4
            }
            3 -> {
                while (hasMore()) {
                    val tag = readTag()
                    if (tag == 0 || (tag and 0x07) == 4) break
                    skipField(tag and 0x07)
                }
            }
            4 -> {}
            else -> throw IllegalArgumentException("Unknown wire type: $wireType")
        }
    }
}

object TachiyomiImporter {

    fun parse(inputStream: InputStream, importAsFavorites: Boolean = false): List<MediaEntry> {
        val rawBytes = try {
            inputStream.readBytes()
        } catch (_: Exception) {
            return emptyList()
        }

        if (rawBytes.isEmpty()) return emptyList()

        // 1. Decompress if GZIP compressed
        val decompressedBytes = if (rawBytes.size >= 2 && rawBytes[0] == 0x1F.toByte() && rawBytes[1] == 0x8B.toByte()) {
            try {
                GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.readBytes() }
            } catch (_: Exception) {
                rawBytes
            }
        } else {
            rawBytes
        }

        // 2. Check if JSON (legacy or converted backup)
        val trimmedFirstChar = decompressedBytes.asSequence()
            .map { it.toInt().toChar() }
            .firstOrNull { !it.isWhitespace() }

        if (trimmedFirstChar == '{' || trimmedFirstChar == '[') {
            try {
                val jsonString = String(decompressedBytes, Charsets.UTF_8).trim()
                val jsonEntries = parseJson(jsonString, importAsFavorites)
                if (jsonEntries.isNotEmpty()) return jsonEntries
            } catch (_: Exception) {}
        }

        // 3. Parse Protobuf
        return try {
            parseProtobuf(decompressedBytes, importAsFavorites)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseProtobuf(bytes: ByteArray, importAsFavorites: Boolean = false): List<MediaEntry> {
        val reader = ProtoReader(bytes)
        val mangaList = mutableListOf<TachiyomiManga>()
        val categoryMap = mutableMapOf<Long, String>()
        val sourceMap = mutableMapOf<Long, String>()
        var categoryIndex = 0L

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> { // repeated BackupManga backupManga = 1;
                    if (wire == 2) {
                        mangaList.add(parseManga(reader.subReader()))
                    } else {
                        reader.skipField(wire)
                    }
                }
                2 -> { // repeated BackupCategory backupCategories = 2;
                    if (wire == 2) {
                        val cat = parseCategory(reader.subReader())
                        categoryMap[cat.order] = cat.name
                        categoryMap[categoryIndex] = cat.name
                        if (cat.id > 0L) categoryMap[cat.id] = cat.name
                        categoryIndex++
                    } else {
                        reader.skipField(wire)
                    }
                }
                3, 4, 101 -> { // backupSources
                    if (wire == 2) {
                        val src = parseSource(reader.subReader())
                        if (src.id != 0L && src.name.isNotBlank()) {
                            sourceMap[src.id] = src.name
                        }
                    } else {
                        reader.skipField(wire)
                    }
                }
                else -> reader.skipField(wire)
            }
        }

        return mangaList.mapNotNull { manga ->
            mangaToMediaEntry(manga, categoryMap, sourceMap, importAsFavorites)
        }
    }

    private fun parseManga(reader: ProtoReader): TachiyomiManga {
        var source = 0L
        var url = ""
        var title = ""
        var artist: String? = null
        var author: String? = null
        var description: String? = null
        val genres = mutableListOf<String>()
        var status = 0
        var thumbnailUrl: String? = null
        var dateAdded = 0L
        var viewer = 0
        val chapters = mutableListOf<TachiyomiChapter>()
        val categories = mutableListOf<Long>()
        val tracking = mutableListOf<TachiyomiTracking>()
        val history = mutableListOf<TachiyomiHistory>()
        var favorite = false

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> source = reader.readVarint64()
                2 -> url = reader.readString()
                3 -> title = reader.readString()
                4 -> artist = reader.readString()
                5 -> author = reader.readString()
                6 -> description = reader.readString()
                7 -> genres.add(reader.readString())
                8 -> status = reader.readVarint32()
                9 -> thumbnailUrl = reader.readString()
                13 -> dateAdded = reader.readVarint64()
                14 -> viewer = reader.readVarint32()
                16 -> chapters.add(parseChapter(reader.subReader()))
                17 -> {
                    when (wire) {
                        0 -> categories.add(reader.readVarint64())
                        2 -> {
                            val sub = reader.subReader()
                            while (sub.hasMore()) {
                                categories.add(sub.readVarint64())
                            }
                        }
                        else -> reader.skipField(wire)
                    }
                }
                18 -> tracking.add(parseTracking(reader.subReader()))
                19 -> history.add(parseHistory(reader.subReader()))
                100 -> favorite = reader.readBoolean()
                else -> reader.skipField(wire)
            }
        }

        return TachiyomiManga(
            source = source,
            url = url,
            title = title,
            artist = artist,
            author = author,
            description = description,
            genres = genres,
            status = status,
            thumbnailUrl = thumbnailUrl,
            dateAdded = dateAdded,
            viewer = viewer,
            chapters = chapters,
            categories = categories,
            tracking = tracking,
            history = history,
            favorite = favorite
        )
    }

    private fun parseChapter(reader: ProtoReader): TachiyomiChapter {
        var url = ""
        var name = ""
        var scanlator: String? = null
        var read = false
        var bookmark = false
        var lastPageRead = 0L
        var dateFetch = 0L
        var dateUpload = 0L
        var chapterNumber = 0f
        var sourceOrder = 0L

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> url = reader.readString()
                2 -> name = reader.readString()
                3 -> scanlator = reader.readString()
                4 -> read = reader.readBoolean()
                5 -> bookmark = reader.readBoolean()
                6 -> lastPageRead = reader.readVarint64()
                7 -> dateFetch = reader.readVarint64()
                8 -> dateUpload = reader.readVarint64()
                9 -> chapterNumber = if (wire == 5) reader.readFloat() else reader.readVarint64().toFloat()
                10 -> sourceOrder = reader.readVarint64()
                else -> reader.skipField(wire)
            }
        }

        return TachiyomiChapter(
            url = url,
            name = name,
            scanlator = scanlator,
            read = read,
            bookmark = bookmark,
            lastPageRead = lastPageRead,
            dateFetch = dateFetch,
            dateUpload = dateUpload,
            chapterNumber = chapterNumber,
            sourceOrder = sourceOrder
        )
    }

    private fun parseTracking(reader: ProtoReader): TachiyomiTracking {
        var syncId = 0
        var libraryId = 0L
        var mediaIdInt = 0
        var mediaId = 0L
        var trackingUrl: String? = null
        var title: String? = null
        var lastChapterRead = 0f
        var totalChapters = 0
        var score = 0f
        var status = 0
        var startedReadingDate = 0L
        var finishedReadingDate = 0L

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> syncId = reader.readVarint32()
                2 -> libraryId = reader.readVarint64()
                3 -> mediaIdInt = reader.readVarint32()
                4 -> trackingUrl = reader.readString()
                5 -> title = reader.readString()
                6 -> lastChapterRead = if (wire == 5) reader.readFloat() else reader.readVarint64().toFloat()
                7 -> totalChapters = reader.readVarint32()
                8 -> score = if (wire == 5) reader.readFloat() else reader.readVarint64().toFloat()
                9 -> status = reader.readVarint32()
                10 -> startedReadingDate = reader.readVarint64()
                11 -> finishedReadingDate = reader.readVarint64()
                100 -> mediaId = reader.readVarint64()
                else -> reader.skipField(wire)
            }
        }

        return TachiyomiTracking(
            syncId = syncId,
            libraryId = libraryId,
            mediaIdInt = mediaIdInt,
            mediaId = mediaId,
            trackingUrl = trackingUrl,
            title = title,
            lastChapterRead = lastChapterRead,
            totalChapters = totalChapters,
            score = score,
            status = status,
            startedReadingDate = startedReadingDate,
            finishedReadingDate = finishedReadingDate
        )
    }

    private fun parseHistory(reader: ProtoReader): TachiyomiHistory {
        var url = ""
        var lastRead = 0L

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> url = reader.readString()
                2 -> lastRead = reader.readVarint64()
                else -> reader.skipField(wire)
            }
        }

        return TachiyomiHistory(url = url, lastRead = lastRead)
    }

    private fun parseCategory(reader: ProtoReader): TachiyomiCategory {
        var name = ""
        var order = 0L
        var id = 0L

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> name = reader.readString()
                2 -> order = reader.readVarint64()
                4 -> id = reader.readVarint64()
                else -> reader.skipField(wire)
            }
        }

        return TachiyomiCategory(name = name, order = order, id = id)
    }

    private fun parseSource(reader: ProtoReader): TachiyomiSource {
        var id = 0L
        var name = ""

        while (reader.hasMore()) {
            val tag = reader.readTag()
            if (tag == 0) break
            val field = tag ushr 3
            val wire = tag and 0x07

            when (field) {
                1 -> {
                    if (wire == 0) id = reader.readVarint64()
                    else if (wire == 2) name = reader.readString()
                    else reader.skipField(wire)
                }
                2 -> {
                    if (wire == 2) name = reader.readString()
                    else if (wire == 0) id = reader.readVarint64()
                    else reader.skipField(wire)
                }
                else -> reader.skipField(wire)
            }
        }

        return TachiyomiSource(id = id, name = name)
    }

    fun isStatusCategory(name: String): Boolean {
        val lower = name.lowercase().trim()
        return lower.contains("reading") || lower.contains("completed") ||
                lower.contains("plan to read") || lower.contains("to read") ||
                lower.contains("backlog") || lower.contains("planned") ||
                lower.contains("on hold") || lower.contains("hold") ||
                lower.contains("paused") || lower.contains("dropped") ||
                lower.contains("finished") || lower.contains("done")
    }

    fun isBuiltInTypeCategory(name: String): Boolean {
        val lower = name.lowercase().trim()
        return lower == "manga" || lower == "japanese manga" ||
                lower == "manhwa" || lower == "webtoon" || lower == "webtoons" || lower == "korean" ||
                lower == "anime" || lower == "show" || lower == "tv show" || lower == "movie" || lower == "book" || lower == "books"
    }

    fun isGenericCategory(name: String): Boolean {
        val lower = name.lowercase().trim()
        return lower == "default" || lower == "default category" || lower == "all" || lower == "uncategorized" || lower.isBlank()
    }

    private fun mangaToMediaEntry(
        manga: TachiyomiManga,
        categoryMap: Map<Long, String>,
        sourceMap: Map<Long, String>,
        importAsFavorites: Boolean = false
    ): MediaEntry? {
        val title = manga.title.trim()
        if (title.isBlank()) return null

        val resolvedCategories = manga.categories.mapNotNull { categoryMap[it] }.distinct()
        val sourceName = sourceMap[manga.source]

        // In .tachibk, categories mentioned in the file are equivalent to sub categories in the app
        val isLightNovelCat = resolvedCategories.any { MediaEntry.isLightNovelMarker(it) }
        val rawSubCategory = resolvedCategories.firstOrNull {
            it.isNotBlank() && !isGenericCategory(it)
        }?.trim()
        val subCategory = if (isLightNovelCat && (rawSubCategory == null || MediaEntry.isLightNovelMarker(rawSubCategory))) {
            "Light Novel"
        } else {
            rawSubCategory
        }

        // 1. Determine MediaType (BOOK for Light Novels, MANHWA vs MANGA otherwise)
        val mediaType = when {
            isLightNovelCat -> MediaType.BOOK
            isManhwa(manga, resolvedCategories, sourceName) -> MediaType.MANHWA
            else -> MediaType.MANGA
        }

        val orderedTracking = manga.tracking.sortedBy { trackerPriority(it.syncId) }

        // 2. Determine Progress (Current & Total Chapters/Episodes)
        val trackedTotal = orderedTracking.map { it.totalChapters }.firstOrNull { it > 0 } ?: 0
        val maxChapterFromList = manga.chapters.maxOfOrNull { it.chapterNumber }?.toInt() ?: 0
        // Copies of one chapter (different scanlators) count once.
        val chapterGroups = groupChapterCopies(manga.chapters)
        val chapterCount = chapterGroups.size
        val readCount = chapterGroups.count { copies -> copies.any { it.read } }
        val allListedChaptersRead = chapterGroups.isNotEmpty() && readCount == chapterCount

        val trackedRead = orderedTracking.map { it.lastChapterRead.toInt() }.firstOrNull { it > 0 } ?: 0
        val maxReadChapter = manga.chapters.filter { it.read }.maxOfOrNull { it.chapterNumber }?.toInt() ?: 0
        val chapterReadProgress = if (maxReadChapter > 0) maxReadChapter else readCount

        var currentChapters = maxOf(trackedRead, chapterReadProgress)

        var totalChapters = if (trackedTotal > 0) {
            trackedTotal
        } else if (isPublicationFinished(manga.status)) {
            maxOf(maxChapterFromList, chapterCount)
        } else {
            0
        }
        if (totalChapters in 1 until currentChapters) {
            totalChapters = currentChapters
        }

        // 3. Determine Status from reading progress only (tracker statuses and category names are ignored)
        val status = statusFromProgress(
            publicationStatus = manga.status,
            hasChapterList = chapterGroups.isNotEmpty(),
            allListedChaptersRead = allListedChaptersRead,
            currentChapters = currentChapters,
            trackedTotal = trackedTotal,
            totalChapters = totalChapters
        )
        if (status == MediaStatus.COMPLETED) {
            // Read through with an unknown publication status: the listed chapters are the whole series as far as
            // anyone knows, so show e.g. "Ch 60/60" rather than "Ch 60/?".
            if (totalChapters == 0) {
                totalChapters = maxOf(maxChapterFromList, chapterCount, currentChapters)
            }
            // Extras such as chapter 10.5 make the list longer than its last chapter number: a series read through
            // shows as fully read rather than e.g. 60/61.
            if (totalChapters > currentChapters) {
                currentChapters = totalChapters
            }
        }
        val isOngoing = when {
            isPublicationOngoing(manga.status) -> true
            isPublicationFinished(manga.status) -> false
            else -> status != MediaStatus.COMPLETED
        }
        val airedChapters = if (isOngoing && maxChapterFromList > 0) maxChapterFromList else 0

        // 4. Score (prefer highest-priority tracker; normalize Kitsu 2..20 and AniList /100 scales)
        val score = orderedTracking.firstOrNull { it.score > 0f }
            ?.let { normalizeTrackerScore(it.syncId, it.score) }

        // 5. Tags & Description
        val allTags = (manga.genres + resolvedCategories).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val tags = allTags.joinToString(", ").takeIf { it.isNotBlank() }

        val noteParts = mutableListOf<String>()
        val author = manga.author?.trim()
        val artist = manga.artist?.trim()
        val creator = listOfNotNull(
            author?.takeIf { it.isNotBlank() },
            artist?.takeIf { it.isNotBlank() && !it.equals(author, ignoreCase = true) }
        ).joinToString(", ").takeIf { it.isNotBlank() }
        if (!author.isNullOrBlank() && !artist.isNullOrBlank() && author != artist) {
            noteParts.add("Author: $author • Artist: $artist")
        } else if (!author.isNullOrBlank()) {
            noteParts.add("Author: $author")
        } else if (!artist.isNullOrBlank()) {
            noteParts.add("Artist: $artist")
        }
        if (!manga.description.isNullOrBlank()) {
            noteParts.add(manga.description.trim())
        }
        val desc = noteParts.joinToString("\n\n").takeIf { it.isNotBlank() }

        // 6. Cover image URL
        val coverImageUri = manga.thumbnailUrl?.takeIf { it.isNotBlank() }

        // 7. External Tracker mapping (prefer MAL -> AniList -> Kitsu with canonical names)
        fun extractTrackerId(track: TachiyomiTracking): String? {
            return when {
                track.mediaId > 0L -> track.mediaId.toString()
                track.mediaIdInt > 0 -> track.mediaIdInt.toString()
                track.libraryId > 0L -> track.libraryId.toString()
                !track.trackingUrl.isNullOrBlank() -> {
                    val candidate = track.trackingUrl.trim().trimEnd('/').substringAfterLast('/')
                    candidate.takeIf { it.toLongOrNull() != null && it != "0" }
                }
                else -> null
            }
        }

        val resolvedExternal = orderedTracking.firstNotNullOfOrNull { track ->
            val rawSource = when (track.syncId) {
                SYNC_ID_MAL -> ExternalSources.MAL
                SYNC_ID_ANILIST -> ExternalSources.ANILIST
                SYNC_ID_KITSU -> ExternalSources.KITSU
                else -> null
            } ?: return@firstNotNullOfOrNull null
            val id = extractTrackerId(track)?.takeIf { it.isNotBlank() && it != "0" }
                ?: return@firstNotNullOfOrNull null
            ExternalSources.canonical(rawSource, id)?.let { it to id }
        }
        val (externalSource, externalId) = resolvedExternal ?: Pair(
            ExternalSources.TACHIYOMI,
            if (manga.url.isNotBlank()) manga.url else manga.title
        )

        // 8. Timestamps
        val startDate = orderedTracking.mapNotNull { normalizeDate(it.startedReadingDate) }.firstOrNull()
        val finishDate = if (status == MediaStatus.COMPLETED) {
            orderedTracking.mapNotNull { normalizeDate(it.finishedReadingDate) }.firstOrNull()
        } else {
            null
        }
        val createdAt = normalizeDate(manga.dateAdded) ?: System.currentTimeMillis()
        val lastRead = manga.history.mapNotNull { normalizeDate(it.lastRead) }.maxOrNull()
        val updatedAt = lastRead ?: createdAt

        val isFavorite = if (importAsFavorites) (manga.favorite || manga.dateAdded > 0L) else false

        val trackingUnit = when {
            subCategory != null && (subCategory.contains("volume", ignoreCase = true) || subCategory.contains("tankobon", ignoreCase = true)) -> TrackingUnit.VOLUMES
            else -> TrackingUnit.CHAPTERS
        }

        return MediaEntry(
            title = title,
            mediaType = mediaType,
            customCategory = null,
            subCategory = subCategory,
            status = status,
            creator = creator,
            score = score,
            isRewatching = false,
            startDate = startDate,
            finishDate = finishDate,
            description = desc,
            tags = tags,
            coverImageUri = coverImageUri,
            priority = Priority.MEDIUM,
            isFavorite = isFavorite,
            isAdult = MediaEntry.hasAdultTag(tags, mediaType),
            externalId = externalId,
            externalSource = externalSource,
            createdAt = createdAt,
            updatedAt = updatedAt,
            currentEpisodes = 0,
            totalEpisodes = 0,
            currentChapters = currentChapters,
            totalChapters = totalChapters,
            airedChapters = airedChapters,
            isAiring = isOngoing,
            trackingUnit = trackingUnit
        )
    }

    private fun isManhwa(
        manga: TachiyomiManga,
        categoryNames: List<String>,
        sourceName: String?
    ): Boolean {
        val manhwaKeywords = listOf(
            "manhwa",
            "webtoon",
            "webtoons",
            "korean",
            "long strip",
            "vertical strip"
        )

        // 1. Genres
        for (genre in manga.genres) {
            val lower = genre.lowercase().trim()
            if (manhwaKeywords.any { lower.contains(it) }) return true
        }

        // 2. User categories
        for (cat in categoryNames) {
            val lower = cat.lowercase().trim()
            if (manhwaKeywords.any { lower.contains(it) }) return true
        }

        // 3. Source name
        if (!sourceName.isNullOrBlank()) {
            val sLower = sourceName.lowercase().trim()
            val manhwaSources = listOf(
                "asura",
                "reaper",
                "flame",
                "webtoon",
                "manhwa",
                "naver",
                "kakao",
                "tappytoon",
                "tapas"
            )
            if (manhwaSources.any { sLower.contains(it) }) return true
        }

        // 4. Title
        val tLower = manga.title.lowercase()
        if (tLower.contains("manhwa") || tLower.contains("webtoon")) return true

        return false
    }

    // Tracker IDs verified from mihonapp/mihon TrackerManager, MyAnimeList, Anilist, Kitsu,
    // Shikimori, Bangumi, and MangaUpdates definitions.
    internal const val SYNC_ID_MAL = 1
    internal const val SYNC_ID_ANILIST = 2
    internal const val SYNC_ID_KITSU = 3
    internal const val SYNC_ID_SHIKIMORI = 4
    internal const val SYNC_ID_BANGUMI = 5
    internal const val SYNC_ID_MANGAUPDATES = 7

    private fun trackerPriority(syncId: Int): Int = when (syncId) {
        SYNC_ID_MAL -> 0
        SYNC_ID_ANILIST -> 1
        SYNC_ID_KITSU -> 2
        SYNC_ID_SHIKIMORI -> 3
        SYNC_ID_BANGUMI -> 4
        SYNC_ID_MANGAUPDATES -> 5
        else -> 10 + syncId
    }

    // Publication status values of Tachiyomi/Mihon `SManga.status` (tachiyomiorg extensions-lib).
    internal const val PUB_ONGOING = 1
    internal const val PUB_COMPLETED = 2
    internal const val PUB_PUBLISHING_FINISHED = 4
    internal const val PUB_CANCELLED = 5
    internal const val PUB_ON_HIATUS = 6

    /** The series has ended, so its chapter list is the full series. */
    internal fun isPublicationFinished(status: Int): Boolean =
        status == PUB_COMPLETED || status == PUB_PUBLISHING_FINISHED || status == PUB_CANCELLED

    /** New chapters are still expected. */
    internal fun isPublicationOngoing(status: Int): Boolean =
        status == PUB_ONGOING || status == PUB_ON_HIATUS

    internal fun normalizeTrackerScore(syncId: Int, rawScore: Float): Int? {
        if (rawScore <= 0f) return null
        return when (syncId) {
            SYNC_ID_MAL -> when {
                rawScore in 1f..10f -> rawScore.roundToInt().coerceIn(1, 10)
                rawScore in 11f..100f -> (rawScore / 10f).roundToInt().coerceIn(1, 10)
                else -> null
            }
            SYNC_ID_KITSU -> (rawScore / 2f).roundToInt().coerceIn(1, 10)
            SYNC_ID_ANILIST, SYNC_ID_SHIKIMORI, SYNC_ID_BANGUMI, SYNC_ID_MANGAUPDATES -> when {
                rawScore > 10f -> (rawScore / 10f).roundToInt().coerceIn(1, 10)
                rawScore >= 1f -> rawScore.roundToInt().coerceIn(1, 10)
                else -> null
            }
            else -> when {
                rawScore in 1f..10f -> rawScore.roundToInt().coerceIn(1, 10)
                rawScore in 11f..100f -> (rawScore / 10f).roundToInt().coerceIn(1, 10)
                else -> null
            }
        }
    }

    /**
     * Status comes only from what was read: nothing read -> Plan to Read; every chapter read and the series has
     * ended (or its publication status is unknown) -> Completed; anything else -> Reading. Tracker statuses and
     * category names are ignored, so a series in a "Completed" category or tracked as completed is not Completed
     * unless it was actually read through. Being caught up on an ongoing series counts as Reading.
     */
    private fun statusFromProgress(
        publicationStatus: Int,
        hasChapterList: Boolean,
        allListedChaptersRead: Boolean,
        currentChapters: Int,
        trackedTotal: Int,
        totalChapters: Int
    ): MediaStatus {
        if (currentChapters <= 0) return MediaStatus.PLAN_TO_WATCH

        val allRead = if (hasChapterList) {
            // A tracker that knows more chapters than the source lists (e.g. 60 of 100 available) is not read through.
            allListedChaptersRead && (trackedTotal <= 0 || currentChapters >= trackedTotal)
        } else {
            totalChapters > 0 && currentChapters >= totalChapters
        }

        return if (allRead && !isPublicationOngoing(publicationStatus)) {
            MediaStatus.COMPLETED
        } else {
            MediaStatus.WATCHING
        }
    }

    /**
     * Groups copies of the same chapter (e.g. from different scanlators) so each chapter counts once; a group is
     * read when any copy is read. Chapters without a usable number (0 or negative) each form their own group.
     */
    private fun groupChapterCopies(chapters: List<TachiyomiChapter>): List<List<TachiyomiChapter>> =
        chapters.withIndex()
            .groupBy({ (index, ch) -> if (ch.chapterNumber > 0f) "#${ch.chapterNumber}" else "@$index" }, { it.value })
            .values
            .toList()

    private fun normalizeDate(timestamp: Long): Long? {
        if (timestamp <= 0L) return null
        return if (timestamp < 100_000_000_000L) timestamp * 1000L else timestamp
    }

    private fun parseJson(content: String, importAsFavorites: Boolean = false): List<MediaEntry> {
        val element = JsonParser.parseString(content)
        if (!element.isJsonObject) return emptyList()
        val obj = element.asJsonObject

        val mangaArray = when {
            obj.has("backupManga") -> obj.getAsJsonArray("backupManga")
            obj.has("mangas") -> obj.getAsJsonArray("mangas")
            else -> null
        } ?: return emptyList()

        val categoriesArray = when {
            obj.has("backupCategories") -> obj.getAsJsonArray("backupCategories")
            obj.has("categories") -> obj.getAsJsonArray("categories")
            else -> null
        }

        val categoryMap = mutableMapOf<Long, String>()
        categoriesArray?.forEachIndexed { index, catEl ->
            if (catEl.isJsonObject) {
                val cObj = catEl.asJsonObject
                val name = cObj.get("name")?.asString ?: ""
                val order = cObj.get("order")?.asLong ?: index.toLong()
                val id = cObj.get("id")?.asLong ?: 0L
                categoryMap[order] = name
                categoryMap[index.toLong()] = name
                if (id > 0L) categoryMap[id] = name
            }
        }

        val entries = mutableListOf<MediaEntry>()
        for (mEl in mangaArray) {
            if (!mEl.isJsonObject) continue
            val rootMangaObj = mEl.asJsonObject
            val mObj = if (rootMangaObj.has("manga")) rootMangaObj.getAsJsonObject("manga") else rootMangaObj

            val title = mObj.get("title")?.asString ?: continue
            if (title.isBlank()) continue

            val genres = mObj.get("genre")?.let { gEl ->
                if (gEl.isJsonArray) gEl.asJsonArray.mapNotNull { it.asString }
                else gEl.asString.split(",").map { it.trim() }
            } ?: emptyList()

            val statusInt = mObj.get("status")?.asInt ?: 0
            val thumb = mObj.get("thumbnailUrl")?.asString
            val author = mObj.get("author")?.asString
            val artist = mObj.get("artist")?.asString
            val desc = mObj.get("description")?.asString
            val url = mObj.get("url")?.asString ?: ""

            val catList = mutableListOf<Long>()
            val catsEl = if (rootMangaObj.has("categories")) rootMangaObj.get("categories") else mObj.get("categories")
            if (catsEl != null && catsEl.isJsonArray) {
                catsEl.asJsonArray.forEach { c ->
                    if (c.isJsonPrimitive && c.asJsonPrimitive.isNumber) {
                        catList.add(c.asLong)
                    }
                }
            }

            val chList = mutableListOf<TachiyomiChapter>()
            val chaptersEl = if (rootMangaObj.has("chapters")) rootMangaObj.get("chapters") else mObj.get("chapters")
            if (chaptersEl != null && chaptersEl.isJsonArray) {
                chaptersEl.asJsonArray.forEach { chEl ->
                    if (chEl.isJsonObject) {
                        val chObj = chEl.asJsonObject
                        val chNum = chObj.get("chapterNumber")?.asFloat ?: 0f
                        val chRead = chObj.get("read")?.asBoolean ?: false
                        chList.add(TachiyomiChapter(chapterNumber = chNum, read = chRead))
                    }
                }
            }

            val tManga = TachiyomiManga(
                title = title,
                url = url,
                author = author,
                artist = artist,
                description = desc,
                genres = genres,
                status = statusInt,
                thumbnailUrl = thumb,
                categories = catList,
                chapters = chList
            )

            mangaToMediaEntry(tManga, categoryMap, emptyMap(), importAsFavorites)?.let { entries.add(it) }
        }

        return entries
    }
}

