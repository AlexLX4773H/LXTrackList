package com.lx.tracklist.data.local

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class CoverImageDownloaderTest {

    @Test
    fun `detectImageFormat recognizes jpeg png gif webp and avif magic bytes`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00)
        assertEquals(DetectedImageFormat("jpg", "image/jpeg"), CoverImageDownloader.detectImageFormat(jpeg))

        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00
        )
        assertEquals(DetectedImageFormat("png", "image/png"), CoverImageDownloader.detectImageFormat(png))

        assertEquals(
            DetectedImageFormat("gif", "image/gif"),
            CoverImageDownloader.detectImageFormat("GIF87a....".toByteArray(Charsets.US_ASCII))
        )
        assertEquals(
            DetectedImageFormat("gif", "image/gif"),
            CoverImageDownloader.detectImageFormat("GIF89a....".toByteArray(Charsets.US_ASCII))
        )

        val webp = "RIFF".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x24, 0x00, 0x00, 0x00) +
            "WEBP".toByteArray(Charsets.US_ASCII)
        assertEquals(DetectedImageFormat("webp", "image/webp"), CoverImageDownloader.detectImageFormat(webp))

        val avifMajor = ftypBox(majorBrand = "avif", compatibleBrands = listOf("mif1"))
        assertEquals(DetectedImageFormat("avif", "image/avif"), CoverImageDownloader.detectImageFormat(avifMajor))

        val avisMajor = ftypBox(majorBrand = "avis", compatibleBrands = emptyList())
        assertEquals(DetectedImageFormat("avif", "image/avif"), CoverImageDownloader.detectImageFormat(avisMajor))

        val avifCompatible = ftypBox(majorBrand = "mif1", compatibleBrands = listOf("mif1", "miaf", "avif"))
        assertEquals(DetectedImageFormat("avif", "image/avif"), CoverImageDownloader.detectImageFormat(avifCompatible))
    }

    @Test
    fun `detectImageFormat handles extended ftyp size and rejects non-matching or truncated data`() {
        val largeAvif = byteArrayOf(0x00, 0x00, 0x00, 0x01) +
            "ftyp".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x20) +
            "mif1".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x00, 0x00, 0x00, 0x00) +
            "avif".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x00, 0x00, 0x00, 0x00)
        assertEquals(DetectedImageFormat("avif", "image/avif"), CoverImageDownloader.detectImageFormat(largeAvif))

        val heic = ftypBox(majorBrand = "heic", compatibleBrands = listOf("mif1", "heic"))
        assertNull(CoverImageDownloader.detectImageFormat(heic))

        val html = "<!DOCTYPE html>".toByteArray(Charsets.US_ASCII)
        assertNull(CoverImageDownloader.detectImageFormat(html))

        assertNull(CoverImageDownloader.detectImageFormat(byteArrayOf()))
        assertNull(CoverImageDownloader.detectImageFormat(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))

        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertNull(CoverImageDownloader.detectImageFormat(png, length = 7))
    }

    @Test
    fun `sanitizeCoverFileBaseName strips illegal chars collapses spaces caps length and falls back`() {
        assertEquals(
            "Spider-Man No Way Home",
            CoverImageDownloader.sanitizeCoverFileBaseName("Spider-Man: No Way Home")
        )
        assertEquals(
            "Fate stay night Heaven's Feel",
            CoverImageDownloader.sanitizeCoverFileBaseName("  Fate/stay night: \"Heaven's Feel\"...\t ")
        )
        assertEquals(
            "a b c",
            CoverImageDownloader.sanitizeCoverFileBaseName("a\\b\u0000c")
        )
        assertEquals(
            CoverImageDownloader.FALLBACK_COVER_FILE_NAME,
            CoverImageDownloader.sanitizeCoverFileBaseName(null)
        )
        assertEquals(
            CoverImageDownloader.FALLBACK_COVER_FILE_NAME,
            CoverImageDownloader.sanitizeCoverFileBaseName("   ")
        )
        assertEquals(
            CoverImageDownloader.FALLBACK_COVER_FILE_NAME,
            CoverImageDownloader.sanitizeCoverFileBaseName("///:*?\"<>|...")
        )

        val longTitle = "A".repeat(120)
        val capped = CoverImageDownloader.sanitizeCoverFileBaseName(longTitle)
        assertEquals(CoverImageDownloader.MAX_COVER_BASE_NAME_CHARS, capped.length)

        val emojiTitle = "\uD83C\uDFAC".repeat(60)
        val cappedEmoji = CoverImageDownloader.sanitizeCoverFileBaseName(emojiTitle)
        assertTrue(cappedEmoji.length <= CoverImageDownloader.MAX_COVER_BASE_NAME_CHARS)
        assertTrue(cappedEmoji.toByteArray(Charsets.UTF_8).size <= CoverImageDownloader.MAX_COVER_BASE_NAME_UTF8_BYTES)
        assertTrue("Expected even UTF-16 length without split surrogate", cappedEmoji.length % 2 == 0)

        val cjkTitle = "進".repeat(100)
        val cappedCjk = CoverImageDownloader.sanitizeCoverFileBaseName(cjkTitle)
        assertEquals(60, cappedCjk.length)
        assertEquals(180, cappedCjk.toByteArray(Charsets.UTF_8).size)
    }

    @Test
    fun `resolveUniqueFileName avoids overwriting existing files`() {
        val empty = emptySet<String>()
        assertEquals(
            "Elden Ring.jpg",
            CoverImageDownloader.resolveUniqueFileName("Elden Ring", ".JPG") { it in empty }
        )

        val existing = setOf("Elden Ring.jpg", "Elden Ring (2).jpg", "Elden Ring (3).jpg")
        assertEquals(
            "Elden Ring (4).jpg",
            CoverImageDownloader.resolveUniqueFileName("Elden Ring", "jpg") { it in existing }
        )

        assertEquals(
            "Elden Ring-12345.png",
            CoverImageDownloader.resolveUniqueFileName("Elden Ring", "png", fallbackSuffix = "12345") { true }
        )

        assertEquals(
            "${CoverImageDownloader.FALLBACK_COVER_FILE_NAME}.webp",
            CoverImageDownloader.resolveUniqueFileName("", "webp") { false }
        )
    }

    @Test
    fun `classifyCoverSource and extractLocalFilePath support all cover URI formats`() {
        assertEquals(
            CoverImageSource.Http("https://example.com/a.jpg"),
            CoverImageDownloader.classifyCoverSource("  https://example.com/a.jpg  ")
        )
        assertEquals(
            CoverImageSource.Http("http://example.com/a.jpg"),
            CoverImageDownloader.classifyCoverSource("http://example.com/a.jpg")
        )
        assertEquals(
            CoverImageSource.DataUri("data:image/png;base64,iVBOR"),
            CoverImageDownloader.classifyCoverSource("data:image/png;base64,iVBOR")
        )
        assertEquals(
            CoverImageSource.Content("content://media/external/images/media/42"),
            CoverImageDownloader.classifyCoverSource("content://media/external/images/media/42")
        )
        assertEquals(
            CoverImageSource.LocalFile("/storage/emulated/0/My Cover.jpg"),
            CoverImageDownloader.classifyCoverSource("file:///storage/emulated/0/My%20Cover.jpg?cache=1#top")
        )
        assertEquals(
            CoverImageSource.LocalFile("/tmp/poster+1.png"),
            CoverImageDownloader.classifyCoverSource("file://localhost/tmp/poster+1.png")
        )
        assertEquals(
            CoverImageSource.LocalFile("/sdcard/cover.webp"),
            CoverImageDownloader.classifyCoverSource("/sdcard/cover.webp")
        )
        assertEquals(
            CoverImageSource.LocalFile("C:\\covers\\cover.png"),
            CoverImageDownloader.classifyCoverSource("C:\\covers\\cover.png")
        )
        assertEquals(CoverImageSource.Unsupported, CoverImageDownloader.classifyCoverSource("ftp://host/a.jpg"))
        assertEquals(CoverImageSource.Unsupported, CoverImageDownloader.classifyCoverSource("   "))
    }

    @Test
    fun `decodeDataImageUri decodes base64 and percent-encoded payloads and rejects invalid data`() {
        val original = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val b64 = Base64.getEncoder().encodeToString(original)
        val wrapped = "data:image/png;charset=utf-8;base64,${b64.take(4)}\n${b64.drop(4)}"
        assertArrayEquals(original, CoverImageDownloader.decodeDataImageUri(wrapped))

        val rawPercent = "data:image/gif,GIF89a+%21"
        assertArrayEquals("GIF89a+!".toByteArray(Charsets.US_ASCII), CoverImageDownloader.decodeDataImageUri(rawPercent))

        assertNull(CoverImageDownloader.decodeDataImageUri("data:text/plain;base64,SGVsbG8="))
        assertNull(CoverImageDownloader.decodeDataImageUri("data:image/png;base64,"))
        assertNull(CoverImageDownloader.decodeDataImageUri("data:image/png;base64"))
        assertNull(CoverImageDownloader.decodeDataImageUri("data:image/png;base64,%%%invalid%%%"))
    }

    private fun ftypBox(majorBrand: String, compatibleBrands: List<String>): ByteArray {
        val size = 16 + compatibleBrands.size * 4
        val sizeBytes = byteArrayOf(
            ((size shr 24) and 0xFF).toByte(),
            ((size shr 16) and 0xFF).toByte(),
            ((size shr 8) and 0xFF).toByte(),
            (size and 0xFF).toByte()
        )
        val minorVersion = byteArrayOf(0, 0, 0, 0)
        var out = sizeBytes + "ftyp".toByteArray(Charsets.US_ASCII) +
            majorBrand.toByteArray(Charsets.US_ASCII) + minorVersion
        compatibleBrands.forEach { brand ->
            out += brand.toByteArray(Charsets.US_ASCII)
        }
        return out
    }
}
