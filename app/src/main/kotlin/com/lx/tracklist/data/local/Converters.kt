package com.lx.tracklist.data.local

import androidx.room.TypeConverter
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.Priority
import com.lx.tracklist.data.model.TrackingUnit

class Converters {
    private fun logFallback(message: String) {
        try {
            android.util.Log.w("Converters", message)
        } catch (_: Throwable) {}
    }

    @TypeConverter
    fun fromMediaType(value: MediaType?): String? = value?.name

    @TypeConverter
    fun toMediaType(value: String?): MediaType? {
        if (value == null) return null
        return MediaType.fromStringOrNull(value) ?: run {
            logFallback("Unknown stored MediaType '$value'; falling back to ANIME")
            MediaType.ANIME
        }
    }

    @TypeConverter
    fun fromMediaStatus(value: MediaStatus?): String? = value?.name

    @TypeConverter
    fun toMediaStatus(value: String?): MediaStatus? {
        if (value == null) return null
        return MediaStatus.fromStringOrNull(value) ?: run {
            logFallback("Unknown stored MediaStatus '$value'; falling back to WATCHING")
            MediaStatus.WATCHING
        }
    }

    @TypeConverter
    fun fromTrackingUnit(value: TrackingUnit?): String? = value?.name

    @TypeConverter
    fun toTrackingUnit(value: String?): TrackingUnit? = value?.let { TrackingUnit.fromString(it) }

    @TypeConverter
    fun fromPriority(value: Priority?): String? = value?.name

    @TypeConverter
    fun toPriority(value: String?): Priority? = value?.let { Priority.fromString(it) }
}
