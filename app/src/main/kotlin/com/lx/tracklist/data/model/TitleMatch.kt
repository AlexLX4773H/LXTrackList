package com.lx.tracklist.data.model

import java.text.Normalizer
import java.util.Locale

/**
 * Decides whether two titles name the same work. Pure string comparison, shared by metadata
 * lookups, merges and the Tachiyomi resolver.
 */
object TitleMatch {

    /**
     * Normalizes a title for confident exact matching:
     * - Converts to lowercase
     * - Strips combining diacritics / accents
     * - Replaces dashes, underscores, slashes with spaces
     * - Strips all punctuation and special characters (quotes, apostrophes, commas, colons, etc.)
     * - Collapses whitespace into single spaces and trims
     */
    fun normalizeTitle(title: String?): String {
        if (title.isNullOrBlank()) return ""
        val decomposed = Normalizer.normalize(title.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val withoutAccents = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val withSpaceSeparators = withoutAccents.replace(Regex("[-_/]"), " ")
        val onlyLettersDigitsAndSpace = withSpaceSeparators.replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
        return onlyLettersDigitsAndSpace.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Strips common brackets / suffixes / quality tags like (Manhwa), [Official], (Webtoon), [4K], [1080p], (Uncensored)
     */
    fun stripBracketedSuffixes(title: String): String {
        if (title.isBlank()) return ""
        val withoutAllBrackets = title
            .replace(Regex("[\\[\\(\\{（【［〔〈《].*?[\\]\\)\\}）】］〕〉》]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        val candidate = if (withoutAllBrackets.isNotBlank()) {
            withoutAllBrackets
        } else {
            title
                .replace(Regex("(?i)\\s*[\\[\\(\\{（【［〔〈《](?:official|manhwa|webtoon|manga|novel|comic|colored|color|uncensored|censored|digital|raw|hd|hq)[\\]\\)\\}）】］〕〉》]"), "")
                .replace(Regex("\\s*[\\[\\(\\{（【［〔〈《].*?[\\]\\)\\}）】］〕〉》]\\s*$"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        // Also remove standalone or delimited suffix variants like "- Uncensored" or "Uncensored"
        val withoutTrailingUncensored = candidate
            .replace(Regex("(?i)\\s*[-–—:]?\\s*uncensored\\s*$"), "")
            .trim()

        return withoutTrailingUncensored.ifBlank { candidate.ifBlank { title.trim() } }
    }

    /**
     * Determines whether candidate title or candidate's alternate titles exactly match the query title.
     * Match is confident ONLY if the normalized query (or normalized clean query) matches:
     * - the candidate's primary title
     * - or any of the candidate's alternate titles / synonyms
     * Checks exact normalized equality as well as space-agnostic equality (e.g. "Neverdie Extra" vs "Never Die Extra").
     */
    fun isConfidentExactMatch(
        queryTitle: String,
        candidateTitle: String?,
        candidateAltTitles: String? = null,
        entryAltTitles: String? = null
    ): Boolean {
        if (candidateTitle.isNullOrBlank()) return false
        if (isSingleTitleConfidentMatch(queryTitle, candidateTitle, candidateAltTitles)) return true

        if (!entryAltTitles.isNullOrBlank()) {
            val entryAlts = entryAltTitles.split("\n").map { it.trim() }.filter { it.isNotBlank() }
            for (alt in entryAlts) {
                if (isSingleTitleConfidentMatch(alt, candidateTitle, candidateAltTitles)) return true
            }
        }

        return false
    }

    private fun isSingleTitleConfidentMatch(
        queryTitle: String,
        candidateTitle: String,
        candidateAltTitles: String?
    ): Boolean {
        val normQuery = normalizeTitle(queryTitle)
        if (normQuery.isBlank()) return false

        val cleanQuery = stripBracketedSuffixes(queryTitle)
        val normCleanQuery = normalizeTitle(cleanQuery)

        val normCandidateTitle = normalizeTitle(candidateTitle)
        val cleanCandidateTitle = stripBracketedSuffixes(candidateTitle)
        val normCleanCandidate = normalizeTitle(cleanCandidateTitle)

        // 1. Primary title match
        if (isExactOrSpaceAgnosticMatch(normQuery, normCleanQuery, normCandidateTitle, normCleanCandidate)) {
            return true
        }

        // 2. Candidate alternate titles & synonyms
        val altTitles = candidateAltTitles?.split("\n")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
        for (alt in altTitles) {
            val normAlt = normalizeTitle(alt)
            val cleanAlt = stripBracketedSuffixes(alt)
            val normCleanAlt = normalizeTitle(cleanAlt)
            if (isExactOrSpaceAgnosticMatch(normQuery, normCleanQuery, normAlt, normCleanAlt)) {
                return true
            }
        }

        return false
    }

    private fun isExactOrSpaceAgnosticMatch(
        normQuery: String,
        normCleanQuery: String,
        normTarget: String,
        normCleanTarget: String
    ): Boolean {
        if (normTarget.isBlank() && normCleanTarget.isBlank()) return false

        // Exact match
        if (normTarget == normQuery || (normCleanQuery.isNotBlank() && normTarget == normCleanQuery)) {
            return true
        }
        if (normCleanTarget.isNotBlank() && (normCleanTarget == normQuery || normCleanTarget == normCleanQuery)) {
            return true
        }

        // Space-agnostic exact match (e.g. "Neverdie Extra" vs "Never Die Extra", "Solo-Leveling" vs "SoloLeveling")
        val noSpaceQuery = normQuery.replace(" ", "")
        val noSpaceCleanQuery = normCleanQuery.replace(" ", "")
        val noSpaceTarget = normTarget.replace(" ", "")
        val noSpaceCleanTarget = normCleanTarget.replace(" ", "")

        if (noSpaceTarget.isNotBlank() && (noSpaceTarget == noSpaceQuery || (noSpaceCleanQuery.isNotBlank() && noSpaceTarget == noSpaceCleanQuery))) {
            return true
        }
        if (noSpaceCleanTarget.isNotBlank() && (noSpaceCleanTarget == noSpaceQuery || (noSpaceCleanQuery.isNotBlank() && noSpaceCleanTarget == noSpaceCleanQuery))) {
            return true
        }

        return false
    }
}
