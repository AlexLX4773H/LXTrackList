package com.lx.tracklist.data.exporter

import com.google.gson.GsonBuilder
import com.lx.tracklist.data.importer.BackupWrapper
import com.lx.tracklist.data.importer.CustomCategoryBackupDto
import com.lx.tracklist.data.importer.SubCategoryBackupDto
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.SubCategory
import java.io.OutputStream
import java.io.OutputStreamWriter

object JsonExporter {

    const val BACKUP_VERSION: Int = 2

    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun exportToJson(
        entries: List<MediaEntry>,
        customCategories: List<CustomCategory> = emptyList(),
        subCategories: List<SubCategory> = emptyList()
    ): String {
        val backup = BackupWrapper(
            app = "LX Track List",
            version = BACKUP_VERSION,
            exportedAt = System.currentTimeMillis(),
            totalCount = entries.size,
            customCategories = customCategories.map { category ->
                CustomCategoryBackupDto(
                    name = category.name,
                    mediaType = category.mediaType?.name,
                    isWatchType = category.isWatchType,
                    trackingUnit = category.trackingUnit.name,
                    colorHex = category.colorHex
                )
            },
            subCategories = subCategories.map { sub ->
                SubCategoryBackupDto(
                    categoryKey = sub.categoryKey,
                    name = sub.name,
                    colorHex = sub.colorHex
                )
            },
            entries = entries
        )
        return gson.toJson(backup)
    }

    fun writeToStream(
        entries: List<MediaEntry>,
        outputStream: OutputStream,
        customCategories: List<CustomCategory> = emptyList(),
        subCategories: List<SubCategory> = emptyList()
    ) {
        val json = exportToJson(entries, customCategories, subCategories)
        OutputStreamWriter(outputStream, "UTF-8").use {
            it.write(json)
            it.flush()
        }
    }
}
