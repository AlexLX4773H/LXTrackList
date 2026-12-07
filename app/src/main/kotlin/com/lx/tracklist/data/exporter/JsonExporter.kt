package com.lx.tracklist.data.exporter

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.lx.tracklist.data.importer.CustomCategoryBackupDto
import com.lx.tracklist.data.importer.SubCategoryBackupDto
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.UserProfile
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.StringWriter
import java.io.Writer

/** A finished backup file body: plain backup JSON, or an [EncryptedBackup] envelope. */
data class ExportedBackup(
    val content: String,
    val isEncrypted: Boolean
)

object JsonExporter {

    const val BACKUP_VERSION: Int = 2
    private const val APP_NAME = "LX Track List"

    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val customCategoryListType = object : TypeToken<List<CustomCategoryBackupDto>>() {}.type
    private val subCategoryListType = object : TypeToken<List<SubCategoryBackupDto>>() {}.type

    fun exportToJson(
        entries: List<MediaEntry>,
        customCategories: List<CustomCategory> = emptyList(),
        subCategories: List<SubCategory> = emptyList(),
        exportedAt: Long = System.currentTimeMillis()
    ): String {
        val writer = StringWriter()
        writeBackupStreaming(entries, customCategories, subCategories, writer, exportedAt)
        return writer.toString()
    }

    fun writeToStream(
        entries: List<MediaEntry>,
        outputStream: OutputStream,
        customCategories: List<CustomCategory> = emptyList(),
        subCategories: List<SubCategory> = emptyList()
    ) {
        OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
            writeBackupStreaming(entries, customCategories, subCategories, writer)
        }
    }

    /**
     * Writes a backup in the [com.lx.tracklist.data.importer.BackupWrapper] layout one entry at a time,
     * calling [onProgress] with the number of entries written so far after each one.
     */
    fun writeBackupStreaming(
        entries: List<MediaEntry>,
        customCategories: List<CustomCategory>,
        subCategories: List<SubCategory>,
        writer: Writer,
        exportedAt: Long = System.currentTimeMillis(),
        onProgress: (written: Int) -> Unit = {}
    ) {
        val json = gson.newJsonWriter(writer)
        json.beginObject()
        json.name("app").value(APP_NAME)
        json.name("version").value(BACKUP_VERSION.toLong())
        json.name("exportedAt").value(exportedAt)
        json.name("totalCount").value(entries.size.toLong())
        json.name("customCategories")
        gson.toJson(customCategories.map { it.toBackupDto() }, customCategoryListType, json)
        json.name("subCategories")
        gson.toJson(subCategories.map { it.toBackupDto() }, subCategoryListType, json)
        json.name("entries")
        json.beginArray()
        entries.forEachIndexed { index, entry ->
            gson.toJson(entry, MediaEntry::class.java, json)
            onProgress(index + 1)
        }
        json.endArray()
        json.endObject()
        json.flush()
    }

    /**
     * Builds the backup for [profile]. When the profile has a passkey the result is encrypted with it,
     * so every export path (manual, Save As, automatic, pre-import snapshot) protects passkey profiles.
     */
    fun exportForProfile(
        entries: List<MediaEntry>,
        customCategories: List<CustomCategory>,
        subCategories: List<SubCategory>,
        profile: UserProfile?,
        exportedAt: Long = System.currentTimeMillis(),
        encryptionIterations: Int = EncryptedBackup.DEFAULT_ITERATIONS,
        onProgress: (written: Int) -> Unit = {}
    ): ExportedBackup {
        val writer = StringWriter()
        writeBackupStreaming(entries, customCategories, subCategories, writer, exportedAt, onProgress)
        val plain = writer.toString()
        val passkey = profile?.passKey?.takeIf { it.isNotBlank() } ?: return ExportedBackup(plain, isEncrypted = false)
        val encrypted = EncryptedBackup.encrypt(
            plainJson = plain,
            passkey = passkey,
            profileName = profile.name,
            exportedAt = exportedAt,
            iterations = encryptionIterations
        )
        return ExportedBackup(encrypted, isEncrypted = true)
    }

    /** The custom categories and sub-categories that [entries] actually use. */
    fun categoriesUsedBy(
        entries: List<MediaEntry>,
        customCategories: List<CustomCategory>,
        subCategories: List<SubCategory>
    ): Pair<List<CustomCategory>, List<SubCategory>> {
        val usedCategories = customCategories.filter { cat ->
            entries.any { it.customCategory.equals(cat.name, ignoreCase = true) }
        }
        val usedSubCategories = subCategories.filter { sub ->
            entries.any { entry ->
                val entryCategoryKey = entry.customCategory?.trim()?.takeIf { it.isNotBlank() }
                    ?: entry.mediaType.name
                entryCategoryKey.equals(sub.categoryKey.trim(), ignoreCase = true) &&
                    entry.subCategory?.trim().equals(sub.name.trim(), ignoreCase = true)
            }
        }
        return usedCategories to usedSubCategories
    }

    private fun CustomCategory.toBackupDto() = CustomCategoryBackupDto(
        name = name,
        mediaType = mediaType?.name,
        isWatchType = isWatchType,
        trackingUnit = trackingUnit.name,
        colorHex = colorHex
    )

    private fun SubCategory.toBackupDto() = SubCategoryBackupDto(
        categoryKey = categoryKey,
        name = name,
        colorHex = colorHex
    )
}
