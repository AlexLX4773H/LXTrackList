package com.lx.tracklist.data.exporter

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.lx.tracklist.data.importer.BackupWrapper
import com.lx.tracklist.data.importer.CustomCategoryBackupDto
import com.lx.tracklist.data.importer.JsonImporter
import com.lx.tracklist.data.importer.SubCategoryBackupDto
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.ui.settings.PreparedImport
import com.lx.tracklist.ui.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.StringWriter
import java.nio.file.Files

class EncryptedBackupTest {

    private val fastIterations = 1_000

    private val entries = listOf(
        MediaEntry(
            title = "Frieren: Beyond Journey's End",
            mediaType = MediaType.ANIME,
            status = MediaStatus.COMPLETED,
            score = 10,
            customCategory = "Donghua",
            subCategory = "Cultivation"
        ),
        MediaEntry(
            title = "Project Hail Mary",
            mediaType = MediaType.BOOK,
            status = MediaStatus.WATCHING,
            trackingUnit = TrackingUnit.PAGES,
            currentPages = 210,
            totalPages = 496
        )
    )
    private val customCategories = listOf(
        CustomCategory(name = "Donghua", mediaType = MediaType.ANIME, isWatchType = true, colorHex = "#FF6B6B")
    )
    private val subCategories = listOf(SubCategory(categoryKey = "Donghua", name = "Cultivation", colorHex = "#FFD166"))

    private val plainProfile = UserProfile(id = 1L, name = "Main Profile")
    private val lockedProfile = UserProfile(id = 2L, name = "Kids", passKey = "4821")

    private fun encryptedExport(profile: UserProfile = lockedProfile): ExportedBackup =
        JsonExporter.exportForProfile(
            entries, customCategories, subCategories, profile,
            exportedAt = 1_764_480_000_000L,
            encryptionIterations = fastIterations
        )

    @Test
    fun `encrypt then decrypt with the same passkey returns the original json`() {
        val plain = JsonExporter.exportToJson(entries, customCategories, subCategories)
        val envelopeJson = EncryptedBackup.encrypt(plain, "4821", "Kids", iterations = fastIterations)
        val envelope = EncryptedBackup.readEnvelope(envelopeJson.toByteArray())

        assertNotNull(envelope)
        assertEquals(plain, EncryptedBackup.decrypt(envelope!!, "4821"))
    }

    @Test
    fun `wrong passkey is reported as WrongPasskeyException`() {
        val envelope = EncryptedBackup.readEnvelope(encryptedExport().content.toByteArray())!!
        try {
            EncryptedBackup.decrypt(envelope, "0000")
            fail("Expected WrongPasskeyException")
        } catch (_: WrongPasskeyException) {
        }
    }

    @Test
    fun `altered payload cannot be decrypted`() {
        val envelope = EncryptedBackup.readEnvelope(encryptedExport().content.toByteArray())!!
        val bytes = java.util.Base64.getDecoder().decode(envelope.payload)
        bytes[bytes.size / 2] = (bytes[bytes.size / 2].toInt() xor 0x01).toByte()
        val tampered = envelope.copy(payload = java.util.Base64.getEncoder().encodeToString(bytes))
        try {
            EncryptedBackup.decrypt(tampered, "4821")
            fail("Expected tampered payload to be rejected")
        } catch (_: WrongPasskeyException) {
        }
    }

    @Test
    fun `envelope is detected and hides entry data`() {
        val export = encryptedExport()
        assertTrue(export.isEncrypted)
        assertTrue(EncryptedBackup.isEncryptedBackup(export.content.toByteArray()))
        assertTrue(export.content.trimStart().startsWith("{\n  \"format\": \"lx-encrypted-backup\""))
        assertFalse(export.content.contains("Frieren"))
        assertFalse(export.content.contains("Donghua"))
        assertFalse(export.content.contains("4821"))
        assertTrue(export.content.contains("\"profileName\": \"Kids\""))
    }

    @Test
    fun `plain backups, csv and empty input are not treated as encrypted`() {
        val plain = JsonExporter.exportToJson(entries, customCategories, subCategories)
        assertFalse(EncryptedBackup.isEncryptedBackup(plain.toByteArray()))
        assertFalse(EncryptedBackup.isEncryptedBackup("title,mediaType\nBerserk,MANGA".toByteArray()))
        assertFalse(EncryptedBackup.isEncryptedBackup(ByteArray(0)))
        assertFalse(EncryptedBackup.isEncryptedBackup("{\"format\": \"lx-encrypted-backup\"}".toByteArray()))
    }

    @Test
    fun `profile without passkey exports plain json that imports directly`() {
        val export = encryptedExport(plainProfile)
        assertFalse(export.isEncrypted)
        val parsed = JsonImporter.parseWithReport(ByteArrayInputStream(export.content.toByteArray()))
        assertTrue(parsed.errors.isEmpty())
        assertEquals(entries.map { it.title }, parsed.entries.map { it.title })
    }

    @Test
    fun `encrypted export decrypts back to the same entries and categories`() {
        val export = encryptedExport()
        val envelope = EncryptedBackup.readEnvelope(export.content.toByteArray())!!
        val plain = EncryptedBackup.decrypt(envelope, "4821")
        val parsed = JsonImporter.parseWithReport(ByteArrayInputStream(plain.toByteArray()))

        assertTrue("Unexpected parse errors: ${parsed.errors}", parsed.errors.isEmpty())
        assertEquals(entries.map { it.title }, parsed.entries.map { it.title })
        assertEquals(210, parsed.entries[1].currentPages)
        assertEquals(listOf("Donghua"), parsed.customCategories.map { it.name })
        assertEquals(listOf("Cultivation"), parsed.subCategories.map { it.name })
    }

    @Test
    fun `streamed backup matches the BackupWrapper layout and reports progress per entry`() {
        val exportedAt = 1_764_480_000_000L
        val progress = mutableListOf<Int>()
        val writer = StringWriter()
        JsonExporter.writeBackupStreaming(entries, customCategories, subCategories, writer, exportedAt) { progress.add(it) }

        val legacy = Gson().toJson(
            BackupWrapper(
                app = "LX Track List",
                version = JsonExporter.BACKUP_VERSION,
                exportedAt = exportedAt,
                totalCount = entries.size,
                customCategories = customCategories.map {
                    CustomCategoryBackupDto(it.name, it.mediaType?.name, it.isWatchType, it.trackingUnit.name, it.colorHex)
                },
                subCategories = subCategories.map { SubCategoryBackupDto(it.categoryKey, it.name, it.colorHex) },
                entries = entries
            )
        )
        assertEquals(JsonParser.parseString(legacy), JsonParser.parseString(writer.toString()))
        assertEquals(listOf(1, 2), progress)
    }

    @Test
    fun `importing an encrypted file asks for the passkey`() {
        val dir = Files.createTempDirectory("encrypted_import_test").toFile()
        try {
            val file = java.io.File(dir, "LX_Track_List_Backup_Encrypted.json")
            file.writeText(encryptedExport().content)
            val prepared = SettingsViewModel.prepareImportFromFile(file, file.name, importAsFavorites = false)
            assertTrue(prepared is PreparedImport.Encrypted)
            assertEquals("Kids", (prepared as PreparedImport.Encrypted).envelope.profileName)
        } finally {
            dir.deleteRecursively()
        }
    }
}
