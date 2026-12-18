package com.lx.tracklist.data.importer

import com.lx.tracklist.data.model.ExternalSources
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.ui.search.OriginalLanguageRegistry
import com.lx.tracklist.util.DateFormats
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt

object CsvImporter {

    private fun normalizeHeaderKey(raw: String): String =
        raw.trimStart('\uFEFF').trim().lowercase().replace(" ", "").replace("_", "").replace("-", "")

    private fun findHeaderIndex(normalizedHeaders: List<String>, vararg exactAliases: String): Int {
        for (alias in exactAliases) {
            val idx = normalizedHeaders.indexOf(alias)
            if (idx != -1) return idx
        }
        return -1
    }

    /**
     * Rounds decimal CSV ratings to 1–10 using Half-Up rounding (e.g. `8.5` -> `9`),
     * while treating `<= 0` or values that round to `0` as unrated (`null`, matching BUG-30).
     */
    internal fun parseScore(raw: String?): Int? {
        val parsed = raw?.trim()?.toDoubleOrNull() ?: return null
        if (parsed <= 0.0) return null
        val rounded = BigDecimal.valueOf(parsed).setScale(0, RoundingMode.HALF_UP).toInt()
        return if (rounded <= 0) null else rounded.coerceAtMost(10)
    }

    /**
     * RFC 4180 record parser supporting a leading UTF-8 BOM, quoted fields, escaped quotes (`""`),
     * and embedded newlines inside quoted cells.
     */
    internal fun parseCsvRecords(rawInput: String): List<List<String>> {
        val text = rawInput.trimStart('\uFEFF')
        if (text.isBlank()) return emptyList()

        val records = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var currentCell = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        currentCell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    currentRow.add(currentCell.toString().trim())
                    currentCell = StringBuilder()
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentCell.toString().trim())
                    if (!(currentRow.size == 1 && currentRow[0].isEmpty())) {
                        records.add(currentRow)
                    }
                    currentRow = mutableListOf()
                    currentCell = StringBuilder()
                }
                else -> currentCell.append(c)
            }
            i++
        }

        if (currentCell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentCell.toString().trim())
            if (!(currentRow.size == 1 && currentRow[0].isEmpty())) {
                records.add(currentRow)
            }
        }
        return records
    }

    private fun parseBooleanFlag(raw: String): Boolean {
        val v = raw.trim().lowercase()
        return v == "1" || v == "true" || v == "yes"
    }

    private fun parseMinutesValue(raw: String?): Int? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return clean.toIntOrNull()?.takeIf { it > 0 }
            ?: clean.toDoubleOrNull()?.takeIf { it > 0.0 }?.roundToInt()
    }

    private fun parseHoursToMinutes(raw: String?): Int? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return clean.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { (it * 60.0).roundToInt() }
    }

    internal fun parseMusicDurationToSeconds(raw: String?): Int? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (clean.contains(':')) {
            val parts = clean.split(':').map { it.trim() }
            if (parts.size == 2) {
                val mins = parts[0].toIntOrNull()
                val secs = parts[1].toIntOrNull()
                if (mins != null && secs != null && mins >= 0 && secs in 0..59) {
                    return (mins * 60 + secs).takeIf { it > 0 }
                }
            } else if (parts.size == 3) {
                val hrs = parts[0].toIntOrNull()
                val mins = parts[1].toIntOrNull()
                val secs = parts[2].toIntOrNull()
                if (hrs != null && mins != null && secs != null && hrs >= 0 && mins in 0..59 && secs in 0..59) {
                    return (hrs * 3600 + mins * 60 + secs).takeIf { it > 0 }
                }
            }
        }
        return clean.toDoubleOrNull()?.takeIf { it > 0.0 }?.let { (it * 60.0).roundToInt() }
    }

    fun parse(inputStream: InputStream): List<MediaEntry> = parseWithReport(inputStream).entries

    fun parseWithReport(inputStream: InputStream): JsonImportResult {
        val text = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { it.readText() }
        val records = parseCsvRecords(text)
        if (records.isEmpty()) return JsonImportResult()

        val normalizedHeaders = records.first().map { normalizeHeaderKey(it) }

        val titleIdx = findHeaderIndex(normalizedHeaders, "title", "name")
        if (titleIdx == -1) {
            return JsonImportResult(errors = listOf("Missing required 'title' or 'name' CSV header column"))
        }

        val typeIdx = findHeaderIndex(normalizedHeaders, "mediatype", "type", "category")
        val customCategoryIdx = findHeaderIndex(normalizedHeaders, "customcategory")
        val subCategoryIdx = findHeaderIndex(normalizedHeaders, "subcategory", "subcat")
        val statusIdx = findHeaderIndex(normalizedHeaders, "status", "watchstatus", "readstatus", "mystatus")
        val scoreIdx = findHeaderIndex(normalizedHeaders, "score", "rating", "myscore", "userrating")
        val externalScoreIdx = findHeaderIndex(normalizedHeaders, "externalscore", "malscore", "tmdbscore")
        val externalScoreSourceIdx = findHeaderIndex(normalizedHeaders, "externalscoresource")
        val currentEpIdx = findHeaderIndex(normalizedHeaders, "currentepisodes", "currentepisode", "episodes", "episode", "mywatchedepisodes")
        val progressIdx = findHeaderIndex(normalizedHeaders, "progress")
        val totalEpIdx = findHeaderIndex(normalizedHeaders, "totalepisodes", "totalepisode", "totalep", "totaleps", "seriesepisodes", "numepisodes")
        val currentVolIdx = findHeaderIndex(normalizedHeaders, "currentvolumes", "currentvolume", "volumes", "volume", "myreadvolumes")
        val totalVolIdx = findHeaderIndex(normalizedHeaders, "totalvolumes", "totalvolume", "mangavolumes", "numvolumes")
        val currentChIdx = findHeaderIndex(normalizedHeaders, "currentchapters", "currentchapter", "chapters", "chapter", "myreadchapters")
        val totalChIdx = findHeaderIndex(normalizedHeaders, "totalchapters", "totalchapter", "mangachapters", "numchapters")
        val currentPagesIdx = findHeaderIndex(normalizedHeaders, "currentpages", "currentpage", "pagesread", "pages", "page")
        val totalPagesIdx = findHeaderIndex(normalizedHeaders, "totalpages", "totalpage", "pagecount", "pagescount")
        val totalSeasonsIdx = findHeaderIndex(normalizedHeaders, "totalseasons", "seasons", "seasoncount")
        val trackingUnitIdx = findHeaderIndex(normalizedHeaders, "trackingunit", "unit")
        val platformsIdx = findHeaderIndex(normalizedHeaders, "platforms", "gameplatforms", "platform")
        val gameProgressPercentIdx = findHeaderIndex(normalizedHeaders, "gameprogresspercent", "gameprogress", "completionpercent")
        val hoursUsedIdx = findHeaderIndex(normalizedHeaders, "hoursused", "usedhours")
        val totalHoursIdx = findHeaderIndex(normalizedHeaders, "totalhours", "targethours")
        val hoursIdx = findHeaderIndex(normalizedHeaders, "hours", "estimatedhours", "gameplayhours", "timetobeat")
        val originalLanguageIdx = findHeaderIndex(normalizedHeaders, "originallanguage", "language", "lang")
        val priorityIdx = findHeaderIndex(normalizedHeaders, "priority")
        val startDateIdx = findHeaderIndex(normalizedHeaders, "startdate", "started", "mystartdate")
        val finishDateIdx = findHeaderIndex(normalizedHeaders, "finishdate", "enddate", "completeddate", "myfinishdate")
        val releaseDateIdx = findHeaderIndex(normalizedHeaders, "releasedate", "airedstartdate", "releaseyear")
        val isFavoriteIdx = findHeaderIndex(normalizedHeaders, "isfavorite", "favorite", "favourite")
        val isAdultIdx = findHeaderIndex(normalizedHeaders, "isadult", "adult", "is18plus", "nsfw")
        val alternateTitleIdx = findHeaderIndex(normalizedHeaders, "alternatetitle", "alternatetitles", "alttitle")
        val coverUrlIdx = findHeaderIndex(normalizedHeaders, "coverurl", "coverimageuri", "cover", "posterurl")
        val descIdx = findHeaderIndex(normalizedHeaders, "description", "desc", "synopsis", "overview")
        val userCommentsIdx = findHeaderIndex(normalizedHeaders, "usercomments", "usercomment", "usernotes", "usernote")
        val notesIdx = findHeaderIndex(normalizedHeaders, "notes", "note")
        val commentIdx = findHeaderIndex(normalizedHeaders, "comments", "comment")
        val tagsIdx = findHeaderIndex(normalizedHeaders, "tags", "tag", "mytags")
        val foreignDbIdIdx = findHeaderIndex(
            normalizedHeaders,
            "foreigndatabaseid",
            "externalid",
            "malid",
            "seriesanimedbid",
            "mangamangadbid"
        )
        val foreignDbSourceIdx = findHeaderIndex(normalizedHeaders, "foreigndatabasesource", "externalsource")
        val rewatchCountIdx = findHeaderIndex(normalizedHeaders, "rewatchcount", "timeswatched", "timesread", "rewatches", "rewatch")
        val isRewatchingIdx = findHeaderIndex(normalizedHeaders, "isrewatching", "rewatching", "isrereading", "rereading")
        val episodeLengthIdx = findHeaderIndex(normalizedHeaders, "episodelength", "episodelengthminutes", "runtime", "duration", "durationminutes")
        val currentTimeIdx = findHeaderIndex(normalizedHeaders, "currenttime", "currenttimeminutes", "watchtime", "watchtimeminutes")
        val currentTimeSecondsIdx = findHeaderIndex(normalizedHeaders, "currenttimeseconds", "watchtimeseconds")
        val creatorIdx = findHeaderIndex(normalizedHeaders, "creator", "artist", "author", "studio", "developer", "director")
        val albumIdx = findHeaderIndex(normalizedHeaders, "album", "albumname", "series", "franchise")
        val trackNumberIdx = findHeaderIndex(normalizedHeaders, "tracknumber", "track", "trackno", "seriesnumber")
        val musicAlbumIdIdx = findHeaderIndex(normalizedHeaders, "musicalbumid", "albumid")

        val entries = mutableListOf<MediaEntry>()
        val errors = mutableListOf<String>()

        for (i in 1 until records.size) {
            val cols = records[i]
            if (cols.size <= titleIdx) continue

            val title = cols[titleIdx].trim()
            if (title.isBlank()) continue

            val rawType = if (typeIdx in cols.indices) cols[typeIdx].trim() else ""
            val isLightNovelImport = MediaEntry.isLightNovelTypeToken(rawType)
            val mediaType = when {
                isLightNovelImport -> MediaType.BOOK
                rawType.isNotEmpty() -> {
                    val parsedType = MediaType.fromStringOrNull(rawType)
                    if (parsedType == null) {
                        errors.add("Row ${i + 1} ('$title'): unknown mediaType '$rawType'")
                        continue
                    }
                    parsedType
                }
                else -> MediaType.ANIME
            }
            val parsedSubCat = if (subCategoryIdx in cols.indices) cols[subCategoryIdx].trim().takeIf { it.isNotBlank() } else null
            val subCategory = parsedSubCat ?: if (isLightNovelImport) "Light Novel" else null
            val isBookLightNovel = mediaType == MediaType.BOOK && (isLightNovelImport || subCategory.equals("Light Novel", ignoreCase = true))
            val customCategory = if (customCategoryIdx in cols.indices) cols[customCategoryIdx].trim().takeIf { it.isNotBlank() } else null
            val rawStatus = if (statusIdx in cols.indices) cols[statusIdx].trim() else ""
            val status = if (rawStatus.isNotEmpty()) {
                val parsedStatus = MediaStatus.fromStringOrNull(rawStatus)
                if (parsedStatus == null) {
                    errors.add("Row ${i + 1} ('$title'): unknown status '$rawStatus'")
                    continue
                }
                parsedStatus
            } else {
                MediaStatus.WATCHING
            }
            val score = if (scoreIdx in cols.indices) parseScore(cols[scoreIdx]) else null
            val externalScore = if (externalScoreIdx in cols.indices) cols[externalScoreIdx].trim().toFloatOrNull() else null
            val externalScoreSource = if (externalScoreSourceIdx in cols.indices) {
                ExternalSources.canonical(cols[externalScoreSourceIdx].trim())
            } else null

            val rawProgress = if (progressIdx in cols.indices) cols[progressIdx].trim().toDoubleOrNull() else null
            val rawHoursUsed = if (hoursUsedIdx in cols.indices) cols[hoursUsedIdx].trim().toDoubleOrNull() else null
            val rawTotalHours = if (totalHoursIdx in cols.indices) cols[totalHoursIdx].trim().toDoubleOrNull() else null
            val softwareTotalHours = rawTotalHours?.takeIf { it > 0.0 } ?: MediaEntry.SOFTWARE_DEFAULT_TOTAL_HOURS
            val softwareHoursUsed = when {
                rawHoursUsed != null -> rawHoursUsed.coerceAtLeast(0.0)
                rawProgress != null -> rawProgress.coerceAtLeast(0.0)
                mediaType == MediaType.SOFTWARE && status == MediaStatus.COMPLETED -> softwareTotalHours
                else -> 0.0
            }
            val explicitEp = if (currentEpIdx in cols.indices) cols[currentEpIdx].toIntOrNull() else null
            val explicitCh = if (currentChIdx in cols.indices) cols[currentChIdx].toIntOrNull() else null
            val explicitPages = if (currentPagesIdx in cols.indices) cols[currentPagesIdx].toIntOrNull() else null
            val explicitGamePct = if (gameProgressPercentIdx in cols.indices) {
                cols[gameProgressPercentIdx].trim().toDoubleOrNull()?.roundToInt()
            } else null

            val currentEp = explicitEp ?: if (rawProgress != null && (mediaType == MediaType.ANIME || mediaType == MediaType.SHOW || (mediaType == MediaType.MOVIE && rawProgress >= 1.0))) {
                if (mediaType == MediaType.MOVIE) 1 else rawProgress.roundToInt()
            } else 0
            val totalEp = if (totalEpIdx in cols.indices) cols[totalEpIdx].toIntOrNull() ?: 0 else 0
            val currentVol = if (currentVolIdx in cols.indices) cols[currentVolIdx].toIntOrNull() ?: 0 else 0
            val totalVol = if (totalVolIdx in cols.indices) cols[totalVolIdx].toIntOrNull() ?: 0 else 0
            val currentCh = explicitCh ?: if (rawProgress != null && (mediaType == MediaType.MANGA || mediaType == MediaType.MANHWA || (mediaType == MediaType.BOOK && isBookLightNovel))) {
                rawProgress.roundToInt()
            } else 0
            val totalCh = if (totalChIdx in cols.indices) cols[totalChIdx].toIntOrNull() ?: 0 else 0
            val currentPages = explicitPages ?: if (rawProgress != null && mediaType == MediaType.BOOK && !isBookLightNovel) {
                rawProgress.roundToInt()
            } else 0
            val totalPages = if (totalPagesIdx in cols.indices) cols[totalPagesIdx].toIntOrNull() ?: 0 else 0
            val totalSeasons = if (totalSeasonsIdx in cols.indices) cols[totalSeasonsIdx].toIntOrNull() ?: 1 else 1
            val gameProgressPercent = (explicitGamePct ?: if (rawProgress != null && mediaType == MediaType.GAME) rawProgress.roundToInt() else null)
                ?.coerceIn(0, 100) ?: 0

            val explicitTrackingUnit = if (trackingUnitIdx in cols.indices && cols[trackingUnitIdx].isNotBlank()) {
                TrackingUnit.fromString(cols[trackingUnitIdx].trim())
            } else null
            val rawResolvedTrackingUnit = explicitTrackingUnit ?: when {
                mediaType == MediaType.GAME -> TrackingUnit.PERCENTAGE
                mediaType == MediaType.SOFTWARE -> TrackingUnit.CUSTOM
                mediaType == MediaType.BOOK && !isBookLightNovel && (currentPages > 0 || totalPages > 0 || rawProgress != null) -> TrackingUnit.PAGES
                currentVol > 0 && currentCh > 0 -> TrackingUnit.COMBINED
                currentVol > 0 -> TrackingUnit.VOLUMES
                else -> TrackingUnit.CHAPTERS
            }
            val resolvedTrackingUnit = TrackingUnit.sanitizeForMediaType(rawResolvedTrackingUnit, mediaType)

            val explicitDesc = if (descIdx in cols.indices) cols[descIdx].takeIf { it.isNotBlank() } else null
            val explicitUserComments = if (userCommentsIdx in cols.indices) cols[userCommentsIdx].takeIf { it.isNotBlank() } else null
            val legacyNotes = if (notesIdx in cols.indices && notesIdx != userCommentsIdx) cols[notesIdx].takeIf { it.isNotBlank() } else null
            val legacyComments = if (commentIdx in cols.indices && commentIdx != userCommentsIdx && commentIdx != descIdx) cols[commentIdx].takeIf { it.isNotBlank() } else null

            val finalDesc = explicitDesc ?: legacyNotes
            val finalUserComments = explicitUserComments ?: legacyComments
            val tags = if (tagsIdx in cols.indices) cols[tagsIdx].takeIf { it.isNotBlank() } else null
            val foreignId = if (foreignDbIdIdx in cols.indices) cols[foreignDbIdIdx].trim().takeIf { it.isNotBlank() } else null
            val rawForeignSource = if (foreignDbSourceIdx in cols.indices) cols[foreignDbSourceIdx].trim().takeIf { it.isNotBlank() } else null
            val foreignSource = ExternalSources.canonical(rawForeignSource)
            val rewatchCount = if (rewatchCountIdx in cols.indices) cols[rewatchCountIdx].toIntOrNull() ?: 0 else 0
            val isRewatching = if (isRewatchingIdx in cols.indices) parseBooleanFlag(cols[isRewatchingIdx]) else false
            val isFavorite = if (isFavoriteIdx in cols.indices) parseBooleanFlag(cols[isFavoriteIdx]) else false
            val isAdult = (if (isAdultIdx in cols.indices) parseBooleanFlag(cols[isAdultIdx]) else false) ||
                MediaEntry.hasAdultTag(tags, mediaType)

            val rawDuration = if (episodeLengthIdx in cols.indices) cols[episodeLengthIdx].trim().takeIf { it.isNotBlank() } else null
            val rawHours = if (hoursIdx in cols.indices) cols[hoursIdx].trim().takeIf { it.isNotBlank() } else null
            val resolvedEpisodeLengthMinutes: Int? = when (mediaType) {
                MediaType.ANIME, MediaType.SHOW -> parseMinutesValue(rawDuration) ?: parseHoursToMinutes(rawHours)
                else -> null
            }
            val resolvedDurationMinutes: Int? = when (mediaType) {
                MediaType.MOVIE -> parseMinutesValue(rawDuration) ?: parseHoursToMinutes(rawHours)
                MediaType.MUSIC -> parseMusicDurationToSeconds(rawDuration)
                MediaType.GAME -> parseHoursToMinutes(rawHours) ?: parseMinutesValue(rawDuration)
                else -> null
            }

            val parsedCurrentTimeSeconds = (if (currentTimeSecondsIdx in cols.indices) {
                cols[currentTimeSecondsIdx].trim().toIntOrNull()?.takeIf { it > 0 }
            } else null) ?: if (currentTimeIdx in cols.indices) {
                val rawWatch = cols[currentTimeIdx].trim()
                if (rawWatch.contains(':')) {
                    parseMusicDurationToSeconds(rawWatch)
                } else {
                    rawWatch.toIntOrNull()?.takeIf { it > 0 }?.let { it * 60 }
                }
            } else null
            val parsedCurrentTime = parsedCurrentTimeSeconds?.let { (it / 60).takeIf { mins -> mins > 0 } }
            val creator = if (creatorIdx in cols.indices) cols[creatorIdx].trim().takeIf { it.isNotBlank() } else null
            val albumName = if (albumIdx in cols.indices) cols[albumIdx].trim().takeIf { it.isNotBlank() } else null
            val trackNumber = if (trackNumberIdx in cols.indices) cols[trackNumberIdx].toIntOrNull() else null
            val musicAlbumId = if (musicAlbumIdIdx in cols.indices) cols[musicAlbumIdIdx].trim().takeIf { it.isNotBlank() } else null
            val gamePlatforms = if (platformsIdx in cols.indices) {
                cols[platformsIdx].split(',').map { it.trim() }.filter { it.isNotBlank() }.joinToString(", ").takeIf { it.isNotBlank() }
            } else null
            val originalLanguage = if (originalLanguageIdx in cols.indices) {
                cols[originalLanguageIdx].trim().takeIf { it.isNotBlank() }?.let { rawLang ->
                    OriginalLanguageRegistry.normalizeToIso6391(rawLang) ?: rawLang
                }
            } else null
            val priority = if (priorityIdx in cols.indices && cols[priorityIdx].isNotBlank()) {
                Priority.fromString(cols[priorityIdx].trim())
            } else Priority.MEDIUM
            val startDate = if (startDateIdx in cols.indices) DateFormats.parseDateOnly(cols[startDateIdx]) else null
            val finishDate = if (finishDateIdx in cols.indices) DateFormats.parseDateOnly(cols[finishDateIdx]) else null
            val releaseDate = if (releaseDateIdx in cols.indices) DateFormats.parseFlexibleDateOnly(cols[releaseDateIdx]) else null
            val alternateTitle = if (alternateTitleIdx in cols.indices) cols[alternateTitleIdx].trim().takeIf { it.isNotBlank() } else null
            val coverUrl = if (coverUrlIdx in cols.indices) cols[coverUrlIdx].trim().takeIf { it.isNotBlank() } else null

            val entry = MediaEntry(
                title = title,
                alternateTitle = alternateTitle,
                mediaType = mediaType,
                customCategory = customCategory,
                subCategory = subCategory,
                status = status,
                score = score,
                externalScore = externalScore,
                externalScoreSource = if (externalScore != null) (externalScoreSource ?: foreignSource) else null,
                currentEpisodes = currentEp,
                totalEpisodes = totalEp,
                totalSeasons = totalSeasons,
                currentVolumes = currentVol,
                totalVolumes = totalVol,
                currentChapters = currentCh,
                totalChapters = totalCh,
                currentPages = currentPages,
                totalPages = totalPages,
                trackingUnit = resolvedTrackingUnit,
                gamePlatforms = gamePlatforms,
                gameProgressPercent = gameProgressPercent,
                customUnitLabel = if (mediaType == MediaType.SOFTWARE) MediaEntry.SOFTWARE_HOURS_LABEL else null,
                customUnitCurrent = if (mediaType == MediaType.SOFTWARE) softwareHoursUsed else 0.0,
                customUnitTotal = if (mediaType == MediaType.SOFTWARE) softwareTotalHours else 0.0,
                description = finalDesc,
                userComments = finalUserComments,
                tags = tags,
                priority = priority,
                isFavorite = isFavorite,
                isAdult = isAdult,
                originalLanguage = originalLanguage,
                coverImageUri = coverUrl,
                startDate = startDate,
                finishDate = finishDate,
                airedStartDate = releaseDate,
                externalId = foreignId,
                externalSource = foreignSource,
                rewatchCount = rewatchCount,
                isRewatching = isRewatching,
                episodeLengthMinutes = resolvedEpisodeLengthMinutes,
                currentTimeMinutes = parsedCurrentTime,
                currentTimeSeconds = parsedCurrentTimeSeconds,
                durationMinutes = resolvedDurationMinutes,
                creator = creator,
                movieSeriesName = albumName,
                movieSeriesNumber = trackNumber,
                musicAlbumId = musicAlbumId
            )
            entries.add(if (entry.mediaType == MediaType.SOFTWARE) entry.normalizeSoftwareHours() else entry)
        }

        return JsonImportResult(entries = entries, errors = errors)
    }
}
