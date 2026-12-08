package com.lx.tracklist.ui.settings

import com.lx.tracklist.data.model.UserProfile
import kotlin.math.roundToInt

/** Ordering rules behind Settings → Profile Order, kept free of Compose so they can be unit-tested. */
object ProfileOrdering {

    /** [items] with the element at [from] moved to [to]; unchanged when either index is out of range. */
    fun <T> moved(items: List<T>, from: Int, to: Int): List<T> {
        if (from == to || from !in items.indices || to !in items.indices) return items
        val result = items.toMutableList()
        result.add(to, result.removeAt(from))
        return result
    }

    /**
     * Where a row dragged by [dragOffsetPx] from [currentIndex] lands, when rows are [stepPx] apart
     * (row height plus spacing). A row moves one slot once it is dragged past half a step.
     */
    fun dragTargetIndex(currentIndex: Int, dragOffsetPx: Float, stepPx: Float, lastIndex: Int): Int {
        if (stepPx <= 0f || lastIndex < 0) return currentIndex.coerceAtLeast(0)
        val slots = (dragOffsetPx / stepPx).roundToInt()
        return (currentIndex + slots).coerceIn(0, lastIndex)
    }

    /** True when [profiles] are in creation order (by id), the order before any reordering. */
    fun isCreationOrder(profiles: List<UserProfile>): Boolean =
        profiles.zipWithNext().all { (a, b) -> a.id < b.id }

    /** Ids of [profiles] in creation order, for Reset to Creation Order. */
    fun creationOrderIds(profiles: List<UserProfile>): List<Long> = profiles.map { it.id }.sorted()
}

/** Subtitle of the Settings → Profile Order row: the profile names in their current order. */
internal fun profileOrderSubtitle(profiles: List<UserProfile>): String =
    if (profiles.size < 2) {
        "Set the order of profiles in Switch Profile"
    } else {
        profiles.joinToString(" • ") { it.name }
    }
