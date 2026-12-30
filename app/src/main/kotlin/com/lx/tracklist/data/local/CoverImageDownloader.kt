package com.lx.tracklist.data.local

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Base64
import java.util.Locale

internal data class DetectedImageFormat(
    val extension: String,
    val mimeType: String
)

internal sealed class CoverImageSource {
    data class Http(val url: String) : CoverImageSource()
    data class DataUri(val uri: String) : CoverImageSource()
    data class Content(val uri: String) : CoverImageSource()
    data class LocalFile(val path: String) : CoverImageSource()
    data object Unsupported : CoverImageSource()
}

data class SavedCoverResult(
    val fileName: String,
    val displayLocation: String,
    val mimeType: String
)

/**
 * Downloads and saves a cover image's original bytes into `Pictures/LXTrackList` without
 * re-encoding. HTTP/HTTPS URLs read from Coil's disk cache first and fall back to executing
 * a request through the app's DoH-enabled Coil [coil.ImageLoader].
 */
object CoverImageDownloader {

    internal const val COVER_DOWNLOAD_DIR_NAME = "LXTrackList"
    internal const val FALLBACK_COVER_FILE_NAME = "LXTrackList_cover"
    internal const val MAX_COVER_BASE_NAME_CHARS = 80
    internal const val MAX_COVER_BASE_NAME_UTF8_BYTES = 180
    internal const val IMAGE_HEADER_SNIFF_BYTES = 256
    internal const val DISPLAY_FOLDER_PATH = "Pictures/$COVER_DOWNLOAD_DIR_NAME"

    private const val MIN_FETCH_DECODE_SIDE_PX = 64

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    private val GIF87A_SIGNATURE = "GIF87a".toByteArray(Charsets.US_ASCII)
    private val GIF89A_SIGNATURE = "GIF89a".toByteArray(Charsets.US_ASCII)
    private val RIFF_SIGNATURE = "RIFF".toByteArray(Charsets.US_ASCII)
    private val WEBP_SIGNATURE = "WEBP".toByteArray(Charsets.US_ASCII)
    private val FTYP_SIGNATURE = "ftyp".toByteArray(Charsets.US_ASCII)
    private val AVIF_BRANDS = setOf("avif", "avis")
    private val WINDOWS_DRIVE_PATH = Regex("""^[A-Za-z]:\\""")

    /**
     * Saves the original bytes for [coverUri] to `Pictures/LXTrackList`, deriving the file name
     * from [entryTitle] and the extension/MIME type from the image's magic bytes.
     */
    suspend fun saveCoverImage(
        context: Context,
        coverUri: String,
        entryTitle: String?
    ): Result<SavedCoverResult> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val cleanUri = coverUri.trim()
        if (cleanUri.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("No image URL available"))
        }

        val baseName = sanitizeCoverFileBaseName(entryTitle)
        try {
            val saved = when (val source = classifyCoverSource(cleanUri)) {
                is CoverImageSource.Http -> saveFromHttp(appContext, source.url, baseName)
                is CoverImageSource.DataUri -> saveFromDataUri(appContext, source.uri, baseName)
                is CoverImageSource.Content -> saveFromContentUri(appContext, source.uri, baseName)
                is CoverImageSource.LocalFile -> saveFromLocalFile(appContext, source.path, baseName)
                CoverImageSource.Unsupported -> {
                    throw IllegalArgumentException("Unsupported image source")
                }
            }
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    internal fun classifyCoverSource(rawUri: String?): CoverImageSource {
        val clean = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return CoverImageSource.Unsupported
        return when {
            clean.startsWith("http://", ignoreCase = true) ||
                clean.startsWith("https://", ignoreCase = true) -> CoverImageSource.Http(clean)
            clean.startsWith("data:image/", ignoreCase = true) -> CoverImageSource.DataUri(clean)
            clean.startsWith("content://", ignoreCase = true) -> CoverImageSource.Content(clean)
            clean.startsWith("file:", ignoreCase = true) -> {
                val path = extractLocalFilePath(clean)
                if (path.isNotBlank()) CoverImageSource.LocalFile(path) else CoverImageSource.Unsupported
            }
            !clean.contains("://") && (clean.startsWith("/") || WINDOWS_DRIVE_PATH.containsMatchIn(clean)) -> {
                CoverImageSource.LocalFile(clean)
            }
            else -> CoverImageSource.Unsupported
        }
    }

    internal fun extractLocalFilePath(fileUri: String): String {
        val withoutSuffix = fileUri.substringBefore('#').substringBefore('?')
        val rawPath = when {
            withoutSuffix.startsWith("file://", ignoreCase = true) -> {
                val afterScheme = withoutSuffix.substring(7)
                if (afterScheme.startsWith("localhost/", ignoreCase = true)) {
                    afterScheme.substring(9)
                } else {
                    afterScheme
                }
            }
            withoutSuffix.startsWith("file:", ignoreCase = true) -> withoutSuffix.substring(5)
            else -> withoutSuffix
        }
        return percentDecodeBytes(rawPath).toString(Charsets.UTF_8)
    }

    /**
     * Decodes a `data:image/...` URI (base64 or raw percent-encoded) into its original bytes,
     * returning null if malformed or empty.
     */
    internal fun decodeDataImageUri(rawUri: String): ByteArray? {
        val clean = rawUri.trim()
        if (!clean.startsWith("data:image/", ignoreCase = true)) return null
        val commaIndex = clean.indexOf(',')
        if (commaIndex <= 0 || commaIndex == clean.lastIndex) return null

        val metadata = clean.substring(5, commaIndex)
        val payload = clean.substring(commaIndex + 1)
        val isBase64 = metadata
            .split(';')
            .drop(1)
            .any { it.trim().equals("base64", ignoreCase = true) }

        val decoded = if (isBase64) {
            if (!isValidBase64MimePayload(payload)) return null
            try {
                Base64.getMimeDecoder().decode(payload)
            } catch (_: IllegalArgumentException) {
                return null
            }
        } else {
            percentDecodeBytes(payload)
        }
        return decoded.takeIf { it.isNotEmpty() }
    }

    private fun isValidBase64MimePayload(payload: String): Boolean {
        for (ch in payload) {
            val valid = ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' ||
                ch == '+' || ch == '/' || ch == '=' ||
                ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n'
            if (!valid) return false
        }
        return true
    }

    /**
     * Detects JPEG, PNG, WebP, GIF, or AVIF purely from file header magic bytes.
     * Returns null when the bytes are truncated or not one of the supported formats.
     */
    internal fun detectImageFormat(
        header: ByteArray,
        length: Int = header.size
    ): DetectedImageFormat? {
        val len = length.coerceIn(0, header.size)
        if (len >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) {
            return DetectedImageFormat(extension = "jpg", mimeType = "image/jpeg")
        }
        if (matchesAt(header, len, 0, PNG_SIGNATURE)) {
            return DetectedImageFormat(extension = "png", mimeType = "image/png")
        }
        if (matchesAt(header, len, 0, GIF87A_SIGNATURE) || matchesAt(header, len, 0, GIF89A_SIGNATURE)) {
            return DetectedImageFormat(extension = "gif", mimeType = "image/gif")
        }
        if (len >= 12 &&
            matchesAt(header, len, 0, RIFF_SIGNATURE) &&
            matchesAt(header, len, 8, WEBP_SIGNATURE)
        ) {
            return DetectedImageFormat(extension = "webp", mimeType = "image/webp")
        }
        if (isAvifHeader(header, len)) {
            return DetectedImageFormat(extension = "avif", mimeType = "image/avif")
        }
        return null
    }

    private fun isAvifHeader(header: ByteArray, len: Int): Boolean {
        if (len < 12 || !matchesAt(header, len, 4, FTYP_SIGNATURE)) return false
        val rawBoxSize = readUInt32Be(header, 0)
        val majorBrandOffset: Int
        val compatibleOffset: Int
        val boxEndLong: Long
        if (rawBoxSize == 1L) {
            if (len < 24) return false
            val largeSize = readUInt64Be(header, 8)
            if (largeSize in 1L..23L) return false
            majorBrandOffset = 16
            compatibleOffset = 24
            boxEndLong = if (largeSize == 0L) len.toLong() else largeSize
        } else {
            if (rawBoxSize in 1L..11L) return false
            majorBrandOffset = 8
            compatibleOffset = 16
            boxEndLong = if (rawBoxSize == 0L) len.toLong() else rawBoxSize
        }

        if (majorBrandOffset + 4 <= len && readAscii4(header, majorBrandOffset) in AVIF_BRANDS) {
            return true
        }
        val boxEnd = minOf(len.toLong(), boxEndLong).toInt()
        var offset = compatibleOffset
        while (offset + 4 <= boxEnd) {
            if (readAscii4(header, offset) in AVIF_BRANDS) {
                return true
            }
            offset += 4
        }
        return false
    }

    /**
     * Converts an entry title into a filesystem-safe base name (no extension), capped in both
     * character count and UTF-8 byte length, with [FALLBACK_COVER_FILE_NAME] when empty.
     */
    internal fun sanitizeCoverFileBaseName(
        rawTitle: String?,
        maxChars: Int = MAX_COVER_BASE_NAME_CHARS,
        maxUtf8Bytes: Int = MAX_COVER_BASE_NAME_UTF8_BYTES
    ): String {
        if (rawTitle.isNullOrBlank()) return FALLBACK_COVER_FILE_NAME
        val replaced = buildString(rawTitle.length) {
            for (ch in rawTitle) {
                val illegal = ch.code <= 0x1F || ch.code == 0x7F || ch in "\\/:*?\"<>|"
                append(if (illegal) ' ' else ch)
            }
        }
        val collapsed = replaced
            .replace(Regex("""\s+"""), " ")
            .trim { it == ' ' || it == '.' }
        if (collapsed.isEmpty()) return FALLBACK_COVER_FILE_NAME

        val capped = truncateByCodePoints(collapsed, maxChars = maxChars, maxUtf8Bytes = maxUtf8Bytes)
            .trim { it == ' ' || it == '.' }
        return capped.ifEmpty { FALLBACK_COVER_FILE_NAME }
    }

    /**
     * Picks a non-colliding file name (`Title.ext`, `Title (2).ext`, ...) using [exists].
     */
    internal fun resolveUniqueFileName(
        baseName: String,
        extension: String,
        fallbackSuffix: String = System.currentTimeMillis().toString(),
        exists: (String) -> Boolean
    ): String {
        val cleanBase = baseName.ifBlank { FALLBACK_COVER_FILE_NAME }
        val cleanExt = extension.trimStart('.').lowercase(Locale.ROOT)
        val initial = "$cleanBase.$cleanExt"
        if (!exists(initial)) return initial

        for (index in 2..999) {
            val candidate = "$cleanBase ($index).$cleanExt"
            if (!exists(candidate)) return candidate
        }
        return "$cleanBase-$fallbackSuffix.$cleanExt"
    }

    @OptIn(ExperimentalCoilApi::class)
    private suspend fun saveFromHttp(
        context: Context,
        url: String,
        baseName: String
    ): SavedCoverResult {
        val imageLoader = Coil.imageLoader(context)
        val cachedSnapshot = imageLoader.diskCache?.openSnapshot(url)
        if (cachedSnapshot != null) {
            return cachedSnapshot.use { snapshot ->
                FileInputStream(snapshot.data.toFile()).use { input ->
                    saveStream(context, input, baseName)
                }
            }
        }

        // Not cached on disk yet: fetch via the app-wide Coil loader so DoH and custom headers apply.
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(MIN_FETCH_DECODE_SIDE_PX, MIN_FETCH_DECODE_SIDE_PX)
            .precision(Precision.INEXACT)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()

        val result = imageLoader.execute(request)
        if (result is ErrorResult) {
            val cause = result.throwable
            if (cause is CancellationException) throw cause
            throw IOException(cause.message ?: "Failed to download image", cause)
        }
        val success = result as? SuccessResult
            ?: throw IOException("Failed to download image")

        val diskCache = imageLoader.diskCache
        val snapshot = success.diskCacheKey?.let { diskCache?.openSnapshot(it) }
            ?: diskCache?.openSnapshot(url)
            ?: throw IOException("Downloaded image could not be read from cache")

        return snapshot.use { snap ->
            FileInputStream(snap.data.toFile()).use { input ->
                saveStream(context, input, baseName)
            }
        }
    }

    private fun saveFromDataUri(
        context: Context,
        uri: String,
        baseName: String
    ): SavedCoverResult {
        val bytes = decodeDataImageUri(uri)
            ?: throw IOException("Invalid embedded image data")
        return ByteArrayInputStream(bytes).use { input ->
            saveStream(context, input, baseName)
        }
    }

    private fun saveFromContentUri(
        context: Context,
        uriString: String,
        baseName: String
    ): SavedCoverResult {
        val uri = Uri.parse(uriString)
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open image source")
        return stream.use { input ->
            saveStream(context, input, baseName)
        }
    }

    private fun saveFromLocalFile(
        context: Context,
        path: String,
        baseName: String
    ): SavedCoverResult {
        val file = File(path)
        if (!file.exists() || !file.isFile) {
            throw IOException("Image file not found")
        }
        return FileInputStream(file).use { input ->
            saveStream(context, input, baseName)
        }
    }

    private fun saveStream(
        context: Context,
        input: InputStream,
        baseName: String
    ): SavedCoverResult {
        val header = readHeaderPrefix(input, IMAGE_HEADER_SNIFF_BYTES)
        if (header.isEmpty()) {
            throw IOException("Image is empty")
        }
        val format = detectImageFormat(header)
            ?: throw IOException("Unsupported or unrecognized image format")

        val fileName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(context, baseName, format) { output ->
                writePrefixAndStream(header, input, output)
            }
        } else {
            saveToLegacyPicturesDir(context, baseName, format) { output ->
                writePrefixAndStream(header, input, output)
            }
        }
        return SavedCoverResult(
            fileName = fileName,
            displayLocation = "$DISPLAY_FOLDER_PATH/$fileName",
            mimeType = format.mimeType
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveViaMediaStore(
        context: Context,
        baseName: String,
        format: DetectedImageFormat,
        writeBytes: (OutputStream) -> Unit
    ): String {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = "${Environment.DIRECTORY_PICTURES}/$COVER_DOWNLOAD_DIR_NAME/"
        val existingNames = queryExistingDisplayNames(resolver, collection, relativePath)
        val fileName = resolveUniqueFileName(baseName, format.extension) { it in existingNames }

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val insertedUri = resolver.insert(collection, values)
            ?: throw IOException("Could not create MediaStore entry")

        try {
            val outputStream = resolver.openOutputStream(insertedUri)
                ?: throw IOException("Could not open output stream")
            outputStream.use(writeBytes)

            val doneValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            val updated = resolver.update(insertedUri, doneValues, null, null)
            if (updated <= 0) {
                throw IOException("Could not finalize saved image")
            }
        } catch (t: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw t
        }

        // MediaStore may still adjust DISPLAY_NAME on concurrent inserts; read back the stored name.
        val storedName = runCatching {
            resolver.query(
                insertedUri,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

        return storedName?.takeIf { it.isNotBlank() } ?: fileName
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun queryExistingDisplayNames(
        resolver: android.content.ContentResolver,
        collection: Uri,
        relativePath: String
    ): Set<String> {
        val withoutSlash = relativePath.trimEnd('/')
        val names = mutableSetOf<String>()
        runCatching {
            resolver.query(
                collection,
                arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
                "${MediaStore.Images.Media.RELATIVE_PATH} = ? OR ${MediaStore.Images.Media.RELATIVE_PATH} = ?",
                arrayOf(relativePath, withoutSlash),
                null
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                while (nameCol >= 0 && cursor.moveToNext()) {
                    cursor.getString(nameCol)?.let(names::add)
                }
            }
        }
        return names
    }

    @Suppress("DEPRECATION")
    private fun saveToLegacyPicturesDir(
        context: Context,
        baseName: String,
        format: DetectedImageFormat,
        writeBytes: (OutputStream) -> Unit
    ): String {
        val picturesRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val targetDir = File(picturesRoot, COVER_DOWNLOAD_DIR_NAME)
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw IOException("Could not create $DISPLAY_FOLDER_PATH folder")
        }

        val targetFile = reserveUniqueFile(targetDir, baseName, format.extension)
        try {
            FileOutputStream(targetFile).use(writeBytes)
        } catch (t: Throwable) {
            runCatching { targetFile.delete() }
            throw t
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(targetFile.absolutePath),
            arrayOf(format.mimeType),
            null
        )
        return targetFile.name
    }

    private fun reserveUniqueFile(dir: File, baseName: String, extension: String): File {
        repeat(20) { attempt ->
            val candidateName = resolveUniqueFileName(
                baseName = baseName,
                extension = extension,
                fallbackSuffix = "${System.currentTimeMillis()}_$attempt"
            ) { name -> File(dir, name).exists() }
            val file = File(dir, candidateName)
            if (file.createNewFile()) {
                return file
            }
        }
        throw IOException("Could not allocate a unique file name")
    }

    private fun readHeaderPrefix(input: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val count = input.read(buffer, total, maxBytes - total)
            if (count == -1) break
            total += count
        }
        return if (total == buffer.size) buffer else buffer.copyOf(total)
    }

    private fun writePrefixAndStream(prefix: ByteArray, remaining: InputStream, output: OutputStream) {
        output.write(prefix)
        remaining.copyTo(output)
        output.flush()
    }

    private fun matchesAt(data: ByteArray, len: Int, offset: Int, signature: ByteArray): Boolean {
        if (offset < 0 || offset + signature.size > len) return false
        for (i in signature.indices) {
            if (data[offset + i] != signature[i]) return false
        }
        return true
    }

    private fun readAscii4(data: ByteArray, offset: Int): String =
        String(data, offset, 4, Charsets.US_ASCII)

    private fun readUInt32Be(data: ByteArray, offset: Int): Long =
        ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)

    private fun readUInt64Be(data: ByteArray, offset: Int): Long =
        (readUInt32Be(data, offset) shl 32) or readUInt32Be(data, offset + 4)

    private fun truncateByCodePoints(text: String, maxChars: Int, maxUtf8Bytes: Int): String {
        val safeMaxChars = maxChars.coerceAtLeast(1)
        val safeMaxBytes = maxUtf8Bytes.coerceAtLeast(1)
        val out = StringBuilder(minOf(text.length, safeMaxChars))
        var charCount = 0
        var byteCount = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val cpCharLen = Character.charCount(codePoint)
            val cpUtf8Len = when {
                codePoint <= 0x7F -> 1
                codePoint <= 0x7FF -> 2
                codePoint <= 0xFFFF -> 3
                else -> 4
            }
            if (charCount + cpCharLen > safeMaxChars || byteCount + cpUtf8Len > safeMaxBytes) {
                break
            }
            out.appendCodePoint(codePoint)
            charCount += cpCharLen
            byteCount += cpUtf8Len
            index += cpCharLen
        }
        return out.toString()
    }

    private fun percentDecodeBytes(input: String): ByteArray {
        val out = ByteArrayOutputStream(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '%' && i + 2 < input.length) {
                val hi = Character.digit(input[i + 1], 16)
                val lo = Character.digit(input[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            val bytes = if (ch.code <= 0x7F) {
                out.write(ch.code)
                null
            } else {
                val cp = input.codePointAt(i)
                val cpLen = Character.charCount(cp)
                val segment = input.substring(i, i + cpLen).toByteArray(Charsets.UTF_8)
                i += cpLen - 1
                segment
            }
            if (bytes != null) {
                out.write(bytes)
            }
            i++
        }
        return out.toByteArray()
    }
}
