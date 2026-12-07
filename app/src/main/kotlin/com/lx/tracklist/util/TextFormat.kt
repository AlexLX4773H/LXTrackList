package com.lx.tracklist.util

import java.text.NumberFormat
import java.util.Locale

/** Formats a count with singular [one] when [count] == 1, otherwise [many]. */
fun plural(count: Int, one: String, many: String = "${one}s"): String =
    "$count ${if (count == 1) one else many}"

/** Formats an integer using locale-aware grouping separators. */
fun formatCount(n: Int, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getIntegerInstance(locale).format(n)

/**
 * Formats included/excluded filter counts consistently as "+N / −M", "+N", "−M", or "".
 */
fun formatIncludeExclude(included: Int, excluded: Int): String = when {
    included > 0 && excluded > 0 -> "+$included / \u2212$excluded"
    included > 0 -> "+$included"
    excluded > 0 -> "\u2212$excluded"
    else -> ""
}

/**
 * Formats included/excluded counts for filter summaries, falling back to [emptyLabel] when empty.
 */
fun formatIncludeExcludeOrDefault(
    included: Int,
    excluded: Int,
    emptyLabel: String = "None"
): String = formatIncludeExclude(included, excluded).ifEmpty { emptyLabel }

/**
 * Formats a filter submenu primary action label ("Done (+N / −M)" or "Done").
 */
fun formatFilterDoneLabel(included: Int, excluded: Int = 0): String {
    val counts = formatIncludeExclude(included, excluded)
    return if (counts.isNotEmpty()) "Done ($counts)" else "Done"
}

/**
 * Formats a filter count suffix for apply buttons (" (+N / −M)" or " (+N / −M unit)").
 */
fun formatFilterCountSuffix(
    included: Int,
    excluded: Int,
    unit: String? = null
): String {
    val counts = formatIncludeExclude(included, excluded)
    return when {
        counts.isEmpty() -> ""
        unit != null -> " ($counts $unit)"
        else -> " ($counts)"
    }
}

/**
 * Strips common GitHub Markdown syntax from release notes and returns non-blank display lines.
 */
fun formatReleaseNotesLines(rawNotes: String): List<String> = rawNotes
    .lines()
    .map { line ->
        line.trim()
            .replace(Regex("""^#{1,6}\s*"""), "")
            .replace(Regex("""^[-*+]\s+"""), "• ")
            .replace(Regex("""\[([^\]]+)\]\([^)]+\)"""), "$1")
            .replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
            .replace(Regex("""__([^_]+)__"""), "$1")
            .replace(Regex("""`([^`]+)`"""), "$1")
            .trim()
    }
    .filter { it.isNotBlank() }

private val NUMERIC_HTML_ENTITY = Regex("&#(x?[0-9A-Fa-f]+);")

/**
 * Decodes numeric entities and the named ones scraped pages and API text use. `&amp;` is
 * decoded last so `&amp;lt;` stays the literal text `&lt;`.
 */
fun decodeHtmlEntities(raw: String): String {
    val withNumeric = NUMERIC_HTML_ENTITY.replace(raw) { match ->
        val token = match.groupValues[1]
        val codePoint = if (token.startsWith("x", ignoreCase = true)) {
            token.substring(1).toIntOrNull(16)
        } else {
            token.toIntOrNull()
        }
        if (codePoint == null || codePoint !in 0..0x10FFFF) match.value
        else String(Character.toChars(codePoint))
    }
    return withNumeric
        .replace("&nbsp;", " ")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
}
