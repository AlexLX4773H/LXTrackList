package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.TrackingUnit
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

object MalXmlImporter {

    private const val PROLOG_SCAN_LIMIT_BYTES = 64 * 1024

    fun parse(inputStream: InputStream): List<MediaEntry> =
        parse(inputStream, DocumentBuilderFactory.newInstance())

    internal fun parse(
        inputStream: InputStream,
        factory: DocumentBuilderFactory
    ): List<MediaEntry> {
        val xmlStream = prepareXmlStream(inputStream)
        rejectDoctypeInProlog(xmlStream)

        val entries = mutableListOf<MediaEntry>()
        factory.apply {
            runCatching { isNamespaceAware = false }
            // Android's DocumentBuilderFactoryImpl inherits a stub setXIncludeAware() that throws
            // UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\"").
            runCatching { isXIncludeAware = false }
            runCatching { isExpandEntityReferences = false }
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        val builder = factory.newDocumentBuilder().apply {
            setEntityResolver { _, _ -> InputSource(StringReader("")) }
        }
        val doc = builder.parse(xmlStream)
        if (doc.doctype != null) {
            throw IllegalArgumentException("DOCTYPE declarations are not allowed in MAL XML")
        }

        val animeNodes = doc.getElementsByTagName("anime")
        for (i in 0 until animeNodes.length) {
            val node = animeNodes.item(i)
            if (node is Element) {
                parseAnime(node)?.let { entries.add(it) }
            }
        }

        val mangaNodes = doc.getElementsByTagName("manga")
        for (i in 0 until mangaNodes.length) {
            val node = mangaNodes.item(i)
            if (node is Element) {
                parseManga(node)?.let { entries.add(it) }
            }
        }

        return entries
    }

    private fun parseAnime(element: Element): MediaEntry? {
        val map = getChildMap(element)
        val title = map["series_title"]?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val externalId = map["series_animedb_id"]?.trim()?.takeIf { it.isNotBlank() }
        val seriesType = map["series_type"]?.trim()
        val totalEpisodes = map["series_episodes"]?.toIntOrNull() ?: 0
        val watchedEpisodes = map["my_watched_episodes"]?.toIntOrNull() ?: 0
        val score = map["my_score"]?.toIntOrNull()?.takeIf { it in 1..10 }

        val rawStatus = map["my_status"]?.trim() ?: ""
        val status = rawStatus.toIntOrNull()?.let { MediaStatus.fromMalStatus(it) }
            ?: MediaStatus.fromString(rawStatus)

        val startDate = parseDate(map["my_start_date"])
        val finishDate = parseDate(map["my_finish_date"])
        val airedStartDate = parseDate(map["series_start"])
        val airedEndDate = parseDate(map["series_end"])

        val rawSeriesStatus = map["series_status"]?.trim() ?: ""
        val isAiring = rawSeriesStatus == "1" || rawSeriesStatus.contains("Airing", ignoreCase = true)

        val rewatchCount = map["my_times_watched"]?.toIntOrNull() ?: 0
        val isRewatching = map["my_rewatching"]?.trim() == "1"
        val comments = map["my_comments"]?.trim()?.takeIf { it.isNotBlank() }
        val isMovie = seriesType.equals("Movie", ignoreCase = true)
        val parsedTags = map["my_tags"]?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        val tags = if (isMovie && parsedTags.none { it.equals("Movie", ignoreCase = true) }) {
            (listOf("Movie") + parsedTags).joinToString(", ")
        } else {
            map["my_tags"]?.trim()?.takeIf { it.isNotBlank() }
        }
        val priority = map["my_priority"]?.trim()?.takeIf { it.isNotBlank() }
            ?.let { Priority.fromString(it) } ?: Priority.MEDIUM

        return MediaEntry(
            title = title,
            mediaType = MediaType.ANIME,
            status = status,
            score = score,
            currentEpisodes = watchedEpisodes,
            totalEpisodes = totalEpisodes,
            userComments = comments,
            tags = tags,
            isAdult = MediaEntry.hasAdultTag(tags, MediaType.ANIME),
            priority = priority,
            startDate = startDate,
            finishDate = finishDate,
            airedStartDate = airedStartDate,
            airedEndDate = airedEndDate,
            isAiring = isAiring,
            rewatchCount = rewatchCount,
            isRewatching = isRewatching,
            externalId = externalId,
            externalSource = "MAL"
        )
    }

    private fun parseManga(element: Element): MediaEntry? {
        val map = getChildMap(element)
        val title = map["manga_title"]?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val externalId = map["manga_mangadb_id"]?.trim()?.takeIf { it.isNotBlank() }
        val totalVolumes = map["manga_volumes"]?.toIntOrNull() ?: 0
        val totalChapters = map["manga_chapters"]?.toIntOrNull() ?: 0
        val readVolumes = map["my_read_volumes"]?.toIntOrNull() ?: 0
        val readChapters = map["my_read_chapters"]?.toIntOrNull() ?: 0
        val score = map["my_score"]?.toIntOrNull()?.takeIf { it in 1..10 }

        val rawStatus = map["my_status"]?.trim() ?: ""
        val status = rawStatus.toIntOrNull()?.let { MediaStatus.fromMalStatus(it) }
            ?: MediaStatus.fromString(rawStatus)

        val startDate = parseDate(map["my_start_date"])
        val finishDate = parseDate(map["my_finish_date"])
        val airedStartDate = parseDate(map["manga_start"])
        val airedEndDate = parseDate(map["manga_end"])

        val rawSeriesStatus = map["manga_status"]?.trim() ?: ""
        val isPublishing = rawSeriesStatus == "1" || rawSeriesStatus.contains("Publishing", ignoreCase = true)
        val rawMangaType = map["manga_type"] ?: map["series_type"]
        val normalizedMangaType = rawMangaType?.trim()?.lowercase(Locale.ROOT)
        val isNovel = MediaEntry.isLightNovelTypeToken(rawMangaType)
        val mediaType = when {
            isNovel -> MediaType.BOOK
            normalizedMangaType == "manhwa" || normalizedMangaType == "oel" -> MediaType.MANHWA
            else -> MediaType.MANGA
        }

        val rewatchCount = map["my_times_read"]?.toIntOrNull() ?: 0
        val isRewatching = (map["my_rereadingg"] ?: map["my_rereading"])?.trim() == "1"
        val comments = map["my_comments"]?.trim()?.takeIf { it.isNotBlank() }
        val tags = map["my_tags"]?.trim()?.takeIf { it.isNotBlank() }
        val priority = map["my_priority"]?.trim()?.takeIf { it.isNotBlank() }
            ?.let { Priority.fromString(it) } ?: Priority.MEDIUM

        val trackingUnit = if (isNovel) {
            TrackingUnit.CHAPTERS
        } else if (totalVolumes > 0 && totalChapters > 0) {
            TrackingUnit.COMBINED
        } else if (totalVolumes > 0) {
            TrackingUnit.VOLUMES
        } else {
            TrackingUnit.CHAPTERS
        }

        return MediaEntry(
            title = title,
            mediaType = mediaType,
            subCategory = if (isNovel) "Light Novel" else null,
            status = status,
            score = score,
            currentVolumes = readVolumes,
            totalVolumes = totalVolumes,
            currentChapters = readChapters,
            totalChapters = totalChapters,
            trackingUnit = trackingUnit,
            userComments = comments,
            tags = tags,
            isAdult = MediaEntry.hasAdultTag(tags, mediaType),
            priority = priority,
            startDate = startDate,
            finishDate = finishDate,
            airedStartDate = airedStartDate,
            airedEndDate = airedEndDate,
            isAiring = isPublishing,
            rewatchCount = rewatchCount,
            isRewatching = isRewatching,
            externalId = externalId,
            externalSource = "MAL"
        )
    }

    private fun getChildMap(element: Element): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                map[child.nodeName] = child.textContent ?: ""
            }
        }
        return map
    }

    private fun prepareXmlStream(inputStream: InputStream): BufferedInputStream {
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(4)
        val magic = ByteArray(2)
        var magicRead = 0
        while (magicRead < 2) {
            val n = buffered.read(magic, magicRead, 2 - magicRead)
            if (n <= 0) break
            magicRead += n
        }
        buffered.reset()

        val rawXml = if (magicRead == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()) {
            BufferedInputStream(GZIPInputStream(buffered), PROLOG_SCAN_LIMIT_BYTES)
        } else {
            BufferedInputStream(buffered, PROLOG_SCAN_LIMIT_BYTES)
        }

        rawXml.mark(4)
        val bom = ByteArray(3)
        var bomRead = 0
        while (bomRead < 3) {
            val n = rawXml.read(bom, bomRead, 3 - bomRead)
            if (n <= 0) break
            bomRead += n
        }
        val isUtf8Bom = bomRead == 3 &&
            bom[0] == 0xEF.toByte() &&
            bom[1] == 0xBB.toByte() &&
            bom[2] == 0xBF.toByte()
        if (!isUtf8Bom) {
            rawXml.reset()
        }
        return rawXml
    }

    /**
     * Rejects `<!DOCTYPE` / `<!ENTITY` declarations in the XML prolog before parsing so XXE and
     * entity-expansion payloads remain blocked on Android's Harmony XML parser, which ignores
     * `disallow-doctype-decl`.
     */
    private fun rejectDoctypeInProlog(xmlStream: BufferedInputStream) {
        xmlStream.mark(PROLOG_SCAN_LIMIT_BYTES)
        var remaining = PROLOG_SCAN_LIMIT_BYTES - 16

        fun nextByte(): Int {
            if (remaining <= 0) return -1
            val b = xmlStream.read()
            if (b >= 0) remaining--
            return b
        }

        try {
            while (remaining > 0) {
                var b = nextByte()
                while (b in 0..0x20) {
                    b = nextByte()
                }
                if (b < 0 || b != '<'.code) break

                val second = nextByte()
                if (second < 0) break
                when (second) {
                    '?'.code -> {
                        var prev = -1
                        while (remaining > 0) {
                            val c = nextByte()
                            if (c < 0 || (prev == '?'.code && c == '>'.code)) break
                            prev = c
                        }
                    }
                    '!'.code -> {
                        val c1 = nextByte()
                        val c2 = nextByte()
                        if (c1 == '-'.code && c2 == '-'.code) {
                            var d2 = -1
                            var d1 = -1
                            while (remaining > 0) {
                                val c = nextByte()
                                if (c < 0 || (d2 == '-'.code && d1 == '-'.code && c == '>'.code)) break
                                d2 = d1
                                d1 = c
                            }
                        } else {
                            throw IllegalArgumentException("DOCTYPE declarations are not allowed in MAL XML")
                        }
                    }
                    else -> break
                }
            }
        } finally {
            xmlStream.reset()
        }
    }

    private fun parseDate(str: String?): Long? {
        if (str.isNullOrBlank() || str.startsWith("0000")) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(str.trim())?.time
        } catch (_: Exception) {
            null
        }
    }
}
